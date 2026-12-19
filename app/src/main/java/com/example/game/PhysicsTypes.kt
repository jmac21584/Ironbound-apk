package com.example.game

import com.example.data.GearItem
import com.example.data.SkillNode
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class Vec2(val x: Float = 0f, val y: Float = 0f) {
    operator fun plus(o: Vec2) = Vec2(x + o.x, y + o.y)
    operator fun minus(o: Vec2) = Vec2(x - o.x, y - o.y)
    operator fun times(s: Float) = Vec2(x * s, y * s)
    fun lengthSq() = x * x + y * y
    fun length() = sqrt(lengthSq())
    fun normalized(): Vec2 {
        val len = length()
        return if (len > 1e-4f) Vec2(x / len, y / len) else Vec2(0f, 0f)
    }
    fun angle() = atan2(y, x)

    companion object {
        fun fromAngle(rad: Float, mag: Float = 1f) = Vec2(cos(rad) * mag, sin(rad) * mag)
    }
}

fun normalizeAngle(a: Float): Float {
    var r = a
    val twoPi = (Math.PI * 2.0).toFloat()
    while (r > Math.PI) r -= twoPi
    while (r < -Math.PI) r += twoPi
    return r
}

fun angleDiff(target: Float, current: Float): Float = normalizeAngle(target - current)

data class WallSegment(
    val ax: Float,
    val ay: Float,
    val bx: Float,
    val by: Float,
    val sealedByPropId: String? = null
)

enum class RoomKind {
    NORMAL, START, BOSS, SECRET, PUZZLE
}

data class FloorRect(
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float,
    val isCorridor: Boolean = false,
    val roomKind: RoomKind = RoomKind.NORMAL,
    val roomId: String = "",
    val isDiscovered: Boolean = true
)

enum class EnemyVisualKind {
    THRALL, CRAWLER, ACOLYTE, STALKER, SPEARMAN, SHIELDBEARER, EXECUTIONER, BRUTE,
    BOSS_JAILER, BOSS_BONE_REAPER, BOSS_IRON_TYRANT, BOSS_ASH_WRAITH, BOSS_DREAD_KNIGHT
}

enum class EnemyArchetype(
    val label: String,
    val radius: Float,
    val mass: Float,
    val baseHp: Float,
    val moveSpeed: Float,
    val xpReward: Int,
    val shardReward: Int,
    val aggroRadius: Float,
    val visualKind: EnemyVisualKind,
    val isBoss: Boolean = false
) {
    // Regular scary dungeon denizens
    THRALL("Rusted Thrall", 17f, 1.0f, 52f, 120f, 24, 5, 320f, EnemyVisualKind.THRALL),
    CRAWLER("Crypt Ghoul", 15.5f, 0.85f, 44f, 168f, 30, 6, 360f, EnemyVisualKind.CRAWLER),
    ACOLYTE("Flayed Acolyte", 16.5f, 0.95f, 58f, 134f, 36, 8, 370f, EnemyVisualKind.ACOLYTE),
    STALKER("Pale Stalker", 17.5f, 1.05f, 66f, 152f, 44, 10, 410f, EnemyVisualKind.STALKER),
    SPEARMAN("Halberd Guard", 19f, 1.15f, 78f, 130f, 40, 8, 355f, EnemyVisualKind.SPEARMAN),
    SHIELDBEARER("Iron Zealot", 20f, 1.38f, 96f, 108f, 50, 12, 330f, EnemyVisualKind.SHIELDBEARER),
    EXECUTIONER("Headsman", 22.5f, 1.75f, 124f, 106f, 68, 15, 345f, EnemyVisualKind.EXECUTIONER),
    BRUTE("Chained Brute", 24f, 1.95f, 146f, 94f, 78, 17, 340f, EnemyVisualKind.BRUTE),

    // Floor Boss Archetypes (one generated on EVERY floor!)
    BOSS_JAILER("Hollow Jailer", 27f, 2.2f, 215f, 112f, 145, 36, 460f, EnemyVisualKind.BOSS_JAILER, isBoss = true),
    BOSS_BONE_REAPER("Ossuary Reaper", 28f, 2.3f, 250f, 124f, 175, 45, 470f, EnemyVisualKind.BOSS_BONE_REAPER, isBoss = true),
    BOSS_IRON_TYRANT("Iron Tyrant", 31f, 2.9f, 310f, 98f, 210, 55, 460f, EnemyVisualKind.BOSS_IRON_TYRANT, isBoss = true),
    BOSS_ASH_WRAITH("Cinder Wraith", 26f, 2.0f, 270f, 138f, 230, 62, 500f, EnemyVisualKind.BOSS_ASH_WRAITH, isBoss = true),
    BOSS_DREAD_KNIGHT("Dread Sovereign", 32f, 3.1f, 355f, 118f, 280, 80, 510f, EnemyVisualKind.BOSS_DREAD_KNIGHT, isBoss = true)
}

enum class EnemyTier(
    val label: String,
    val prefix: String,
    val hpMult: Float,
    val dmgMult: Float,
    val balMult: Float,
    val scaleMult: Float,
    val rewardMult: Float,
    val dropChance: Float,
    val lootDepthBonus: Int,
    val rarityLuckBonus: Float
) {
    STANDARD("Standard", "", 1.0f, 1.0f, 1.0f, 1.0f, 1.0f, 0.34f, 0, 0f),
    VETERAN("Veteran", "Veteran ", 1.48f, 1.18f, 1.28f, 1.10f, 1.5f, 0.68f, 1, 0.14f),
    ELITE("Elite", "Elite ", 2.02f, 1.36f, 1.58f, 1.20f, 2.2f, 0.92f, 2, 0.28f)
}

enum class AiPhase {
    IDLE, APPROACH, STRAFE, WINDUP, SWING, RECOVER, GUARD, SPECIAL_CHARGE, SPECIAL_SLAM
}

enum class AttackPhase {
    NONE, WINDUP, ACTIVE, RECOVER
}

enum class AttackMoveKind {
    DAGGER_SLASH_L, DAGGER_SLASH_R, DAGGER_STAB,
    SWORD_CLEAVE_R, SWORD_CLEAVE_L, SWORD_THRUST,
    MACE_OVERHEAD, MACE_BACKHAND,
    AXE_CHOP, AXE_HOOK,
    SPEAR_THRUST, SPEAR_SWEEP,
    LONGSWORD_SWEEP_R, LONGSWORD_SWEEP_L, LONGSWORD_THRUST,
    HALBERD_REAP, HALBERD_THRUST,
    HAMMER_SLAM, HAMMER_SWEEP
}

data class SwingTrailPoint(
    val baseX: Float,
    val baseY: Float,
    val tipX: Float,
    val tipY: Float,
    val speedNorm: Float,
    val life: Float
)

data class Actor(
    val id: String,
    val isPlayer: Boolean,
    val name: String,
    val archetype: EnemyArchetype? = null,
    val tier: EnemyTier = EnemyTier.STANDARD,
    val isBoss: Boolean = false,
    val bossTitle: String = "",
    val bossPhase: Int = 1,
    val bossSpecialCooldown: Float = 3.5f,
    val bossAggroed: Boolean = false,
    val x: Float,
    val y: Float,
    val vx: Float = 0f,
    val vy: Float = 0f,
    val radius: Float = 18f,
    val bodyMass: Float = 1.15f,
    val facingAngle: Float = 0f,
    // Articulated weapon arm angle (relative to world frame)
    val weaponAngle: Float = 0.6f,
    val weaponAngVel: Float = 0f,
    val weaponThrustExt: Float = 0f,
    val prevTipX: Float = 0f,
    val prevTipY: Float = 0f,
    val hitTargetsThisSwing: Set<String> = emptySet(),
    val swingCooldown: Float = 0f,
    // Button-driven weapon attack animation state (player)
    val attackPhase: AttackPhase = AttackPhase.NONE,
    val attackMoveKind: AttackMoveKind = AttackMoveKind.SWORD_CLEAVE_R,
    val attackTimer: Float = 0f,
    val attackDuration: Float = 0f,
    val attackComboStep: Int = 0,
    val attackComboWindow: Float = 0f,
    val attackBaseAngle: Float = 0f,
    val attackQueued: Boolean = false,
    val attackHitSpeed: Float = 0f,
    val attackImpactBurstDone: Boolean = false,
    // Warrior skill tree state & active skill attacks
    val unlockedSkills: Set<SkillNode> = emptySet(),
    val skillCooldowns: Map<SkillNode, Float> = emptyMap(),
    val activeSkillKind: SkillNode? = null,
    val activeSkillTimer: Float = 0f,
    // Defense & mobility
    val isGuarding: Boolean = false,
    val guardActiveTime: Float = 0f,
    val dashTimer: Float = 0f,
    val dashCooldown: Float = 0f,
    val stepPhase: Float = 0f,
    // Vitals & Posture
    val hp: Float = 100f,
    val maxHp: Float = 100f,
    val stamina: Float = 100f,
    val maxStamina: Float = 100f,
    val balance: Float = 100f,
    val maxBalance: Float = 100f,
    val staggerTimer: Float = 0f,
    val knockdownTimer: Float = 0f,
    val hitFlashTimer: Float = 0f,
    val invulnTimer: Float = 0f,
    // RPG Stats
    val strength: Int = 3,
    val agility: Int = 3,
    val endurance: Int = 3,
    // Equipped snapshot for fast physics reads
    val weapon: GearItem? = null,
    val shield: GearItem? = null,
    val helm: GearItem? = null,
    val chest: GearItem? = null,
    val greaves: GearItem? = null,
    // AI state
    val aiPhase: AiPhase = AiPhase.IDLE,
    val aiTimer: Float = 0f,
    val aiSwingDir: Float = 1f,
    val aiTargetAngle: Float = 0f,
    val trail: List<SwingTrailPoint> = emptyList()
) {
    val isAlive: Boolean get() = hp > 0f
    val isDowned: Boolean get() = knockdownTimer > 0f
    val isStaggered: Boolean get() = staggerTimer > 0f

    val totalWeight: Float
        get() = (weapon?.weight ?: 0f) +
            (shield?.weight ?: 0f) +
            (helm?.weight ?: 0f) +
            (chest?.weight ?: 0f) +
            (greaves?.weight ?: 0f)

    val carryCapacity: Float get() = 14f + endurance * 4.5f + strength * 2.2f
    val encumbranceRatio: Float get() = (totalWeight / carryCapacity).coerceIn(0.15f, 1.5f)

    fun weaponLength(): Float = weapon?.weaponArchetype?.length ?: 34f
    fun weaponBasePos(): Vec2 {
        val rightAngle = facingAngle + (Math.PI * 0.38).toFloat()
        return Vec2(x + cos(rightAngle) * (radius * 0.72f), y + sin(rightAngle) * (radius * 0.72f))
    }

    fun weaponTipPos(): Vec2 {
        val base = weaponBasePos()
        val len = weaponLength() + weaponThrustExt
        return Vec2(base.x + cos(weaponAngle) * len, base.y + sin(weaponAngle) * len)
    }

    fun armorMitigation(): Triple<Float, Float, Float> {
        var slash = 0f
        var pierce = 0f
        var crush = 0f
        listOfNotNull(helm, chest, greaves).forEach { piece ->
            val mult = piece.effectiveMultiplier(strength, agility, endurance)
            slash += piece.slashStat * mult
            pierce += piece.pierceStat * mult
            crush += piece.crushStat * mult
        }
        return Triple(slash.coerceAtMost(0.76f), pierce.coerceAtMost(0.72f), crush.coerceAtMost(0.65f))
    }
}

enum class PropKind {
    PILLAR, CRATE, BRAZIER, ANVIL, CHEST, STAIRS,
    SECRET_WALL, PUZZLE_RUNE, PUZZLE_PLATE, NPC
}

data class WorldProp(
    val id: String,
    val kind: PropKind,
    val x: Float,
    val y: Float,
    val radius: Float,
    val isOpen: Boolean = false,
    val hp: Float = 20f,
    // Secret & Puzzle room metadata
    val isSecretChest: Boolean = false,
    val isPuzzleChest: Boolean = false,
    val isLocked: Boolean = false,
    val puzzleRoomId: String = "",
    val puzzleIndex: Int = 0, // 1, 2, 3 order for ordered runes
    val puzzleActive: Boolean = false,
    val puzzleTimer: Float = 0f,
    val linkedChestId: String = "",
    val isHorizontal: Boolean = true
)

data class GroundLoot(
    val id: String,
    val x: Float,
    val y: Float,
    val item: GearItem,
    val bobPhase: Float = 0f
)

enum class DecalKind { BLOOD, SCORCH, CRACK }

data class Decal(
    val x: Float,
    val y: Float,
    val radius: Float,
    val angle: Float,
    val kind: DecalKind,
    val alpha: Float = 0.75f
)

enum class ParticleKind { SPARK, BLOOD, DUST, EMBER, SHARD, SHOCKWAVE }

data class Particle(
    val x: Float,
    val y: Float,
    val vx: Float,
    val vy: Float,
    val size: Float,
    val life: Float,
    val maxLife: Float,
    val kind: ParticleKind
)

data class FloatingNumber(
    val x: Float,
    val y: Float,
    val vy: Float,
    val text: String,
    val colorArgb: Long,
    val life: Float,
    val maxLife: Float,
    val isCritical: Boolean = false
)

enum class InteractKind {
    LOOT, CHEST, CHEST_LOCKED, ANVIL, STAIRS, STAIRS_LOCKED, CRATE,
    SECRET_WALL, PUZZLE_RUNE, NPC
}

data class InteractPrompt(
    val kind: InteractKind,
    val targetId: String,
    val label: String
)

enum class NpcKind(val label: String, val accentArgb: Long) {
    TRADER("Wandering Trader", 0xFFE8B04B),
    POTION_DEALER("Apothecary", 0xFF6CD48B)
}

data class DungeonNpc(
    val id: String,
    val name: String,
    val title: String,
    val greeting: String,
    val kind: NpcKind,
    val x: Float,
    val y: Float,
    val radius: Float = 17f,
    val stock: List<GearItem> = emptyList(),
    val stockPrices: Map<String, Int> = emptyMap(),
    val buybackRate: Float = 0.72f
)

enum class CombatHaptic { LIGHT_HIT, HEAVY_HIT, PARRY, WALL_CLANG, STAGGER, PLAYER_HURT, BOSS_ROAR, SECRET_FOUND, PUZZLE_SOLVED }

enum class PuzzleKind {
    ORDERED_RUNES, PRESSURE_PLATES
}

data class PuzzleRoomMeta(
    val roomId: String,
    val kind: PuzzleKind,
    val chestId: String,
    val progress: Int = 0,
    val totalSteps: Int = 3,
    val isSolved: Boolean = false
)

data class DungeonFloor(
    val seed: Long,
    val depth: Int,
    val rooms: List<FloorRect>,
    val walls: List<WallSegment>,
    val solidRects: List<FloorRect>,
    val props: List<WorldProp>,
    val groundLoot: List<GroundLoot>,
    val decals: List<Decal>,
    val spawnPoint: Vec2,
    val stairsPoint: Vec2,
    val bossName: String = "",
    val bossTitle: String = "",
    val puzzles: List<PuzzleRoomMeta> = emptyList(),
    val secretsTotal: Int = 0,
    val secretsFound: Int = 0,
    val npcs: List<DungeonNpc> = emptyList()
)

data class GameInput(
    val moveX: Float = 0f,
    val moveY: Float = 0f,
    val attackQueued: Boolean = false,
    val attackHeld: Boolean = false,
    val skillQueued: SkillNode? = null,
    val guardHeld: Boolean = false,
    val dashQueued: Boolean = false
)

data class GameWorldState(
    val floor: DungeonFloor,
    val player: Actor,
    val enemies: List<Actor>,
    val particles: List<Particle> = emptyList(),
    val floatingNumbers: List<FloatingNumber> = emptyList(),
    val cameraX: Float = 0f,
    val cameraY: Float = 0f,
    val shakeIntensity: Float = 0f,
    val hitStopTimer: Float = 0f,
    val timeSec: Float = 0f,
    val interactPrompt: InteractPrompt? = null,
    val killedBy: String? = null,
    val pendingEvents: List<CombatHaptic> = emptyList(),
    val lastBannerText: String? = null,
    val lastBannerTimer: Float = 0f,
    val lootedCount: Int = 0
) {
    val activeBoss: Actor? get() = enemies.firstOrNull { it.isBoss && it.isAlive }
    val bossDefeated: Boolean get() = activeBoss == null
}
