package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Backpack
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.Whatshot
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.EnchantmentType
import com.example.data.GameMode
import com.example.data.GearItem
import com.example.data.ItemSlot
import com.example.game.Actor
import com.example.game.InteractPrompt
import com.example.ui.theme.BalanceGold
import com.example.ui.theme.CryptVoid
import com.example.ui.theme.DriedBloodBright
import com.example.ui.theme.DriedBloodDark
import com.example.ui.theme.IronBorder
import com.example.ui.theme.IronElevated
import com.example.ui.theme.IronSurface
import com.example.ui.theme.MutedAsh
import com.example.ui.theme.ParchmentBone
import com.example.ui.theme.ScrimDark
import com.example.ui.theme.StaminaMoss
import com.example.ui.theme.StaminaMossBright
import com.example.ui.theme.TorchAmber
import kotlin.math.roundToInt

@Composable
fun DungeonHudOverlay(
    state: IronboundUiState,
    onOpenPack: () -> Unit,
    onOpenPause: () -> Unit,
    onOpenLevelUp: () -> Unit,
    onInteract: () -> Unit,
    modifier: Modifier = Modifier
) {
    val world = state.world ?: return
    val p = world.player

    Box(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        // Top HUD Strip: Vitals & Utility Buttons
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            // Left: Vitality, Stamina, Balance bars + Mode/Depth pill
            Column(
                modifier = Modifier.widthIn(max = 215.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = CryptVoid.copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, IronBorder.copy(alpha = 0.8f))
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        HudMeterBar(
                            ratio = (p.hp / p.maxHp).coerceIn(0f, 1f),
                            color = DriedBloodBright,
                            bgColor = DriedBloodDark.copy(alpha = 0.7f),
                            label = "${p.hp.roundToInt()}/${p.maxHp.roundToInt()}",
                            heightDp = 9
                        )
                        HudMeterBar(
                            ratio = (p.stamina / p.maxStamina).coerceIn(0f, 1f),
                            color = StaminaMossBright,
                            bgColor = StaminaMoss.copy(alpha = 0.35f),
                            label = null,
                            heightDp = 6
                        )
                        HudMeterBar(
                            ratio = (p.balance / p.maxBalance).coerceIn(0f, 1f),
                            color = BalanceGold,
                            bgColor = IronElevated,
                            label = null,
                            heightDp = 4
                        )
                        HudMeterBar(
                            ratio = if (state.xpToNext > 0) (state.xp.toFloat() / state.xpToNext.toFloat()).coerceIn(0f, 1f) else 0f,
                            color = Color(0xFFB388FF),
                            bgColor = IronElevated.copy(alpha = 0.7f),
                            label = null,
                            heightDp = 3
                        )
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = CryptVoid.copy(alpha = 0.75f),
                        border = BorderStroke(
                            1.dp,
                            if (state.selectedMode == GameMode.IRONCLAD) DriedBloodBright.copy(alpha = 0.7f)
                            else TorchAmber.copy(alpha = 0.6f)
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = if (state.selectedMode == GameMode.IRONCLAD)
                                    Icons.Rounded.LocalFireDepartment else Icons.Rounded.Shield,
                                contentDescription = null,
                                tint = if (state.selectedMode == GameMode.IRONCLAD) DriedBloodBright else TorchAmber,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = "D${state.depth}  •  ${state.shardsEarned}◈",
                                style = MaterialTheme.typography.labelSmall,
                                color = ParchmentBone
                            )
                        }
                    }

                    // Always-tappable Level / Skill Tree badge! Lights up amber when points are ready
                    val totalPts = state.statPoints + state.skillPoints
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (totalPts > 0) TorchAmber else CryptVoid.copy(alpha = 0.75f),
                        border = if (totalPts == 0) BorderStroke(1.dp, IronBorder) else null,
                        modifier = Modifier
                            .clickable(onClick = onOpenLevelUp)
                            .testTag("level_up_badge")
                    ) {
                        Text(
                            text = if (totalPts > 0) "Lv ${state.level} (+$totalPts)" else "Lv ${state.level} Skills",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (totalPts > 0) CryptVoid else ParchmentBone,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            // Right: Pack & Pause icon buttons (min 48.dp touch target!)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = CryptVoid.copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, IronBorder)
                ) {
                    IconButton(
                        onClick = onOpenPack,
                        modifier = Modifier.testTag("pack_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Backpack,
                            contentDescription = stringResource(R.string.cd_pack_button),
                            tint = ParchmentBone,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = CryptVoid.copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, IronBorder)
                ) {
                    IconButton(
                        onClick = onOpenPause,
                        modifier = Modifier.testTag("pause_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Pause,
                            contentDescription = stringResource(R.string.cd_pause_button),
                            tint = ParchmentBone,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }

        // Transient floor / loot banner
        AnimatedVisibility(
            visible = world.lastBannerText != null && world.lastBannerTimer > 0f,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 84.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = CryptVoid.copy(alpha = 0.88f),
                border = BorderStroke(1.dp, TorchAmber.copy(alpha = 0.65f))
            ) {
                Text(
                    text = world.lastBannerText.orEmpty(),
                    style = MaterialTheme.typography.titleMedium,
                    color = ParchmentBone,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp)
                )
            }
        }

        // Dramatic Floor Boss Health & Posture Bar (visible when boss is awake!)
        val activeBoss = world.activeBoss
        AnimatedVisibility(
            visible = activeBoss != null && activeBoss.bossAggroed && state.modal == PlayModal.NONE,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 204.dp, start = 20.dp, end = 20.dp)
        ) {
            activeBoss?.let { boss ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = CryptVoid.copy(alpha = 0.88f),
                    border = BorderStroke(
                        1.4.dp,
                        if (boss.bossPhase == 2) DriedBloodBright else TorchAmber.copy(alpha = 0.78f)
                    ),
                    modifier = Modifier.fillMaxWidth().widthIn(max = 420.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = boss.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (boss.bossPhase == 2) DriedBloodBright else ParchmentBone,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = boss.bossTitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MutedAsh,
                                    maxLines = 1
                                )
                            }
                            if (boss.bossPhase == 2) {
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = DriedBloodDark,
                                    border = BorderStroke(1.dp, DriedBloodBright)
                                ) {
                                    Text(
                                        text = "PHASE II",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ParchmentBone,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        HudMeterBar(
                            ratio = (boss.hp / boss.maxHp).coerceIn(0f, 1f),
                            color = if (boss.bossPhase == 2) DriedBloodBright else Color(0xFFC94446),
                            bgColor = DriedBloodDark.copy(alpha = 0.7f),
                            label = "${boss.hp.roundToInt()}/${boss.maxHp.roundToInt()}",
                            heightDp = 11
                        )
                        HudMeterBar(
                            ratio = (boss.balance / boss.maxBalance).coerceIn(0f, 1f),
                            color = BalanceGold,
                            bgColor = IronElevated,
                            label = null,
                            heightDp = 4
                        )
                    }
                }
            }
        }

        // Contextual Interact Floating Pill (Loot / Chest / Anvil / Stairs)
        val prompt: InteractPrompt? = world.interactPrompt
        AnimatedVisibility(
            visible = prompt != null && state.modal == PlayModal.NONE,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 148.dp)
        ) {
            prompt?.let { pr ->
                val isLocked = pr.kind == com.example.game.InteractKind.STAIRS_LOCKED ||
                    pr.kind == com.example.game.InteractKind.CHEST_LOCKED
                val bg = when {
                    isLocked -> DriedBloodDark
                    pr.kind == com.example.game.InteractKind.PUZZLE_RUNE -> Color(0xFF4CA8CC)
                    pr.kind == com.example.game.InteractKind.NPC -> {
                        val npc = world.floor.npcs.firstOrNull { it.id == pr.targetId }
                        if (npc != null) Color(npc.kind.accentArgb) else TorchAmber
                    }
                    else -> TorchAmber
                }
                Button(
                    onClick = onInteract,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = bg,
                        contentColor = if (isLocked) ParchmentBone else CryptVoid
                    ),
                    border = if (isLocked) BorderStroke(1.dp, DriedBloodBright) else null,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("interact_button")
                ) {
                    Text(
                        text = pr.label,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Toast pill
        AnimatedVisibility(
            visible = state.toastMessage != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 128.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = IronElevated,
                border = BorderStroke(1.dp, TorchAmber)
            ) {
                Text(
                    text = state.toastMessage.orEmpty(),
                    style = MaterialTheme.typography.labelMedium,
                    color = ParchmentBone,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }
        }
    }
}

@Composable
private fun HudMeterBar(
    ratio: Float,
    color: Color,
    bgColor: Color,
    label: String?,
    heightDp: Int
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(heightDp.dp.coerceAtLeast(if (label != null) 12.dp else heightDp.dp))
            .clip(RoundedCornerShape(3.dp))
            .background(bgColor),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(ratio)
                .fillMaxHeight()
                .background(color)
        )
        if (label != null) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = ParchmentBone,
                modifier = Modifier.padding(horizontal = 5.dp)
            )
        }
    }
}

@Composable
fun PackAndEquipmentModal(
    state: IronboundUiState,
    onEquip: (String) -> Unit,
    onUnequip: (String) -> Unit,
    onSalvage: (String) -> Unit,
    onDrop: (String) -> Unit,
    onClose: () -> Unit
) {
    val player = state.world?.player
    val equipped = state.items.filter { it.isEquipped }
    val backpack = state.items.filter { !it.isEquipped }

    ModalShell(
        title = "Pack & Harness",
        subtitle = if (player != null) {
            "STR ${player.strength}  •  AGI ${player.agility}  •  END ${player.endurance}  •  Burden ${(player.totalWeight).roundToInt()}/${player.carryCapacity.roundToInt()}"
        } else null,
        onClose = onClose
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                Text(
                    text = "EQUIPPED",
                    style = MaterialTheme.typography.labelSmall,
                    color = TorchAmber,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            if (equipped.isEmpty()) {
                item {
                    Text(
                        text = "No gear equipped.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MutedAsh
                    )
                }
            } else {
                items(equipped, key = { it.id }) { item ->
                    GearItemCard(
                        item = item,
                        player = player,
                        primaryLabel = stringResource(R.string.action_unequip),
                        onPrimary = { onUnequip(item.id) },
                        onSalvage = null,
                        onDrop = { onDrop(item.id) }
                    )
                }
            }

            item {
                HorizontalDivider(color = IronBorder, modifier = Modifier.padding(vertical = 4.dp))
                Text(
                    text = "SATCHEL (${backpack.size}/18)",
                    style = MaterialTheme.typography.labelSmall,
                    color = TorchAmber
                )
            }
            if (backpack.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.label_pack_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MutedAsh,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                }
            } else {
                items(backpack, key = { it.id }) { item ->
                    GearItemCard(
                        item = item,
                        player = player,
                        primaryLabel = if (item.slot == ItemSlot.CONSUMABLE)
                            stringResource(R.string.action_use) else stringResource(R.string.action_equip),
                        onPrimary = { onEquip(item.id) },
                        onSalvage = { onSalvage(item.id) },
                        onDrop = { onDrop(item.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun GearItemCard(
    item: GearItem,
    player: Actor?,
    primaryLabel: String,
    onPrimary: () -> Unit,
    onSalvage: (() -> Unit)?,
    onDrop: () -> Unit
) {
    val meetsReq = player == null || item.slot == ItemSlot.CONSUMABLE ||
        item.meetsRequirements(player.strength, player.agility, player.endurance)

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = IronSurface,
        border = BorderStroke(
            width = if (item.isEquipped) 1.5.dp else 1.dp,
            color = if (item.enchantment != EnchantmentType.NONE) item.enchantment.color.copy(alpha = 0.72f)
            else if (item.isEquipped) TorchAmber.copy(alpha = 0.65f) else IronBorder
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(11.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                GearItemThumbnail(item = item, size = 46.dp)
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = item.name,
                            style = MaterialTheme.typography.titleSmall,
                            color = item.rarity.color,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (item.enchantment != EnchantmentType.NONE) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = item.enchantment.label,
                                tint = item.enchantment.color,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                    Text(
                        text = "${item.rarity.label.uppercase()} • ${item.slot.label} • ${item.weight.roundToInt()}w",
                        style = MaterialTheme.typography.labelSmall,
                        color = item.rarity.color
                    )
                }
            }

            if (item.slot == ItemSlot.CONSUMABLE && item.consumableKind != null) {
                Text(
                    text = item.consumableKind.desc,
                    style = MaterialTheme.typography.bodyMedium,
                    color = ParchmentBone.copy(alpha = 0.85f)
                )
            } else {
                // Realistic Slash / Pierce / Crush profile
                val statText = if (item.slot == ItemSlot.WEAPON) {
                    "Slash ${item.slashStat.roundToInt()}  •  Pierce ${item.pierceStat.roundToInt()}  •  Crush ${item.crushStat.roundToInt()}  •  Imp ${"%.1f".format(item.impact)}"
                } else {
                    "Def S ${(item.slashStat * 100).roundToInt()}%  •  P ${(item.pierceStat * 100).roundToInt()}%  •  C ${(item.crushStat * 100).roundToInt()}%" +
                        if (item.slot == ItemSlot.SHIELD) "  •  Arc ${item.blockArcDeg.roundToInt()}°" else ""
                }
                Text(
                    text = statText,
                    style = MaterialTheme.typography.labelSmall,
                    color = ParchmentBone.copy(alpha = 0.88f)
                )

                // Durability meter
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LinearProgressIndicator(
                        progress = { item.durabilityRatio },
                        color = when {
                            item.durabilityRatio < 0.25f -> DriedBloodBright
                            item.durabilityRatio < 0.55f -> BalanceGold
                            else -> StaminaMossBright
                        },
                        trackColor = IronElevated,
                        modifier = Modifier
                            .weight(1f)
                            .height(5.dp)
                            .clip(RoundedCornerShape(3.dp))
                    )
                    Text(
                        text = "${(item.durabilityRatio * 100).roundToInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (item.durabilityRatio < 0.25f) DriedBloodBright else MutedAsh
                    )
                }

                // Skill Requirements
                Text(
                    text = "Req: STR ${item.reqStr}  AGI ${item.reqAgi}  END ${item.reqEnd}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (meetsReq) MutedAsh else DriedBloodBright
                )
                if (!meetsReq) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Rounded.Warning, contentDescription = null, tint = DriedBloodBright, modifier = Modifier.size(13.dp))
                        Text(
                            text = stringResource(R.string.label_req_unmet),
                            style = MaterialTheme.typography.labelSmall,
                            color = DriedBloodBright
                        )
                    }
                }
                if (item.enchantment != EnchantmentType.NONE) {
                    Text(
                        text = "${item.enchantment.label}: ${item.enchantment.shortDesc}",
                        style = MaterialTheme.typography.labelSmall,
                        color = item.enchantment.color
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onPrimary,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (item.isEquipped) IronElevated else TorchAmber,
                        contentColor = if (item.isEquipped) ParchmentBone else CryptVoid
                    ),
                    shape = RoundedCornerShape(7.dp),
                    modifier = Modifier.height(48.dp)
                ) {
                    Text(primaryLabel, style = MaterialTheme.typography.labelMedium)
                }
                if (onSalvage != null) {
                    OutlinedButton(
                        onClick = onSalvage,
                        border = BorderStroke(1.dp, IronBorder),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = TorchAmber),
                        shape = RoundedCornerShape(7.dp),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("+${(item.valueShards * 0.65f).roundToInt().coerceAtLeast(2)}◈", style = MaterialTheme.typography.labelMedium)
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                IconButton(onClick = onDrop) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = stringResource(R.string.action_drop),
                        tint = MutedAsh,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun AnvilRepairModal(
    state: IronboundUiState,
    onRepair: (String) -> Unit,
    onClose: () -> Unit
) {
    val repairables = state.items.filter { it.slot != ItemSlot.CONSUMABLE }
    ModalShell(
        title = stringResource(R.string.label_anvil_title),
        subtitle = "Available Shards: ${state.shardsEarned}◈",
        onClose = onClose
    ) {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(repairables, key = { it.id }) { item ->
                val needsRepair = item.durability < item.maxDurability - 0.5f
                val estCost = ((1f - item.durabilityRatio) * (10 + item.rarity.ordinal * 6)).roundToInt().coerceAtLeast(3)
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = IronSurface,
                    border = BorderStroke(1.dp, IronBorder)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        GearItemThumbnail(item = item, size = 44.dp)
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(item.name, style = MaterialTheme.typography.titleSmall, color = item.rarity.color)
                            Text(
                                text = "${(item.durabilityRatio * 100).roundToInt()}% Durability • ${if (item.isEquipped) "Equipped" else "In Pack"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MutedAsh
                            )
                        }
                        Button(
                            onClick = { onRepair(item.id) },
                            enabled = needsRepair && state.shardsEarned >= estCost,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = TorchAmber,
                                contentColor = CryptVoid
                            ),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(Icons.Rounded.Build, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (needsRepair) "Repair $estCost◈" else "Intact",
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun LevelUpModal(
    state: IronboundUiState,
    onSpend: (String) -> Unit,
    onClose: () -> Unit
) {
    val p = state.world?.player ?: return
    ModalShell(
        title = stringResource(R.string.label_level_up),
        subtitle = "Points remaining: ${state.statPoints}",
        onClose = onClose
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            StatUpgradeRow(
                label = "Strength (STR ${p.strength})",
                desc = "Raises melee strike force, heavy weapon requirements, and +6 Max HP.",
                onClick = { onSpend("STR") }
            )
            StatUpgradeRow(
                label = "Agility (AGI ${p.agility})",
                desc = "Boosts footwork speed, dagger/spear requirements, and +6 Max Stamina.",
                onClick = { onSpend("AGI") }
            )
            StatUpgradeRow(
                label = "Endurance (END ${p.endurance})",
                desc = "Increases carry capacity, posture balance, armor requirements, and +8 HP.",
                onClick = { onSpend("END") }
            )
        }
    }
}

@Composable
private fun StatUpgradeRow(label: String, desc: String, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = IronSurface,
        border = BorderStroke(1.dp, IronBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                Text(label, style = MaterialTheme.typography.titleSmall, color = ParchmentBone)
                Text(desc, style = MaterialTheme.typography.labelSmall, color = MutedAsh)
            }
            Button(
                onClick = onClick,
                colors = ButtonDefaults.buttonColors(containerColor = TorchAmber, contentColor = CryptVoid),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.height(48.dp)
            ) {
                Text("+1", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
fun PauseModal(
    mode: GameMode,
    onResume: () -> Unit,
    onSaveAndTitle: () -> Unit,
    onAbandon: () -> Unit
) {
    ModalShell(
        title = "Paused",
        subtitle = if (mode.isPermadeath) "Ironclad Oath Active" else "Pilgrim Descent Saved",
        onClose = onResume
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = onResume,
                colors = ButtonDefaults.buttonColors(containerColor = TorchAmber, contentColor = CryptVoid),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("resume_pause_button")
            ) {
                Text(stringResource(R.string.action_resume), style = MaterialTheme.typography.labelLarge)
            }
            OutlinedButton(
                onClick = onSaveAndTitle,
                border = BorderStroke(1.dp, IronBorder),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = ParchmentBone),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("save_title_button")
            ) {
                Text(stringResource(R.string.action_abandon_run), style = MaterialTheme.typography.labelLarge)
            }
            OutlinedButton(
                onClick = onAbandon,
                border = BorderStroke(1.dp, DriedBloodBright.copy(alpha = 0.65f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = DriedBloodBright),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("abandon_run_button")
            ) {
                Text(stringResource(R.string.action_end_run), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
fun GameOverScreen(
    state: IronboundUiState,
    onRetry: () -> Unit,
    onReturnTitle: () -> Unit
) {
    val isPermadeath = state.selectedMode.isPermadeath
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ScrimDark)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = IronSurface,
            border = BorderStroke(1.5.dp, if (isPermadeath) DriedBloodBright else TorchAmber),
            modifier = Modifier.fillMaxWidth().widthIn(max = 460.dp)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = if (isPermadeath) Icons.Rounded.LocalFireDepartment else Icons.Rounded.Whatshot,
                    contentDescription = null,
                    tint = if (isPermadeath) DriedBloodBright else TorchAmber,
                    modifier = Modifier.size(40.dp)
                )
                Text(
                    text = stringResource(R.string.label_you_fell),
                    style = MaterialTheme.typography.displaySmall,
                    color = ParchmentBone,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "${state.heroName} — Slain by ${state.causeOfDeath ?: "The Dark"}",
                    style = MaterialTheme.typography.bodyLarge,
                    color = DriedBloodBright,
                    textAlign = TextAlign.Center
                )
                HorizontalDivider(color = IronBorder)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    SummaryStat("Depth", "${state.depth}")
                    SummaryStat("Slain", "${state.enemiesSlain}")
                    SummaryStat("Score", "${state.score}")
                    if (!isPermadeath) SummaryStat("Shards", "+${state.shardsEarned}")
                }
                Text(
                    text = if (isPermadeath) stringResource(R.string.label_permadeath_wiped)
                    else stringResource(R.string.label_pilgrim_banked),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isPermadeath) DriedBloodBright else TorchAmber,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                Button(
                    onClick = onRetry,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isPermadeath) DriedBloodBright else TorchAmber,
                        contentColor = if (isPermadeath) ParchmentBone else CryptVoid
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().height(52.dp).testTag("retry_run_button")
                ) {
                    Text(stringResource(R.string.action_try_again), style = MaterialTheme.typography.labelLarge)
                }
                OutlinedButton(
                    onClick = onReturnTitle,
                    border = BorderStroke(1.dp, IronBorder),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = ParchmentBone),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("return_title_button")
                ) {
                    Text(stringResource(R.string.action_return_title), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun SummaryStat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.headlineMedium, color = ParchmentBone)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MutedAsh)
    }
}

@Composable
private fun ModalShell(
    title: String,
    subtitle: String? = null,
    onClose: () -> Unit,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ScrimDark)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .clickable(onClick = onClose)
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = CryptVoid.copy(alpha = 0.96f),
            border = BorderStroke(1.2.dp, IronBorder),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .clickable(enabled = false) {}
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(title, style = MaterialTheme.typography.headlineMedium, color = ParchmentBone)
                        if (subtitle != null) {
                            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MutedAsh)
                        }
                    }
                    IconButton(onClick = onClose) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.cd_close_dialog),
                            tint = ParchmentBone
                        )
                    }
                }
                HorizontalDivider(color = IronBorder)
                Box(modifier = Modifier.weight(1f, fill = false)) {
                    content()
                }
            }
        }
    }
}
