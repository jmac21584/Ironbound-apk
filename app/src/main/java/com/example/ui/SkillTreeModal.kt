package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Cyclone
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.SkillBranch
import com.example.data.SkillNode
import com.example.ui.theme.CryptVoid
import com.example.ui.theme.IronBorder
import com.example.ui.theme.IronElevated
import com.example.ui.theme.IronSurface
import com.example.ui.theme.MutedAsh
import com.example.ui.theme.ParchmentBone
import com.example.ui.theme.ScrimDark
import com.example.ui.theme.TorchAmber

@Composable
fun WarriorProgressionModal(
    state: IronboundUiState,
    onUnlockSkill: (SkillNode) -> Unit,
    onSpendStat: (String) -> Unit,
    onClose: () -> Unit
) {
    val p = state.world?.player ?: return
    var selectedTab by remember { mutableIntStateOf(if (state.skillPoints > 0 || state.statPoints == 0) 0 else 1) }
    val xpRatio = if (state.xpToNext > 0) (state.xp.toFloat() / state.xpToNext.toFloat()).coerceIn(0f, 1f) else 0f

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ScrimDark)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .clickable(onClick = onClose)
            .padding(14.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = CryptVoid.copy(alpha = 0.97f),
            border = BorderStroke(1.2.dp, IronBorder),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .clickable(enabled = false) {}
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Header with Level + XP meter
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Level ${state.level} Warrior",
                            style = MaterialTheme.typography.headlineMedium,
                            color = ParchmentBone
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(top = 4.dp)
                        ) {
                            LinearProgressIndicator(
                                progress = { xpRatio },
                                color = TorchAmber,
                                trackColor = IronElevated,
                                modifier = Modifier
                                    .width(120.dp)
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(3.dp))
                            )
                            Text(
                                text = "${state.xp} / ${state.xpToNext} XP",
                                style = MaterialTheme.typography.labelSmall,
                                color = TorchAmber
                            )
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

                // Tabs: Skill Tree vs Attributes
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ProgressionTabButton(
                        label = "Skill Tree (${state.skillPoints})",
                        selected = selectedTab == 0,
                        highlight = state.skillPoints > 0,
                        onClick = { selectedTab = 0 },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("tab_skill_tree")
                    )
                    ProgressionTabButton(
                        label = "Attributes (${state.statPoints})",
                        selected = selectedTab == 1,
                        highlight = state.statPoints > 0,
                        onClick = { selectedTab = 1 },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("tab_attributes")
                    )
                }

                HorizontalDivider(color = IronBorder)

                Box(modifier = Modifier.weight(1f, fill = false)) {
                    if (selectedTab == 0) {
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SkillBranch.entries.forEach { branch ->
                                item(key = branch.name) {
                                    SkillBranchSection(
                                        branch = branch,
                                        unlocked = state.unlockedSkills,
                                        skillPoints = state.skillPoints,
                                        onUnlock = onUnlockSkill
                                    )
                                }
                            }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "Unspent Attribute Points: ${state.statPoints}",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (state.statPoints > 0) TorchAmber else MutedAsh
                            )
                            AttributeRow(
                                label = "Strength (STR ${p.strength})",
                                desc = "Raises melee strike force, heavy weapon requirements, and +6 Max HP.",
                                enabled = state.statPoints > 0,
                                onClick = { onSpendStat("STR") }
                            )
                            AttributeRow(
                                label = "Agility (AGI ${p.agility})",
                                desc = "Boosts footwork & swing speed, dagger/spear requirements, and +6 Max Stamina.",
                                enabled = state.statPoints > 0,
                                onClick = { onSpendStat("AGI") }
                            )
                            AttributeRow(
                                label = "Endurance (END ${p.endurance})",
                                desc = "Increases carry capacity, posture balance, armor requirements, and +8 HP.",
                                enabled = state.statPoints > 0,
                                onClick = { onSpendStat("END") }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProgressionTabButton(
    label: String,
    selected: Boolean,
    highlight: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (selected) IronElevated else IronSurface,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = when {
                selected -> TorchAmber
                highlight -> TorchAmber.copy(alpha = 0.65f)
                else -> IronBorder
            }
        ),
        modifier = modifier
            .height(48.dp)
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = when {
                    selected -> ParchmentBone
                    highlight -> TorchAmber
                    else -> MutedAsh
                }
            )
        }
    }
}

@Composable
private fun SkillBranchSection(
    branch: SkillBranch,
    unlocked: Set<SkillNode>,
    skillPoints: Int,
    onUnlock: (SkillNode) -> Unit
) {
    val nodes = SkillNode.byBranch(branch)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(IronSurface.copy(alpha = 0.5f))
            .padding(10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(bottom = 8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(branch.accentColor)
            )
            Text(
                text = branch.label.uppercase(),
                style = MaterialTheme.typography.labelMedium,
                color = branch.accentColor
            )
        }

        nodes.forEachIndexed { idx, node ->
            val isUnlocked = node in unlocked
            val prereqMet = node.prerequisite == null || node.prerequisite in unlocked
            val canUnlock = !isUnlocked && prereqMet && skillPoints > 0

            SkillNodeRow(
                node = node,
                accentColor = branch.accentColor,
                isUnlocked = isUnlocked,
                prereqMet = prereqMet,
                canUnlock = canUnlock,
                onUnlock = { onUnlock(node) }
            )

            if (idx < nodes.lastIndex) {
                Box(
                    modifier = Modifier
                        .padding(start = 21.dp)
                        .width(2.5.dp)
                        .height(10.dp)
                        .background(
                            if (isUnlocked) branch.accentColor else IronBorder
                        )
                )
            }
        }
    }
}

@Composable
private fun SkillNodeRow(
    node: SkillNode,
    accentColor: Color,
    isUnlocked: Boolean,
    prereqMet: Boolean,
    canUnlock: Boolean,
    onUnlock: () -> Unit
) {
    val icon = skillIconFor(node)
    Surface(
        shape = RoundedCornerShape(9.dp),
        color = if (isUnlocked) accentColor.copy(alpha = 0.14f) else IronSurface,
        border = BorderStroke(
            width = if (isUnlocked || canUnlock) 1.4.dp else 1.dp,
            color = when {
                isUnlocked -> accentColor.copy(alpha = 0.85f)
                canUnlock -> TorchAmber.copy(alpha = 0.8f)
                else -> IronBorder.copy(alpha = 0.7f)
            }
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(if (isUnlocked) accentColor.copy(alpha = 0.25f) else IronElevated),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (!prereqMet && !isUnlocked) Icons.Rounded.Lock else icon,
                    contentDescription = null,
                    tint = when {
                        isUnlocked -> accentColor
                        canUnlock -> TorchAmber
                        else -> MutedAsh.copy(alpha = 0.5f)
                    },
                    modifier = Modifier.size(19.dp)
                )
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = node.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = if (isUnlocked || prereqMet) ParchmentBone else MutedAsh
                    )
                    if (node.isActiveSkill) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = accentColor.copy(alpha = 0.25f),
                            border = BorderStroke(1.dp, accentColor.copy(alpha = 0.7f))
                        ) {
                            Text(
                                text = "ACTIVE",
                                style = MaterialTheme.typography.labelSmall,
                                color = accentColor,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
                Text(
                    text = node.desc,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isUnlocked || prereqMet) MutedAsh else MutedAsh.copy(alpha = 0.55f)
                )
                if (node.isActiveSkill) {
                    Text(
                        text = "CD ${node.cooldownSec}s  •  ${node.staminaCost.toInt()} Stamina",
                        style = MaterialTheme.typography.labelSmall,
                        color = accentColor.copy(alpha = 0.9f)
                    )
                }
            }

            when {
                isUnlocked -> {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "Unlocked",
                        tint = accentColor,
                        modifier = Modifier.padding(horizontal = 6.dp).size(22.dp)
                    )
                }
                canUnlock -> {
                    Button(
                        onClick = onUnlock,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TorchAmber,
                            contentColor = CryptVoid
                        ),
                        shape = RoundedCornerShape(7.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("unlock_skill_${node.name.lowercase()}")
                    ) {
                        Text("Learn", style = MaterialTheme.typography.labelMedium)
                    }
                }
                else -> {
                    Spacer(modifier = Modifier.width(8.dp))
                }
            }
        }
    }
}

@Composable
private fun AttributeRow(
    label: String,
    desc: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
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
                enabled = enabled,
                colors = ButtonDefaults.buttonColors(containerColor = TorchAmber, contentColor = CryptVoid),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.height(48.dp)
            ) {
                Text("+1", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

fun skillIconFor(node: SkillNode): ImageVector = when (node) {
    SkillNode.IRON_EDGE -> Icons.Rounded.LocalFireDepartment
    SkillNode.WHIRLWIND_CLEAVE -> Icons.Rounded.Cyclone
    SkillNode.BLOOD_FRENZY -> Icons.Rounded.Favorite
    SkillNode.FLEET_FOOT -> Icons.Rounded.Speed
    SkillNode.VAULTING_LUNGE -> Icons.Rounded.Bolt
    SkillNode.KEEN_TIMING -> Icons.Rounded.AutoAwesome
    SkillNode.STALWART_FRAME -> Icons.Rounded.Shield
    SkillNode.EARTH_SHATTER -> Icons.Rounded.Security
    SkillNode.UNBREAKABLE_OATH -> Icons.Rounded.AutoAwesome
}
