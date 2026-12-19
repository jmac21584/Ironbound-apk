package com.example.game

import com.example.data.EnchantmentType
import com.example.data.GameMode
import com.example.data.GearItem
import com.example.data.SkillNode
import com.example.data.WeaponArchetype
import java.util.UUID
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

class CombatPhysicsEngine(
    private val onEnemyKilled: (enemy: Actor, xp: Int, shards: Int, score: Int) -> Unit,
    private val onPlayerGearWorn: (itemId: String, amount: Float) -> Unit,
    private val onPlayerHeal: (amount: Float) -> Unit,
    private val onBonusReward: (xp: Int, shards: Int, score: Int) -> Unit = { _, _, _ -> }
) {
    private val rng = Random(System.nanoTime())

    fun step(
        state: GameWorldState,
        input: GameInput,
        dtRaw: Float,
        mode: GameMode,
        poiseBonus: Float
    ): GameWorldState {
        val dt = dtRaw.coerceIn(0.001f, 0.035f)
        val events = mutableListOf<CombatHaptic>()

        var timeSec = state.timeSec + dt
        var shake = (state.shakeIntensity - dt * 28f).coerceAtLeast(0f)
        var bannerTimer = (state.lastBannerTimer - dt).coerceAtLeast(0f)
        val bannerText = if (bannerTimer > 0f) state.lastBannerText else null

        // Micro hit-stop freeze frames for meaty physical blows
        if (state.hitStopTimer > 0f) {
            return state.copy(
                hitStopTimer = (state.hitStopTimer - dt).coerceAtLeast(0f),
                shakeIntensity = shake,
                timeSec = timeSec,
                lastBannerTimer = bannerTimer,
                lastBannerText = bannerText,
                pendingEvents = emptyList()
            )
        }

        val particles = state.particles.mapNotNull { p ->
            val nl = p.life - dt
            if (nl <= 0f) null
            else p.copy(
                x = p.x + p.vx * dt,
                y = p.y + p.vy * dt,
                vx = p.vx * (1f - dt * 3.8f),
                vy = p.vy * (1f - dt * 3.8f),
                life = nl
            )
        }.toMutableList()

        val floats = state.floatingNumbers.mapNotNull { f ->
            val nl = f.life - dt
            if (nl <= 0f) null
            else f.copy(y = f.y + f.vy * dt, vy = f.vy * 0.94f, life = nl)
        }.toMutableList()

        val decals = state.floor.decals.toMutableList()
        val props = state.floor.props.toMutableList()
        var walls = state.floor.walls
        var rooms = state.floor.rooms
        var puzzles = state.floor.puzzles
        var secretsFound = state.floor.secretsFound
        val lootList = state.floor.groundLoot.toMutableList()
        var hitStop = 0f
        var newBannerText = bannerText
        var newBannerTimer = bannerTimer

        // 1. Update player actor (passes live enemies for gentle attack-start aim assist)
        var player = updatePlayer(state.player, state.enemies, input, dt, poiseBonus, particles, decals, events)
        if (player.attackImpactBurstDone && !state.player.attackImpactBurstDone) {
            shake = max(shake, 5.2f)
        }

        // 2. Update enemies AI + physics
        val enemies = state.enemies.map { e ->
            if (!e.isAlive) e else updateEnemy(e, player, state.floor.walls, dt)
        }.toMutableList()

        // 3. Resolve actor-vs-wall, actor-vs-prop, and actor-vs-actor momentum collisions
        player = resolveWorldCollisions(player, state.floor.walls, props, dt)
        for (i in enemies.indices) {
            enemies[i] = resolveWorldCollisions(enemies[i], state.floor.walls, props, dt)
        }
        val separated = resolveActorCollisions(player, enemies, particles, floats, events)
        player = separated.first
        enemies.clear()
        enemies.addAll(separated.second)

        // 4. Weapon-vs-Wall clang physics (player — horizontal sweeps only so thrusts shine in corridors)
        val wallClangResult = if (player.attackPhase == AttackPhase.ACTIVE &&
            !WeaponAttackAnimations.specForKind(player.attackMoveKind).isThrust
        ) {
            checkWeaponWallCollision(player, state.floor.walls, particles, events)
        } else {
            player to false
        }
        player = wallClangResult.first
        if (wallClangResult.second) {
            shake = max(shake, 3.5f)
            val spec = WeaponAttackAnimations.specForKind(player.attackMoveKind)
            player = player.copy(
                attackPhase = AttackPhase.RECOVER,
                attackTimer = spec.windupSec + spec.activeSec,
                attackHitSpeed = 0f
            )
            player.weapon?.let { w ->
                val wear = if (w.enchantment == EnchantmentType.WARDENS_IRON) 0.5f else 0.9f
                onPlayerGearWorn(w.id, wear)
            }
        }

        // 5. Player weapon hitting crates & enemies during ACTIVE button-attack window
        val pTip = player.weaponTipPos()
        val pBase = player.weaponBasePos()
        val rawTipSpeed = Vec2(pTip.x - player.prevTipX, pTip.y - player.prevTipY).length() / dt
        val pTipSpeed = max(rawTipSpeed, player.attackHitSpeed)

        if (player.isAlive && !player.isDowned && !player.isStaggered &&
            player.attackPhase == AttackPhase.ACTIVE
        ) {
            // Check destructible crates & cracked secret masonry walls!
            for (i in props.indices) {
                val prop = props[i]
                if (prop.isOpen) continue
                if (prop.kind == PropKind.SECRET_WALL) {
                    val d = VisibilityShadowCaster.pointToSegmentDist(prop.x, prop.y, pBase.x, pBase.y, pTip.x, pTip.y)
                    if (d < prop.radius + 12f) {
                        val dmg = (pTipSpeed * 0.055f).coerceIn(12f, 26f)
                        val newHp = prop.hp - dmg
                        spawnBurst(particles, prop.x, prop.y, ParticleKind.DUST, 10, 160f)
                        spawnBurst(particles, prop.x, prop.y, ParticleKind.SHARD, 4, 130f)
                        shake = max(shake, 4.5f)
                        if (newHp <= 0f) {
                            props[i] = prop.copy(hp = 0f, isOpen = true)
                            walls = walls.filterNot { it.sealedByPropId == prop.id }
                            rooms = rooms.map { r ->
                                if (r.roomId == prop.puzzleRoomId) r.copy(isDiscovered = true) else r
                            }
                            secretsFound++
                            decals.add(Decal(prop.x, prop.y, 26f, rng.nextFloat() * 6.28f, DecalKind.CRACK, 0.72f))
                            particles.add(Particle(prop.x, prop.y, 0f, 0f, 28f, 0.55f, 0.55f, ParticleKind.SHOCKWAVE))
                            spawnBurst(particles, prop.x, prop.y, ParticleKind.EMBER, 12, 190f)
                            floats.add(FloatingNumber(prop.x, prop.y - 34f, -38f, "SECRET ROOM!", 0xFFF2B665, 1.5f, 1.5f, true))
                            events.add(CombatHaptic.SECRET_FOUND)
                            newBannerText = "Secret Chamber Discovered!"
                            newBannerTimer = 2.8f
                            onBonusReward(35 * state.floor.depth, 8 + state.floor.depth * 2, 140 * state.floor.depth)
                        } else {
                            props[i] = prop.copy(hp = newHp)
                            floats.add(FloatingNumber(prop.x, prop.y - 24f, -34f, "CRACK...", 0xFFD9C06C, 0.65f, 0.65f))
                            events.add(CombatHaptic.HEAVY_HIT)
                        }
                    }
                    continue
                }
                if (prop.kind != PropKind.CRATE) continue
                val d = VisibilityShadowCaster.pointToSegmentDist(prop.x, prop.y, pBase.x, pBase.y, pTip.x, pTip.y)
                if (d < prop.radius + 7f) {
                    val dmg = (pTipSpeed * 0.04f).coerceIn(5f, 22f)
                    val newHp = prop.hp - dmg
                    spawnBurst(particles, prop.x, prop.y, ParticleKind.DUST, 7, 130f)
                    if (newHp <= 0f) {
                        props[i] = prop.copy(hp = 0f, isOpen = true)
                        decals.add(Decal(prop.x, prop.y, 18f, rng.nextFloat() * 6.28f, DecalKind.CRACK, 0.55f))
                        if (rng.nextFloat() < 0.65f) {
                            lootList.add(
                                GroundLoot(
                                    id = UUID.randomUUID().toString(),
                                    x = prop.x,
                                    y = prop.y,
                                    item = LootGenerator.generateDrop(
                                        depth = state.floor.depth,
                                        mode = mode,
                                        isBoss = false,
                                        enemyTier = EnemyTier.STANDARD,
                                        rng = rng
                                    )
                                )
                            )
                        }
                        events.add(CombatHaptic.LIGHT_HIT)
                    } else {
                        props[i] = prop.copy(hp = newHp)
                    }
                }
            }

            // Check enemy impacts
            for (i in enemies.indices) {
                val target = enemies[i]
                if (!target.isAlive || target.id in player.hitTargetsThisSwing) continue
                val res = resolveMeleeStrike(
                    attacker = player,
                    defender = target,
                    tipSpeed = pTipSpeed,
                    mode = mode,
                    particles = particles,
                    floats = floats,
                    decals = decals,
                    events = events
                )
                if (res.connected) {
                    player = res.updatedAttacker
                    enemies[i] = res.updatedDefender
                    hitStop = max(hitStop, res.hitStop)
                    shake = max(shake, res.shake)
                    if (res.defenderDamaged && player.weapon != null) {
                        val wear = (if (player.weapon!!.enchantment == EnchantmentType.WARDENS_IRON) 0.55f else 1.0f) *
                            (if (res.isSweetSpot) 0.85f else 1.15f)
                        onPlayerGearWorn(player.weapon!!.id, wear)
                        if (player.weapon!!.enchantment == EnchantmentType.SANGUINE_BRASS && res.isSweetSpot) {
                            onPlayerHeal(3f)
                            floats.add(FloatingNumber(player.x, player.y - 26f, -38f, "+3", 0xFFD14F5A, 0.7f, 0.7f))
                        }
                        if (res.isSweetSpot && SkillNode.KEEN_TIMING in player.unlockedSkills && player.skillCooldowns.isNotEmpty()) {
                            player = player.copy(
                                skillCooldowns = player.skillCooldowns.mapValues { (_, cd) -> (cd - 1.0f).coerceAtLeast(0f) }
                            )
                        }
                    }
                    if (res.blocked && target.shield != null) {
                        // Shield deflection sound/sparks already emitted
                    }
                    if (!enemies[i].isAlive) {
                        val dead = enemies[i]
                        val arch = dead.archetype ?: EnemyArchetype.THRALL
                        val tier = dead.tier
                        val modeXpMult = if (mode == GameMode.IRONCLAD) 1.20f else 1.0f
                        val depthXpMult = 1f + (state.floor.depth - 1) * 0.22f
                        val xpReward = (arch.xpReward * tier.rewardMult * depthXpMult * modeXpMult).roundToInt()
                        val shardReward = (arch.shardReward * tier.rewardMult * (1f + (state.floor.depth - 1) * 0.15f)).roundToInt()
                        val scoreReward = (xpReward * 4 * state.floor.depth).coerceAtLeast(10)
                        onEnemyKilled(dead, xpReward, shardReward, scoreReward)
                        if (SkillNode.BLOOD_FRENZY in player.unlockedSkills) {
                            onPlayerHeal(12f)
                            floats.add(FloatingNumber(player.x, player.y - 34f, -42f, "+12 HP", 0xFFD14F5A, 0.8f, 0.8f))
                        }
                        decals.add(Decal(dead.x, dead.y, arch.radius * tier.scaleMult * 1.45f, rng.nextFloat() * 6.28f, DecalKind.BLOOD, 0.82f))
                        spawnBurst(particles, dead.x, dead.y, ParticleKind.BLOOD, if (arch.isBoss) 28 else 16, if (arch.isBoss) 280f else 220f)
                        if (arch.isBoss) {
                            events.add(CombatHaptic.BOSS_ROAR)
                            shake = max(shake, 11f)
                            spawnBurst(particles, dead.x, dead.y, ParticleKind.EMBER, 28, 260f)
                            spawnBurst(particles, dead.x, dead.y, ParticleKind.SHARD, 18, 210f)
                            particles.add(
                                Particle(dead.x, dead.y, 0f, 0f, dead.radius * 1.5f, 0.65f, 0.65f, ParticleKind.SHOCKWAVE)
                            )
                            val trophies = LootGenerator.generateBossTrophyDrops(state.floor.depth, mode, rng)
                            val allDrops = trophies + LootGenerator.makeConsumable(com.example.data.ConsumableKind.EMBER_FLASK)
                            val stepAngle = (PI * 2.0 / allDrops.size).toFloat()
                            allDrops.forEachIndexed { idx, drop ->
                                val ox = cos(idx * stepAngle) * 26f
                                val oy = sin(idx * stepAngle) * 26f
                                lootList.add(GroundLoot(UUID.randomUUID().toString(), dead.x + ox, dead.y + oy, drop))
                            }
                            val hasLegendary = trophies.any { it.rarity == com.example.data.ItemRarity.LEGENDARY }
                            floats.add(
                                FloatingNumber(
                                    dead.x,
                                    dead.y - 44f,
                                    -36f,
                                    when {
                                        hasLegendary -> "LEGENDARY DROP!"
                                        trophies.size > 1 -> "${trophies.size} TROPHIES!"
                                        else -> "TROPHY DROPPED!"
                                    },
                                    if (hasLegendary) 0xFFF2A93B else 0xFFE0A44D,
                                    1.6f,
                                    1.6f,
                                    true
                                )
                            )
                        } else {
                            val baseArchBonus = when (arch) {
                                EnemyArchetype.BRUTE, EnemyArchetype.EXECUTIONER -> 0.24f
                                EnemyArchetype.SHIELDBEARER, EnemyArchetype.STALKER -> 0.10f
                                else -> 0f
                            }
                            val dropChance = (tier.dropChance + baseArchBonus).coerceAtMost(0.95f)
                            if (rng.nextFloat() < dropChance) {
                                val drop = LootGenerator.generateDrop(
                                    depth = state.floor.depth,
                                    mode = mode,
                                    isBoss = false,
                                    enemyTier = tier,
                                    rng = rng
                                )
                                lootList.add(GroundLoot(UUID.randomUUID().toString(), dead.x, dead.y, drop))
                                if (tier == EnemyTier.ELITE || tier == EnemyTier.VETERAN) {
                                    spawnBurst(particles, dead.x, dead.y, ParticleKind.SHARD, if (tier == EnemyTier.ELITE) 12 else 6, 175f)
                                    floats.add(
                                        FloatingNumber(
                                            dead.x,
                                            dead.y - 34f,
                                            -30f,
                                            if (tier == EnemyTier.ELITE) "ELITE LOOT!" else "VETERAN LOOT",
                                            if (tier == EnemyTier.ELITE) 0xFFA26FD4 else 0xFF7CB86F,
                                            1.05f,
                                            1.05f,
                                            tier == EnemyTier.ELITE
                                        )
                                    )
                                }
                            }
                        }
                    } else if (enemies[i].isBoss && enemies[i].bossPhase == 1 && enemies[i].hp <= enemies[i].maxHp * 0.5f) {
                        // Trigger terrifying Phase 2 Enrage!
                        enemies[i] = enemies[i].copy(
                            bossPhase = 2,
                            bossSpecialCooldown = 1.6f,
                            staggerTimer = 0f,
                            knockdownTimer = 0f
                        )
                        events.add(CombatHaptic.BOSS_ROAR)
                        shake = max(shake, 9.5f)
                        hitStop = max(hitStop, 0.06f)
                        spawnBurst(particles, enemies[i].x, enemies[i].y, ParticleKind.EMBER, 22, 260f)
                        particles.add(
                            Particle(enemies[i].x, enemies[i].y, 0f, 0f, enemies[i].radius * 1.4f, 0.58f, 0.58f, ParticleKind.SHOCKWAVE)
                        )
                        floats.add(FloatingNumber(enemies[i].x, enemies[i].y - 38f, -35f, "ENRAGED!", 0xFFFF5252, 1.2f, 1.2f, true))
                    }
                }
            }
        }

        // 5b. Active Warrior Skill AoE / Lunge Hit Processing (Whirlwind, Breaker Lunge, Ground Slam)
        val activeSkill = player.activeSkillKind
        if (player.isAlive && !player.isDowned && !player.isStaggered && activeSkill != null) {
            val hitRadius = when (activeSkill) {
                SkillNode.WHIRLWIND_CLEAVE -> player.weaponLength() + 42f
                SkillNode.EARTH_SHATTER -> 132f
                SkillNode.VAULTING_LUNGE -> player.weaponLength() + 26f
                else -> 0f
            }
            val hitWindowOpen = when (activeSkill) {
                SkillNode.WHIRLWIND_CLEAVE -> player.activeSkillTimer in 0.04f..0.40f
                SkillNode.EARTH_SHATTER -> player.activeSkillTimer in 0.14f..0.28f
                SkillNode.VAULTING_LUNGE -> player.activeSkillTimer in 0.03f..0.30f
                else -> false
            }
            if (hitWindowOpen && hitRadius > 0f) {
                val weapon = player.weapon
                val wBase = (weapon?.totalOffense ?: 18f) * (weapon?.effectiveMultiplier(player.strength, player.agility, player.endurance) ?: 1f)
                val mightMult = if (SkillNode.IRON_EDGE in player.unlockedSkills) 1.16f else 1.0f
                val skillDmgMult = when (activeSkill) {
                    SkillNode.WHIRLWIND_CLEAVE -> 1.38f
                    SkillNode.VAULTING_LUNGE -> 1.48f
                    SkillNode.EARTH_SHATTER -> 1.62f
                    else -> 1.0f
                } * mightMult * (1f + player.strength * 0.06f)
                var hitAny = player.hitTargetsThisSwing

                for (i in enemies.indices) {
                    val target = enemies[i]
                    if (!target.isAlive || target.id in hitAny) continue
                    val dx = target.x - player.x
                    val dy = target.y - player.y
                    val dist = sqrt(dx * dx + dy * dy)
                    if (dist > hitRadius + target.radius) continue
                    if (activeSkill == SkillNode.VAULTING_LUNGE) {
                        val diff = abs(angleDiff(atan2(dy, dx), player.attackBaseAngle))
                        if (diff > 0.72f) continue
                    }
                    hitAny = hitAny + target.id
                    val (mitSlash, mitPierce, mitCrush) = target.armorMitigation()
                    val avgMit = when (activeSkill) {
                        SkillNode.VAULTING_LUNGE -> mitPierce * 0.55f // ignores half armor!
                        SkillNode.EARTH_SHATTER -> mitCrush * 0.45f
                        else -> mitSlash * 0.65f
                    }
                    val downedMult = if (target.isDowned) 1.45f else 1.0f
                    val frenzyMult = if (SkillNode.BLOOD_FRENZY in player.unlockedSkills && (target.isDowned || target.isStaggered)) 1.24f else 1.0f
                    val dmg = (wBase * skillDmgMult * (1f - avgMit) * downedMult * frenzyMult).coerceAtLeast(8f)
                    val pushDir = Vec2(dx, dy).normalized()
                    val pushForce = when (activeSkill) {
                        SkillNode.EARTH_SHATTER -> 300f
                        SkillNode.WHIRLWIND_CLEAVE -> 240f
                        else -> 270f
                    } / target.bodyMass
                    val newHp = (target.hp - dmg).coerceAtLeast(0f)
                    val triggersDown = activeSkill == SkillNode.EARTH_SHATTER || target.balance - 60f <= 0.1f
                    enemies[i] = target.copy(
                        hp = newHp,
                        vx = target.vx + pushDir.x * pushForce,
                        vy = target.vy + pushDir.y * pushForce,
                        balance = if (triggersDown) target.maxBalance * 0.45f else (target.balance - 52f).coerceAtLeast(0f),
                        staggerTimer = if (!triggersDown) 0.70f else target.staggerTimer,
                        knockdownTimer = if (triggersDown) 1.65f else target.knockdownTimer,
                        hitFlashTimer = 0.2f
                    )
                    val callout = when (activeSkill) {
                        SkillNode.EARTH_SHATTER -> "SLAM ${dmg.roundToInt()}!"
                        SkillNode.VAULTING_LUNGE -> "BREAK ${dmg.roundToInt()}!"
                        else -> "SPIN ${dmg.roundToInt()}!"
                    }
                    val calloutColor = when (activeSkill) {
                        SkillNode.EARTH_SHATTER -> 0xFF7CB86F
                        SkillNode.VAULTING_LUNGE -> 0xFFF2B665
                        else -> 0xFFD14F5A
                    }
                    floats.add(FloatingNumber(target.x, target.y - 30f, -46f, callout, calloutColor, 0.92f, 0.92f, true))
                    spawnBurst(particles, target.x, target.y, if (activeSkill == SkillNode.EARTH_SHATTER) ParticleKind.EMBER else ParticleKind.SPARK, 10, 230f)
                    decals.add(Decal(target.x, target.y, 12f, pushDir.angle(), DecalKind.BLOOD, 0.65f))
                    events.add(if (triggersDown) CombatHaptic.STAGGER else CombatHaptic.HEAVY_HIT)
                    hitStop = max(hitStop, 0.036f)
                    shake = max(shake, 6.2f)

                    if (!enemies[i].isAlive) {
                        val dead = enemies[i]
                        val arch = dead.archetype ?: EnemyArchetype.THRALL
                        val tier = dead.tier
                        val modeXpMult = if (mode == GameMode.IRONCLAD) 1.20f else 1.0f
                        val depthXpMult = 1f + (state.floor.depth - 1) * 0.22f
                        val xpReward = (arch.xpReward * tier.rewardMult * depthXpMult * modeXpMult).roundToInt()
                        val shardReward = (arch.shardReward * tier.rewardMult * (1f + (state.floor.depth - 1) * 0.15f)).roundToInt()
                        val scoreReward = (xpReward * 4 * state.floor.depth).coerceAtLeast(10)
                        onEnemyKilled(dead, xpReward, shardReward, scoreReward)
                        if (SkillNode.BLOOD_FRENZY in player.unlockedSkills) {
                            onPlayerHeal(12f)
                            floats.add(FloatingNumber(player.x, player.y - 34f, -42f, "+12 HP", 0xFFD14F5A, 0.8f, 0.8f))
                        }
                        decals.add(Decal(dead.x, dead.y, arch.radius * tier.scaleMult * 1.45f, rng.nextFloat() * 6.28f, DecalKind.BLOOD, 0.82f))
                        spawnBurst(particles, dead.x, dead.y, ParticleKind.BLOOD, if (arch.isBoss) 28 else 16, if (arch.isBoss) 280f else 220f)
                        if (arch.isBoss) {
                            events.add(CombatHaptic.BOSS_ROAR)
                            shake = max(shake, 11f)
                            spawnBurst(particles, dead.x, dead.y, ParticleKind.EMBER, 28, 260f)
                            spawnBurst(particles, dead.x, dead.y, ParticleKind.SHARD, 18, 210f)
                            particles.add(Particle(dead.x, dead.y, 0f, 0f, dead.radius * 1.5f, 0.65f, 0.65f, ParticleKind.SHOCKWAVE))
                            val trophies = LootGenerator.generateBossTrophyDrops(state.floor.depth, mode, rng)
                            val allDrops = trophies + LootGenerator.makeConsumable(com.example.data.ConsumableKind.EMBER_FLASK)
                            val stepAngle = (PI * 2.0 / allDrops.size).toFloat()
                            allDrops.forEachIndexed { idx, drop ->
                                lootList.add(GroundLoot(UUID.randomUUID().toString(), dead.x + cos(idx * stepAngle) * 26f, dead.y + sin(idx * stepAngle) * 26f, drop))
                            }
                            val hasLegendary = trophies.any { it.rarity == com.example.data.ItemRarity.LEGENDARY }
                            floats.add(FloatingNumber(dead.x, dead.y - 44f, -36f, if (hasLegendary) "LEGENDARY DROP!" else "TROPHY DROPPED!", if (hasLegendary) 0xFFF2A93B else 0xFFE0A44D, 1.6f, 1.6f, true))
                        } else {
                            val baseArchBonus = when (arch) {
                                EnemyArchetype.BRUTE, EnemyArchetype.EXECUTIONER -> 0.24f
                                EnemyArchetype.SHIELDBEARER, EnemyArchetype.STALKER -> 0.10f
                                else -> 0f
                            }
                            if (rng.nextFloat() < (tier.dropChance + baseArchBonus).coerceAtMost(0.95f)) {
                                lootList.add(GroundLoot(UUID.randomUUID().toString(), dead.x, dead.y, LootGenerator.generateDrop(state.floor.depth, mode, false, tier, rng)))
                            }
                        }
                    } else if (enemies[i].isBoss && enemies[i].bossPhase == 1 && enemies[i].hp <= enemies[i].maxHp * 0.5f) {
                        enemies[i] = enemies[i].copy(bossPhase = 2, bossSpecialCooldown = 1.6f, staggerTimer = 0f, knockdownTimer = 0f)
                        events.add(CombatHaptic.BOSS_ROAR)
                        shake = max(shake, 9.5f)
                        particles.add(Particle(enemies[i].x, enemies[i].y, 0f, 0f, enemies[i].radius * 1.4f, 0.58f, 0.58f, ParticleKind.SHOCKWAVE))
                        floats.add(FloatingNumber(enemies[i].x, enemies[i].y - 38f, -35f, "ENRAGED!", 0xFFFF5252, 1.2f, 1.2f, true))
                    }
                }
                player = player.copy(hitTargetsThisSwing = hitAny)
            }
        }

        // 6. Enemy weapons & Boss Special Shockwave Slam hitting player
        var killedBy = state.killedBy
        for (i in enemies.indices) {
            val e = enemies[i]
            if (!e.isAlive || e.isDowned || e.isStaggered) continue

            // Boss dread aura wake-up roar on first sight
            if (e.isBoss && !e.bossAggroed && player.isAlive) {
                val d = (Vec2(player.x, player.y) - Vec2(e.x, e.y)).length()
                if (d < 420f && VisibilityShadowCaster.hasLineOfSight(e.x, e.y, player.x, player.y, state.floor.walls)) {
                    enemies[i] = e.copy(bossAggroed = true)
                    events.add(CombatHaptic.BOSS_ROAR)
                    shake = max(shake, 6.5f)
                    particles.add(Particle(e.x, e.y, 0f, 0f, e.radius * 1.4f, 0.65f, 0.65f, ParticleKind.SHOCKWAVE))
                    floats.add(FloatingNumber(e.x, e.y - 42f, -26f, e.bossTitle, 0xFFE0A44D, 1.5f, 1.5f, true))
                }
            }

            // Boss shockwave slam burst!
            if (e.isBoss && e.aiPhase == AiPhase.SPECIAL_SLAM && player.id !in e.hitTargetsThisSwing) {
                val blastRadius = e.radius + 94f + (if (e.bossPhase == 2) 18f else 0f)
                particles.add(Particle(e.x, e.y, 0f, 0f, blastRadius * 0.45f, 0.45f, 0.45f, ParticleKind.SHOCKWAVE))
                spawnBurst(particles, e.x, e.y, ParticleKind.EMBER, 18, 250f)
                spawnBurst(particles, e.x, e.y, ParticleKind.DUST, 14, 190f)
                shake = max(shake, 8.5f)
                events.add(CombatHaptic.BOSS_ROAR)
                val dist = (Vec2(player.x, player.y) - Vec2(e.x, e.y)).length()
                enemies[i] = enemies[i].copy(hitTargetsThisSwing = e.hitTargetsThisSwing + player.id)
                if (dist <= blastRadius && player.isAlive && player.invulnTimer <= 0f) {
                    val push = (Vec2(player.x - e.x, player.y - e.y)).normalized()
                    val raw = (24f + state.floor.depth * 4.5f) * (if (e.bossPhase == 2) 1.25f else 1.0f) *
                        (if (mode == GameMode.PILGRIM) 0.78f else 1.0f)
                    val newHp = (player.hp - raw).coerceAtLeast(0f)
                    val newBal = (player.balance - 58f).coerceAtLeast(0f)
                    player = player.copy(
                        hp = newHp,
                        vx = player.vx + push.x * 290f,
                        vy = player.vy + push.y * 290f,
                        balance = if (newBal <= 0.1f) player.maxBalance * 0.45f else newBal,
                        staggerTimer = if (newBal > 0.1f) 0.55f else player.staggerTimer,
                        knockdownTimer = if (newBal <= 0.1f) 1.2f else player.knockdownTimer,
                        hitFlashTimer = 0.22f,
                        invulnTimer = 0.3f
                    )
                    floats.add(FloatingNumber(player.x, player.y - 28f, -44f, "SLAM ${raw.roundToInt()}", 0xFFFF5252, 0.9f, 0.9f, true))
                    events.add(CombatHaptic.PLAYER_HURT)
                    if (!player.isAlive && killedBy == null) killedBy = e.name
                }
                continue
            }

            val eTip = e.weaponTipPos()
            val eTipSpeed = Vec2(eTip.x - e.prevTipX, eTip.y - e.prevTipY).length() / dt
            if (e.aiPhase == AiPhase.SWING && (abs(e.weaponAngVel) > 2.2f || eTipSpeed > 210f) &&
                player.id !in e.hitTargetsThisSwing && player.isAlive && player.invulnTimer <= 0f
            ) {
                val res = resolveMeleeStrike(
                    attacker = e,
                    defender = player,
                    tipSpeed = max(eTipSpeed, 260f),
                    mode = mode,
                    particles = particles,
                    floats = floats,
                    decals = decals,
                    events = events
                )
                if (res.connected) {
                    enemies[i] = res.updatedAttacker
                    player = res.updatedDefender
                    hitStop = max(hitStop, res.hitStop)
                    shake = max(shake, res.shake)
                    if (res.blocked && player.shield != null) {
                        val wear = if (player.shield!!.enchantment == EnchantmentType.WARDENS_IRON) 0.9f else 1.8f
                        onPlayerGearWorn(player.shield!!.id, wear)
                    } else if (res.defenderDamaged) {
                        player.chest?.let { onPlayerGearWorn(it.id, 1.1f) }
                        if (rng.nextFloat() < 0.5f) player.helm?.let { onPlayerGearWorn(it.id, 0.8f) }
                    }
                    if (!player.isAlive && killedBy == null) {
                        killedBy = e.name
                    }
                }
            }
        }

        // Keep corpses cleaned out
        val aliveEnemies = enemies.filter { it.isAlive }
        val bossStillAlive = aliveEnemies.any { it.isBoss }

        // Ambient dread wisps drifting off bosses & spectral enemies
        if (rng.nextFloat() < 0.45f) {
            val scaryOnes = aliveEnemies.filter {
                it.isBoss || it.archetype == EnemyArchetype.STALKER || it.archetype == EnemyArchetype.ACOLYTE
            }
            if (scaryOnes.isNotEmpty()) {
                val s = scaryOnes.random(rng)
                if ((Vec2(s.x, s.y) - Vec2(player.x, player.y)).length() < 460f) {
                    particles.add(
                        Particle(
                            x = s.x + rng.nextFloat() * s.radius * 1.4f - s.radius * 0.7f,
                            y = s.y + rng.nextFloat() * s.radius * 1.4f - s.radius * 0.7f,
                            vx = rng.nextFloat() * 20f - 10f,
                            vy = -16f - rng.nextFloat() * 22f,
                            size = if (s.isBoss) 3.4f else 2.2f,
                            life = 0.7f,
                            maxLife = 0.7f,
                            kind = if (s.isBoss && s.bossPhase == 2) ParticleKind.EMBER else ParticleKind.DUST
                        )
                    )
                }
            }
        }

        // Ambient brazier embers
        if (rng.nextFloat() < 0.35f) {
            val braziers = props.filter { it.kind == PropKind.BRAZIER }
            if (braziers.isNotEmpty()) {
                val b = braziers.random(rng)
                if ((Vec2(b.x, b.y) - Vec2(player.x, player.y)).length() < 460f) {
                    particles.add(
                        Particle(
                            x = b.x + rng.nextFloat() * 10f - 5f,
                            y = b.y + rng.nextFloat() * 10f - 5f,
                            vx = rng.nextFloat() * 24f - 12f,
                            vy = -18f - rng.nextFloat() * 26f,
                            size = 1.8f + rng.nextFloat() * 2f,
                            life = 0.65f,
                            maxLife = 0.65f,
                            kind = ParticleKind.EMBER
                        )
                    )
                }
            }
        }

        // 7. Pressure-Plate Puzzle Room ticking & auto-stepping activation
        if (puzzles.any { !it.isSolved && it.kind == PuzzleKind.PRESSURE_PLATES }) {
            val updatedPuzzles = puzzles.toMutableList()
            for (pIdx in updatedPuzzles.indices) {
                val meta = updatedPuzzles[pIdx]
                if (meta.isSolved || meta.kind != PuzzleKind.PRESSURE_PLATES) continue
                var activeCount = 0
                for (i in props.indices) {
                    val pr = props[i]
                    if (pr.kind != PropKind.PUZZLE_PLATE || pr.puzzleRoomId != meta.roomId) continue
                    val dist = Vec2(player.x - pr.x, player.y - pr.y).length()
                    val onPlate = player.isAlive && dist < pr.radius + player.radius * 0.55f
                    if (onPlate) {
                        if (!pr.puzzleActive) {
                            events.add(CombatHaptic.PARRY)
                            spawnBurst(particles, pr.x, pr.y, ParticleKind.SHARD, 10, 150f)
                            floats.add(FloatingNumber(pr.x, pr.y - 26f, -34f, "SEAL LIT!", 0xFF6AD5FF, 0.9f, 0.9f, true))
                        }
                        props[i] = pr.copy(puzzleActive = true, puzzleTimer = 14f)
                        activeCount++
                    } else if (pr.puzzleActive) {
                        val rem = (pr.puzzleTimer - dt).coerceAtLeast(0f)
                        if (rem <= 0f) {
                            props[i] = pr.copy(puzzleActive = false, puzzleTimer = 0f)
                        } else {
                            props[i] = pr.copy(puzzleTimer = rem)
                            activeCount++
                        }
                    }
                }
                if (activeCount >= meta.totalSteps) {
                    updatedPuzzles[pIdx] = meta.copy(progress = meta.totalSteps, isSolved = true)
                    for (i in props.indices) {
                        val pr = props[i]
                        if (pr.id == meta.chestId) {
                            props[i] = pr.copy(isLocked = false)
                            particles.add(Particle(pr.x, pr.y, 0f, 0f, 30f, 0.65f, 0.65f, ParticleKind.SHOCKWAVE))
                            spawnBurst(particles, pr.x, pr.y, ParticleKind.SHARD, 18, 220f)
                            floats.add(FloatingNumber(pr.x, pr.y - 38f, -40f, "VAULT UNSEALED!", 0xFF6AD5FF, 1.5f, 1.5f, true))
                        } else if (pr.kind == PropKind.PUZZLE_PLATE && pr.puzzleRoomId == meta.roomId) {
                            props[i] = pr.copy(puzzleActive = true, puzzleTimer = 999f)
                        }
                    }
                    events.add(CombatHaptic.PUZZLE_SOLVED)
                    shake = max(shake, 8f)
                    newBannerText = "Runic Vault Unsealed!"
                    newBannerTimer = 2.8f
                    onBonusReward(50 * state.floor.depth, 10 + state.floor.depth * 3, 200 * state.floor.depth)
                } else {
                    updatedPuzzles[pIdx] = meta.copy(progress = activeCount)
                }
            }
            puzzles = updatedPuzzles
        }

        // Ambient golden dust shimmer drifting off intact secret walls (fair discovery clue!)
        if (rng.nextFloat() < 0.35f) {
            for (sw in props) {
                if (sw.kind == PropKind.SECRET_WALL && !sw.isOpen) {
                    if ((Vec2(sw.x, sw.y) - Vec2(player.x, player.y)).length() < 340f) {
                        particles.add(
                            Particle(
                                x = sw.x + rng.nextFloat() * 26f - 13f,
                                y = sw.y + rng.nextFloat() * 26f - 13f,
                                vx = rng.nextFloat() * 14f - 7f,
                                vy = -12f - rng.nextFloat() * 16f,
                                size = 2.2f + rng.nextFloat() * 1.4f,
                                life = 0.7f,
                                maxLife = 0.7f,
                                kind = ParticleKind.SHARD
                            )
                        )
                    }
                }
            }
        }

        // Trim decals & particles to keep frame time locked at 60 FPS
        val trimmedDecals = if (decals.size > 90) decals.takeLast(90) else decals
        val trimmedParticles = if (particles.size > 130) particles.takeLast(130) else particles

        // Camera smoothly leads toward player facing & velocity
        val leadX = cos(player.facingAngle) * 26f + player.vx * 0.14f
        val leadY = sin(player.facingAngle) * 26f + player.vy * 0.14f
        val camLerp = (dt * 7.5f).coerceAtMost(1f)
        val camX = state.cameraX + ((player.x + leadX) - state.cameraX) * camLerp
        val camY = state.cameraY + ((player.y + leadY) - state.cameraY) * camLerp

        // Determine nearest contextual interaction prompt
        val prompt = findInteractPrompt(player, props, lootList, state.floor.npcs, bossStillAlive)

        return state.copy(
            floor = state.floor.copy(
                rooms = rooms,
                walls = walls,
                props = props,
                groundLoot = lootList.map { it.copy(bobPhase = it.bobPhase + dt * 2.8f) },
                decals = trimmedDecals,
                puzzles = puzzles,
                secretsFound = secretsFound
            ),
            player = player,
            enemies = aliveEnemies,
            particles = trimmedParticles,
            floatingNumbers = floats,
            cameraX = camX,
            cameraY = camY,
            shakeIntensity = shake,
            hitStopTimer = hitStop,
            timeSec = timeSec,
            interactPrompt = prompt,
            killedBy = killedBy,
            pendingEvents = events,
            lastBannerText = newBannerText,
            lastBannerTimer = newBannerTimer
        )
    }

    private fun updatePlayer(
        p: Actor,
        enemies: List<Actor>,
        input: GameInput,
        dt: Float,
        poiseBonus: Float,
        particles: MutableList<Particle>,
        decals: MutableList<Decal>,
        events: MutableList<CombatHaptic>
    ): Actor {
        if (!p.isAlive) return p

        val prevTip = p.weaponTipPos()
        var stagger = (p.staggerTimer - dt).coerceAtLeast(0f)
        var knockdown = (p.knockdownTimer - dt).coerceAtLeast(0f)
        var hitFlash = (p.hitFlashTimer - dt).coerceAtLeast(0f)
        var invuln = (p.invulnTimer - dt).coerceAtLeast(0f)
        var dashTimer = (p.dashTimer - dt).coerceAtLeast(0f)
        var dashCd = (p.dashCooldown - dt).coerceAtLeast(0f)
        var swingCd = (p.swingCooldown - dt).coerceAtLeast(0f)

        var attackPhase = p.attackPhase
        var attackMoveKind = p.attackMoveKind
        var attackTimer = p.attackTimer
        var attackDuration = p.attackDuration
        var attackComboStep = p.attackComboStep
        var attackComboWindow = (p.attackComboWindow - dt).coerceAtLeast(0f)
        var attackBaseAngle = p.attackBaseAngle
        var attackQueued = p.attackQueued
        var attackHitSpeed = p.attackHitSpeed
        var attackImpactBurstDone = p.attackImpactBurstDone
        var hitTargets = p.hitTargetsThisSwing

        val burden = p.encumbranceRatio
        val speedFactor = (1.12f - (burden - 0.35f) * 0.42f).coerceIn(0.60f, 1.12f)
        val agiBonus = 1f + p.agility * 0.032f
        val weapon = p.weapon
        val arch = weapon?.weaponArchetype
        val reqPenalty = weapon?.requirementPenalty(p.strength, p.agility, p.endurance) ?: 0f
        val enchantSpeedMult = if (weapon?.enchantment == EnchantmentType.SURE_BALANCED) 1.22f else 1.0f
        val quickstepMult = if (SkillNode.FLEET_FOOT in p.unlockedSkills) 1.15f else 1.0f
        val stamDiscount = if (SkillNode.FLEET_FOOT in p.unlockedSkills) 0.82f else 1.0f
        val animSpeed = (1f + p.agility * 0.025f) * enchantSpeedMult * quickstepMult * (1f - reqPenalty * 0.38f)

        val moveVec = Vec2(input.moveX, input.moveY)
        val moveMag = moveVec.length().coerceAtMost(1f)
        var vx = p.vx
        var vy = p.vy
        var stamina = p.stamina
        var balance = p.balance
        var facingAngle = p.facingAngle

        // Tick down active skill cooldowns
        var skillCooldowns = p.skillCooldowns.mapValues { (_, cd) -> (cd - dt).coerceAtLeast(0f) }.filterValues { it > 0.01f }
        var activeSkillKind = p.activeSkillKind
        var activeSkillTimer = p.activeSkillTimer

        // Cancel combo window when expired while idle
        if (attackPhase == AttackPhase.NONE && attackComboWindow <= 0f) {
            attackComboStep = 0
        }

        // Record buffered button press / hold-to-chain
        val wantsAttack = input.attackQueued || input.attackHeld
        if (input.attackQueued && attackPhase != AttackPhase.NONE) {
            attackQueued = true
        }

        // Trigger newly unlocked Active Skill Attack!
        val requestedSkill = input.skillQueued
        if (requestedSkill != null &&
            requestedSkill in p.unlockedSkills &&
            requestedSkill.isActiveSkill &&
            (skillCooldowns[requestedSkill] ?: 0f) <= 0f &&
            activeSkillKind == null &&
            stagger <= 0f &&
            knockdown <= 0f &&
            stamina >= requestedSkill.staminaCost * stamDiscount
        ) {
            val refAngle = if (moveMag > 0.25f) moveVec.angle() else facingAngle
            val assistTarget = enemies.filter { it.isAlive }.minByOrNull { e ->
                val d = sqrt((e.x - p.x) * (e.x - p.x) + (e.y - p.y) * (e.y - p.y))
                d
            }?.takeIf { e ->
                val d = sqrt((e.x - p.x) * (e.x - p.x) + (e.y - p.y) * (e.y - p.y))
                d < 220f + e.radius
            }
            attackBaseAngle = if (assistTarget != null && requestedSkill == SkillNode.VAULTING_LUNGE) {
                atan2(assistTarget.y - p.y, assistTarget.x - p.x)
            } else refAngle
            facingAngle = attackBaseAngle
            activeSkillKind = requestedSkill
            activeSkillTimer = 0f
            attackPhase = AttackPhase.NONE
            attackQueued = false
            hitTargets = emptySet()
            stamina = (stamina - requestedSkill.staminaCost * stamDiscount).coerceAtLeast(0f)
            skillCooldowns = skillCooldowns + (requestedSkill to requestedSkill.cooldownSec)
            when (requestedSkill) {
                SkillNode.VAULTING_LUNGE -> {
                    vx = cos(attackBaseAngle) * 540f * speedFactor
                    vy = sin(attackBaseAngle) * 540f * speedFactor
                    invuln = 0.24f
                    spawnBurst(particles, p.x, p.y, ParticleKind.DUST, 9, 140f)
                }
                SkillNode.EARTH_SHATTER -> {
                    particles.add(Particle(p.x, p.y, 0f, 0f, 24f, 0.45f, 0.45f, ParticleKind.SHOCKWAVE))
                    spawnBurst(particles, p.x, p.y, ParticleKind.DUST, 14, 210f)
                    spawnBurst(particles, p.x, p.y, ParticleKind.EMBER, 12, 200f)
                    decals.add(Decal(p.x, p.y, 24f, attackBaseAngle, DecalKind.CRACK, 0.7f))
                    events.add(CombatHaptic.BOSS_ROAR)
                }
                SkillNode.WHIRLWIND_CLEAVE -> {
                    spawnBurst(particles, p.x, p.y, ParticleKind.SPARK, 12, 220f)
                    events.add(CombatHaptic.HEAVY_HIT)
                }
                else -> Unit
            }
        }

        // Allow crisp dash cancel during idle or recovery
        val dashCost = 20f * stamDiscount
        val canDash = input.dashQueued && dashCd <= 0f && stagger <= 0f && knockdown <= 0f &&
            activeSkillKind == null && stamina >= dashCost && (attackPhase == AttackPhase.NONE || attackPhase == AttackPhase.RECOVER)
        if (canDash) {
            val dir = if (moveMag > 0.15f) moveVec.normalized() else Vec2.fromAngle(facingAngle)
            vx = dir.x * 460f * speedFactor
            vy = dir.y * 460f * speedFactor
            dashTimer = 0.19f
            dashCd = 0.72f
            invuln = 0.22f
            stamina = (stamina - dashCost).coerceAtLeast(0f)
            attackPhase = AttackPhase.NONE
            attackQueued = false
            attackHitSpeed = 0f
            spawnBurst(particles, p.x, p.y, ParticleKind.DUST, 6, 95f)
        } else {
            val attackingMoveSlow = when {
                activeSkillKind == SkillNode.WHIRLWIND_CLEAVE -> 0.85f
                activeSkillKind == SkillNode.EARTH_SHATTER -> 0.20f
                activeSkillKind == SkillNode.VAULTING_LUNGE -> 0.15f
                attackPhase == AttackPhase.WINDUP -> 0.45f
                attackPhase == AttackPhase.ACTIVE -> 0.32f
                attackPhase == AttackPhase.RECOVER -> 0.58f
                else -> 1f
            }
            val guardSlow = if (input.guardHeld && p.shield != null && attackPhase == AttackPhase.NONE && activeSkillKind == null) 0.62f else 1f
            val maxMoveSpeed = 196f * speedFactor * agiBonus * guardSlow * attackingMoveSlow
            if (dashTimer <= 0f && knockdown <= 0f && activeSkillKind != SkillNode.VAULTING_LUNGE) {
                val accel = if (stagger > 0f) 260f else 1020f * speedFactor
                val targetVx = moveVec.x * maxMoveSpeed
                val targetVy = moveVec.y * maxMoveSpeed
                val alpha = (dt * (accel / 150f)).coerceAtMost(1f)
                vx += (targetVx - vx) * alpha
                vy += (targetVy - vy) * alpha
            } else {
                vx *= (1f - dt * (if (activeSkillKind == SkillNode.VAULTING_LUNGE) 3.4f else 5.2f))
                vy *= (1f - dt * (if (activeSkillKind == SkillNode.VAULTING_LUNGE) 3.4f else 5.2f))
            }
        }

        // Interrupt swing if staggered or knocked down
        if (stagger > 0f || knockdown > 0f) {
            attackPhase = AttackPhase.NONE
            attackQueued = false
            attackHitSpeed = 0f
            attackImpactBurstDone = false
            activeSkillKind = null
            activeSkillTimer = 0f
        }

        val x = p.x + vx * dt
        val y = p.y + vy * dt
        val speedNow = sqrt(vx * vx + vy * vy)
        val stepPhase = p.stepPhase + speedNow * dt * 0.048f

        // Smooth facing follows left movement stick when not locked in a swing/skill
        if (attackPhase == AttackPhase.NONE && activeSkillKind == null && moveMag > 0.22f && dashTimer <= 0f) {
            val facingTurnSpeed = 12.5f * speedFactor
            facingAngle += angleDiff(moveVec.angle(), facingAngle) * (dt * facingTurnSpeed).coerceAtMost(1f)
        }

        val isGuarding = input.guardHeld && attackPhase == AttackPhase.NONE && activeSkillKind == null && stagger <= 0f && knockdown <= 0f && p.shield != null && stamina > 5f
        val guardActiveTime = if (isGuarding) p.guardActiveTime + dt else 0f

        // Helper lambda logic to start an attack step with gentle target lock assist
        fun beginAttackStep(stepIndex: Int) {
            val spec = WeaponAttackAnimations.moveFor(arch, stepIndex)
            val cost = spec.staminaCost * stamDiscount * (1f + reqPenalty * 0.6f)
            if (stamina < 6f) return
            stamina = (stamina - cost).coerceAtLeast(0f)

            val refAngle = if (moveMag > 0.25f) moveVec.angle() else facingAngle
            val assistRange = p.weaponLength() + 128f
            val bestTarget = enemies.filter { it.isAlive }.mapNotNull { e ->
                val dx = e.x - x
                val dy = e.y - y
                val dist = sqrt(dx * dx + dy * dy)
                if (dist > assistRange + e.radius) return@mapNotNull null
                val a = atan2(dy, dx)
                val diff = abs(angleDiff(a, refAngle))
                if (diff > 1.85f) return@mapNotNull null
                Triple(a, dist, diff)
            }.minByOrNull { it.second + it.third * 48f }

            attackBaseAngle = bestTarget?.first ?: refAngle
            facingAngle = attackBaseAngle
            attackMoveKind = spec.kind
            attackPhase = AttackPhase.WINDUP
            attackTimer = 0f
            attackDuration = spec.totalDuration
            attackComboStep = stepIndex
            attackComboWindow = 0f
            attackQueued = false
            attackHitSpeed = 0f
            attackImpactBurstDone = false
            hitTargets = emptySet()
            swingCd = 0.04f
        }

        if (knockdown <= 0f) {
            // Start new basic attack from idle
            if (activeSkillKind == null && attackPhase == AttackPhase.NONE && stagger <= 0f && !isGuarding && wantsAttack && dashTimer <= 0f) {
                beginAttackStep(attackComboStep)
            }

            var weaponAngle = p.weaponAngle
            var angVel = p.weaponAngVel
            var thrustExt = p.weaponThrustExt
            var trailSpeedNorm = 0f

            if (activeSkillKind != null) {
                activeSkillTimer += dt
                val skillDuration = when (activeSkillKind) {
                    SkillNode.WHIRLWIND_CLEAVE -> 0.46f
                    SkillNode.VAULTING_LUNGE -> 0.34f
                    SkillNode.EARTH_SHATTER -> 0.44f
                    else -> 0.3f
                }
                when (activeSkillKind) {
                    SkillNode.WHIRLWIND_CLEAVE -> {
                        val spinT = (activeSkillTimer / skillDuration).coerceIn(0f, 1f)
                        facingAngle = normalizeAngle(attackBaseAngle + spinT * (PI * 4.0).toFloat())
                        weaponAngle = normalizeAngle(facingAngle + 0.1f)
                        angVel = 24f
                        thrustExt = 14f
                        trailSpeedNorm = 1f
                    }
                    SkillNode.VAULTING_LUNGE -> {
                        weaponAngle = attackBaseAngle
                        angVel = 0f
                        thrustExt = 34f
                        trailSpeedNorm = 0.95f
                    }
                    SkillNode.EARTH_SHATTER -> {
                        weaponAngle = normalizeAngle(attackBaseAngle + 0.25f)
                        angVel = 14f
                        thrustExt = 10f
                        trailSpeedNorm = 0.9f
                    }
                    else -> Unit
                }
                if (activeSkillTimer >= skillDuration) {
                    activeSkillKind = null
                    activeSkillTimer = 0f
                    hitTargets = emptySet()
                }
            } else if (attackPhase != AttackPhase.NONE) {
                val spec = WeaponAttackAnimations.specForKind(attackMoveKind)
                val prevPhase = attackPhase
                attackTimer += dt * animSpeed
                val sampled = WeaponAttackAnimations.sample(spec, attackTimer)
                attackPhase = sampled.phase

                // Crisp footwork lunge the instant weapon releases from windup into active!
                if (prevPhase == AttackPhase.WINDUP && attackPhase == AttackPhase.ACTIVE) {
                    val lungeSpeed = spec.lungeImpulse * speedFactor
                    vx += cos(attackBaseAngle) * lungeSpeed
                    vy += sin(attackBaseAngle) * lungeSpeed
                    if (spec.isThrust) {
                        spawnBurst(particles, x, y, ParticleKind.DUST, 5, 110f)
                    }
                }

                // Heavy Slam impact shockwave burst & floor crack at peak swing!
                if (attackPhase == AttackPhase.ACTIVE && spec.isSlam && !attackImpactBurstDone && sampled.activeNormalized >= 0.55f) {
                    attackImpactBurstDone = true
                    val len = p.weaponLength() + sampled.thrustExt
                    val ix = x + cos(attackBaseAngle + sampled.relAngle) * len
                    val iy = y + sin(attackBaseAngle + sampled.relAngle) * len
                    particles.add(Particle(ix, iy, 0f, 0f, 18f, 0.36f, 0.36f, ParticleKind.SHOCKWAVE))
                    spawnBurst(particles, ix, iy, ParticleKind.DUST, 10, 180f)
                    spawnBurst(particles, ix, iy, if (weapon?.enchantment == EnchantmentType.EMBER_TEMPERED) ParticleKind.EMBER else ParticleKind.SPARK, 8, 175f)
                    decals.add(Decal(ix, iy, 16f, attackBaseAngle, DecalKind.CRACK, 0.55f))
                    events.add(CombatHaptic.HEAVY_HIT)
                }

                weaponAngle = normalizeAngle(attackBaseAngle + sampled.relAngle)
                angVel = sampled.angVel * animSpeed
                thrustExt = sampled.thrustExt
                trailSpeedNorm = sampled.trailSpeedNorm
                attackHitSpeed = if (attackPhase == AttackPhase.ACTIVE) spec.hitTipSpeed * (1f - reqPenalty * 0.28f) else 0f

                // Chain into next combo step smoothly during late recovery
                if (attackPhase == AttackPhase.RECOVER && sampled.phaseProgress > 0.38f && (attackQueued || input.attackHeld)) {
                    val nextStep = (attackComboStep + 1) % WeaponAttackAnimations.comboCount(arch)
                    beginAttackStep(nextStep)
                } else if (attackPhase == AttackPhase.NONE) {
                    val nextStep = (attackComboStep + 1) % WeaponAttackAnimations.comboCount(arch)
                    if (attackQueued || input.attackHeld) {
                        beginAttackStep(nextStep)
                    } else {
                        attackComboStep = nextStep
                        attackComboWindow = 0.72f
                        attackHitSpeed = 0f
                    }
                }
            } else {
                val neutralAngle = normalizeAngle(facingAngle + 0.68f)
                val guardAngle = normalizeAngle(facingAngle - 0.55f)
                val targetWeaponAngle = if (isGuarding) guardAngle else neutralAngle
                val err = angleDiff(targetWeaponAngle, p.weaponAngle)
                angVel = err * 10f
                weaponAngle = normalizeAngle(p.weaponAngle + angVel * dt)
                thrustExt += (0f - thrustExt) * (dt * 12f).coerceAtMost(1f)
                attackHitSpeed = 0f
                hitTargets = emptySet()
            }

            // Regenerate stamina & balance
            val stamRegen = (when {
                attackPhase != AttackPhase.NONE || activeSkillKind != null -> 3f
                isGuarding -> 8f
                else -> 24f
            }) * (1f - (burden - 0.5f).coerceAtLeast(0f) * 0.32f)
            stamina = (stamina + stamRegen * dt).coerceAtMost(p.maxStamina)
            val oathBalMult = if (SkillNode.UNBREAKABLE_OATH in p.unlockedSkills) 1.35f else 1.0f
            val balRegen = (19f + p.endurance * 2.4f) * (1f + poiseBonus) * oathBalMult * (if (isGuarding) 0.85f else 1.0f)
            if (knockdown <= 0f && stagger <= 0f) {
                balance = (balance + balRegen * dt).coerceAtMost(p.maxBalance)
            }

            // Record weapon swing trail for readable visual arcs
            val tipNow = run {
                val rA = facingAngle + (PI * 0.38).toFloat()
                val bx = x + cos(rA) * (p.radius * 0.72f)
                val by = y + sin(rA) * (p.radius * 0.72f)
                val len = p.weaponLength() + thrustExt
                Pair(Vec2(bx, by), Vec2(bx + cos(weaponAngle) * len, by + sin(weaponAngle) * len))
            }
            val newTrail = p.trail.mapNotNull { t ->
                val nl = t.life - dt * (if (arch == WeaponArchetype.DAGGER) 8.5f else 6.2f)
                if (nl <= 0f) null else t.copy(life = nl)
            }.toMutableList()
            if (trailSpeedNorm > 0.18f) {
                newTrail.add(
                    SwingTrailPoint(
                        baseX = tipNow.first.x,
                        baseY = tipNow.first.y,
                        tipX = tipNow.second.x,
                        tipY = tipNow.second.y,
                        speedNorm = trailSpeedNorm.coerceIn(0f, 1f),
                        life = 1f
                    )
                )
            }

            return p.copy(
                x = x, y = y, vx = vx, vy = vy,
                facingAngle = facingAngle,
                weaponAngle = weaponAngle,
                weaponAngVel = angVel,
                weaponThrustExt = thrustExt,
                prevTipX = prevTip.x,
                prevTipY = prevTip.y,
                hitTargetsThisSwing = hitTargets,
                swingCooldown = swingCd,
                attackPhase = attackPhase,
                attackMoveKind = attackMoveKind,
                attackTimer = attackTimer,
                attackDuration = attackDuration,
                attackComboStep = attackComboStep,
                attackComboWindow = attackComboWindow,
                attackBaseAngle = attackBaseAngle,
                attackQueued = attackQueued,
                attackHitSpeed = attackHitSpeed,
                attackImpactBurstDone = attackImpactBurstDone,
                skillCooldowns = skillCooldowns,
                activeSkillKind = activeSkillKind,
                activeSkillTimer = activeSkillTimer,
                isGuarding = isGuarding,
                guardActiveTime = guardActiveTime,
                dashTimer = dashTimer,
                dashCooldown = dashCd,
                stepPhase = stepPhase,
                stamina = stamina,
                balance = balance,
                staggerTimer = stagger,
                knockdownTimer = knockdown,
                hitFlashTimer = hitFlash,
                invulnTimer = invuln,
                trail = if (newTrail.size > 16) newTrail.takeLast(16) else newTrail
            )
        } else {
            // Knocked down recovery
            balance = (balance + 28f * dt).coerceAtMost(p.maxBalance)
            return p.copy(
                x = x, y = y, vx = vx, vy = vy,
                prevTipX = prevTip.x, prevTipY = prevTip.y,
                attackPhase = AttackPhase.NONE,
                attackQueued = false,
                attackHitSpeed = 0f,
                attackImpactBurstDone = false,
                skillCooldowns = skillCooldowns,
                activeSkillKind = null,
                activeSkillTimer = 0f,
                isGuarding = false, guardActiveTime = 0f,
                dashTimer = dashTimer, dashCooldown = dashCd,
                stamina = (stamina + 14f * dt).coerceAtMost(p.maxStamina),
                balance = balance,
                staggerTimer = stagger,
                knockdownTimer = knockdown,
                hitFlashTimer = hitFlash,
                invulnTimer = invuln,
                trail = emptyList()
            )
        }
    }

    private fun updateEnemy(e: Actor, player: Actor, walls: List<WallSegment>, dt: Float): Actor {
        val arch = e.archetype ?: EnemyArchetype.THRALL
        val prevTip = e.weaponTipPos()
        val stagger = (e.staggerTimer - dt).coerceAtLeast(0f)
        val knockdown = (e.knockdownTimer - dt).coerceAtLeast(0f)
        val hitFlash = (e.hitFlashTimer - dt).coerceAtLeast(0f)
        var timer = e.aiTimer - dt
        var specialCd = (e.bossSpecialCooldown - dt).coerceAtLeast(0f)
        var phase = e.aiPhase
        var swingDir = e.aiSwingDir
        var targetAng = e.aiTargetAngle
        var hitTargets = e.hitTargetsThisSwing
        var isGuarding = false
        val enrageMult = if (e.isBoss && e.bossPhase == 2) 1.30f else 1.0f

        val toPlayer = Vec2(player.x - e.x, player.y - e.y)
        val dist = toPlayer.length()
        val angleToPlayer = toPlayer.angle()
        val preferredRange = e.weaponLength() + player.radius + 14f
        val canSee = dist < arch.aggroRadius && player.isAlive &&
            VisibilityShadowCaster.hasLineOfSight(e.x, e.y, player.x, player.y, walls)

        var desiredMove = Vec2(0f, 0f)
        var desiredFacing = e.facingAngle
        var desiredWeapon = normalizeAngle(e.facingAngle + 0.6f)

        if (knockdown > 0f) {
            phase = AiPhase.RECOVER
            timer = 0.25f
        } else if (stagger > 0f) {
            phase = AiPhase.RECOVER
            timer = 0.35f
        } else if (!canSee && dist > arch.aggroRadius * 1.15f) {
            phase = AiPhase.IDLE
        } else {
            desiredFacing = angleToPlayer
            when (phase) {
                AiPhase.IDLE -> {
                    if (canSee) {
                        phase = AiPhase.APPROACH
                        timer = 0.35f
                    }
                }
                AiPhase.APPROACH -> {
                    if (e.isBoss && specialCd <= 0f && dist < 175f) {
                        phase = AiPhase.SPECIAL_CHARGE
                        timer = if (e.bossPhase == 2) 0.72f else 0.92f
                        specialCd = if (e.bossPhase == 2) 4.0f else 5.8f
                        hitTargets = emptySet()
                    } else if (dist > preferredRange * 0.94f) {
                        desiredMove = toPlayer.normalized() * if (arch == EnemyArchetype.CRAWLER) 1.25f else 1f
                    } else {
                        phase = if (e.shield != null && rng.nextFloat() < 0.35f) AiPhase.GUARD else AiPhase.STRAFE
                        timer = (0.42f + rng.nextFloat() * 0.48f) / enrageMult
                        swingDir = if (rng.nextBoolean()) 1f else -1f
                    }
                    if (dist < preferredRange * 1.18f && timer <= 0f && phase == AiPhase.APPROACH) {
                        phase = AiPhase.WINDUP
                        timer = windupFor(arch) / enrageMult
                        swingDir = if (rng.nextBoolean()) 1f else -1f
                        targetAng = angleToPlayer
                    }
                }
                AiPhase.STRAFE -> {
                    val perp = Vec2(-toPlayer.y, toPlayer.x).normalized() * swingDir
                    val radial = if (dist > preferredRange * 1.05f) toPlayer.normalized() * 0.65f
                    else if (dist < preferredRange * 0.72f) toPlayer.normalized() * -0.55f
                    else Vec2(0f, 0f)
                    desiredMove = (perp * (if (arch == EnemyArchetype.STALKER) 1.1f else 0.78f) + radial).normalized()
                    desiredWeapon = normalizeAngle(angleToPlayer + 0.65f * swingDir)
                    if (timer <= 0f) {
                        if (e.isBoss && specialCd <= 0f && dist < 180f) {
                            phase = AiPhase.SPECIAL_CHARGE
                            timer = if (e.bossPhase == 2) 0.72f else 0.92f
                            specialCd = if (e.bossPhase == 2) 4.0f else 5.8f
                        } else {
                            phase = AiPhase.WINDUP
                            timer = windupFor(arch) / enrageMult
                        }
                        targetAng = angleToPlayer
                        hitTargets = emptySet()
                    }
                }
                AiPhase.GUARD -> {
                    isGuarding = e.shield != null
                    desiredWeapon = normalizeAngle(angleToPlayer - 0.5f)
                    if (dist > preferredRange * 1.1f) {
                        desiredMove = toPlayer.normalized() * 0.5f
                    }
                    if (timer <= 0f) {
                        phase = AiPhase.WINDUP
                        timer = windupFor(arch) / enrageMult
                        targetAng = angleToPlayer
                        hitTargets = emptySet()
                    }
                }
                AiPhase.WINDUP -> {
                    desiredWeapon = normalizeAngle(targetAng + 1.42f * swingDir)
                    desiredMove = toPlayer.normalized() * (if (arch == EnemyArchetype.CRAWLER) 0.2f else -0.18f)
                    if (timer <= 0f) {
                        phase = AiPhase.SWING
                        timer = 0.28f
                        hitTargets = emptySet()
                    }
                }
                AiPhase.SWING -> {
                    desiredWeapon = normalizeAngle(targetAng - 1.52f * swingDir)
                    val lunge = when (arch) {
                        EnemyArchetype.CRAWLER -> 1.18f
                        EnemyArchetype.STALKER -> 0.88f
                        EnemyArchetype.EXECUTIONER -> 0.72f
                        else -> 0.62f
                    } * enrageMult
                    desiredMove = toPlayer.normalized() * lunge
                    if (timer <= 0f) {
                        phase = AiPhase.RECOVER
                        timer = when {
                            e.isBoss && e.bossPhase == 2 -> 0.34f
                            e.isBoss -> 0.48f
                            arch == EnemyArchetype.BRUTE || arch == EnemyArchetype.EXECUTIONER -> 0.78f
                            arch == EnemyArchetype.CRAWLER -> 0.44f
                            else -> 0.58f
                        }
                    }
                }
                AiPhase.SPECIAL_CHARGE -> {
                    // Boss holds weapon overhead and coils for shockwave slam
                    desiredWeapon = normalizeAngle(angleToPlayer - 1.8f)
                    desiredMove = Vec2(0f, 0f)
                    if (timer <= 0f) {
                        phase = AiPhase.SPECIAL_SLAM
                        timer = 0.22f
                        hitTargets = emptySet()
                    }
                }
                AiPhase.SPECIAL_SLAM -> {
                    desiredWeapon = normalizeAngle(angleToPlayer + 0.2f)
                    if (timer <= 0f) {
                        phase = AiPhase.RECOVER
                        timer = if (e.bossPhase == 2) 0.65f else 0.92f
                    }
                }
                AiPhase.RECOVER -> {
                    desiredWeapon = normalizeAngle(angleToPlayer + 0.75f * swingDir)
                    if (timer <= 0f) {
                        phase = AiPhase.APPROACH
                        timer = (0.32f + rng.nextFloat() * 0.35f) / enrageMult
                    }
                }
            }
        }

        val speed = arch.moveSpeed * enrageMult * (if (isGuarding) 0.55f else 1f) * (if (stagger > 0f || knockdown > 0f) 0.1f else 1f)
        val vx = e.vx + (desiredMove.x * speed - e.vx) * (dt * 6.5f).coerceAtMost(1f)
        val vy = e.vy + (desiredMove.y * speed - e.vy) * (dt * 6.5f).coerceAtMost(1f)
        val x = e.x + vx * dt
        val y = e.y + vy * dt
        val stepPhase = e.stepPhase + sqrt(vx * vx + vy * vy) * dt * 0.045f

        val facingAngle = e.facingAngle + angleDiff(desiredFacing, e.facingAngle) * (dt * 7.8f).coerceAtMost(1f)

        val stiffness = if (phase == AiPhase.SWING) 120f * enrageMult else 40f
        val damping = if (phase == AiPhase.SWING) 7.5f else 9.5f
        val err = angleDiff(desiredWeapon, e.weaponAngle)
        var angVel = e.weaponAngVel + (err * stiffness - e.weaponAngVel * damping) * dt
        angVel = angVel.coerceIn(-13.5f * enrageMult, 13.5f * enrageMult)
        val weaponAngle = normalizeAngle(e.weaponAngle + angVel * dt)

        val newTrail = e.trail.mapNotNull { t ->
            val nl = t.life - dt * 5.2f
            if (nl <= 0f) null else t.copy(life = nl)
        }.toMutableList()
        if (phase == AiPhase.SWING && abs(angVel) > 2.4f) {
            val rA = facingAngle + (PI * 0.38).toFloat()
            val bx = x + cos(rA) * (e.radius * 0.72f)
            val by = y + sin(rA) * (e.radius * 0.72f)
            val len = e.weaponLength()
            newTrail.add(
                SwingTrailPoint(bx, by, bx + cos(weaponAngle) * len, by + sin(weaponAngle) * len, (abs(angVel) / 10f).coerceIn(0f, 1f), 1f)
            )
        }

        val balance = if (stagger <= 0f && knockdown <= 0f) (e.balance + 18f * dt).coerceAtMost(e.maxBalance) else e.balance

        return e.copy(
            x = x, y = y, vx = vx, vy = vy,
            facingAngle = facingAngle,
            weaponAngle = weaponAngle,
            weaponAngVel = angVel,
            prevTipX = prevTip.x, prevTipY = prevTip.y,
            hitTargetsThisSwing = hitTargets,
            isGuarding = isGuarding,
            stepPhase = stepPhase,
            balance = balance,
            staggerTimer = stagger,
            knockdownTimer = knockdown,
            hitFlashTimer = hitFlash,
            bossSpecialCooldown = specialCd,
            aiPhase = phase,
            aiTimer = timer,
            aiSwingDir = swingDir,
            aiTargetAngle = targetAng,
            trail = if (newTrail.size > 10) newTrail.takeLast(10) else newTrail
        )
    }

    private fun windupFor(arch: EnemyArchetype): Float = when (arch) {
        EnemyArchetype.THRALL -> 0.42f
        EnemyArchetype.CRAWLER -> 0.32f
        EnemyArchetype.ACOLYTE -> 0.38f
        EnemyArchetype.STALKER -> 0.36f
        EnemyArchetype.EXECUTIONER -> 0.64f
        EnemyArchetype.BRUTE -> 0.66f
        EnemyArchetype.BOSS_ASH_WRAITH -> 0.40f
        EnemyArchetype.BOSS_BONE_REAPER -> 0.46f
        EnemyArchetype.BOSS_IRON_TYRANT -> 0.56f
        else -> 0.48f
    }

    private data class StrikeResult(
        val connected: Boolean,
        val blocked: Boolean,
        val defenderDamaged: Boolean,
        val isSweetSpot: Boolean,
        val updatedAttacker: Actor,
        val updatedDefender: Actor,
        val hitStop: Float,
        val shake: Float
    )

    private fun resolveMeleeStrike(
        attacker: Actor,
        defender: Actor,
        tipSpeed: Float,
        mode: GameMode,
        particles: MutableList<Particle>,
        floats: MutableList<FloatingNumber>,
        decals: MutableList<Decal>,
        events: MutableList<CombatHaptic>
    ): StrikeResult {
        val base = attacker.weaponBasePos()
        val tip = attacker.weaponTipPos()
        val dist = VisibilityShadowCaster.pointToSegmentDist(defender.x, defender.y, base.x, base.y, tip.x, tip.y)
        if (dist > defender.radius + 6f) {
            return StrikeResult(false, false, false, false, attacker, defender, 0f, 0f)
        }

        // Compute contact point ratio along weapon shaft (0 = hilt, 1 = tip) for Exanima sweet-spot!
        val closest = VisibilityShadowCaster.closestPointOnSegment(defender.x, defender.y, base.x, base.y, tip.x, tip.y)
        val segLen = max(1f, (tip - base).length())
        val ratio = ((closest - base).length() / segLen).coerceIn(0f, 1f)
        val arch = attacker.weapon?.weaponArchetype
        val isSweetSpot = if (arch != null) ratio in arch.sweetSpotMin..arch.sweetSpotMax else ratio > 0.6f
        val leverageMult = when {
            isSweetSpot -> 1.24f
            ratio < 0.35f -> 0.48f // "face-hugging" weak hilt tap
            else -> 0.88f
        }

        val velocityMult = (tipSpeed / 390f).coerceIn(0.45f, 1.48f)
        val incomingAngle = atan2(attacker.y - defender.y, attacker.x - defender.x)
        val angleFromFront = abs(angleDiff(incomingAngle, defender.facingAngle))

        // Check Shield Guard / Timed Parry!
        val shieldArcRad = ((defender.shield?.blockArcDeg ?: 110f) * PI / 180.0).toFloat() * 0.5f
        if (defender.isGuarding && defender.shield != null && angleFromFront <= shieldArcRad && !defender.isDowned) {
            val isParry = defender.isPlayer && defender.guardActiveTime in 0f..0.28f
            val knock = (defender.x - attacker.x)
            val knockDir = Vec2(attacker.x - defender.x, attacker.y - defender.y).normalized()
            spawnBurst(particles, closest.x, closest.y, ParticleKind.SPARK, if (isParry) 14 else 8, 260f)

            return if (isParry) {
                events.add(CombatHaptic.PARRY)
                floats.add(FloatingNumber(defender.x, defender.y - 30f, -45f, "PARRY!", 0xFFF2B665, 0.85f, 0.85f, true))
                val shock = if (defender.shield.enchantment == EnchantmentType.WARDENS_IRON) 1.35f else 1.0f
                StrikeResult(
                    connected = true,
                    blocked = true,
                    defenderDamaged = false,
                    isSweetSpot = false,
                    updatedAttacker = attacker.copy(
                        vx = attacker.vx + knockDir.x * 165f * shock,
                        vy = attacker.vy + knockDir.y * 165f * shock,
                        weaponAngVel = -attacker.weaponAngVel * 0.7f,
                        staggerTimer = 0.95f * shock,
                        balance = (attacker.balance - 48f * shock).coerceAtLeast(0f),
                        hitTargetsThisSwing = attacker.hitTargetsThisSwing + defender.id,
                        aiPhase = if (attacker.isPlayer) attacker.aiPhase else AiPhase.RECOVER,
                        aiTimer = 0.95f
                    ),
                    updatedDefender = defender.copy(
                        hp = if (SkillNode.UNBREAKABLE_OATH in defender.unlockedSkills) (defender.hp + 10f).coerceAtMost(defender.maxHp) else defender.hp,
                        stamina = (defender.stamina + if (SkillNode.UNBREAKABLE_OATH in defender.unlockedSkills) 22f else 10f).coerceAtMost(defender.maxStamina)
                    ),
                    hitStop = 0.055f,
                    shake = 7f
                )
            } else {
                events.add(CombatHaptic.WALL_CLANG)
                val shieldMit = defender.shield.slashStat.coerceIn(0.45f, 0.85f)
                val stamCost = (14f + (attacker.weapon?.impact ?: 0.8f) * 10f) * (1f - shieldMit * 0.4f)
                val newStam = (defender.stamina - stamCost).coerceAtLeast(0f)
                val guardBroken = newStam <= 1f
                floats.add(FloatingNumber(closest.x, closest.y - 18f, -34f, if (guardBroken) "BREAK!" else "BLOCK", 0xFFD9C06C, 0.65f, 0.65f))
                StrikeResult(
                    connected = true,
                    blocked = true,
                    defenderDamaged = false,
                    isSweetSpot = false,
                    updatedAttacker = attacker.copy(
                        weaponAngVel = -attacker.weaponAngVel * 0.45f,
                        hitTargetsThisSwing = attacker.hitTargetsThisSwing + defender.id
                    ),
                    updatedDefender = defender.copy(
                        vx = defender.vx - knockDir.x * 110f,
                        vy = defender.vy - knockDir.y * 110f,
                        stamina = newStam,
                        staggerTimer = if (guardBroken) 0.75f else defender.staggerTimer,
                        balance = (defender.balance - 14f).coerceAtLeast(0f)
                    ),
                    hitStop = 0.025f,
                    shake = 3.5f
                )
            }
        }

        // Unblocked hit — compute Slash / Pierce / Crush vs layered armor!
        val weapon = attacker.weapon
        val wEff = weapon?.effectiveMultiplier(attacker.strength, attacker.agility, attacker.endurance) ?: 1f
        val strBonus = 1f + attacker.strength * 0.06f
        val rawSlash = (weapon?.slashStat ?: 8f) * leverageMult * velocityMult * wEff * strBonus
        val rawPierce = (weapon?.pierceStat ?: 2f) * leverageMult * velocityMult * wEff * strBonus
        val rawCrush = (weapon?.crushStat ?: 3f) * leverageMult * velocityMult * wEff * strBonus

        val (mitSlash, mitPierce, mitCrush) = defender.armorMitigation()
        val downedBonus = if (defender.isDowned) 1.45f else 1.0f
        val mightBonus = if (attacker.isPlayer && SkillNode.IRON_EDGE in attacker.unlockedSkills) 1.16f else 1.0f
        val frenzyBonus = if (attacker.isPlayer && SkillNode.BLOOD_FRENZY in attacker.unlockedSkills && (defender.isDowned || defender.isStaggered)) 1.24f else 1.0f
        val keenBonus = if (attacker.isPlayer && isSweetSpot && SkillNode.KEEN_TIMING in attacker.unlockedSkills) 1.28f else 1.0f
        var finalDamage = (rawSlash * (1f - mitSlash) + rawPierce * (1f - mitPierce) + rawCrush * (1f - mitCrush)) *
            downedBonus * mightBonus * frenzyBonus * keenBonus
        if (defender.isPlayer && mode == GameMode.PILGRIM) finalDamage *= 0.82f
        if (defender.isPlayer && SkillNode.STALWART_FRAME in defender.unlockedSkills) finalDamage *= 0.88f
        finalDamage = finalDamage.coerceAtLeast(2f)

        val pushDir = Vec2(defender.x - attacker.x, defender.y - attacker.y).normalized()
        val moveImpactMult = if (attacker.isPlayer) WeaponAttackAnimations.specForKind(attacker.attackMoveKind).impactMult else 1.0f
        val skillImpactBonus = if (attacker.isPlayer && SkillNode.IRON_EDGE in attacker.unlockedSkills) 1.14f else 1.0f
        val impact = (weapon?.impact ?: 0.7f) * leverageMult * velocityMult * moveImpactMult * skillImpactBonus * (1f + attacker.strength * 0.04f)
        val poiseDmg = impact * (if (defender.isPlayer) 24f else 31f)
        val newBalance = (defender.balance - poiseDmg).coerceAtLeast(0f)
        val triggersKnockdown = newBalance <= 0.1f && !defender.isDowned
        val triggersStagger = !triggersKnockdown && impact > 1.05f && !defender.isDowned

        val newHp = (defender.hp - finalDamage).coerceAtLeast(0f)
        val rounded = finalDamage.roundToInt()

        val sparkKind = when {
            weapon?.enchantment == EnchantmentType.EMBER_TEMPERED -> ParticleKind.EMBER
            finalDamage > 20f -> ParticleKind.BLOOD
            else -> ParticleKind.SPARK
        }
        spawnBurst(particles, closest.x, closest.y, sparkKind, if (isSweetSpot) 13 else 7, 230f)
        decals.add(Decal(defender.x + pushDir.x * 8f, defender.y + pushDir.y * 8f, 9f + (finalDamage * 0.35f).coerceAtMost(14f), pushDir.angle(), DecalKind.BLOOD, 0.55f))

        val labelText = when {
            triggersKnockdown -> "DOWN! $rounded"
            isSweetSpot && !defender.isPlayer -> "$rounded!"
            else -> "$rounded"
        }
        val colorArgb = when {
            defender.isPlayer -> 0xFFE05252
            isSweetSpot -> 0xFFF2B665
            weapon?.enchantment != EnchantmentType.NONE && weapon != null -> 0xFF7BB8D4
            else -> 0xFFEAE0D0
        }
        floats.add(FloatingNumber(defender.x, defender.y - 24f, -44f, labelText, colorArgb, 0.78f, 0.78f, isSweetSpot || triggersKnockdown))

        events.add(
            when {
                defender.isPlayer -> CombatHaptic.PLAYER_HURT
                triggersKnockdown -> CombatHaptic.STAGGER
                isSweetSpot -> CombatHaptic.HEAVY_HIT
                else -> CombatHaptic.LIGHT_HIT
            }
        )

        return StrikeResult(
            connected = true,
            blocked = false,
            defenderDamaged = true,
            isSweetSpot = isSweetSpot,
            updatedAttacker = attacker.copy(
                hitTargetsThisSwing = attacker.hitTargetsThisSwing + defender.id
            ),
            updatedDefender = defender.copy(
                hp = newHp,
                vx = defender.vx + pushDir.x * (140f * impact / defender.bodyMass),
                vy = defender.vy + pushDir.y * (140f * impact / defender.bodyMass),
                balance = if (triggersKnockdown) defender.maxBalance * 0.45f else newBalance,
                staggerTimer = if (triggersStagger) 0.42f else defender.staggerTimer,
                knockdownTimer = if (triggersKnockdown) 1.65f else defender.knockdownTimer,
                hitFlashTimer = 0.16f,
                invulnTimer = if (defender.isPlayer) 0.24f else 0f
            ),
            hitStop = if (isSweetSpot || triggersKnockdown) 0.042f else 0.018f,
            shake = if (defender.isPlayer) 7.5f else if (isSweetSpot) 5.5f else 2.5f
        )
    }

    private fun checkWeaponWallCollision(
        actor: Actor,
        walls: List<WallSegment>,
        particles: MutableList<Particle>,
        events: MutableList<CombatHaptic>
    ): Pair<Actor, Boolean> {
        if (abs(actor.weaponAngVel) < 3.4f || actor.isDowned) return actor to false
        val base = actor.weaponBasePos()
        val tip = actor.weaponTipPos()
        val minX = min(base.x, tip.x) - 10f
        val maxX = max(base.x, tip.x) + 10f
        val minY = min(base.y, tip.y) - 10f
        val maxY = max(base.y, tip.y) + 10f

        for (i in walls.indices) {
            val w = walls[i]
            if (max(w.ax, w.bx) < minX || min(w.ax, w.bx) > maxX || max(w.ay, w.by) < minY || min(w.ay, w.by) > maxY) continue
            if (VisibilityShadowCaster.segmentsIntersect(base.x, base.y, tip.x, tip.y, w.ax, w.ay, w.bx, w.by)) {
                val sparkPt = VisibilityShadowCaster.closestPointOnSegment(tip.x, tip.y, w.ax, w.ay, w.bx, w.by)
                spawnBurst(particles, sparkPt.x, sparkPt.y, ParticleKind.SPARK, 7, 170f)
                events.add(CombatHaptic.WALL_CLANG)
                val bounced = actor.copy(
                    weaponAngVel = -actor.weaponAngVel * 0.58f,
                    weaponAngle = normalizeAngle(actor.weaponAngle - actor.weaponAngVel * 0.035f)
                )
                return bounced to true
            }
        }
        return actor to false
    }

    private fun resolveWorldCollisions(
        actor: Actor,
        walls: List<WallSegment>,
        props: List<WorldProp>,
        dt: Float
    ): Actor {
        var ax = actor.x
        var ay = actor.y
        var vx = actor.vx
        var vy = actor.vy
        val r = actor.radius

        for (i in walls.indices) {
            val w = walls[i]
            val c = VisibilityShadowCaster.closestPointOnSegment(ax, ay, w.ax, w.ay, w.bx, w.by)
            val dx = ax - c.x
            val dy = ay - c.y
            val distSq = dx * dx + dy * dy
            if (distSq < r * r) {
                val dist = sqrt(distSq).coerceAtLeast(0.001f)
                val overlap = r - dist
                val nx = dx / dist
                val ny = dy / dist
                ax += nx * overlap
                ay += ny * overlap
                val vn = vx * nx + vy * ny
                if (vn < 0f) {
                    vx -= vn * nx * 1.1f
                    vy -= vn * ny * 1.1f
                }
            }
        }

        for (i in props.indices) {
            val prop = props[i]
            if (prop.kind == PropKind.STAIRS ||
                prop.kind == PropKind.PUZZLE_PLATE ||
                prop.kind == PropKind.SECRET_WALL ||
                (prop.kind == PropKind.CRATE && prop.isOpen)
            ) continue
            val dx = ax - prop.x
            val dy = ay - prop.y
            val minD = r + prop.radius
            val distSq = dx * dx + dy * dy
            if (distSq < minD * minD) {
                val dist = sqrt(distSq).coerceAtLeast(0.001f)
                val overlap = minD - dist
                ax += (dx / dist) * overlap
                ay += (dy / dist) * overlap
            }
        }

        return actor.copy(x = ax, y = ay, vx = vx, vy = vy)
    }

    private fun resolveActorCollisions(
        player: Actor,
        enemies: MutableList<Actor>,
        particles: MutableList<Particle>,
        floats: MutableList<FloatingNumber>,
        events: MutableList<CombatHaptic>
    ): Pair<Actor, List<Actor>> {
        var p = player
        // Player vs enemies (with dash shove knockback!)
        for (i in enemies.indices) {
            var e = enemies[i]
            val dx = e.x - p.x
            val dy = e.y - p.y
            val minD = p.radius + e.radius
            val dSq = dx * dx + dy * dy
            if (dSq < minD * minD) {
                val d = sqrt(dSq).coerceAtLeast(0.001f)
                val nx = dx / d
                val ny = dy / d
                val overlap = minD - d
                val totalMass = p.bodyMass + e.bodyMass
                p = p.copy(x = p.x - nx * overlap * (e.bodyMass / totalMass), y = p.y - ny * overlap * (e.bodyMass / totalMass))
                e = e.copy(x = e.x + nx * overlap * (p.bodyMass / totalMass), y = e.y + ny * overlap * (p.bodyMass / totalMass))
                if (p.dashTimer > 0f && !e.isStaggered) {
                    e = e.copy(
                        vx = e.vx + nx * 280f,
                        vy = e.vy + ny * 280f,
                        balance = (e.balance - 42f).coerceAtLeast(0f),
                        staggerTimer = 0.55f
                    )
                    spawnBurst(particles, (p.x + e.x) * 0.5f, (p.y + e.y) * 0.5f, ParticleKind.DUST, 6, 120f)
                    floats.add(FloatingNumber(e.x, e.y - 24f, -32f, "SHOVE!", 0xFFD9C06C, 0.55f, 0.55f))
                    events.add(CombatHaptic.LIGHT_HIT)
                }
                enemies[i] = e
            }
        }
        // Enemy vs enemy soft separation
        for (i in 0 until enemies.size) {
            for (j in i + 1 until enemies.size) {
                var a = enemies[i]
                var b = enemies[j]
                val dx = b.x - a.x
                val dy = b.y - a.y
                val minD = a.radius + b.radius
                val dSq = dx * dx + dy * dy
                if (dSq < minD * minD) {
                    val d = sqrt(dSq).coerceAtLeast(0.001f)
                    val nx = dx / d
                    val ny = dy / d
                    val push = (minD - d) * 0.5f
                    a = a.copy(x = a.x - nx * push, y = a.y - ny * push)
                    b = b.copy(x = b.x + nx * push, y = b.y + ny * push)
                    enemies[i] = a
                    enemies[j] = b
                }
            }
        }
        return p to enemies
    }

    private fun findInteractPrompt(
        player: Actor,
        props: List<WorldProp>,
        loot: List<GroundLoot>,
        npcs: List<DungeonNpc>,
        bossStillAlive: Boolean
    ): InteractPrompt? {
        val reach = 56f
        val nearestLoot = loot.minByOrNull { (Vec2(it.x, it.y) - Vec2(player.x, player.y)).length() }
        if (nearestLoot != null && (Vec2(nearestLoot.x, nearestLoot.y) - Vec2(player.x, player.y)).length() < reach) {
            return InteractPrompt(InteractKind.LOOT, nearestLoot.id, "Claim ${nearestLoot.item.name}")
        }
        val nearestNpc = npcs.minByOrNull { (Vec2(it.x, it.y) - Vec2(player.x, player.y)).length() }
        if (nearestNpc != null && (Vec2(nearestNpc.x, nearestNpc.y) - Vec2(player.x, player.y)).length() < reach + 18f) {
            val action = if (nearestNpc.kind == NpcKind.TRADER) "Trade with" else "Buy Potions —"
            return InteractPrompt(InteractKind.NPC, nearestNpc.id, "$action ${nearestNpc.name}")
        }
        val nearestProp = props.filter {
            (it.kind == PropKind.CHEST && !it.isOpen) ||
                it.kind == PropKind.ANVIL ||
                it.kind == PropKind.STAIRS ||
                (it.kind == PropKind.SECRET_WALL && !it.isOpen) ||
                (it.kind == PropKind.PUZZLE_RUNE && !it.puzzleActive)
        }.minByOrNull { (Vec2(it.x, it.y) - Vec2(player.x, player.y)).length() }

        if (nearestProp != null && (Vec2(nearestProp.x, nearestProp.y) - Vec2(player.x, player.y)).length() < reach + 12f) {
            return when (nearestProp.kind) {
                PropKind.CHEST -> when {
                    nearestProp.isLocked -> InteractPrompt(InteractKind.CHEST_LOCKED, nearestProp.id, "Sealed — Activate 3 Runes")
                    nearestProp.isPuzzleChest -> InteractPrompt(InteractKind.CHEST, nearestProp.id, "Open Runic Vault")
                    nearestProp.isSecretChest -> InteractPrompt(InteractKind.CHEST, nearestProp.id, "Open Secret Cache")
                    else -> InteractPrompt(InteractKind.CHEST, nearestProp.id, "Open Relic Chest")
                }
                PropKind.SECRET_WALL -> InteractPrompt(InteractKind.SECRET_WALL, nearestProp.id, "Break Cracked Wall")
                PropKind.PUZZLE_RUNE -> {
                    val roman = when (nearestProp.puzzleIndex) {
                        1 -> "I"; 2 -> "II"; 3 -> "III"; else -> nearestProp.puzzleIndex.toString()
                    }
                    InteractPrompt(InteractKind.PUZZLE_RUNE, nearestProp.id, "Ignite Rune $roman")
                }
                PropKind.ANVIL -> InteractPrompt(InteractKind.ANVIL, nearestProp.id, "Use Anvil")
                PropKind.STAIRS -> if (bossStillAlive) {
                    InteractPrompt(InteractKind.STAIRS_LOCKED, nearestProp.id, "Sealed — Slay Floor Boss")
                } else {
                    InteractPrompt(InteractKind.STAIRS, nearestProp.id, "Descend Deeper")
                }
                else -> null
            }
        }
        return null
    }

    private fun spawnBurst(
        particles: MutableList<Particle>,
        x: Float,
        y: Float,
        kind: ParticleKind,
        count: Int,
        speed: Float
    ) {
        repeat(count) {
            val a = rng.nextFloat() * 6.283f
            val sp = speed * (0.4f + rng.nextFloat() * 0.7f)
            particles.add(
                Particle(
                    x = x,
                    y = y,
                    vx = cos(a) * sp,
                    vy = sin(a) * sp,
                    size = when (kind) {
                        ParticleKind.SPARK -> 2.4f + rng.nextFloat() * 2f
                        ParticleKind.BLOOD -> 3.2f + rng.nextFloat() * 3f
                        else -> 2.8f + rng.nextFloat() * 2.5f
                    },
                    life = 0.25f + rng.nextFloat() * 0.25f,
                    maxLife = 0.5f,
                    kind = kind
                )
            )
        }
    }
}
