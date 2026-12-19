package com.example.game

import com.example.data.GameMode
import com.example.data.ItemRarity
import com.example.data.WeaponArchetype
import java.util.UUID
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

object DungeonGenerator {

    private const val CELL = 44f
    private const val GRID_W = 54
    private const val GRID_H = 54

    data class GeneratedFloor(
        val floor: DungeonFloor,
        val enemies: List<Actor>
    )

    fun generate(seed: Long, depth: Int, mode: GameMode): GeneratedFloor {
        val rng = Random(seed + depth * 7919L)
        val walkable = Array(GRID_H) { BooleanArray(GRID_W) }
        val roomRects = mutableListOf<GridRect>()
        val floorRects = mutableListOf<FloorRect>()

        val targetRooms = (7 + depth.coerceAtMost(4)).coerceAtMost(11)
        var attempts = 0
        while (roomRects.size < targetRooms && attempts < 140) {
            attempts++
            val rw = rng.nextInt(6, 11)
            val rh = rng.nextInt(6, 10)
            val rx = rng.nextInt(2, GRID_W - rw - 2)
            val ry = rng.nextInt(2, GRID_H - rh - 2)
            val candidate = GridRect(rx, ry, rw, rh)
            val overlaps = roomRects.any { it.intersectsWithPadding(candidate, 1) }
            if (!overlaps) {
                roomRects.add(candidate)
                for (y in ry until ry + rh) {
                    for (x in rx until rx + rw) {
                        walkable[y][x] = true
                    }
                }
                floorRects.add(FloorRect(rx * CELL, ry * CELL, rw * CELL, rh * CELL, isCorridor = false))
            }
        }

        // Guarantee at least 2 rooms even in edge seeds
        if (roomRects.size < 2) {
            val r1 = GridRect(4, 4, 8, 8)
            val r2 = GridRect(18, 4, 8, 8)
            listOf(r1, r2).forEach { r ->
                roomRects.add(r)
                for (y in r.y until r.y + r.h) {
                    for (x in r.x until r.x + r.w) walkable[y][x] = true
                }
                floorRects.add(FloorRect(r.x * CELL, r.y * CELL, r.w * CELL, r.h * CELL))
            }
        }

        // Connect rooms sequentially with wide (2-tile) combat corridors
        for (i in 0 until roomRects.size - 1) {
            val a = roomRects[i]
            val b = roomRects[i + 1]
            val ax = a.centerX
            val ay = a.centerY
            val bx = b.centerX
            val by = b.centerY
            if (rng.nextBoolean()) {
                carveHCorridor(walkable, floorRects, ax, bx, ay)
                carveVCorridor(walkable, floorRects, ay, by, bx)
            } else {
                carveVCorridor(walkable, floorRects, ay, by, ax)
                carveHCorridor(walkable, floorRects, ax, bx, by)
            }
        }

        // Pick farthest room from room 0 as exit/boss room
        val startRoom = roomRects.first()
        val endRoom = roomRects.drop(1).maxByOrNull {
            val dx = (it.centerX - startRoom.centerX).toFloat()
            val dy = (it.centerY - startRoom.centerY).toFloat()
            dx * dx + dy * dy
        } ?: roomRects.last()

        // Pick one non-start, non-end room for the Puzzle Room (prefer spacious rooms)
        val puzzleRoom = roomRects
            .filter { it != startRoom && it != endRoom }
            .maxByOrNull { it.w * it.h }
        val puzzleRoomId = if (puzzleRoom != null) "puzzle_room_1" else ""

        // Tag roomKinds on the already-created room FloorRects
        for (i in floorRects.indices) {
            val fr = floorRects[i]
            if (fr.isCorridor) continue
            val matchesStart = fr.x == startRoom.x * CELL && fr.y == startRoom.y * CELL
            val matchesEnd = fr.x == endRoom.x * CELL && fr.y == endRoom.y * CELL
            val matchesPuzzle = puzzleRoom != null && fr.x == puzzleRoom.x * CELL && fr.y == puzzleRoom.y * CELL
            floorRects[i] = when {
                matchesStart -> fr.copy(roomKind = RoomKind.START, roomId = "start")
                matchesEnd -> fr.copy(roomKind = RoomKind.BOSS, roomId = "boss")
                matchesPuzzle -> fr.copy(roomKind = RoomKind.PUZZLE, roomId = puzzleRoomId)
                else -> fr.copy(roomKind = RoomKind.NORMAL, roomId = "room_$i")
            }
        }

        val spawnPoint = Vec2((startRoom.centerX + 0.5f) * CELL, (startRoom.centerY + 0.5f) * CELL)
        val stairsPoint = Vec2((endRoom.centerX + 0.5f) * CELL, (endRoom.centerY + 0.5f) * CELL)

        // Build props (pillars, braziers, chests, anvils, crates, stairs, puzzles, secret walls)
        val props = mutableListOf<WorldProp>()
        val groundLoot = mutableListOf<GroundLoot>()
        val decals = mutableListOf<Decal>()
        val enemies = mutableListOf<Actor>()
        val solidRects = mutableListOf<FloorRect>()
        val puzzles = mutableListOf<PuzzleRoomMeta>()
        val extraSealedWalls = mutableListOf<WallSegment>()
        var secretsTotal = 0

        // Starting room braziers & optional anvil on even floors or floor 1
        props.add(WorldProp("brazier_s1", PropKind.BRAZIER, (startRoom.x + 1.2f) * CELL, (startRoom.y + 1.2f) * CELL, 13f))
        props.add(WorldProp("brazier_s2", PropKind.BRAZIER, (startRoom.x + startRoom.w - 1.2f) * CELL, (startRoom.y + startRoom.h - 1.2f) * CELL, 13f))
        if (depth % 2 == 1 || mode == GameMode.PILGRIM) {
            props.add(WorldProp("anvil_start", PropKind.ANVIL, (startRoom.x + startRoom.w - 1.5f) * CELL, (startRoom.y + 1.5f) * CELL, 16f))
        }
        props.add(WorldProp("stairs_exit", PropKind.STAIRS, stairsPoint.x, stairsPoint.y, 26f))

        // Populate other rooms
        val modeEnemyMult = if (mode == GameMode.IRONCLAD) 1.22f else 0.94f
        var anvilPlaced = false
        roomRects.forEachIndexed { idx, room ->
            if (idx == 0) return@forEachIndexed
            val isEndRoom = room == endRoom
            val isPuzzleRoom = room == puzzleRoom

            // Braziers near corners for dramatic flickering pools of light
            if (rng.nextFloat() < 0.85f || isEndRoom || isPuzzleRoom) {
                val bx = (room.x + 1.3f) * CELL
                val by = (room.y + 1.3f) * CELL
                props.add(WorldProp("brazier_${idx}_a", PropKind.BRAZIER, bx, by, 13f))
                if (isEndRoom || isPuzzleRoom || (room.w >= 8 && rng.nextFloat() < 0.6f)) {
                    props.add(
                        WorldProp(
                            "brazier_${idx}_b",
                            PropKind.BRAZIER,
                            (room.x + room.w - 1.3f) * CELL,
                            (room.y + room.h - 1.3f) * CELL,
                            13f
                        )
                    )
                }
            }

            if (isPuzzleRoom) {
                // Dedicated Runic Puzzle Chamber — clean layout with central Locked Runic Vault Chest
                val cx = (room.centerX + 0.5f) * CELL
                val cy = (room.centerY + 0.5f) * CELL
                val chestId = "puzzle_chest_$idx"
                val puzzleKind = if (depth % 2 == 1) PuzzleKind.ORDERED_RUNES else PuzzleKind.PRESSURE_PLATES

                props.add(
                    WorldProp(
                        id = chestId,
                        kind = PropKind.CHEST,
                        x = cx,
                        y = cy,
                        radius = 18f,
                        isPuzzleChest = true,
                        isLocked = true,
                        puzzleRoomId = puzzleRoomId
                    )
                )

                // Place 3 Rune Pedestals or Pressure Plates symmetrically around the vault chest
                val nodePositions = listOf(
                    Vec2((room.x + 1.6f) * CELL, (room.y + room.h - 1.6f) * CELL),
                    Vec2((room.x + room.w - 1.6f) * CELL, (room.y + 1.6f) * CELL),
                    Vec2((room.x + room.w - 1.6f) * CELL, (room.y + room.h - 1.6f) * CELL)
                ).shuffled(rng)

                val propKind = if (puzzleKind == PuzzleKind.ORDERED_RUNES) PropKind.PUZZLE_RUNE else PropKind.PUZZLE_PLATE
                nodePositions.forEachIndexed { nIdx, pos ->
                    props.add(
                        WorldProp(
                            id = "puzzle_node_${idx}_${nIdx + 1}",
                            kind = propKind,
                            x = pos.x,
                            y = pos.y,
                            radius = if (propKind == PropKind.PUZZLE_RUNE) 15f else 22f,
                            puzzleRoomId = puzzleRoomId,
                            puzzleIndex = nIdx + 1,
                            puzzleActive = false,
                            puzzleTimer = 0f,
                            linkedChestId = chestId
                        )
                    )
                }

                puzzles.add(
                    PuzzleRoomMeta(
                        roomId = puzzleRoomId,
                        kind = puzzleKind,
                        chestId = chestId,
                        progress = 0,
                        totalSteps = 3,
                        isSolved = false
                    )
                )

                // Light thematic guardian patrol
                val guardCount = if (depth >= 2) 2 else 1
                repeat(guardCount) { g ->
                    val gx = cx + (if (g == 0) -60f else 60f)
                    val gy = cy - 48f
                    val tier = if (g == 0 && depth >= 2) EnemyTier.VETERAN else EnemyTier.STANDARD
                    enemies.add(spawnEnemy(pickArchetype(depth, rng), tier, gx, gy, depth, modeEnemyMult, rng))
                }
                return@forEachIndexed
            }

            // Tactical stone pillars that snag wide swings and occlude shadows!
            if (room.w >= 7 && room.h >= 7 && rng.nextFloat() < 0.72f) {
                val pxOffsets = if (isEndRoom) {
                    listOf(Pair(room.x + 2, room.y + 2), Pair(room.x + room.w - 3, room.y + 2), Pair(room.x + 2, room.y + room.h - 3), Pair(room.x + room.w - 3, room.y + room.h - 3))
                } else {
                    listOf(Pair(room.centerX, room.centerY))
                }
                pxOffsets.forEachIndexed { pIdx, (gx, gy) ->
                    val wx = (gx + 0.5f) * CELL
                    val wy = (gy + 0.5f) * CELL
                    if ((Vec2(wx, wy) - stairsPoint).length() > 70f) {
                        val half = CELL * 0.42f
                        solidRects.add(FloorRect(wx - half, wy - half, half * 2f, half * 2f))
                        props.add(WorldProp("pillar_${idx}_$pIdx", PropKind.PILLAR, wx, wy, half))
                    }
                }
            }

            // Destructible crates
            val crateCount = rng.nextInt(1, 3)
            repeat(crateCount) { c ->
                val cx = (room.x + rng.nextInt(1, room.w - 1) + 0.5f) * CELL
                val cy = (room.y + rng.nextInt(1, room.h - 1) + 0.5f) * CELL
                if ((Vec2(cx, cy) - stairsPoint).length() > 64f &&
                    props.none { (Vec2(cx, cy) - Vec2(it.x, it.y)).length() < 42f }
                ) {
                    props.add(WorldProp("crate_${idx}_$c", PropKind.CRATE, cx, cy, 15f, hp = 18f))
                }
            }

            // Loot Chests
            if (isEndRoom || rng.nextFloat() < 0.45f) {
                val lx = (room.x + 1.5f) * CELL
                val ly = (room.y + room.h - 1.5f) * CELL
                if (props.none { (Vec2(lx, ly) - Vec2(it.x, it.y)).length() < 36f }) {
                    props.add(WorldProp("chest_$idx", PropKind.CHEST, lx, ly, 16f))
                }
            }

            // Mid-dungeon Anvil
            if (!anvilPlaced && !isEndRoom && idx == roomRects.size / 2) {
                val ax = (room.x + room.w - 1.5f) * CELL
                val ay = (room.y + 1.5f) * CELL
                props.add(WorldProp("anvil_mid", PropKind.ANVIL, ax, ay, 16f))
                anvilPlaced = true
            }

            // Ambient floor cracks / dried bloodstains
            repeat(rng.nextInt(1, 4)) {
                decals.add(
                    Decal(
                        x = (room.x + 1f + rng.nextFloat() * (room.w - 2)) * CELL,
                        y = (room.y + 1f + rng.nextFloat() * (room.h - 2)) * CELL,
                        radius = 12f + rng.nextFloat() * 18f,
                        angle = rng.nextFloat() * 6.28f,
                        kind = if (rng.nextFloat() < 0.35f) DecalKind.BLOOD else DecalKind.CRACK,
                        alpha = 0.28f + rng.nextFloat() * 0.28f
                    )
                )
            }

            // Spawn scary enemies & guaranteed unique floor Boss in endRoom!
            val enemyCount = if (isEndRoom) {
                2 + (depth / 2).coerceAtMost(2)
            } else {
                rng.nextInt(2, 3 + (depth / 2).coerceAtMost(2))
            }

            repeat(enemyCount) { eIdx ->
                val isFloorBoss = isEndRoom && eIdx == 0
                val archetype = if (isFloorBoss) {
                    pickBossArchetype(depth, rng)
                } else {
                    pickArchetype(depth, rng)
                }
                val ex = if (isFloorBoss) {
                    (room.centerX + 0.5f) * CELL
                } else {
                    (room.x + 1.2f + rng.nextFloat() * (room.w - 2.4f)) * CELL
                }
                val ey = if (isFloorBoss) {
                    (room.centerY + 0.5f) * CELL - 42f
                } else {
                    (room.y + 1.2f + rng.nextFloat() * (room.h - 2.4f)) * CELL
                }
                if (isFloorBoss || props.none { it.kind == PropKind.PILLAR && (Vec2(ex, ey) - Vec2(it.x, it.y)).length() < 38f }) {
                    val tier = if (isFloorBoss) EnemyTier.STANDARD else pickEnemyTier(depth, mode, rng)
                    enemies.add(spawnEnemy(archetype, tier, ex, ey, depth, modeEnemyMult, rng))
                }
            }
        }

        // Carve 1 hidden Secret Room tucked off an eligible host room behind a breakable cracked wall!
        val secretCandidates = roomRects.filter { it != endRoom }.sortedBy { if (it == startRoom) 1 else 0 }
        val secretPlacement = carveSecretRoom(walkable, secretCandidates, rng)
        if (secretPlacement != null) {
            secretsTotal = 1
            val sRoom = secretPlacement.roomRect
            val sId = "secret_room_1"
            floorRects.add(
                FloorRect(
                    x = sRoom.x * CELL,
                    y = sRoom.y * CELL,
                    w = sRoom.w * CELL,
                    h = sRoom.h * CELL,
                    isCorridor = false,
                    roomKind = RoomKind.SECRET,
                    roomId = sId,
                    isDiscovered = false
                )
            )
            // Add doorway corridor floor rect (also hidden until discovered)
            val d = secretPlacement.doorRect
            floorRects.add(
                FloorRect(
                    x = d.x * CELL,
                    y = d.y * CELL,
                    w = d.w * CELL,
                    h = d.h * CELL,
                    isCorridor = true,
                    roomKind = RoomKind.SECRET,
                    roomId = sId,
                    isDiscovered = false
                )
            )
            val wallPropId = "secret_wall_1"
            val wCx = (d.x + d.w * 0.5f) * CELL
            val wCy = (d.y + d.h * 0.5f) * CELL
            props.add(
                WorldProp(
                    id = wallPropId,
                    kind = PropKind.SECRET_WALL,
                    x = wCx,
                    y = wCy,
                    radius = 28f,
                    hp = 24f,
                    puzzleRoomId = sId,
                    isHorizontal = secretPlacement.isHorizontal
                )
            )
            // Shadow-casting & physics-blocking segment flush across the cracked doorway until breached
            val seg = if (secretPlacement.isHorizontal) {
                WallSegment(d.x * CELL, wCy, (d.x + d.w) * CELL, wCy, sealedByPropId = wallPropId)
            } else {
                WallSegment(wCx, d.y * CELL, wCx, (d.y + d.h) * CELL, sealedByPropId = wallPropId)
            }
            extraSealedWalls.add(seg)

            // Gilded Secret Room treasure chest + ambient brazier + free glowing bonus relic!
            val scx = (sRoom.centerX + 0.5f) * CELL
            val scy = (sRoom.centerY + 0.5f) * CELL
            props.add(
                WorldProp(
                    id = "secret_chest_1",
                    kind = PropKind.CHEST,
                    x = scx,
                    y = scy,
                    radius = 18f,
                    isSecretChest = true
                )
            )
            props.add(
                WorldProp(
                    id = "secret_brazier_1",
                    kind = PropKind.BRAZIER,
                    x = (sRoom.x + 1.0f) * CELL,
                    y = (sRoom.y + 1.0f) * CELL,
                    radius = 12f
                )
            )
            // Extra bonus floor drop inside the secret vault
            val secretFloorDrop = LootGenerator.generateDrop(
                depth = depth + 1,
                mode = mode,
                isBoss = false,
                enemyTier = EnemyTier.ELITE,
                rng = rng
            )
            groundLoot.add(
                GroundLoot(
                    id = UUID.randomUUID().toString(),
                    x = scx + 34f,
                    y = scy + 24f,
                    item = secretFloorDrop
                )
            )
        }

        val floorBoss = enemies.firstOrNull { it.isBoss }

        // Starter room teaser loot (a glowing whetstone or common gear) on floor 1
        if (depth == 1) {
            groundLoot.add(
                GroundLoot(
                    id = UUID.randomUUID().toString(),
                    x = (startRoom.x + 1.7f) * CELL,
                    y = (startRoom.y + startRoom.h - 1.7f) * CELL,
                    item = LootGenerator.generateDrop(1, mode, false, EnemyTier.STANDARD, rng)
                )
            )
        }

        // Random wandering NPCs (slight chance of Trader and/or Apothecary appearing per floor)
        val npcEligibleRooms = floorRects.filter {
            !it.isCorridor && (it.roomKind == RoomKind.NORMAL || it.roomKind == RoomKind.START)
        }
        val npcs = NpcGenerator.maybeSpawnNpcs(npcEligibleRooms, props, depth, mode, rng)

        // Build clean outer wall segments + pillar segments + secret sealed wall segments
        val wallSegments = buildWallSegments(walkable, solidRects) + extraSealedWalls

        return GeneratedFloor(
            floor = DungeonFloor(
                seed = seed,
                depth = depth,
                rooms = floorRects,
                walls = wallSegments,
                solidRects = solidRects,
                props = props,
                groundLoot = groundLoot,
                decals = decals,
                spawnPoint = spawnPoint,
                stairsPoint = stairsPoint,
                bossName = floorBoss?.name.orEmpty(),
                bossTitle = floorBoss?.bossTitle.orEmpty(),
                puzzles = puzzles,
                secretsTotal = secretsTotal,
                secretsFound = 0,
                npcs = npcs
            ),
            enemies = enemies
        )
    }

    private val bossFirstNames = listOf(
        "Malakor", "Vexis", "Morgrain", "Thalor", "Sable", "Korrath", "Nyxen", "Grimward", "Ozul", "Vespera", "Durnak", "Ashveil"
    )
    private val bossEpithets = mapOf(
        EnemyArchetype.BOSS_JAILER to listOf("Keeper of the Iron Pit", "the Chain-Bound", "Warden of Screams"),
        EnemyArchetype.BOSS_BONE_REAPER to listOf("Harvester of Marrow", "the Ossuary Scythe", "Bone-Gnarled"),
        EnemyArchetype.BOSS_IRON_TYRANT to listOf("the Unbroken Bastion", "Breaker of Shields", "Forge-Crowned"),
        EnemyArchetype.BOSS_ASH_WRAITH to listOf("Lantern-Eater", "the Pale Shroud", "Hollow Flame"),
        EnemyArchetype.BOSS_DREAD_KNIGHT to listOf("Sovereign of the Deep", "the Black Oath", "Crypt-Emperor")
    )

    private fun pickBossArchetype(depth: Int, rng: Random): EnemyArchetype {
        val pool = when (depth) {
            1 -> listOf(EnemyArchetype.BOSS_JAILER, EnemyArchetype.BOSS_BONE_REAPER)
            2 -> listOf(EnemyArchetype.BOSS_BONE_REAPER, EnemyArchetype.BOSS_IRON_TYRANT)
            3 -> listOf(EnemyArchetype.BOSS_IRON_TYRANT, EnemyArchetype.BOSS_ASH_WRAITH)
            else -> listOf(
                EnemyArchetype.BOSS_BONE_REAPER,
                EnemyArchetype.BOSS_IRON_TYRANT,
                EnemyArchetype.BOSS_ASH_WRAITH,
                EnemyArchetype.BOSS_DREAD_KNIGHT
            )
        }
        return pool.random(rng)
    }

    private fun pickEnemyTier(depth: Int, mode: GameMode, rng: Random): EnemyTier {
        val r = rng.nextFloat()
        val depthBonus = (depth - 1) * 0.06f + (if (mode == GameMode.IRONCLAD) 0.08f else 0f)
        val score = r + depthBonus
        return when {
            score >= 0.90f -> EnemyTier.ELITE    // rarest stronger variant (~10% floor 1, higher deeper!)
            score >= 0.62f -> EnemyTier.VETERAN  // mid stronger variant (~28% floor 1)
            else -> EnemyTier.STANDARD
        }
    }

    private fun pickArchetype(depth: Int, rng: Random): EnemyArchetype {
        val r = rng.nextFloat()
        return when {
            depth <= 1 -> when {
                r < 0.28f -> EnemyArchetype.THRALL
                r < 0.56f -> EnemyArchetype.CRAWLER
                r < 0.78f -> EnemyArchetype.ACOLYTE
                r < 0.92f -> EnemyArchetype.SPEARMAN
                else -> EnemyArchetype.SHIELDBEARER
            }
            depth == 2 -> when {
                r < 0.20f -> EnemyArchetype.CRAWLER
                r < 0.40f -> EnemyArchetype.ACOLYTE
                r < 0.58f -> EnemyArchetype.STALKER
                r < 0.74f -> EnemyArchetype.SPEARMAN
                r < 0.90f -> EnemyArchetype.SHIELDBEARER
                else -> EnemyArchetype.EXECUTIONER
            }
            else -> when {
                r < 0.16f -> EnemyArchetype.CRAWLER
                r < 0.34f -> EnemyArchetype.STALKER
                r < 0.50f -> EnemyArchetype.ACOLYTE
                r < 0.66f -> EnemyArchetype.SHIELDBEARER
                r < 0.84f -> EnemyArchetype.EXECUTIONER
                else -> EnemyArchetype.BRUTE
            }
        }
    }

    private fun spawnEnemy(
        archetype: EnemyArchetype,
        tier: EnemyTier,
        x: Float,
        y: Float,
        depth: Int,
        modeMult: Float,
        rng: Random
    ): Actor {
        val depthMult = 1f + (depth - 1) * 0.24f
        val hp = archetype.baseHp * depthMult * modeMult * tier.hpMult
        val weaponType = when (archetype) {
            EnemyArchetype.THRALL -> if (rng.nextBoolean()) WeaponArchetype.DAGGER else WeaponArchetype.ARMING_SWORD
            EnemyArchetype.CRAWLER -> WeaponArchetype.DAGGER
            EnemyArchetype.ACOLYTE -> if (rng.nextBoolean()) WeaponArchetype.DAGGER else WeaponArchetype.MACE
            EnemyArchetype.STALKER -> if (rng.nextBoolean()) WeaponArchetype.SPEAR else WeaponArchetype.LONGSWORD
            EnemyArchetype.SPEARMAN -> if (depth >= 2 && rng.nextBoolean()) WeaponArchetype.HALBERD else WeaponArchetype.SPEAR
            EnemyArchetype.SHIELDBEARER -> if (rng.nextBoolean()) WeaponArchetype.MACE else WeaponArchetype.WAR_AXE
            EnemyArchetype.EXECUTIONER -> if (rng.nextBoolean()) WeaponArchetype.WAR_AXE else WeaponArchetype.LONGSWORD
            EnemyArchetype.BRUTE -> if (rng.nextBoolean()) WeaponArchetype.WARHAMMER else WeaponArchetype.WAR_AXE
            EnemyArchetype.BOSS_JAILER -> WeaponArchetype.MACE
            EnemyArchetype.BOSS_BONE_REAPER -> WeaponArchetype.HALBERD
            EnemyArchetype.BOSS_IRON_TYRANT -> WeaponArchetype.WARHAMMER
            EnemyArchetype.BOSS_ASH_WRAITH -> WeaponArchetype.LONGSWORD
            EnemyArchetype.BOSS_DREAD_KNIGHT -> if (rng.nextBoolean()) WeaponArchetype.LONGSWORD else WeaponArchetype.HALBERD
        }
        val weaponRarity = when {
            archetype.isBoss -> when {
                depth >= 4 -> ItemRarity.LEGENDARY
                depth >= 2 -> ItemRarity.SUPERIOR
                else -> ItemRarity.EPIC
            }
            tier == EnemyTier.ELITE -> ItemRarity.SUPERIOR
            tier == EnemyTier.VETERAN -> ItemRarity.EPIC
            archetype == EnemyArchetype.BRUTE || archetype == EnemyArchetype.EXECUTIONER -> ItemRarity.UNCOMMON
            else -> if (depth >= 3) ItemRarity.UNCOMMON else ItemRarity.COMMON
        }
        val weapon = LootGenerator.generateDrop(depth, GameMode.IRONCLAD, isBoss = archetype.isBoss, enemyTier = tier, rng = rng).let {
            val dmgScale = (if (archetype.isBoss) 0.92f else 0.75f) * tier.dmgMult
            val baseDmg = (12f + weaponType.mass * 5.4f) * depthMult * modeMult * dmgScale
            it.copy(
                name = "${weaponRarity.label} ${weaponType.label}",
                weaponArchetype = weaponType,
                rarity = weaponRarity,
                slashStat = baseDmg * weaponType.slashRatio,
                pierceStat = baseDmg * weaponType.pierceRatio,
                crushStat = baseDmg * weaponType.crushRatio,
                impact = weaponType.impactForce * (if (archetype.isBoss) 1.15f else 0.85f * tier.dmgMult) * (1f + depth * 0.06f)
            )
        }
        val hasShield = archetype == EnemyArchetype.SHIELDBEARER ||
            archetype == EnemyArchetype.BOSS_IRON_TYRANT ||
            archetype == EnemyArchetype.BOSS_DREAD_KNIGHT
        val shield = if (hasShield) {
            com.example.data.GearItem(
                id = UUID.randomUUID().toString(),
                name = if (archetype.isBoss) "Dread Tower Shield" else "Iron Shield",
                slot = com.example.data.ItemSlot.SHIELD,
                rarity = if (archetype.isBoss) ItemRarity.EPIC else if (tier == EnemyTier.ELITE) ItemRarity.EPIC else ItemRarity.COMMON,
                slashStat = if (archetype.isBoss) 0.34f else (0.24f * tier.dmgMult).coerceAtMost(0.36f),
                pierceStat = if (archetype.isBoss) 0.30f else (0.22f * tier.dmgMult).coerceAtMost(0.33f),
                crushStat = if (archetype.isBoss) 0.22f else (0.16f * tier.dmgMult).coerceAtMost(0.26f),
                weight = 5.5f,
                blockArcDeg = if (archetype.isBoss) 145f else 125f
            )
        } else null

        val chestMit = when (archetype) {
            EnemyArchetype.THRALL, EnemyArchetype.CRAWLER -> Triple(0.05f, 0.03f, 0.05f)
            EnemyArchetype.ACOLYTE, EnemyArchetype.STALKER -> Triple(0.10f, 0.08f, 0.08f)
            EnemyArchetype.SPEARMAN -> Triple(0.14f, 0.10f, 0.10f)
            EnemyArchetype.SHIELDBEARER -> Triple(0.22f, 0.16f, 0.12f)
            EnemyArchetype.EXECUTIONER -> Triple(0.18f, 0.14f, 0.14f)
            EnemyArchetype.BRUTE -> Triple(0.16f, 0.12f, 0.18f)
            EnemyArchetype.BOSS_IRON_TYRANT, EnemyArchetype.BOSS_DREAD_KNIGHT -> Triple(0.32f, 0.26f, 0.18f)
            EnemyArchetype.BOSS_ASH_WRAITH -> Triple(0.20f, 0.18f, 0.12f)
            else -> Triple(0.25f, 0.20f, 0.16f)
        }
        val armor = com.example.data.GearItem(
            id = UUID.randomUUID().toString(),
            name = "Harness",
            slot = com.example.data.ItemSlot.CHEST,
            rarity = if (archetype.isBoss) ItemRarity.EPIC else if (tier == EnemyTier.ELITE) ItemRarity.UNCOMMON else ItemRarity.COMMON,
            slashStat = (chestMit.first * tier.dmgMult).coerceAtMost(0.42f),
            pierceStat = (chestMit.second * tier.dmgMult).coerceAtMost(0.38f),
            crushStat = (chestMit.third * tier.dmgMult).coerceAtMost(0.30f),
            weight = 5f
        )

        val displayName = if (archetype.isBoss) {
            "${bossFirstNames.random(rng)} — ${archetype.label}"
        } else "${tier.prefix}${archetype.label}"
        val title = if (archetype.isBoss) {
            bossEpithets[archetype]?.random(rng) ?: "Lord of the Depths"
        } else ""

        return Actor(
            id = UUID.randomUUID().toString(),
            isPlayer = false,
            name = displayName,
            archetype = archetype,
            tier = tier,
            isBoss = archetype.isBoss,
            bossTitle = title,
            bossPhase = 1,
            bossSpecialCooldown = 3.2f + rng.nextFloat() * 1.4f,
            x = x,
            y = y,
            radius = archetype.radius * tier.scaleMult,
            bodyMass = archetype.mass * tier.scaleMult,
            facingAngle = rng.nextFloat() * 6.28f,
            weaponAngle = rng.nextFloat() * 6.28f,
            hp = hp,
            maxHp = hp,
            stamina = 100f,
            maxStamina = 100f,
            balance = (if (archetype.isBoss) 155f + depth * 15f else 75f + archetype.mass * 16f) * tier.balMult,
            maxBalance = (if (archetype.isBoss) 155f + depth * 15f else 75f + archetype.mass * 16f) * tier.balMult,
            strength = 2 + depth + tier.ordinal + (if (archetype.isBoss) 2 else if (archetype == EnemyArchetype.BRUTE) 2 else 0),
            agility = 2 + depth / 2 + (if (tier == EnemyTier.ELITE) 1 else 0) + (if (archetype == EnemyArchetype.STALKER || archetype == EnemyArchetype.CRAWLER) 2 else 0),
            endurance = 2 + depth + tier.ordinal + (if (archetype.isBoss) 2 else 0),
            weapon = weapon,
            shield = shield,
            chest = armor,
            aiTimer = rng.nextFloat() * 0.6f
        )
    }

    private fun carveHCorridor(
        walkable: Array<BooleanArray>,
        floorRects: MutableList<FloorRect>,
        x1: Int,
        x2: Int,
        y: Int
    ) {
        val sx = min(x1, x2)
        val ex = max(x1, x2)
        val cy = y.coerceIn(1, GRID_H - 3)
        for (x in sx..ex) {
            walkable[cy][x] = true
            walkable[cy + 1][x] = true
        }
        floorRects.add(FloorRect(sx * CELL, cy * CELL, (ex - sx + 1) * CELL, 2 * CELL, isCorridor = true))
    }

    private fun carveVCorridor(
        walkable: Array<BooleanArray>,
        floorRects: MutableList<FloorRect>,
        y1: Int,
        y2: Int,
        x: Int
    ) {
        val sy = min(y1, y2)
        val ey = max(y1, y2)
        val cx = x.coerceIn(1, GRID_W - 3)
        for (y in sy..ey) {
            walkable[y][cx] = true
            walkable[y][cx + 1] = true
        }
        floorRects.add(FloorRect(cx * CELL, sy * CELL, 2 * CELL, (ey - sy + 1) * CELL, isCorridor = true))
    }

    private fun buildWallSegments(
        walkable: Array<BooleanArray>,
        solidRects: List<FloorRect>
    ): List<WallSegment> {
        val raw = mutableListOf<WallSegment>()
        // Extract edges between walkable and non-walkable tiles, merging collinear horizontal/vertical spans
        for (y in 0 until GRID_H) {
            var runStart = -1
            for (x in 0..GRID_W) {
                val isEdge = x < GRID_W && walkable[y][x] && (y == 0 || !walkable[y - 1][x])
                if (isEdge && runStart == -1) runStart = x
                if (!isEdge && runStart != -1) {
                    raw.add(WallSegment(runStart * CELL, y * CELL, x * CELL, y * CELL))
                    runStart = -1
                }
            }
            runStart = -1
            for (x in 0..GRID_W) {
                val isEdge = x < GRID_W && walkable[y][x] && (y == GRID_H - 1 || !walkable[y + 1][x])
                if (isEdge && runStart == -1) runStart = x
                if (!isEdge && runStart != -1) {
                    raw.add(WallSegment(runStart * CELL, (y + 1) * CELL, x * CELL, (y + 1) * CELL))
                    runStart = -1
                }
            }
        }
        for (x in 0 until GRID_W) {
            var runStart = -1
            for (y in 0..GRID_H) {
                val isEdge = y < GRID_H && walkable[y][x] && (x == 0 || !walkable[y][x - 1])
                if (isEdge && runStart == -1) runStart = y
                if (!isEdge && runStart != -1) {
                    raw.add(WallSegment(x * CELL, runStart * CELL, x * CELL, y * CELL))
                    runStart = -1
                }
            }
            runStart = -1
            for (y in 0..GRID_H) {
                val isEdge = y < GRID_H && walkable[y][x] && (x == GRID_W - 1 || !walkable[y][x + 1])
                if (isEdge && runStart == -1) runStart = y
                if (!isEdge && runStart != -1) {
                    raw.add(WallSegment((x + 1) * CELL, runStart * CELL, (x + 1) * CELL, y * CELL))
                    runStart = -1
                }
            }
        }
        // Add pillar edges so they physically snag weapons and cast crisp dynamic shadows!
        solidRects.forEach { r ->
            raw.add(WallSegment(r.x, r.y, r.x + r.w, r.y))
            raw.add(WallSegment(r.x + r.w, r.y, r.x + r.w, r.y + r.h))
            raw.add(WallSegment(r.x + r.w, r.y + r.h, r.x, r.y + r.h))
            raw.add(WallSegment(r.x, r.y + r.h, r.x, r.y))
        }
        return raw
    }

    private data class SecretPlacement(
        val roomRect: GridRect,
        val doorRect: GridRect,
        val isHorizontal: Boolean
    )

    private fun carveSecretRoom(
        walkable: Array<BooleanArray>,
        candidates: List<GridRect>,
        rng: Random
    ): SecretPlacement? {
        val secretW = 5
        val secretH = 5
        val dirs = listOf(0, 1, 2, 3) // N, S, W, E

        for (host in candidates) {
            for (dir in dirs.shuffled(rng)) {
                val placement = when (dir) {
                    0 -> { // North
                        val sx = host.centerX - secretW / 2
                        val sy = host.y - 1 - secretH
                        val door = GridRect(host.centerX - 1, host.y - 1, 2, 1)
                        SecretPlacement(GridRect(sx, sy, secretW, secretH), door, isHorizontal = true)
                    }
                    1 -> { // South
                        val sx = host.centerX - secretW / 2
                        val sy = host.y + host.h + 1
                        val door = GridRect(host.centerX - 1, host.y + host.h, 2, 1)
                        SecretPlacement(GridRect(sx, sy, secretW, secretH), door, isHorizontal = true)
                    }
                    2 -> { // West
                        val sx = host.x - 1 - secretW
                        val sy = host.centerY - secretH / 2
                        val door = GridRect(host.x - 1, host.centerY - 1, 1, 2)
                        SecretPlacement(GridRect(sx, sy, secretW, secretH), door, isHorizontal = false)
                    }
                    else -> { // East
                        val sx = host.x + host.w + 1
                        val sy = host.centerY - secretH / 2
                        val door = GridRect(host.x + host.w, host.centerY - 1, 1, 2)
                        SecretPlacement(GridRect(sx, sy, secretW, secretH), door, isHorizontal = false)
                    }
                }
                val sr = placement.roomRect
                val dr = placement.doorRect
                if (sr.x < 2 || sr.y < 2 || sr.x + sr.w >= GRID_W - 2 || sr.y + sr.h >= GRID_H - 2) continue
                // Ensure the secret chamber itself and 1-tile outer margin (except doorway edge) are completely empty stone
                var clear = true
                for (y in sr.y - 1..sr.y + sr.h) {
                    for (x in sr.x - 1..sr.x + sr.w) {
                        if (x in dr.x until dr.x + dr.w && y in dr.y until dr.y + dr.h) continue
                        // Skip the edge touching the host room wall itself
                        if (dir == 0 && y == host.y && x in host.x until host.x + host.w) continue
                        if (dir == 1 && y == host.y + host.h - 1 && x in host.x until host.x + host.w) continue
                        if (dir == 2 && x == host.x && y in host.y until host.y + host.h) continue
                        if (dir == 3 && x == host.x + host.w - 1 && y in host.y until host.y + host.h) continue
                        if (y in 0 until GRID_H && x in 0 until GRID_W && walkable[y][x]) {
                            clear = false
                            break
                        }
                    }
                    if (!clear) break
                }
                if (!clear) continue
                // Also verify doorway tiles aren't already carved by a corridor
                for (y in dr.y until dr.y + dr.h) {
                    for (x in dr.x until dr.x + dr.w) {
                        if (walkable[y][x]) {
                            clear = false
                            break
                        }
                    }
                }
                if (!clear) continue

                // Carve secret chamber + 2-tile doorway
                for (y in sr.y until sr.y + sr.h) {
                    for (x in sr.x until sr.x + sr.w) walkable[y][x] = true
                }
                for (y in dr.y until dr.y + dr.h) {
                    for (x in dr.x until dr.x + dr.w) walkable[y][x] = true
                }
                return placement
            }
        }
        return null
    }

    private data class GridRect(val x: Int, val y: Int, val w: Int, val h: Int) {
        val centerX: Int get() = x + w / 2
        val centerY: Int get() = y + h / 2
        fun intersectsWithPadding(o: GridRect, pad: Int): Boolean {
            return x - pad < o.x + o.w && x + w + pad > o.x &&
                y - pad < o.y + o.h && y + h + pad > o.y
        }
    }
}
