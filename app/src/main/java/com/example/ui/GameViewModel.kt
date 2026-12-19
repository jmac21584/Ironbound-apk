package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ConsumableKind
import com.example.data.FallenHeroRecord
import com.example.data.GameMode
import com.example.data.GameRepository
import com.example.data.GearItem
import com.example.data.IronboundDatabase
import com.example.data.ItemSlot
import com.example.data.MetaUpgradeType
import com.example.data.PlayerMetaEntity
import com.example.data.RunSaveEntity
import com.example.data.RunSnapshot
import com.example.data.SkillNode
import com.example.game.Actor
import com.example.game.CombatHaptic
import com.example.game.CombatPhysicsEngine
import com.example.game.DungeonGenerator
import com.example.game.FloatingNumber
import com.example.game.GameInput
import com.example.game.GameWorldState
import com.example.game.GroundLoot
import com.example.game.InteractKind
import com.example.game.LootGenerator
import com.example.game.PropKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.roundToInt
import kotlin.random.Random

enum class AppScreen {
    TITLE, PLAYING, SANCTUM, FALLEN_HALL, GAME_OVER
}

enum class PlayModal {
    NONE, PACK, ANVIL, PAUSE, LEVEL_UP, MERCHANT
}

data class IronboundUiState(
    val screen: AppScreen = AppScreen.TITLE,
    val selectedMode: GameMode = GameMode.PILGRIM,
    val modal: PlayModal = PlayModal.NONE,
    val activeNpcId: String? = null,
    val heroName: String = "Aldric the Penitent",
    val depth: Int = 1,
    val xp: Int = 0,
    val xpToNext: Int = 60,
    val level: Int = 1,
    val statPoints: Int = 0,
    val skillPoints: Int = 0,
    val unlockedSkills: Set<SkillNode> = emptySet(),
    val shardsEarned: Int = 0,
    val enemiesSlain: Int = 0,
    val score: Int = 0,
    val items: List<GearItem> = emptyList(),
    val world: GameWorldState? = null,
    val causeOfDeath: String? = null,
    val toastMessage: String? = null,
    val floorSeed: Long = 1L
)

class GameViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = GameRepository(IronboundDatabase.getInstance(application).dao())

    val activeSaves: StateFlow<Map<GameMode, RunSaveEntity>> = repo.allRunSaves
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val playerMeta: StateFlow<PlayerMetaEntity> = repo.playerMeta
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), PlayerMetaEntity())

    val metaUpgrades: StateFlow<Map<MetaUpgradeType, Int>> = repo.metaUpgrades
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val fallenHeroes: StateFlow<List<FallenHeroRecord>> = repo.fallenHeroes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _uiState = MutableStateFlow(IronboundUiState())
    val uiState: StateFlow<IronboundUiState> = _uiState.asStateFlow()

    private val _haptics = MutableSharedFlow<CombatHaptic>(extraBufferCapacity = 8)
    val haptics = _haptics.asSharedFlow()

    @Volatile
    private var currentInput = GameInput()
    @Volatile
    private var dashQueuedFlag = false
    @Volatile
    private var attackQueuedFlag = false
    @Volatile
    private var skillQueuedFlag: SkillNode? = null
    private var accumulator = 0f
    private var lastAutoSaveTime = 0f
    private var cachedPoiseBonus = 0f
    private var cachedShardMult = 1f
    private var cachedAnvilRank = 0
    private var deathHandled = false

    private val physicsEngine = CombatPhysicsEngine(
        onEnemyKilled = { enemy, xp, shards, score ->
            handleEnemyKilled(xp, shards, score, enemy.name, enemy.isBoss)
        },
        onPlayerGearWorn = { itemId, amount ->
            wearItem(itemId, amount)
        },
        onPlayerHeal = { amount ->
            healPlayerInternal(amount)
        },
        onBonusReward = { xp, shards, score ->
            handleBonusReward(xp, shards, score)
        }
    )

    fun selectMode(mode: GameMode) {
        _uiState.update { it.copy(selectedMode = mode) }
    }

    fun openSanctum() {
        _uiState.update { it.copy(screen = AppScreen.SANCTUM) }
    }

    fun openFallenHall() {
        _uiState.update { it.copy(screen = AppScreen.FALLEN_HALL) }
    }

    fun returnToTitle() {
        val state = _uiState.value
        if (state.screen == AppScreen.PLAYING && state.world?.player?.isAlive == true) {
            saveCurrentRun()
        }
        _uiState.update {
            it.copy(screen = AppScreen.TITLE, modal = PlayModal.NONE, toastMessage = null)
        }
    }

    fun setModal(modal: PlayModal) {
        _uiState.update {
            it.copy(
                modal = modal,
                activeNpcId = if (modal == PlayModal.MERCHANT) it.activeNpcId else null
            )
        }
        if (modal != PlayModal.NONE) {
            currentInput = GameInput()
        }
    }

    fun clearToast() {
        _uiState.update { it.copy(toastMessage = null) }
    }

    fun startNewRun(mode: GameMode = _uiState.value.selectedMode) {
        viewModelScope.launch {
            val (meta, upgrades) = repo.getMetaSnapshot()
            val gritRank = if (mode == GameMode.PILGRIM) upgrades[MetaUpgradeType.VITALITY_GRIT] ?: 0 else 0
            val poiseRank = if (mode == GameMode.PILGRIM) upgrades[MetaUpgradeType.MARTIAL_POISE] ?: 0 else 0
            val steelRank = if (mode == GameMode.PILGRIM) upgrades[MetaUpgradeType.STARTING_STEEL] ?: 0 else 0
            cachedAnvilRank = if (mode == GameMode.PILGRIM) upgrades[MetaUpgradeType.ANVIL_MASTERY] ?: 0 else 0
            cachedPoiseBonus = poiseRank * 0.10f
            val titheRank = if (mode == GameMode.PILGRIM) upgrades[MetaUpgradeType.SHARD_TITHE] ?: 0 else 0
            cachedShardMult = 1f + titheRank * 0.20f

            val seed = Random.nextLong(1000L, 99999999L)
            val heroName = LootGenerator.randomHeroName()
            val starterItems = LootGenerator.generateStarterKit(mode, steelRank)
            val maxHp = 100f + gritRank * 15f
            val maxStam = 100f + poiseRank * 12f
            val gen = DungeonGenerator.generate(seed, 1, mode)

            val player = buildPlayerActor(
                name = heroName,
                x = gen.floor.spawnPoint.x,
                y = gen.floor.spawnPoint.y,
                hp = maxHp,
                maxHp = maxHp,
                stamina = maxStam,
                maxStamina = maxStam,
                str = if (mode == GameMode.PILGRIM) 3 else 2,
                agi = if (mode == GameMode.PILGRIM) 3 else 2,
                end = if (mode == GameMode.PILGRIM) 3 else 2,
                items = starterItems
            )

            deathHandled = false
            accumulator = 0f
            currentInput = GameInput()
            val world = GameWorldState(
                floor = gen.floor,
                player = player,
                enemies = gen.enemies,
                cameraX = player.x,
                cameraY = player.y,
                lastBannerText = if (gen.floor.bossName.isNotBlank()) "Depth I — Boss: ${gen.floor.bossName}" else "Depth I — Outer Cells",
                lastBannerTimer = 3.1f
            )
            _uiState.value = IronboundUiState(
                screen = AppScreen.PLAYING,
                selectedMode = mode,
                modal = PlayModal.NONE,
                heroName = heroName,
                depth = 1,
                xp = 0,
                xpToNext = 60,
                level = 1,
                statPoints = 0,
                shardsEarned = 0,
                enemiesSlain = 0,
                score = 0,
                items = starterItems,
                world = world,
                floorSeed = seed
            )
            saveCurrentRun()
        }
    }

    fun resumeRun(mode: GameMode = _uiState.value.selectedMode) {
        viewModelScope.launch {
            val snap = repo.loadRun(mode) ?: run {
                startNewRun(mode)
                return@launch
            }
            val (_, upgrades) = repo.getMetaSnapshot()
            cachedAnvilRank = if (mode == GameMode.PILGRIM) upgrades[MetaUpgradeType.ANVIL_MASTERY] ?: 0 else 0
            cachedPoiseBonus = if (mode == GameMode.PILGRIM) (upgrades[MetaUpgradeType.MARTIAL_POISE] ?: 0) * 0.10f else 0f
            cachedShardMult = if (mode == GameMode.PILGRIM) 1f + (upgrades[MetaUpgradeType.SHARD_TITHE] ?: 0) * 0.20f else 1f

            val gen = DungeonGenerator.generate(snap.floorSeed, snap.depth, mode)
            val player = buildPlayerActor(
                name = snap.heroName,
                x = gen.floor.spawnPoint.x,
                y = gen.floor.spawnPoint.y,
                hp = snap.hp.coerceAtLeast(10f),
                maxHp = snap.maxHp,
                stamina = snap.stamina,
                maxStamina = snap.maxStamina,
                str = snap.strength,
                agi = snap.agility,
                end = snap.endurance,
                items = snap.items,
                unlockedSkills = snap.unlockedSkills
            )
            deathHandled = false
            accumulator = 0f
            currentInput = GameInput()
            val world = GameWorldState(
                floor = gen.floor,
                player = player,
                enemies = gen.enemies,
                cameraX = player.x,
                cameraY = player.y,
                lastBannerText = "Depth ${romanNumeral(snap.depth)}",
                lastBannerTimer = 2.2f
            )
            _uiState.value = IronboundUiState(
                screen = AppScreen.PLAYING,
                selectedMode = mode,
                modal = PlayModal.NONE,
                heroName = snap.heroName,
                depth = snap.depth,
                xp = snap.xp,
                xpToNext = xpThresholdForLevel(snap.level),
                level = snap.level,
                statPoints = snap.statPoints,
                skillPoints = snap.skillPoints,
                unlockedSkills = snap.unlockedSkills,
                shardsEarned = snap.shardsEarned,
                enemiesSlain = snap.enemiesSlain,
                score = snap.score,
                items = snap.items,
                world = world,
                floorSeed = snap.floorSeed
            )
        }
    }

    fun abandonCurrentRun() {
        val mode = _uiState.value.selectedMode
        viewModelScope.launch {
            repo.abandonRun(mode)
            _uiState.update { it.copy(screen = AppScreen.TITLE, modal = PlayModal.NONE, world = null) }
        }
    }

    fun updateMoveStick(x: Float, y: Float) {
        currentInput = currentInput.copy(moveX = x, moveY = y)
    }

    fun triggerAttack() {
        attackQueuedFlag = true
    }

    fun triggerSkill(skill: SkillNode) {
        skillQueuedFlag = skill
    }

    fun setAttackHeld(held: Boolean) {
        currentInput = currentInput.copy(attackHeld = held)
    }

    fun setGuardHeld(held: Boolean) {
        currentInput = currentInput.copy(guardHeld = held)
    }

    fun triggerDash() {
        dashQueuedFlag = true
    }

    fun onGameFrame(deltaSec: Float) {
        val state = _uiState.value
        if (state.screen != AppScreen.PLAYING || state.modal != PlayModal.NONE) return
        val world0 = state.world ?: return
        if (deathHandled) return

        val clampedDelta = deltaSec.coerceIn(0f, 0.05f)
        accumulator += clampedDelta
        val fixedDt = 1f / 60f
        var world = world0

        var stepped = false
        while (accumulator >= fixedDt) {
            val stepInput = currentInput.copy(
                dashQueued = dashQueuedFlag,
                attackQueued = attackQueuedFlag,
                skillQueued = skillQueuedFlag
            )
            dashQueuedFlag = false
            attackQueuedFlag = false
            skillQueuedFlag = null
            world = physicsEngine.step(world, stepInput, fixedDt, state.selectedMode, cachedPoiseBonus)
            for (h in world.pendingEvents) {
                _haptics.tryEmit(h)
            }
            accumulator -= fixedDt
            stepped = true
        }
        if (!stepped) return

        // Update death sequence atomically
        if (!world.player.isAlive && !deathHandled) {
            deathHandled = true
            val killer = world.killedBy ?: "The Dark"
            val snapshot = snapshotFromState(state.copy(world = world))
            viewModelScope.launch(Dispatchers.IO) {
                repo.handleDeath(snapshot, killer)
            }
            _uiState.update {
                it.copy(
                    world = world,
                    screen = AppScreen.GAME_OVER,
                    modal = PlayModal.NONE,
                    causeOfDeath = killer
                )
            }
            return
        }

        // Periodic auto-save every ~12 seconds
        lastAutoSaveTime += clampedDelta
        if (lastAutoSaveTime >= 12f) {
            lastAutoSaveTime = 0f
            saveCurrentRun()
        }

        _uiState.update { it.copy(world = world) }
    }

    fun triggerInteract() {
        val state = _uiState.value
        val world = state.world ?: return
        val prompt = world.interactPrompt ?: return
        when (prompt.kind) {
            InteractKind.LOOT -> {
                val target = world.floor.groundLoot.firstOrNull { it.id == prompt.targetId } ?: return
                if (state.items.size >= 18) {
                    _uiState.update { it.copy(toastMessage = "Pack full — salvage or drop gear first.") }
                    return
                }
                val newLoot = world.floor.groundLoot.filterNot { it.id == target.id }
                val newItems = state.items + target.item
                _uiState.update {
                    it.copy(
                        items = newItems,
                        world = world.copy(
                            floor = world.floor.copy(groundLoot = newLoot),
                            lootedCount = world.lootedCount + 1,
                            lastBannerText = "Claimed ${target.item.name}",
                            lastBannerTimer = 1.6f
                        )
                    )
                }
                saveCurrentRun()
            }
            InteractKind.CHEST -> {
                val prop = world.floor.props.firstOrNull { it.id == prompt.targetId } ?: return
                if (prop.isLocked) {
                    _uiState.update { it.copy(toastMessage = "Sealed — activate all 3 glowing runes first.") }
                    return
                }
                val updatedProps = world.floor.props.map {
                    if (it.id == prompt.targetId) it.copy(isOpen = true) else it
                }
                val bonusLoot: List<GroundLoot>
                val shardBonus: Int
                val bannerText: String
                when {
                    prop.isPuzzleChest -> {
                        val drops = LootGenerator.generateTreasureDrops(state.depth, state.selectedMode, isPuzzleVault = true)
                        val flask = LootGenerator.makeConsumable(ConsumableKind.EMBER_FLASK)
                        bonusLoot = listOf(
                            GroundLoot(UUID.randomUUID().toString(), prop.x - 24f, prop.y + 18f, drops[0]),
                            GroundLoot(UUID.randomUUID().toString(), prop.x + 24f, prop.y + 18f, drops[1]),
                            GroundLoot(UUID.randomUUID().toString(), prop.x, prop.y + 32f, flask)
                        )
                        shardBonus = 18 + state.depth * 6
                        bannerText = "Runic Vault Looted (+$shardBonus Shards)"
                    }
                    prop.isSecretChest -> {
                        val drops = LootGenerator.generateTreasureDrops(state.depth, state.selectedMode, isPuzzleVault = false)
                        val supply = LootGenerator.makeConsumable(
                            if (Random.nextBoolean()) ConsumableKind.EMBER_FLASK else ConsumableKind.WHETSTONE
                        )
                        bonusLoot = listOf(
                            GroundLoot(UUID.randomUUID().toString(), prop.x - 24f, prop.y + 18f, drops[0]),
                            GroundLoot(UUID.randomUUID().toString(), prop.x + 24f, prop.y + 18f, drops[1]),
                            GroundLoot(UUID.randomUUID().toString(), prop.x, prop.y + 32f, supply)
                        )
                        shardBonus = 14 + state.depth * 5
                        bannerText = "Secret Cache Looted (+$shardBonus Shards)"
                    }
                    else -> {
                        val drop1 = LootGenerator.generateDrop(state.depth, state.selectedMode, isBoss = true)
                        val drop2 = LootGenerator.makeConsumable(
                            if (Random.nextBoolean()) ConsumableKind.EMBER_FLASK else ConsumableKind.WHETSTONE
                        )
                        bonusLoot = listOf(
                            GroundLoot(UUID.randomUUID().toString(), prop.x - 18f, prop.y + 18f, drop1),
                            GroundLoot(UUID.randomUUID().toString(), prop.x + 18f, prop.y + 18f, drop2)
                        )
                        shardBonus = 8 + state.depth * 3
                        bannerText = "Relic Chest Opened (+$shardBonus Shards)"
                    }
                }
                _uiState.update {
                    it.copy(
                        shardsEarned = it.shardsEarned + (shardBonus * cachedShardMult).roundToInt(),
                        world = world.copy(
                            floor = world.floor.copy(
                                props = updatedProps,
                                groundLoot = world.floor.groundLoot + bonusLoot
                            ),
                            lastBannerText = bannerText,
                            lastBannerTimer = 2.4f
                        )
                    )
                }
                _haptics.tryEmit(CombatHaptic.HEAVY_HIT)
                saveCurrentRun()
            }
            InteractKind.CHEST_LOCKED -> {
                _uiState.update { it.copy(toastMessage = "Runic seal holds — light all 3 room runes or plates.") }
            }
            InteractKind.SECRET_WALL -> {
                val wallProp = world.floor.props.firstOrNull { it.id == prompt.targetId && !it.isOpen } ?: return
                val updatedProps = world.floor.props.map {
                    if (it.id == wallProp.id) it.copy(isOpen = true, hp = 0f) else it
                }
                val updatedWalls = world.floor.walls.filterNot { it.sealedByPropId == wallProp.id }
                val updatedRooms = world.floor.rooms.map {
                    if (it.roomId == wallProp.puzzleRoomId) it.copy(isDiscovered = true) else it
                }
                _uiState.update {
                    it.copy(
                        world = world.copy(
                            floor = world.floor.copy(
                                props = updatedProps,
                                walls = updatedWalls,
                                rooms = updatedRooms,
                                secretsFound = world.floor.secretsFound + 1
                            ),
                            lastBannerText = "Secret Chamber Discovered!",
                            lastBannerTimer = 2.8f,
                            floatingNumbers = world.floatingNumbers + FloatingNumber(
                                wallProp.x, wallProp.y - 30f, -36f, "SECRET ROOM!", 0xFFF2B665, 1.5f, 1.5f, true
                            )
                        )
                    )
                }
                handleBonusReward(35 * state.depth, 8 + state.depth * 2, 140 * state.depth)
                _haptics.tryEmit(CombatHaptic.SECRET_FOUND)
            }
            InteractKind.PUZZLE_RUNE -> {
                val rune = world.floor.props.firstOrNull { it.id == prompt.targetId } ?: return
                val metaIdx = world.floor.puzzles.indexOfFirst { it.roomId == rune.puzzleRoomId }
                if (metaIdx < 0) return
                val meta = world.floor.puzzles[metaIdx]
                if (meta.isSolved) return
                val expected = meta.progress + 1
                if (rune.puzzleIndex == expected) {
                    val newProg = expected
                    val solved = newProg >= meta.totalSteps
                    val updatedProps = world.floor.props.map { p ->
                        when {
                            p.id == rune.id -> p.copy(puzzleActive = true)
                            solved && p.id == meta.chestId -> p.copy(isLocked = false)
                            else -> p
                        }
                    }
                    val updatedPuzzles = world.floor.puzzles.toMutableList().apply {
                        this[metaIdx] = meta.copy(progress = newProg, isSolved = solved)
                    }
                    _uiState.update {
                        it.copy(
                            world = world.copy(
                                floor = world.floor.copy(
                                    props = updatedProps,
                                    puzzles = updatedPuzzles
                                ),
                                lastBannerText = if (solved) "Runic Vault Unsealed!" else "Rune $newProg / ${meta.totalSteps} Ignited",
                                lastBannerTimer = if (solved) 2.8f else 1.5f,
                                floatingNumbers = world.floatingNumbers + FloatingNumber(
                                    rune.x, rune.y - 30f, -36f,
                                    if (solved) "VAULT UNSEALED!" else "RUNE LIT ($newProg/3)",
                                    0xFF6AD5FF, 1.3f, 1.3f, true
                                )
                            )
                        )
                    }
                    if (solved) {
                        handleBonusReward(50 * state.depth, 10 + state.depth * 3, 200 * state.depth)
                        _haptics.tryEmit(CombatHaptic.PUZZLE_SOLVED)
                    } else {
                        _haptics.tryEmit(CombatHaptic.PARRY)
                    }
                } else {
                    // Reset order cleanly so the player can retry immediately
                    val updatedProps = world.floor.props.map { p ->
                        if (p.puzzleRoomId == meta.roomId && p.kind == PropKind.PUZZLE_RUNE) p.copy(puzzleActive = false) else p
                    }
                    val updatedPuzzles = world.floor.puzzles.toMutableList().apply {
                        this[metaIdx] = meta.copy(progress = 0)
                    }
                    _uiState.update {
                        it.copy(
                            toastMessage = "Wrong order! Ignite runes I → II → III.",
                            world = world.copy(
                                floor = world.floor.copy(
                                    props = updatedProps,
                                    puzzles = updatedPuzzles
                                ),
                                floatingNumbers = world.floatingNumbers + FloatingNumber(
                                    rune.x, rune.y - 28f, -34f, "WRONG ORDER", 0xFFE05252, 1.1f, 1.1f, true
                                )
                            )
                        )
                    }
                    _haptics.tryEmit(CombatHaptic.WALL_CLANG)
                }
            }
            InteractKind.NPC -> {
                _uiState.update {
                    it.copy(
                        modal = PlayModal.MERCHANT,
                        activeNpcId = prompt.targetId
                    )
                }
                currentInput = GameInput()
            }
            InteractKind.ANVIL -> {
                setModal(PlayModal.ANVIL)
            }
            InteractKind.STAIRS -> {
                descendNextFloor()
            }
            InteractKind.STAIRS_LOCKED -> {
                val bossLabel = state.world?.floor?.bossName?.ifBlank { "the floor boss" } ?: "the floor boss"
                _uiState.update { it.copy(toastMessage = "Seal holds — slay $bossLabel first.") }
            }
            InteractKind.CRATE -> Unit
        }
    }

    private fun descendNextFloor() {
        val state = _uiState.value
        val nextDepth = state.depth + 1
        val gen = DungeonGenerator.generate(state.floorSeed, nextDepth, state.selectedMode)
        val curPlayer = state.world?.player ?: return
        val restedHp = (curPlayer.hp + curPlayer.maxHp * 0.2f).coerceAtMost(curPlayer.maxHp)
        val updatedPlayer = buildPlayerActor(
            name = curPlayer.name,
            x = gen.floor.spawnPoint.x,
            y = gen.floor.spawnPoint.y,
            hp = restedHp,
            maxHp = curPlayer.maxHp,
            stamina = curPlayer.maxStamina,
            maxStamina = curPlayer.maxStamina,
            str = curPlayer.strength,
            agi = curPlayer.agility,
            end = curPlayer.endurance,
            items = state.items,
            unlockedSkills = state.unlockedSkills
        )
        val title = when {
            nextDepth == 2 -> "The Flooded Vaults"
            nextDepth == 3 -> "Reliquary Halls"
            nextDepth == 4 -> "Iron Ossuary"
            else -> "The Deep Keep"
        }
        val newWorld = GameWorldState(
            floor = gen.floor,
            player = updatedPlayer,
            enemies = gen.enemies,
            cameraX = updatedPlayer.x,
            cameraY = updatedPlayer.y,
            lastBannerText = "Depth ${romanNumeral(nextDepth)} — $title\nBoss: ${gen.floor.bossName}",
            lastBannerTimer = 3.4f
        )
        _uiState.update {
            it.copy(
                depth = nextDepth,
                score = it.score + 200 * nextDepth,
                shardsEarned = it.shardsEarned + (6 * cachedShardMult).roundToInt(),
                world = newWorld
            )
        }
        saveCurrentRun()
    }

    fun equipItem(itemId: String) {
        val state = _uiState.value
        val target = state.items.firstOrNull { it.id == itemId } ?: return
        if (target.slot == ItemSlot.CONSUMABLE) {
            useConsumable(itemId)
            return
        }
        val newItems = state.items.map {
            when {
                it.id == itemId -> it.copy(isEquipped = true)
                it.slot == target.slot && it.isEquipped -> it.copy(isEquipped = false)
                else -> it
            }
        }
        syncEquippedToWorld(newItems)
    }

    fun unequipItem(itemId: String) {
        val newItems = _uiState.value.items.map {
            if (it.id == itemId) it.copy(isEquipped = false) else it
        }
        syncEquippedToWorld(newItems)
    }

    fun useConsumable(itemId: String) {
        val state = _uiState.value
        val target = state.items.firstOrNull { it.id == itemId } ?: return
        val world = state.world ?: return
        val kind = target.consumableKind ?: return
        var newItems = state.items.filterNot { it.id == itemId }
        var p = world.player
        var msg = ""
        when (kind) {
            ConsumableKind.BANDAGE -> {
                p = p.copy(hp = (p.hp + 35f).coerceAtMost(p.maxHp))
                msg = "+35 Vitality restored"
            }
            ConsumableKind.EMBER_FLASK -> {
                p = p.copy(
                    hp = (p.hp + 70f).coerceAtMost(p.maxHp),
                    stamina = (p.stamina + 40f).coerceAtMost(p.maxStamina)
                )
                msg = "+70 Vitality & +40 Stamina"
            }
            ConsumableKind.WHETSTONE -> {
                newItems = newItems.map {
                    if (it.isEquipped && it.slot != ItemSlot.CONSUMABLE) {
                        it.copy(durability = (it.durability + it.maxDurability * 0.45f).coerceAtMost(it.maxDurability))
                    } else it
                }
                msg = "Equipped gear honed (+45% durability)"
            }
        }
        val synced = syncActorGear(p, newItems)
        _uiState.update {
            it.copy(
                items = newItems,
                world = world.copy(player = synced),
                toastMessage = msg
            )
        }
        saveCurrentRun()
    }

    fun repairItemAtAnvil(itemId: String) {
        val state = _uiState.value
        val item = state.items.firstOrNull { it.id == itemId } ?: return
        if (item.durability >= item.maxDurability - 0.5f) return
        val missingRatio = 1f - item.durabilityRatio
        val baseCost = (missingRatio * (10 + item.rarity.ordinal * 6)).roundToInt().coerceAtLeast(3)
        val discount = (1f - cachedAnvilRank * 0.14f).coerceAtLeast(0.45f)
        val cost = (baseCost * discount).roundToInt().coerceAtLeast(2)
        if (state.shardsEarned < cost) {
            _uiState.update { it.copy(toastMessage = "Need $cost Shards to forge repair.") }
            return
        }
        val restoreAmt = item.maxDurability * (0.65f + cachedAnvilRank * 0.12f)
        val newItems = state.items.map {
            if (it.id == itemId) it.copy(durability = (it.durability + restoreAmt).coerceAtMost(it.maxDurability))
            else it
        }
        _uiState.update {
            it.copy(
                shardsEarned = it.shardsEarned - cost,
                items = newItems,
                toastMessage = "Repaired ${item.name} (-$cost Shards)"
            )
        }
        syncEquippedToWorld(newItems)
    }

    fun salvageItem(itemId: String) {
        val state = _uiState.value
        val item = state.items.firstOrNull { it.id == itemId } ?: return
        val gain = (item.valueShards * 0.65f * cachedShardMult).roundToInt().coerceAtLeast(2)
        val newItems = state.items.filterNot { it.id == itemId }
        _uiState.update {
            it.copy(
                shardsEarned = it.shardsEarned + gain,
                items = newItems,
                toastMessage = "Salvaged for +$gain Shards"
            )
        }
        syncEquippedToWorld(newItems)
    }

    fun dropItem(itemId: String) {
        val state = _uiState.value
        val item = state.items.firstOrNull { it.id == itemId } ?: return
        val world = state.world ?: return
        val dropped = item.copy(isEquipped = false)
        val newItems = state.items.filterNot { it.id == itemId }
        val newLoot = world.floor.groundLoot + GroundLoot(UUID.randomUUID().toString(), world.player.x, world.player.y, dropped)
        _uiState.update {
            it.copy(
                items = newItems,
                world = world.copy(
                    floor = world.floor.copy(groundLoot = newLoot),
                    player = syncActorGear(world.player, newItems)
                )
            )
        }
    }

    fun buyFromNpc(itemId: String) {
        val state = _uiState.value
        val world = state.world ?: return
        val npcId = state.activeNpcId ?: return
        val npc = world.floor.npcs.firstOrNull { it.id == npcId } ?: return
        val item = npc.stock.firstOrNull { it.id == itemId } ?: return
        val price = npc.stockPrices[itemId] ?: 12
        if (state.items.size >= 18) {
            _uiState.update { it.copy(toastMessage = "Pack full — sell or salvage extra items first.") }
            return
        }
        if (state.shardsEarned < price) {
            _uiState.update { it.copy(toastMessage = "Need $price Shards to buy ${item.name}.") }
            return
        }
        val updatedNpcs = world.floor.npcs.map { n ->
            if (n.id == npcId) n.copy(stock = n.stock.filterNot { it.id == itemId }) else n
        }
        _uiState.update {
            it.copy(
                shardsEarned = it.shardsEarned - price,
                items = it.items + item,
                world = world.copy(floor = world.floor.copy(npcs = updatedNpcs)),
                toastMessage = "Bought ${item.name} (-$price Shards)"
            )
        }
        _haptics.tryEmit(CombatHaptic.LIGHT_HIT)
        saveCurrentRun()
    }

    fun sellToNpc(itemId: String) {
        val state = _uiState.value
        val world = state.world ?: return
        val npcId = state.activeNpcId ?: return
        val npc = world.floor.npcs.firstOrNull { it.id == npcId } ?: return
        val item = state.items.firstOrNull { it.id == itemId } ?: return
        if (item.isEquipped) {
            _uiState.update { it.copy(toastMessage = "Unequip ${item.name} before selling.") }
            return
        }
        val gain = com.example.game.NpcGenerator.computeSellPrice(item, npc)
        val newItems = state.items.filterNot { it.id == itemId }
        _uiState.update {
            it.copy(
                shardsEarned = it.shardsEarned + gain,
                items = newItems,
                world = world.copy(player = syncActorGear(world.player, newItems)),
                toastMessage = "Sold ${item.name} (+$gain Shards)"
            )
        }
        _haptics.tryEmit(CombatHaptic.LIGHT_HIT)
        saveCurrentRun()
    }

    private fun handleBonusReward(xp: Int, shards: Int, score: Int) {
        _uiState.update { st ->
            val gainShards = (shards * cachedShardMult).roundToInt()
            var newXp = st.xp + xp
            var newLevel = st.level
            var newStatPoints = st.statPoints
            var newSkillPoints = st.skillPoints
            var threshold = xpThresholdForLevel(newLevel)
            var leveledUp = false
            while (newXp >= threshold) {
                newXp -= threshold
                newLevel++
                newStatPoints += 2
                newSkillPoints += 1
                threshold = xpThresholdForLevel(newLevel)
                leveledUp = true
            }
            st.copy(
                xp = newXp,
                xpToNext = threshold,
                level = newLevel,
                statPoints = newStatPoints,
                skillPoints = newSkillPoints,
                shardsEarned = st.shardsEarned + gainShards,
                score = st.score + score,
                world = st.world?.let { w ->
                    val surged = if (leveledUp) w.player.copy(
                        hp = (w.player.hp + w.player.maxHp * 0.25f).coerceAtMost(w.player.maxHp),
                        stamina = w.player.maxStamina
                    ) else w.player
                    w.copy(
                        player = surged,
                        floatingNumbers = w.floatingNumbers + FloatingNumber(
                            w.player.x, w.player.y - 44f, -32f,
                            if (leveledUp) "LEVEL $newLevel! +$xp XP" else "+$xp XP  +$gainShards Shards",
                            0xFFF2B665, 1.3f, 1.3f, leveledUp
                        )
                    )
                }
            )
        }
    }

    fun unlockSkill(node: SkillNode) {
        val state = _uiState.value
        if (state.skillPoints <= 0) return
        if (node in state.unlockedSkills) return
        if (node.prerequisite != null && node.prerequisite !in state.unlockedSkills) return
        val world = state.world ?: return

        val newSkills = state.unlockedSkills + node
        var p = world.player.copy(unlockedSkills = newSkills)
        if (node == SkillNode.STALWART_FRAME) {
            p = p.copy(
                maxHp = p.maxHp + 25f,
                hp = (p.hp + 25f).coerceAtMost(p.maxHp + 25f),
                maxBalance = p.maxBalance + 25f,
                balance = (p.balance + 25f).coerceAtMost(p.maxBalance + 25f)
            )
        }
        val remaining = state.skillPoints - 1
        _uiState.update {
            it.copy(
                skillPoints = remaining,
                unlockedSkills = newSkills,
                world = world.copy(player = p),
                toastMessage = if (node.isActiveSkill) "New Attack Unlocked: ${node.title}!" else "Learned ${node.title}"
            )
        }
        _haptics.tryEmit(CombatHaptic.HEAVY_HIT)
        saveCurrentRun()
    }

    fun spendStatPoint(stat: String) {
        val state = _uiState.value
        if (state.statPoints <= 0) return
        val world = state.world ?: return
        var p = world.player
        p = when (stat) {
            "STR" -> p.copy(strength = p.strength + 1, maxHp = p.maxHp + 6f, hp = (p.hp + 6f).coerceAtMost(p.maxHp + 6f))
            "AGI" -> p.copy(agility = p.agility + 1, maxStamina = p.maxStamina + 6f, stamina = p.stamina + 6f)
            else -> p.copy(endurance = p.endurance + 1, maxHp = p.maxHp + 8f, maxBalance = p.maxBalance + 10f, hp = p.hp + 8f, balance = p.balance + 10f)
        }
        val remaining = state.statPoints - 1
        _uiState.update {
            it.copy(
                statPoints = remaining,
                world = world.copy(player = p)
            )
        }
        saveCurrentRun()
    }

    fun buyMetaUpgrade(type: MetaUpgradeType) {
        viewModelScope.launch {
            val ok = repo.purchaseUpgrade(type)
            _uiState.update {
                it.copy(toastMessage = if (ok) "Forged ${type.title}!" else "Not enough Ember Shards.")
            }
        }
    }

    private fun handleEnemyKilled(xp: Int, shards: Int, score: Int, enemyName: String, isBoss: Boolean) {
        _uiState.update { st ->
            val gainShards = (shards * cachedShardMult).roundToInt()
            var newXp = st.xp + xp
            var newLevel = st.level
            var newStatPoints = st.statPoints
            var newSkillPoints = st.skillPoints
            var threshold = xpThresholdForLevel(newLevel)
            var leveledUp = false
            while (newXp >= threshold) {
                newXp -= threshold
                newLevel++
                newStatPoints += 2
                newSkillPoints += 1
                threshold = xpThresholdForLevel(newLevel)
                leveledUp = true
            }
            val banner = when {
                isBoss && leveledUp -> "$enemyName Vanquished — Level $newLevel!"
                isBoss -> "$enemyName Vanquished — Stairs Unsealed!"
                leveledUp -> "Level $newLevel! New Skill & Stat Points Ready"
                else -> st.world?.lastBannerText
            }
            val bannerTimer = if (isBoss || leveledUp) 3.8f else (st.world?.lastBannerTimer ?: 0f)
            val surgedPlayer = st.world?.player?.let { p ->
                if (leveledUp) {
                    p.copy(
                        hp = (p.hp + p.maxHp * 0.25f).coerceAtMost(p.maxHp),
                        stamina = p.maxStamina
                    )
                } else p
            }
            st.copy(
                xp = newXp,
                xpToNext = threshold,
                level = newLevel,
                statPoints = newStatPoints,
                skillPoints = newSkillPoints,
                shardsEarned = st.shardsEarned + gainShards,
                enemiesSlain = st.enemiesSlain + 1,
                score = st.score + score,
                world = st.world?.copy(
                    player = surgedPlayer ?: st.world.player,
                    lastBannerText = banner,
                    lastBannerTimer = bannerTimer,
                    floatingNumbers = st.world.floatingNumbers + FloatingNumber(
                        st.world.player.x,
                        st.world.player.y - 38f,
                        -30f,
                        when {
                            leveledUp -> "LEVEL $newLevel! +1 SKILL"
                            isBoss -> "BOSS SLAIN! +$xp XP"
                            else -> "+$xp XP"
                        },
                        if (leveledUp || isBoss) 0xFFF2B665 else 0xFFC9A44C,
                        if (leveledUp || isBoss) 1.5f else 0.9f,
                        if (leveledUp || isBoss) 1.5f else 0.9f,
                        leveledUp || isBoss
                    )
                )
            )
        }
    }

    private fun wearItem(itemId: String, amount: Float) {
        _uiState.update { st ->
            val newItems = st.items.map {
                if (it.id == itemId && it.slot != ItemSlot.CONSUMABLE) {
                    it.copy(durability = (it.durability - amount).coerceAtLeast(0f))
                } else it
            }
            val updatedPlayer = st.world?.player?.let { syncActorGear(it, newItems) }
            st.copy(
                items = newItems,
                world = if (updatedPlayer != null) st.world.copy(player = updatedPlayer) else st.world
            )
        }
    }

    private fun healPlayerInternal(amount: Float) {
        _uiState.update { st ->
            val w = st.world ?: return@update st
            st.copy(world = w.copy(player = w.player.copy(hp = (w.player.hp + amount).coerceAtMost(w.player.maxHp))))
        }
    }

    private fun syncEquippedToWorld(newItems: List<GearItem>) {
        _uiState.update { st ->
            val w = st.world ?: return@update st.copy(items = newItems)
            st.copy(items = newItems, world = w.copy(player = syncActorGear(w.player, newItems)))
        }
        saveCurrentRun()
    }

    private fun syncActorGear(actor: Actor, items: List<GearItem>): Actor = actor.copy(
        weapon = items.firstOrNull { it.isEquipped && it.slot == ItemSlot.WEAPON },
        shield = items.firstOrNull { it.isEquipped && it.slot == ItemSlot.SHIELD },
        helm = items.firstOrNull { it.isEquipped && it.slot == ItemSlot.HELM },
        chest = items.firstOrNull { it.isEquipped && it.slot == ItemSlot.CHEST },
        greaves = items.firstOrNull { it.isEquipped && it.slot == ItemSlot.GREAVES }
    )

    private fun buildPlayerActor(
        name: String,
        x: Float,
        y: Float,
        hp: Float,
        maxHp: Float,
        stamina: Float,
        maxStamina: Float,
        str: Int,
        agi: Int,
        end: Int,
        items: List<GearItem>,
        unlockedSkills: Set<SkillNode> = emptySet()
    ): Actor = syncActorGear(
        Actor(
            id = "player",
            isPlayer = true,
            name = name,
            x = x,
            y = y,
            radius = 18f,
            bodyMass = 1.25f,
            hp = hp,
            maxHp = maxHp,
            stamina = stamina,
            maxStamina = maxStamina,
            balance = 100f + end * 10f + if (SkillNode.STALWART_FRAME in unlockedSkills) 25f else 0f,
            maxBalance = 100f + end * 10f + if (SkillNode.STALWART_FRAME in unlockedSkills) 25f else 0f,
            strength = str,
            agility = agi,
            endurance = end,
            unlockedSkills = unlockedSkills
        ),
        items
    )

    private fun snapshotFromState(st: IronboundUiState): RunSnapshot {
        val p = st.world?.player
        return RunSnapshot(
            mode = st.selectedMode,
            heroName = st.heroName,
            floorSeed = st.floorSeed,
            depth = st.depth,
            hp = p?.hp ?: 0f,
            maxHp = p?.maxHp ?: 100f,
            stamina = p?.stamina ?: 0f,
            maxStamina = p?.maxStamina ?: 100f,
            xp = st.xp,
            level = st.level,
            statPoints = st.statPoints,
            skillPoints = st.skillPoints,
            unlockedSkills = st.unlockedSkills,
            strength = p?.strength ?: 2,
            agility = p?.agility ?: 2,
            endurance = p?.endurance ?: 2,
            shardsEarned = st.shardsEarned,
            enemiesSlain = st.enemiesSlain,
            score = st.score,
            items = st.items
        )
    }

    private fun saveCurrentRun() {
        val st = _uiState.value
        if (st.world == null || deathHandled) return
        val snap = snapshotFromState(st)
        viewModelScope.launch(Dispatchers.IO) {
            repo.saveRun(snap)
        }
    }

    private fun xpThresholdForLevel(lvl: Int): Int = 55 + (lvl - 1) * 45

    private fun romanNumeral(n: Int): String = when (n) {
        1 -> "I"; 2 -> "II"; 3 -> "III"; 4 -> "IV"; 5 -> "V"
        6 -> "VI"; 7 -> "VII"; 8 -> "VIII"; 9 -> "IX"; 10 -> "X"
        else -> n.toString()
    }
}
