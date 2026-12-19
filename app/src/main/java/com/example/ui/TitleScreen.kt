package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Whatshot
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.GameMode
import com.example.data.PlayerMetaEntity
import com.example.data.RunSaveEntity
import com.example.ui.theme.CryptVoid
import com.example.ui.theme.DriedBloodBright
import com.example.ui.theme.DriedBloodDark
import com.example.ui.theme.IronBorder
import com.example.ui.theme.IronElevated
import com.example.ui.theme.IronSurface
import com.example.ui.theme.MutedAsh
import com.example.ui.theme.ParchmentBone
import com.example.ui.theme.TorchAmber
import com.example.ui.theme.TorchAmberBright

@Composable
fun TitleScreen(
    selectedMode: GameMode,
    activeSaves: Map<GameMode, RunSaveEntity>,
    meta: PlayerMetaEntity,
    onSelectMode: (GameMode) -> Unit,
    onResumeRun: (GameMode) -> Unit,
    onNewRun: (GameMode) -> Unit,
    onOpenSanctum: () -> Unit,
    onOpenFallenHall: () -> Unit
) {
    val activeSave = activeSaves[selectedMode]

    Box(modifier = Modifier.fillMaxSize()) {
        // Full-bleed atmospheric dungeon backdrop
        Image(
            painter = painterResource(id = R.drawable.keep_backdrop_1797704431963),
            contentDescription = stringResource(R.string.cd_title_backdrop),
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        // Rich dark gradient scrim keeping title crisp & readable
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xD90B0908),
                            Color(0x880B0908),
                            Color(0xBF0B0908),
                            Color(0xF50B0908)
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top bar: Ember Shards & Mode Records
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = IronSurface.copy(alpha = 0.85f),
                    border = BorderStroke(1.dp, IronBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Whatshot,
                            contentDescription = null,
                            tint = TorchAmber,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "${meta.bankedShards} Shards",
                            style = MaterialTheme.typography.labelMedium,
                            color = ParchmentBone
                        )
                    }
                }
                if (meta.bestIroncladDepth > 0 || meta.bestPilgrimDepth > 0) {
                    Text(
                        text = "Best  P:${meta.bestPilgrimDepth}  •  I:${meta.bestIroncladDepth}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MutedAsh
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Crest emblem + Engraved Ironbound title
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Image(
                    painter = painterResource(id = R.drawable.icon_ironbound_1797704431654),
                    contentDescription = stringResource(R.string.cd_app_emblem),
                    modifier = Modifier
                        .size(92.dp)
                        .clip(RoundedCornerShape(18.dp))
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.app_name).uppercase(),
                    style = MaterialTheme.typography.displayLarge,
                    color = ParchmentBone,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = stringResource(R.string.title_tagline),
                    style = MaterialTheme.typography.bodyLarge,
                    color = TorchAmberBright.copy(alpha = 0.88f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            Spacer(modifier = Modifier.height(28.dp))

            // Bottom Action & Mode Selection Panel
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Dual Mode Cards: Pilgrim (Roguelite) vs Ironclad (Permadeath)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ModeCard(
                        mode = GameMode.PILGRIM,
                        title = stringResource(R.string.mode_pilgrim),
                        desc = stringResource(R.string.mode_pilgrim_desc),
                        save = activeSaves[GameMode.PILGRIM],
                        selected = selectedMode == GameMode.PILGRIM,
                        accent = TorchAmber,
                        icon = Icons.Rounded.Shield,
                        onClick = { onSelectMode(GameMode.PILGRIM) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("mode_pilgrim_card")
                    )
                    ModeCard(
                        mode = GameMode.IRONCLAD,
                        title = stringResource(R.string.mode_ironclad),
                        desc = stringResource(R.string.mode_ironclad_desc),
                        save = activeSaves[GameMode.IRONCLAD],
                        selected = selectedMode == GameMode.IRONCLAD,
                        accent = DriedBloodBright,
                        icon = Icons.Rounded.LocalFireDepartment,
                        onClick = { onSelectMode(GameMode.IRONCLAD) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("mode_ironclad_card")
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                // Primary Action: Resume if save exists for selected mode, else New Descent
                if (activeSave != null) {
                    Button(
                        onClick = { onResumeRun(selectedMode) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (selectedMode == GameMode.IRONCLAD) DriedBloodBright else TorchAmber,
                            contentColor = if (selectedMode == GameMode.IRONCLAD) ParchmentBone else CryptVoid
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("resume_run_button")
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(22.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "${stringResource(R.string.action_continue_run)}  •  Depth ${activeSave.depth}",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                    OutlinedButton(
                        onClick = { onNewRun(selectedMode) },
                        border = BorderStroke(1.dp, IronBorder),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = ParchmentBone),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("new_run_button")
                    ) {
                        Text(
                            text = "${stringResource(R.string.action_new_run)} (${selectedMode.label})",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                } else {
                    Button(
                        onClick = { onNewRun(selectedMode) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (selectedMode == GameMode.IRONCLAD) DriedBloodBright else TorchAmber,
                            contentColor = if (selectedMode == GameMode.IRONCLAD) ParchmentBone else CryptVoid
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("new_run_button")
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(22.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "${stringResource(R.string.action_new_run)}  •  ${selectedMode.label}",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }

                // Secondary: Sanctum Forge (Pilgrim meta upgrades) & Hall of Fallen
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onOpenSanctum,
                        border = BorderStroke(1.dp, TorchAmber.copy(alpha = 0.5f)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = IronSurface.copy(alpha = 0.72f),
                            contentColor = ParchmentBone
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("open_sanctum_button")
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = TorchAmber, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.action_sanctum),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1
                        )
                    }
                    OutlinedButton(
                        onClick = onOpenFallenHall,
                        border = BorderStroke(1.dp, IronBorder),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = IronSurface.copy(alpha = 0.72f),
                            contentColor = ParchmentBone
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("open_fallen_button")
                    ) {
                        Icon(Icons.Rounded.MenuBook, contentDescription = null, tint = MutedAsh, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.action_fallen_hall),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.label_controls_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MutedAsh.copy(alpha = 0.78f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun ModeCard(
    mode: GameMode,
    title: String,
    desc: String,
    save: RunSaveEntity?,
    selected: Boolean,
    accent: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) {
            if (mode == GameMode.IRONCLAD) DriedBloodDark.copy(alpha = 0.65f) else IronElevated.copy(alpha = 0.92f)
        } else IronSurface.copy(alpha = 0.72f),
        border = BorderStroke(
            width = if (selected) 1.8.dp else 1.dp,
            color = if (selected) accent else IronBorder
        ),
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (selected) ParchmentBone else MutedAsh
                )
            }
            Text(
                text = desc,
                style = MaterialTheme.typography.labelSmall,
                color = MutedAsh,
                minLines = 2
            )
            if (save != null) {
                Text(
                    text = "Saved • Depth ${save.depth} • Lv ${save.level}",
                    style = MaterialTheme.typography.labelSmall,
                    color = accent
                )
            } else {
                Text(
                    text = if (mode.isPermadeath) "No active oath" else "Ready to descend",
                    style = MaterialTheme.typography.labelSmall,
                    color = MutedAsh.copy(alpha = 0.55f)
                )
            }
        }
    }
}
