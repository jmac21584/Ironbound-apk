package com.example.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.SkillNode
import com.example.data.WeaponArchetype
import com.example.game.AttackPhase
import com.example.game.WeaponAttackAnimations
import com.example.ui.theme.BalanceGold
import com.example.ui.theme.IronBorder
import com.example.ui.theme.IronSurface
import com.example.ui.theme.MutedAsh
import com.example.ui.theme.ParchmentBone
import com.example.ui.theme.TorchAmber
import kotlin.math.min
import kotlin.math.sqrt

@Composable
fun TwinStickControls(
    onMoveChange: (Float, Float) -> Unit,
    onAttackTap: () -> Unit,
    onAttackHoldChange: (Boolean) -> Unit,
    onSkillClick: (SkillNode) -> Unit,
    onGuardChange: (Boolean) -> Unit,
    onDashClick: () -> Unit,
    equippedWeapon: WeaponArchetype?,
    weaponAccent: Color,
    attackPhase: AttackPhase,
    attackProgress: Float,
    comboStep: Int,
    canAttack: Boolean,
    dashReady: Boolean,
    hasShield: Boolean,
    unlockedActiveSkills: List<SkillNode> = emptyList(),
    skillCooldowns: Map<SkillNode, Float> = emptyMap(),
    currentStamina: Float = 100f,
    modifier: Modifier = Modifier
) {
    val comboCount = WeaponAttackAnimations.comboCount(equippedWeapon)
    val moveLabel = WeaponAttackAnimations.buttonLabel(equippedWeapon, comboStep)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 18.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom
    ) {
        // Left stick — Movement & footwork
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            VirtualStick(
                size = 122.dp,
                accentColor = ParchmentBone.copy(alpha = 0.72f),
                label = "MOVE",
                onVectorChange = onMoveChange,
                modifier = Modifier.testTag("left_move_stick")
            )
        }

        // Right action cluster — unlocked Active Skill Attacks above Guard + Dash + Attack
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (unlockedActiveSkills.isNotEmpty()) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    unlockedActiveSkills.forEach { skill ->
                        val rem = skillCooldowns[skill] ?: 0f
                        ActiveSkillButton(
                            skill = skill,
                            remainingCd = rem,
                            canAfford = currentStamina >= skill.staminaCost * 0.82f,
                            onClick = { onSkillClick(skill) },
                            modifier = Modifier.testTag("skill_btn_${skill.name.lowercase()}")
                        )
                    }
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                ActionCircleHoldButton(
                    icon = Icons.Rounded.Shield,
                    label = stringResource(R.string.action_guard),
                    contentDescription = stringResource(R.string.cd_guard_button),
                    enabled = hasShield,
                    activeColor = BalanceGold,
                    onHoldChange = onGuardChange,
                    modifier = Modifier
                        .padding(bottom = 8.dp)
                        .testTag("guard_button")
                )
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ActionCircleTapButton(
                        icon = Icons.Rounded.Speed,
                        label = stringResource(R.string.action_dash),
                        contentDescription = stringResource(R.string.cd_dash_button),
                        enabled = dashReady,
                        activeColor = TorchAmber,
                        onClick = onDashClick,
                        modifier = Modifier.testTag("dash_button")
                    )
                    WeaponAttackButton(
                        archetype = equippedWeapon,
                        moveLabel = moveLabel,
                        accentColor = weaponAccent,
                        attackPhase = attackPhase,
                        attackProgress = attackProgress,
                        comboStep = comboStep % comboCount,
                        comboCount = comboCount,
                        enabled = canAttack,
                        onTap = onAttackTap,
                        onHoldChange = onAttackHoldChange,
                        modifier = Modifier.testTag("attack_button")
                    )
                }
            }
        }
    }
}

@Composable
private fun ActiveSkillButton(
    skill: SkillNode,
    remainingCd: Float,
    canAfford: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = skill.branch.accentColor
    val ready = remainingCd <= 0.01f && canAfford
    val cdRatio = if (skill.cooldownSec > 0f) (remainingCd / skill.cooldownSec).coerceIn(0f, 1f) else 0f
    var pressed by remember { mutableStateOf(false) }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = modifier
                .size(54.dp)
                .clip(CircleShape)
                .semantics { contentDescription = skill.title }
                .pointerInput(ready) {
                    if (!ready) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        pressed = true
                        onClick()
                        down.consume()
                        do {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (change == null || !change.pressed) break
                            change.consume()
                        } while (true)
                        pressed = false
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val r = min(size.width, size.height) * 0.48f
                val c = Offset(size.width * 0.5f, size.height * 0.5f)
                drawCircle(
                    color = if (pressed && ready) accent.copy(alpha = 0.45f) else Color(0xCC181411),
                    radius = r,
                    center = c
                )
                drawCircle(
                    color = if (ready) accent else IronBorder.copy(alpha = 0.5f),
                    radius = r - 1.5f,
                    center = c,
                    style = Stroke(width = if (ready) 2.4f else 1.4f)
                )
                if (cdRatio > 0.01f) {
                    drawArc(
                        color = accent.copy(alpha = 0.72f),
                        startAngle = -90f,
                        sweepAngle = 360f * cdRatio,
                        useCenter = false,
                        topLeft = Offset(c.x - r + 4f, c.y - r + 4f),
                        size = Size((r - 4f) * 2f, (r - 4f) * 2f),
                        style = Stroke(width = 3.2f, cap = StrokeCap.Round)
                    )
                }
            }
            if (remainingCd > 0.05f) {
                Text(
                    text = "%.0f".format(remainingCd + 0.5f),
                    style = MaterialTheme.typography.labelMedium,
                    color = ParchmentBone
                )
            } else {
                Icon(
                    imageVector = skillIconFor(skill),
                    contentDescription = null,
                    tint = if (ready) accent else MutedAsh.copy(alpha = 0.4f),
                    modifier = Modifier.size(23.dp)
                )
            }
        }
        Text(
            text = skill.shortLabel,
            style = MaterialTheme.typography.labelSmall,
            color = if (ready) accent else MutedAsh.copy(alpha = 0.55f),
            modifier = Modifier.padding(top = 2.dp)
        )
    }
}

@Composable
private fun WeaponAttackButton(
    archetype: WeaponArchetype?,
    moveLabel: String,
    accentColor: Color,
    attackPhase: AttackPhase,
    attackProgress: Float,
    comboStep: Int,
    comboCount: Int,
    enabled: Boolean,
    onTap: () -> Unit,
    onHoldChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    var pressed by remember { mutableStateOf(false) }
    val isActiveSwing = attackPhase == AttackPhase.ACTIVE
    val isWindup = attackPhase == AttackPhase.WINDUP
    val targetScale = when {
        pressed -> 0.90f
        isActiveSwing -> 1.07f
        isWindup -> 0.95f
        else -> 1f
    }
    val animScale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 620f),
        label = "attack_btn_scale"
    )
    val cdText = stringResource(R.string.cd_attack_button)

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = modifier
                .size(92.dp)
                .scale(animScale)
                .semantics { contentDescription = cdText }
                .clip(CircleShape)
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        pressed = true
                        onTap()
                        onHoldChange(true)
                        down.consume()
                        do {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (change == null || !change.pressed) break
                            change.consume()
                        } while (true)
                        pressed = false
                        onHoldChange(false)
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val r = min(size.width, size.height) * 0.48f
                val c = Offset(size.width * 0.5f, size.height * 0.5f)
                val ringColor = when {
                    !enabled -> IronBorder.copy(alpha = 0.35f)
                    isActiveSwing -> accentColor
                    isWindup -> Color(0xFFF2B665)
                    pressed -> accentColor
                    else -> accentColor.copy(alpha = 0.78f)
                }

                // Forged dark medallion fill with warm inner ember during press/swing
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            when {
                                isActiveSwing -> accentColor.copy(alpha = 0.44f)
                                pressed -> accentColor.copy(alpha = 0.32f)
                                isWindup -> Color(0x55C97D32)
                                else -> Color(0xCC241E19)
                            },
                            Color(0xDD110E0B)
                        ),
                        center = c,
                        radius = r
                    ),
                    radius = r,
                    center = c
                )

                // Outer iron rim
                drawCircle(
                    color = ringColor,
                    radius = r - 2f,
                    center = c,
                    style = Stroke(width = if (isActiveSwing || pressed) 4.2f else 2.6f)
                )

                // Inner subtle bevel ring
                drawCircle(
                    color = IronBorder.copy(alpha = 0.42f),
                    radius = r * 0.78f,
                    center = c,
                    style = Stroke(width = 1.4f)
                )

                // Live swing animation progress arc around rim
                if (attackPhase != AttackPhase.NONE && attackProgress > 0.01f) {
                    val arcInset = 5.5f
                    drawArc(
                        color = if (isActiveSwing) Color(0xFFFFE0A0) else accentColor,
                        startAngle = -90f,
                        sweepAngle = 360f * attackProgress.coerceIn(0f, 1f),
                        useCenter = false,
                        topLeft = Offset(c.x - r + arcInset, c.y - r + arcInset),
                        size = Size((r - arcInset) * 2f, (r - arcInset) * 2f),
                        style = Stroke(width = 4.5f, cap = StrokeCap.Round)
                    )
                }

                // Weapon-specific silhouette glyph tilted dynamically during attack!
                val glyphAngle = when {
                    isWindup -> -32f
                    isActiveSwing -> 36f
                    attackPhase == AttackPhase.RECOVER -> 14f
                    else -> -12f
                }
                val glyphColor = when {
                    !enabled -> MutedAsh.copy(alpha = 0.35f)
                    isActiveSwing -> Color(0xFFFFF3DC)
                    else -> ParchmentBone
                }
                rotate(degrees = glyphAngle, pivot = c) {
                    drawWeaponGlyph(archetype ?: WeaponArchetype.ARMING_SWORD, c, r * 0.44f, glyphColor, accentColor)
                }
            }

            // Combo step pips neatly nestled along the bottom inside rim
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 11.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                repeat(comboCount) { idx ->
                    val armed = idx == comboStep
                    Box(
                        modifier = Modifier
                            .size(if (armed) 6.dp else 4.5.dp)
                            .clip(CircleShape)
                            .background(
                                if (armed) accentColor else IronBorder.copy(alpha = 0.65f)
                            )
                    )
                }
            }
        }
        Text(
            text = moveLabel,
            style = MaterialTheme.typography.labelSmall,
            color = if (enabled) accentColor else MutedAsh.copy(alpha = 0.4f),
            modifier = Modifier.padding(top = 2.dp)
        )
    }
}

private fun DrawScope.drawWeaponGlyph(
    archetype: WeaponArchetype,
    center: Offset,
    s: Float,
    steel: Color,
    accent: Color
) {
    val hiltColor = accent.copy(alpha = 0.9f)
    when (archetype) {
        WeaponArchetype.DAGGER -> {
            drawLine(steel, center + Offset(-s * 0.25f, s * 0.52f), center + Offset(s * 0.48f, -s * 0.62f), 4.2f, StrokeCap.Round)
            drawLine(hiltColor, center + Offset(-s * 0.42f, s * 0.16f), center + Offset(s * 0.08f, s * 0.44f), 3.6f, StrokeCap.Round)
            // Twin glint flick lines
            drawLine(accent.copy(alpha = 0.65f), center + Offset(-s * 0.52f, -s * 0.1f), center + Offset(s * 0.12f, -s * 0.58f), 2f, StrokeCap.Round)
        }
        WeaponArchetype.ARMING_SWORD, WeaponArchetype.LONGSWORD -> {
            val lenScale = if (archetype == WeaponArchetype.LONGSWORD) 1.0f else 0.84f
            drawLine(steel, center + Offset(-s * 0.42f * lenScale, s * 0.58f * lenScale), center + Offset(s * 0.56f * lenScale, -s * 0.72f * lenScale), if (archetype == WeaponArchetype.LONGSWORD) 5.2f else 4.4f, StrokeCap.Round)
            drawLine(hiltColor, center + Offset(-s * 0.52f, s * 0.06f), center + Offset(s * 0.06f, s * 0.48f), 4f, StrokeCap.Round)
        }
        WeaponArchetype.MACE -> {
            drawLine(hiltColor, center + Offset(-s * 0.42f, s * 0.62f), center + Offset(s * 0.34f, -s * 0.42f), 4.2f, StrokeCap.Round)
            drawCircle(steel, s * 0.30f, center + Offset(s * 0.38f, -s * 0.46f))
            drawCircle(accent.copy(alpha = 0.7f), s * 0.30f, center + Offset(s * 0.38f, -s * 0.46f), style = Stroke(2f))
        }
        WeaponArchetype.WAR_AXE -> {
            drawLine(hiltColor, center + Offset(-s * 0.44f, s * 0.64f), center + Offset(s * 0.40f, -s * 0.56f), 4.2f, StrokeCap.Round)
            drawArc(
                color = steel,
                startAngle = -65f,
                sweepAngle = 125f,
                useCenter = true,
                topLeft = Offset(center.x - s * 0.14f, center.y - s * 0.82f),
                size = Size(s * 0.96f, s * 0.88f)
            )
        }
        WeaponArchetype.SPEAR -> {
            drawLine(hiltColor, center + Offset(-s * 0.60f, s * 0.72f), center + Offset(s * 0.44f, -s * 0.52f), 3.6f, StrokeCap.Round)
            drawLine(steel, center + Offset(s * 0.18f, -s * 0.22f), center + Offset(s * 0.66f, -s * 0.78f), 6.2f, StrokeCap.Round)
            drawLine(accent.copy(alpha = 0.6f), center + Offset(s * 0.32f, -s * 0.82f), center + Offset(s * 0.74f, -s * 0.34f), 1.8f, StrokeCap.Round)
        }
        WeaponArchetype.HALBERD -> {
            drawLine(hiltColor, center + Offset(-s * 0.58f, s * 0.74f), center + Offset(s * 0.48f, -s * 0.60f), 4f, StrokeCap.Round)
            drawLine(steel, center + Offset(s * 0.26f, -s * 0.32f), center + Offset(s * 0.66f, -s * 0.80f), 5.2f, StrokeCap.Round)
            drawLine(steel, center + Offset(s * 0.22f, -s * 0.28f), center + Offset(s * 0.66f, s * 0.04f), 7.2f, StrokeCap.Round)
        }
        WeaponArchetype.WARHAMMER -> {
            drawLine(hiltColor, center + Offset(-s * 0.46f, s * 0.66f), center + Offset(s * 0.34f, -s * 0.44f), 4.6f, StrokeCap.Round)
            drawLine(steel, center + Offset(-s * 0.04f, -s * 0.74f), center + Offset(s * 0.68f, -s * 0.18f), 11f, StrokeCap.Round)
        }
    }
}

@Composable
private fun VirtualStick(
    size: Dp,
    accentColor: Color,
    label: String,
    onVectorChange: (Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    var knobOffset by remember { mutableStateOf(Offset.Zero) }
    var active by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .size(size)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    active = true
                    val center = Offset(this.size.width * 0.5f, this.size.height * 0.5f)
                    val maxRadius = min(this.size.width, this.size.height) * 0.36f

                    fun update(pos: Offset) {
                        val delta = pos - center
                        val dist = sqrt(delta.x * delta.x + delta.y * delta.y)
                        val clamped = if (dist > maxRadius && dist > 0.001f) {
                            Offset(delta.x / dist * maxRadius, delta.y / dist * maxRadius)
                        } else delta
                        knobOffset = clamped
                        val nx = (clamped.x / maxRadius).coerceIn(-1f, 1f)
                        val ny = (clamped.y / maxRadius).coerceIn(-1f, 1f)
                        if (sqrt(nx * nx + ny * ny) < 0.12f) {
                            onVectorChange(0f, 0f)
                        } else {
                            onVectorChange(nx, ny)
                        }
                    }

                    update(down.position)
                    down.consume()

                    do {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change != null) {
                            if (change.pressed) {
                                update(change.position)
                                change.consume()
                            } else {
                                break
                            }
                        } else {
                            break
                        }
                    } while (true)

                    active = false
                    knobOffset = Offset.Zero
                    onVectorChange(0f, 0f)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val r = min(this.size.width, this.size.height) * 0.48f
            val c = Offset(this.size.width * 0.5f, this.size.height * 0.5f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x521C1815), Color(0x88100D0B)),
                    center = c,
                    radius = r
                ),
                radius = r,
                center = c
            )
            drawCircle(
                color = if (active) accentColor.copy(alpha = 0.85f) else IronBorder.copy(alpha = 0.72f),
                radius = r,
                center = c,
                style = Stroke(width = if (active) 2.6f else 1.8f)
            )
            drawLine(IronBorder.copy(alpha = 0.35f), c + Offset(-r * 0.6f, 0f), c + Offset(r * 0.6f, 0f), 1.2f)
            drawLine(IronBorder.copy(alpha = 0.35f), c + Offset(0f, -r * 0.6f), c + Offset(0f, r * 0.6f), 1.2f)

            val kc = c + knobOffset
            drawCircle(
                color = if (active) accentColor.copy(alpha = 0.38f) else IronSurface.copy(alpha = 0.78f),
                radius = r * 0.40f,
                center = kc
            )
            drawCircle(
                color = if (active) accentColor else ParchmentBone.copy(alpha = 0.48f),
                radius = r * 0.40f,
                center = kc,
                style = Stroke(width = 2.2f)
            )
        }
        if (!active) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MutedAsh.copy(alpha = 0.72f)
            )
        }
    }
}

@Composable
private fun ActionCircleHoldButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    contentDescription: String,
    enabled: Boolean,
    activeColor: Color,
    onHoldChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    var held by remember { mutableStateOf(false) }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(
                    if (held && enabled) activeColor.copy(alpha = 0.35f)
                    else IronSurface.copy(alpha = 0.78f)
                )
                .border(
                    width = if (held && enabled) 2.dp else 1.4.dp,
                    color = if (!enabled) IronBorder.copy(alpha = 0.4f)
                    else if (held) activeColor else IronBorder,
                    shape = CircleShape
                )
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        held = true
                        onHoldChange(true)
                        down.consume()
                        do {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (change == null || !change.pressed) break
                            change.consume()
                        } while (true)
                        held = false
                        onHoldChange(false)
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (!enabled) MutedAsh.copy(alpha = 0.35f)
                else if (held) activeColor else ParchmentBone,
                modifier = Modifier.size(24.dp)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (enabled) MutedAsh else MutedAsh.copy(alpha = 0.4f),
            modifier = Modifier.padding(top = 2.dp)
        )
    }
}

@Composable
private fun ActionCircleTapButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    contentDescription: String,
    enabled: Boolean,
    activeColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var pressed by remember { mutableStateOf(false) }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(
                    if (pressed && enabled) activeColor.copy(alpha = 0.35f)
                    else IronSurface.copy(alpha = 0.78f)
                )
                .border(
                    width = if (pressed && enabled) 2.dp else 1.4.dp,
                    color = if (!enabled) IronBorder.copy(alpha = 0.4f)
                    else if (pressed) activeColor else activeColor.copy(alpha = 0.65f),
                    shape = CircleShape
                )
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        pressed = true
                        onClick()
                        down.consume()
                        do {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (change == null || !change.pressed) break
                            change.consume()
                        } while (true)
                        pressed = false
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (!enabled) MutedAsh.copy(alpha = 0.35f)
                else activeColor,
                modifier = Modifier.size(24.dp)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (enabled) MutedAsh else MutedAsh.copy(alpha = 0.4f),
            modifier = Modifier.padding(top = 2.dp)
        )
    }
}
