package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Whatshot
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.FallenHeroRecord
import com.example.data.GameMode
import com.example.data.MetaUpgradeType
import com.example.data.PlayerMetaEntity
import com.example.ui.theme.CryptVoid
import com.example.ui.theme.DriedBloodBright
import com.example.ui.theme.IronBorder
import com.example.ui.theme.IronElevated
import com.example.ui.theme.IronSurface
import com.example.ui.theme.MutedAsh
import com.example.ui.theme.ParchmentBone
import com.example.ui.theme.TorchAmber

@Composable
fun SanctumForgeScreen(
    meta: PlayerMetaEntity,
    upgrades: Map<MetaUpgradeType, Int>,
    toastMessage: String?,
    onBuyUpgrade: (MetaUpgradeType) -> Unit,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CryptVoid)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().widthIn(max = 560.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("sanctum_back_button")) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.action_close), tint = ParchmentBone)
            }
            Text(stringResource(R.string.action_sanctum), style = MaterialTheme.typography.headlineMedium, color = ParchmentBone)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = IronSurface,
                border = BorderStroke(1.dp, TorchAmber.copy(alpha = 0.6f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(Icons.Rounded.Whatshot, contentDescription = null, tint = TorchAmber, modifier = Modifier.size(15.dp))
                    Text("${meta.bankedShards}", style = MaterialTheme.typography.labelMedium, color = ParchmentBone)
                }
            }
        }

        Text(
            text = "Permanent upgrades for Pilgrim mode only. Ironclad stays unbuffed.",
            style = MaterialTheme.typography.bodyLarge,
            color = MutedAsh,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(vertical = 8.dp)
        )

        if (toastMessage != null) {
            Text(
                text = toastMessage,
                style = MaterialTheme.typography.labelMedium,
                color = TorchAmber,
                modifier = Modifier.padding(bottom = 8.dp)
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxWidth().widthIn(max = 560.dp).weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(MetaUpgradeType.entries) { type ->
                val rank = upgrades[type] ?: 0
                val isMax = rank >= type.maxLevel
                val cost = type.baseCost + rank * type.costStep
                val canAfford = !isMax && meta.bankedShards >= cost
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = IronSurface,
                    border = BorderStroke(1.dp, if (rank > 0) TorchAmber.copy(alpha = 0.45f) else IronBorder)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f).padding(end = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = "${type.title}  •  Rank $rank/${type.maxLevel}",
                                style = MaterialTheme.typography.titleSmall,
                                color = ParchmentBone
                            )
                            Text(
                                text = type.description,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MutedAsh
                            )
                        }
                        Button(
                            onClick = { onBuyUpgrade(type) },
                            enabled = canAfford,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = TorchAmber,
                                contentColor = CryptVoid,
                                disabledContainerColor = IronElevated,
                                disabledContentColor = MutedAsh
                            ),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text(
                                text = if (isMax) "MAX" else "$cost◈",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FallenHallScreen(
    records: List<FallenHeroRecord>,
    meta: PlayerMetaEntity,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CryptVoid)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().widthIn(max = 560.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("fallen_back_button")) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.action_close), tint = ParchmentBone)
            }
            Text(stringResource(R.string.action_fallen_hall), style = MaterialTheme.typography.headlineMedium, color = ParchmentBone)
            Spacer(modifier = Modifier.size(48.dp))
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StatBadgeCard("Pilgrim Best", "Depth ${meta.bestPilgrimDepth}", "${meta.totalPilgrimRuns} runs", TorchAmber, Modifier.weight(1f))
            StatBadgeCard("Ironclad Best", "Depth ${meta.bestIroncladDepth}", "${meta.totalIroncladRuns} oaths", DriedBloodBright, Modifier.weight(1f))
        }

        if (records.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.label_no_fallen),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MutedAsh,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().widthIn(max = 560.dp).weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(records, key = { it.id }) { rec ->
                    val isIron = rec.mode == GameMode.IRONCLAD
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = IronSurface,
                        border = BorderStroke(1.dp, if (isIron) DriedBloodBright.copy(alpha = 0.45f) else IronBorder)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(
                                        imageVector = if (isIron) Icons.Rounded.LocalFireDepartment else Icons.Rounded.Shield,
                                        contentDescription = null,
                                        tint = if (isIron) DriedBloodBright else TorchAmber,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(rec.heroName, style = MaterialTheme.typography.titleSmall, color = ParchmentBone)
                                }
                                Text(
                                    text = "${rec.mode.label} • Slain by ${rec.causeOfDeath} • ${rec.weaponName}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MutedAsh
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("D${rec.depthReached}", style = MaterialTheme.typography.titleMedium, color = if (isIron) DriedBloodBright else TorchAmber)
                                Text("${rec.score} pts", style = MaterialTheme.typography.labelSmall, color = MutedAsh)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatBadgeCard(
    title: String,
    primary: String,
    secondary: String,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = IronSurface,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.labelSmall, color = accent)
            Text(primary, style = MaterialTheme.typography.titleMedium, color = ParchmentBone)
            Text(secondary, style = MaterialTheme.typography.labelSmall, color = MutedAsh)
        }
    }
}
