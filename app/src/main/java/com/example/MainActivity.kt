package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.SkillNode
import com.example.game.CombatHaptic
import com.example.ui.AnvilRepairModal
import com.example.ui.AppScreen
import com.example.ui.DungeonCanvas
import com.example.ui.DungeonHudOverlay
import com.example.ui.FallenHallScreen
import com.example.ui.GameOverScreen
import com.example.ui.GameViewModel
import com.example.ui.MerchantModal
import com.example.ui.WarriorProgressionModal
import com.example.ui.PackAndEquipmentModal
import com.example.ui.PauseModal
import com.example.ui.PlayModal
import com.example.ui.SanctumForgeScreen
import com.example.ui.TitleScreen
import com.example.ui.TwinStickControls
import com.example.ui.theme.IronboundTheme
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            IronboundTheme {
                val vm: GameViewModel = viewModel()
                val uiState by vm.uiState.collectAsStateWithLifecycle()
                val activeSaves by vm.activeSaves.collectAsStateWithLifecycle()
                val meta by vm.playerMeta.collectAsStateWithLifecycle()
                val upgrades by vm.metaUpgrades.collectAsStateWithLifecycle()
                val fallen by vm.fallenHeroes.collectAsStateWithLifecycle()
                val haptics = LocalHapticFeedback.current

                // Fixed-timestep simulation driver synchronized to display refresh
                LaunchedEffect(uiState.screen, uiState.modal) {
                    if (uiState.screen != AppScreen.PLAYING || uiState.modal != PlayModal.NONE) {
                        return@LaunchedEffect
                    }
                    var lastNanos = 0L
                    while (true) {
                        withFrameNanos { now ->
                            if (lastNanos != 0L) {
                                val dt = (now - lastNanos) / 1_000_000_000f
                                vm.onGameFrame(dt)
                            }
                            lastNanos = now
                        }
                    }
                }

                // Haptic feedback on combat impacts & parries
                LaunchedEffect(Unit) {
                    vm.haptics.collect { event ->
                        when (event) {
                            CombatHaptic.PARRY, CombatHaptic.STAGGER, CombatHaptic.PLAYER_HURT, CombatHaptic.HEAVY_HIT, CombatHaptic.BOSS_ROAR, CombatHaptic.SECRET_FOUND, CombatHaptic.PUZZLE_SOLVED ->
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            CombatHaptic.LIGHT_HIT, CombatHaptic.WALL_CLANG ->
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    }
                }

                // Auto-dismiss transient toast notifications
                LaunchedEffect(uiState.toastMessage) {
                    if (uiState.toastMessage != null) {
                        delay(2200L)
                        vm.clearToast()
                    }
                }

                when (uiState.screen) {
                    AppScreen.TITLE -> {
                        TitleScreen(
                            selectedMode = uiState.selectedMode,
                            activeSaves = activeSaves,
                            meta = meta,
                            onSelectMode = vm::selectMode,
                            onResumeRun = vm::resumeRun,
                            onNewRun = vm::startNewRun,
                            onOpenSanctum = vm::openSanctum,
                            onOpenFallenHall = vm::openFallenHall
                        )
                    }

                    AppScreen.SANCTUM -> {
                        BackHandler { vm.returnToTitle() }
                        SanctumForgeScreen(
                            meta = meta,
                            upgrades = upgrades,
                            toastMessage = uiState.toastMessage,
                            onBuyUpgrade = vm::buyMetaUpgrade,
                            onBack = vm::returnToTitle
                        )
                    }

                    AppScreen.FALLEN_HALL -> {
                        BackHandler { vm.returnToTitle() }
                        FallenHallScreen(
                            records = fallen,
                            meta = meta,
                            onBack = vm::returnToTitle
                        )
                    }

                    AppScreen.GAME_OVER -> {
                        BackHandler { vm.returnToTitle() }
                        GameOverScreen(
                            state = uiState,
                            onRetry = { vm.startNewRun(uiState.selectedMode) },
                            onReturnTitle = vm::returnToTitle
                        )
                    }

                    AppScreen.PLAYING -> {
                        BackHandler {
                            if (uiState.modal != PlayModal.NONE) vm.setModal(PlayModal.NONE)
                            else vm.setModal(PlayModal.PAUSE)
                        }
                        val world = uiState.world
                        Box(modifier = Modifier.fillMaxSize()) {
                            if (world != null) {
                                DungeonCanvas(world = world)
                                DungeonHudOverlay(
                                    state = uiState,
                                    onOpenPack = { vm.setModal(PlayModal.PACK) },
                                    onOpenPause = { vm.setModal(PlayModal.PAUSE) },
                                    onOpenLevelUp = { vm.setModal(PlayModal.LEVEL_UP) },
                                    onInteract = vm::triggerInteract
                                )
                                if (uiState.modal == PlayModal.NONE) {
                                    val p = world.player
                                    val atkProg = if (p.attackDuration > 0.001f) {
                                        (p.attackTimer / p.attackDuration).coerceIn(0f, 1f)
                                    } else 0f
                                    TwinStickControls(
                                        onMoveChange = vm::updateMoveStick,
                                        onAttackTap = vm::triggerAttack,
                                        onAttackHoldChange = vm::setAttackHeld,
                                        onSkillClick = vm::triggerSkill,
                                        onGuardChange = vm::setGuardHeld,
                                        onDashClick = vm::triggerDash,
                                        equippedWeapon = p.weapon?.weaponArchetype,
                                        weaponAccent = p.weapon?.rarity?.color ?: com.example.ui.theme.TorchAmber,
                                        attackPhase = p.attackPhase,
                                        attackProgress = atkProg,
                                        comboStep = p.attackComboStep,
                                        canAttack = p.stamina >= 6f && !p.isDowned && !p.isStaggered,
                                        dashReady = p.dashCooldown <= 0f && p.stamina >= 20f,
                                        hasShield = p.shield != null,
                                        unlockedActiveSkills = SkillNode.activeSkills().filter { it in p.unlockedSkills },
                                        skillCooldowns = p.skillCooldowns,
                                        currentStamina = p.stamina,
                                        modifier = Modifier.align(androidx.compose.ui.Alignment.BottomCenter)
                                    )
                                }
                            }

                            when (uiState.modal) {
                                PlayModal.PACK -> PackAndEquipmentModal(
                                    state = uiState,
                                    onEquip = vm::equipItem,
                                    onUnequip = vm::unequipItem,
                                    onSalvage = vm::salvageItem,
                                    onDrop = vm::dropItem,
                                    onClose = { vm.setModal(PlayModal.NONE) }
                                )
                                PlayModal.ANVIL -> AnvilRepairModal(
                                    state = uiState,
                                    onRepair = vm::repairItemAtAnvil,
                                    onClose = { vm.setModal(PlayModal.NONE) }
                                )
                                PlayModal.LEVEL_UP -> WarriorProgressionModal(
                                    state = uiState,
                                    onUnlockSkill = vm::unlockSkill,
                                    onSpendStat = vm::spendStatPoint,
                                    onClose = { vm.setModal(PlayModal.NONE) }
                                )
                                PlayModal.PAUSE -> PauseModal(
                                    mode = uiState.selectedMode,
                                    onResume = { vm.setModal(PlayModal.NONE) },
                                    onSaveAndTitle = vm::returnToTitle,
                                    onAbandon = vm::abandonCurrentRun
                                )
                                PlayModal.MERCHANT -> {
                                    val npc = uiState.world?.floor?.npcs?.firstOrNull { it.id == uiState.activeNpcId }
                                    val p = uiState.world?.player
                                    if (npc != null && p != null) {
                                        MerchantModal(
                                            npc = npc,
                                            shards = uiState.shardsEarned,
                                            playerItems = uiState.items,
                                            playerStr = p.strength,
                                            playerAgi = p.agility,
                                            playerEnd = p.endurance,
                                            onBuy = vm::buyFromNpc,
                                            onSell = vm::sellToNpc,
                                            onDismiss = { vm.setModal(PlayModal.NONE) }
                                        )
                                    } else {
                                        vm.setModal(PlayModal.NONE)
                                    }
                                }
                                PlayModal.NONE -> Unit
                            }
                        }
                    }
                }
            }
        }
    }
}
