package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.ConsumableKind
import com.example.data.EnchantmentType
import com.example.data.GearItem
import com.example.data.ItemSlot
import com.example.data.WeaponArchetype
import com.example.ui.theme.CryptVoid
import com.example.ui.theme.IronElevated

@Composable
fun GearItemThumbnail(
    item: GearItem,
    modifier: Modifier = Modifier,
    size: Dp = 46.dp
) {
    val accent = if (item.enchantment != EnchantmentType.NONE) item.enchantment.color else item.rarity.color
    Surface(
        shape = RoundedCornerShape(9.dp),
        color = CryptVoid.copy(alpha = 0.92f),
        border = BorderStroke(1.3.dp, accent.copy(alpha = 0.72f)),
        modifier = modifier.size(size)
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .padding(5.dp)
        ) {
            val c = Offset(this.size.width * 0.5f, this.size.height * 0.5f)
            val s = minOf(this.size.width, this.size.height) * 0.48f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(accent.copy(alpha = 0.24f), IronElevated.copy(alpha = 0.0f)),
                    center = c,
                    radius = s * 1.35f
                ),
                radius = s * 1.35f,
                center = c
            )
            drawItemModel(item = item, center = c, radius = s, isGround = false)
        }
    }
}

fun DrawScope.drawItemModel(
    item: GearItem,
    center: Offset,
    radius: Float,
    isGround: Boolean
) {
    val outline = Color(0xFF0E0B09)
    val enchant = item.enchantment
    val steel = when {
        enchant != EnchantmentType.NONE -> Color(
            red = (enchant.color.red * 0.45f + 0.55f).coerceAtMost(1f),
            green = (enchant.color.green * 0.45f + 0.55f).coerceAtMost(1f),
            blue = (enchant.color.blue * 0.45f + 0.55f).coerceAtMost(1f)
        )
        item.rarity.ordinal >= 2 -> Color(
            red = (item.rarity.color.red * 0.28f + 0.68f).coerceAtMost(1f),
            green = (item.rarity.color.green * 0.28f + 0.68f).coerceAtMost(1f),
            blue = (item.rarity.color.blue * 0.28f + 0.68f).coerceAtMost(1f)
        )
        else -> Color(0xFFCFC7BC)
    }
    val steelDark = Color(
        red = steel.red * 0.58f,
        green = steel.green * 0.58f,
        blue = steel.blue * 0.58f
    )
    val wood = Color(0xFF704B2D)
    val leather = Color(0xFF4A311E)
    val brass = Color(0xFFD6A454)
    val s = radius

    when (item.slot) {
        ItemSlot.WEAPON -> {
            val arch = item.weaponArchetype ?: WeaponArchetype.ARMING_SWORD
            rotate(degrees = if (isGround) -38f else -40f, pivot = center) {
                when (arch) {
                    WeaponArchetype.DAGGER -> {
                        val blade = Path().apply {
                            moveTo(center.x, center.y - s * 0.92f)
                            lineTo(center.x + s * 0.22f, center.y + s * 0.08f)
                            lineTo(center.x - s * 0.22f, center.y + s * 0.08f)
                            close()
                        }
                        drawPath(blade, outline, style = Stroke(2.6f))
                        drawPath(blade, steel)
                        drawLine(Color.White.copy(alpha = 0.55f), Offset(center.x, center.y - s * 0.78f), Offset(center.x, center.y + s * 0.02f), 1.4f)
                        drawRoundRect(brass, Offset(center.x - s * 0.34f, center.y + s * 0.06f), Size(s * 0.68f, s * 0.14f), CornerRadius(2f, 2f))
                        drawLine(leather, Offset(center.x, center.y + s * 0.18f), Offset(center.x, center.y + s * 0.68f), s * 0.18f, StrokeCap.Round)
                        drawCircle(brass, s * 0.14f, Offset(center.x, center.y + s * 0.72f))
                    }
                    WeaponArchetype.ARMING_SWORD, WeaponArchetype.LONGSWORD -> {
                        val w = if (arch == WeaponArchetype.LONGSWORD) s * 0.17f else s * 0.19f
                        val tipY = if (arch == WeaponArchetype.LONGSWORD) -s * 1.05f else -s * 0.92f
                        val guardY = if (arch == WeaponArchetype.LONGSWORD) s * 0.22f else s * 0.26f
                        val guardW = if (arch == WeaponArchetype.LONGSWORD) s * 0.52f else s * 0.44f
                        val blade = Path().apply {
                            moveTo(center.x, center.y + tipY)
                            lineTo(center.x + w, center.y + tipY + s * 0.28f)
                            lineTo(center.x + w * 0.95f, center.y + guardY)
                            lineTo(center.x - w * 0.95f, center.y + guardY)
                            lineTo(center.x - w, center.y + tipY + s * 0.28f)
                            close()
                        }
                        drawPath(blade, outline, style = Stroke(2.6f))
                        drawPath(blade, steel)
                        drawLine(steelDark, Offset(center.x, center.y + tipY + s * 0.3f), Offset(center.x, center.y + guardY - s * 0.05f), 1.6f)
                        drawLine(Color.White.copy(alpha = 0.55f), Offset(center.x - w * 0.45f, center.y + tipY + s * 0.32f), Offset(center.x - w * 0.45f, center.y + guardY - s * 0.1f), 1.1f)
                        drawLine(outline, Offset(center.x - guardW, center.y + guardY), Offset(center.x + guardW, center.y + guardY), s * 0.22f, StrokeCap.Round)
                        drawLine(brass, Offset(center.x - guardW, center.y + guardY), Offset(center.x + guardW, center.y + guardY), s * 0.14f, StrokeCap.Round)
                        drawLine(leather, Offset(center.x, center.y + guardY + s * 0.08f), Offset(center.x, center.y + s * 0.80f), s * 0.17f, StrokeCap.Round)
                        drawCircle(outline, s * 0.16f, Offset(center.x, center.y + s * 0.85f))
                        drawCircle(brass, s * 0.12f, Offset(center.x, center.y + s * 0.85f))
                    }
                    WeaponArchetype.MACE -> {
                        drawLine(outline, Offset(center.x, center.y - s * 0.38f), Offset(center.x, center.y + s * 0.88f), s * 0.24f, StrokeCap.Round)
                        drawLine(wood, Offset(center.x, center.y - s * 0.38f), Offset(center.x, center.y + s * 0.88f), s * 0.15f, StrokeCap.Round)
                        val hc = Offset(center.x, center.y - s * 0.52f)
                        drawCircle(outline, s * 0.34f, hc)
                        drawCircle(steelDark, s * 0.28f, hc)
                        // Flanges / spikes
                        for (deg in listOf(-90f, -35f, 35f, 145f, -145f)) {
                            val rad = Math.toRadians(deg.toDouble())
                            val ex = hc.x + kotlin.math.cos(rad).toFloat() * s * 0.44f
                            val ey = hc.y + kotlin.math.sin(rad).toFloat() * s * 0.44f
                            drawLine(steel, hc, Offset(ex, ey), s * 0.14f, StrokeCap.Round)
                        }
                        drawCircle(brass, s * 0.12f, Offset(center.x, center.y + s * 0.88f))
                    }
                    WeaponArchetype.WAR_AXE -> {
                        drawLine(outline, Offset(center.x - s * 0.1f, center.y - s * 0.82f), Offset(center.x - s * 0.1f, center.y + s * 0.88f), s * 0.24f, StrokeCap.Round)
                        drawLine(wood, Offset(center.x - s * 0.1f, center.y - s * 0.82f), Offset(center.x - s * 0.1f, center.y + s * 0.88f), s * 0.15f, StrokeCap.Round)
                        val axeHead = Path().apply {
                            moveTo(center.x - s * 0.04f, center.y - s * 0.68f)
                            quadraticTo(center.x + s * 0.68f, center.y - s * 0.84f, center.x + s * 0.62f, center.y - s * 0.12f)
                            quadraticTo(center.x + s * 0.24f, center.y - s * 0.02f, center.x - s * 0.04f, center.y - s * 0.34f)
                            close()
                        }
                        drawPath(axeHead, outline, style = Stroke(2.6f))
                        drawPath(axeHead, steelDark)
                        drawArc(
                            color = steel,
                            startAngle = -68f,
                            sweepAngle = 128f,
                            useCenter = false,
                            topLeft = Offset(center.x + s * 0.08f, center.y - s * 0.78f),
                            size = Size(s * 0.56f, s * 0.66f),
                            style = Stroke(width = s * 0.13f, cap = StrokeCap.Round)
                        )
                    }
                    WeaponArchetype.SPEAR -> {
                        drawLine(outline, Offset(center.x, center.y - s * 0.42f), Offset(center.x, center.y + s * 0.98f), s * 0.19f, StrokeCap.Round)
                        drawLine(wood, Offset(center.x, center.y - s * 0.42f), Offset(center.x, center.y + s * 0.98f), s * 0.12f, StrokeCap.Round)
                        drawLine(brass, Offset(center.x - s * 0.14f, center.y - s * 0.36f), Offset(center.x + s * 0.14f, center.y - s * 0.36f), s * 0.10f, StrokeCap.Round)
                        val tip = Path().apply {
                            moveTo(center.x, center.y - s * 1.06f)
                            lineTo(center.x + s * 0.24f, center.y - s * 0.52f)
                            lineTo(center.x, center.y - s * 0.36f)
                            lineTo(center.x - s * 0.24f, center.y - s * 0.52f)
                            close()
                        }
                        drawPath(tip, outline, style = Stroke(2.4f))
                        drawPath(tip, steel)
                    }
                    WeaponArchetype.HALBERD -> {
                        drawLine(outline, Offset(center.x - s * 0.06f, center.y - s * 0.98f), Offset(center.x - s * 0.06f, center.y + s * 0.98f), s * 0.20f, StrokeCap.Round)
                        drawLine(wood, Offset(center.x - s * 0.06f, center.y - s * 0.50f), Offset(center.x - s * 0.06f, center.y + s * 0.98f), s * 0.12f, StrokeCap.Round)
                        val spike = Path().apply {
                            moveTo(center.x - s * 0.06f, center.y - s * 1.08f)
                            lineTo(center.x + s * 0.09f, center.y - s * 0.54f)
                            lineTo(center.x - s * 0.21f, center.y - s * 0.54f)
                            close()
                        }
                        val axe = Path().apply {
                            moveTo(center.x + s * 0.02f, center.y - s * 0.62f)
                            quadraticTo(center.x + s * 0.64f, center.y - s * 0.52f, center.x + s * 0.56f, center.y - s * 0.08f)
                            lineTo(center.x + s * 0.02f, center.y - s * 0.24f)
                            close()
                        }
                        val hook = Path().apply {
                            moveTo(center.x - s * 0.14f, center.y - s * 0.48f)
                            lineTo(center.x - s * 0.52f, center.y - s * 0.34f)
                            lineTo(center.x - s * 0.14f, center.y - s * 0.32f)
                            close()
                        }
                        drawPath(axe, steel)
                        drawPath(hook, steelDark)
                        drawPath(spike, steel)
                    }
                    WeaponArchetype.WARHAMMER -> {
                        drawLine(outline, Offset(center.x, center.y - s * 0.58f), Offset(center.x, center.y + s * 0.92f), s * 0.23f, StrokeCap.Round)
                        drawLine(wood, Offset(center.x, center.y - s * 0.58f), Offset(center.x, center.y + s * 0.92f), s * 0.14f, StrokeCap.Round)
                        // Heavy flat head + armor-piercing rear spike
                        drawRoundRect(
                            color = outline,
                            topLeft = Offset(center.x - s * 0.56f, center.y - s * 0.80f),
                            size = Size(s * 0.92f, s * 0.42f),
                            cornerRadius = CornerRadius(3f, 3f)
                        )
                        drawRoundRect(
                            color = steelDark,
                            topLeft = Offset(center.x - s * 0.52f, center.y - s * 0.76f),
                            size = Size(s * 0.84f, s * 0.34f),
                            cornerRadius = CornerRadius(2f, 2f)
                        )
                        drawRect(steel, Offset(center.x - s * 0.52f, center.y - s * 0.76f), Size(s * 0.22f, s * 0.34f))
                        val rearSpike = Path().apply {
                            moveTo(center.x + s * 0.30f, center.y - s * 0.70f)
                            lineTo(center.x + s * 0.72f, center.y - s * 0.58f)
                            lineTo(center.x + s * 0.30f, center.y - s * 0.46f)
                            close()
                        }
                        drawPath(rearSpike, steel)
                    }
                }
            }
        }

        ItemSlot.SHIELD -> {
            val shieldPath = Path().apply {
                moveTo(center.x - s * 0.68f, center.y - s * 0.72f)
                lineTo(center.x + s * 0.68f, center.y - s * 0.72f)
                lineTo(center.x + s * 0.64f, center.y - s * 0.02f)
                quadraticTo(center.x + s * 0.52f, center.y + s * 0.58f, center.x, center.y + s * 0.88f)
                quadraticTo(center.x - s * 0.52f, center.y + s * 0.58f, center.x - s * 0.64f, center.y - s * 0.02f)
                close()
            }
            drawPath(shieldPath, outline, style = Stroke(3.2f))
            drawPath(shieldPath, Color(0xFF4F3827))
            drawPath(shieldPath, steel, style = Stroke(width = s * 0.16f))
            drawLine(brass, Offset(center.x, center.y - s * 0.66f), Offset(center.x, center.y + s * 0.78f), s * 0.10f)
            drawLine(brass, Offset(center.x - s * 0.60f, center.y - s * 0.14f), Offset(center.x + s * 0.60f, center.y - s * 0.14f), s * 0.10f)
            drawCircle(outline, s * 0.22f, Offset(center.x, center.y - s * 0.14f))
            drawCircle(steel, s * 0.17f, Offset(center.x, center.y - s * 0.14f))
        }

        ItemSlot.HELM -> {
            val dome = Path().apply {
                moveTo(center.x - s * 0.62f, center.y + s * 0.52f)
                lineTo(center.x - s * 0.56f, center.y - s * 0.22f)
                quadraticTo(center.x, center.y - s * 1.02f, center.x + s * 0.56f, center.y - s * 0.22f)
                lineTo(center.x + s * 0.62f, center.y + s * 0.52f)
                lineTo(center.x + s * 0.14f, center.y + s * 0.68f)
                lineTo(center.x - s * 0.14f, center.y + s * 0.68f)
                close()
            }
            drawPath(dome, outline, style = Stroke(3f))
            drawPath(dome, steelDark)
            // Bright crown highlight crest
            drawLine(steel, Offset(center.x, center.y - s * 0.76f), Offset(center.x, center.y + s * 0.64f), s * 0.16f, StrokeCap.Round)
            // Eye visor slit
            drawLine(Color(0xFF0E0B09), Offset(center.x - s * 0.44f, center.y + s * 0.04f), Offset(center.x + s * 0.44f, center.y + s * 0.04f), s * 0.16f, StrokeCap.Round)
            // Brass brow band
            drawLine(brass, Offset(center.x - s * 0.52f, center.y - s * 0.12f), Offset(center.x + s * 0.52f, center.y - s * 0.12f), s * 0.08f, StrokeCap.Round)
        }

        ItemSlot.CHEST -> {
            val cuirass = Path().apply {
                moveTo(center.x - s * 0.34f, center.y - s * 0.72f)
                lineTo(center.x - s * 0.80f, center.y - s * 0.46f)
                lineTo(center.x - s * 0.72f, center.y + s * 0.04f)
                lineTo(center.x - s * 0.48f, center.y + s * 0.04f)
                lineTo(center.x - s * 0.52f, center.y + s * 0.72f)
                lineTo(center.x + s * 0.52f, center.y + s * 0.72f)
                lineTo(center.x + s * 0.48f, center.y + s * 0.04f)
                lineTo(center.x + s * 0.72f, center.y + s * 0.04f)
                lineTo(center.x + s * 0.80f, center.y - s * 0.46f)
                lineTo(center.x + s * 0.34f, center.y - s * 0.72f)
                quadraticTo(center.x, center.y - s * 0.42f, center.x - s * 0.34f, center.y - s * 0.72f)
                close()
            }
            drawPath(cuirass, outline, style = Stroke(3f))
            drawPath(cuirass, steelDark)
            // Center steel breastplate ridge & waist strap
            drawLine(steel, Offset(center.x, center.y - s * 0.44f), Offset(center.x, center.y + s * 0.66f), s * 0.16f, StrokeCap.Round)
            drawLine(brass, Offset(center.x - s * 0.48f, center.y + s * 0.30f), Offset(center.x + s * 0.48f, center.y + s * 0.30f), s * 0.12f, StrokeCap.Round)
            drawCircle(steel, s * 0.12f, Offset(center.x, center.y + s * 0.30f))
        }

        ItemSlot.GREAVES -> {
            // Paired steel armored leg greaves / boots
            for (dir in listOf(-1f, 1f)) {
                val lx = center.x + dir * s * 0.34f
                val boot = Path().apply {
                    moveTo(lx - s * 0.18f, center.y - s * 0.72f)
                    lineTo(lx + s * 0.18f, center.y - s * 0.72f)
                    lineTo(lx + s * 0.16f, center.y + s * 0.36f)
                    lineTo(lx + dir * s * 0.34f, center.y + s * 0.68f)
                    lineTo(lx - s * 0.18f, center.y + s * 0.68f)
                    close()
                }
                drawPath(boot, outline, style = Stroke(2.8f))
                drawPath(boot, steelDark)
                // Knee cop highlight
                drawCircle(steel, s * 0.16f, Offset(lx, center.y - s * 0.18f))
                drawLine(brass, Offset(lx - s * 0.18f, center.y - s * 0.56f), Offset(lx + s * 0.18f, center.y - s * 0.56f), s * 0.08f)
            }
        }

        ItemSlot.CONSUMABLE -> {
            when (item.consumableKind) {
                ConsumableKind.BANDAGE -> {
                    rotate(degrees = -18f, pivot = center) {
                        drawRoundRect(outline, Offset(center.x - s * 0.68f, center.y - s * 0.42f), Size(s * 1.36f, s * 0.84f), CornerRadius(s * 0.28f, s * 0.28f))
                        drawRoundRect(Color(0xFFDED4C1), Offset(center.x - s * 0.62f, center.y - s * 0.36f), Size(s * 1.24f, s * 0.72f), CornerRadius(s * 0.24f, s * 0.24f))
                        drawLine(Color(0xFFB39F82), Offset(center.x - s * 0.32f, center.y - s * 0.36f), Offset(center.x - s * 0.08f, center.y + s * 0.36f), 2f)
                        drawLine(Color(0xFFB39F82), Offset(center.x + s * 0.16f, center.y - s * 0.36f), Offset(center.x + s * 0.40f, center.y + s * 0.36f), 2f)
                        // Small crimson cross emblem
                        drawLine(Color(0xFFC93B3E), Offset(center.x - s * 0.18f, center.y), Offset(center.x + s * 0.18f, center.y), s * 0.15f, StrokeCap.Round)
                        drawLine(Color(0xFFC93B3E), Offset(center.x, center.y - s * 0.18f), Offset(center.x, center.y + s * 0.18f), s * 0.15f, StrokeCap.Round)
                    }
                }
                ConsumableKind.EMBER_FLASK -> {
                    // Round glass potion flask glowing with amber-crimson fire liquid
                    drawRect(outline, Offset(center.x - s * 0.24f, center.y - s * 0.84f), Size(s * 0.48f, s * 0.36f))
                    drawRect(Color(0xFF9E6B43), Offset(center.x - s * 0.18f, center.y - s * 0.88f), Size(s * 0.36f, s * 0.24f))
                    drawCircle(outline, s * 0.60f, Offset(center.x, center.y + s * 0.16f))
                    drawCircle(Color(0xFF281D1C), s * 0.54f, Offset(center.x, center.y + s * 0.16f))
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0xFFFFC15E), Color(0xFFD94A2B)),
                            center = Offset(center.x, center.y + s * 0.28f),
                            radius = s * 0.46f
                        ),
                        radius = s * 0.44f,
                        center = Offset(center.x, center.y + s * 0.20f)
                    )
                    drawCircle(Color.White.copy(alpha = 0.68f), s * 0.12f, Offset(center.x - s * 0.22f, center.y - s * 0.04f))
                }
                ConsumableKind.WHETSTONE, null -> {
                    rotate(degrees = -22f, pivot = center) {
                        val stone = Path().apply {
                            moveTo(center.x - s * 0.72f, center.y - s * 0.22f)
                            lineTo(center.x + s * 0.56f, center.y - s * 0.42f)
                            lineTo(center.x + s * 0.74f, center.y + s * 0.22f)
                            lineTo(center.x - s * 0.54f, center.y + s * 0.44f)
                            close()
                        }
                        drawPath(stone, outline, style = Stroke(3f))
                        drawPath(stone, Color(0xFF5D656B))
                        drawLine(Color(0xFF9EA8AE), Offset(center.x - s * 0.48f, center.y - s * 0.12f), Offset(center.x + s * 0.48f, center.y - s * 0.26f), s * 0.14f, StrokeCap.Round)
                        drawLine(Color.White.copy(alpha = 0.45f), Offset(center.x - s * 0.30f, center.y + s * 0.12f), Offset(center.x + s * 0.34f, center.y + s * 0.04f), 1.8f)
                    }
                }
            }
        }
    }
}
