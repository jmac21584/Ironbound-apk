package com.example.ui

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp
import com.example.data.EnchantmentType
import com.example.data.SkillNode
import com.example.data.WeaponArchetype
import com.example.game.Actor
import com.example.game.AiPhase
import com.example.game.AttackPhase
import com.example.game.DecalKind
import com.example.game.DungeonNpc
import com.example.game.EnemyArchetype
import com.example.game.EnemyTier
import com.example.game.EnemyVisualKind
import com.example.game.GameWorldState
import com.example.game.NpcKind
import com.example.game.ParticleKind
import com.example.game.PropKind
import com.example.game.RoomKind
import com.example.game.Vec2
import com.example.game.VisibilityShadowCaster
import com.example.game.WeaponAttackAnimations
import com.example.game.WorldProp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.random.Random

@Composable
fun DungeonCanvas(
    world: GameWorldState,
    modifier: Modifier = Modifier
) {
    val textPaint = remember {
        Paint().apply {
            isAntiAlias = true
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val viewScale = (minOf(w, h) / 460f).coerceIn(0.88f, 1.45f)

        val shakeX = if (world.shakeIntensity > 0.1f) {
            (sin(world.timeSec * 97f) * world.shakeIntensity)
        } else 0f
        val shakeY = if (world.shakeIntensity > 0.1f) {
            (cos(world.timeSec * 113f) * world.shakeIntensity)
        } else 0f

        val camX = world.cameraX + shakeX
        val camY = world.cameraY + shakeY
        val player = world.player

        // Deep subterranean stone void outside room bounds
        drawRect(Color(0xFF0A0807))

        withTransform({
            translate(w * 0.5f, h * 0.48f)
            scale(viewScale, viewScale, Offset.Zero)
            translate(-camX, -camY)
        }) {
            // 1. Stone floor rooms & flagstone grid
            for (r in world.floor.rooms) {
                val roomColor = when {
                    r.roomKind == RoomKind.SECRET -> Color(0xFF33261A)
                    r.roomKind == RoomKind.PUZZLE -> Color(0xFF21262B)
                    r.isCorridor -> Color(0xFF211D19)
                    else -> Color(0xFF27221E)
                }
                drawRect(
                    color = roomColor,
                    topLeft = Offset(r.x, r.y),
                    size = Size(r.w, r.h)
                )
                // Flagstone mortar grid lines
                val tile = 44f
                val startX = floor(r.x / tile) * tile
                val startY = floor(r.y / tile) * tile
                var gx = startX
                while (gx <= r.x + r.w) {
                    drawLine(
                        color = Color(0xFF191512),
                        start = Offset(gx, r.y),
                        end = Offset(gx, r.y + r.h),
                        strokeWidth = 1.6f
                    )
                    gx += tile
                }
                var gy = startY
                while (gy <= r.y + r.h) {
                    drawLine(
                        color = Color(0xFF191512),
                        start = Offset(r.x, gy),
                        end = Offset(r.x + r.w, gy),
                        strokeWidth = 1.6f
                    )
                    gy += tile
                }
                // Warm subtle stone rim near edges
                drawRect(
                    color = Color(0xFF3A322B),
                    topLeft = Offset(r.x, r.y),
                    size = Size(r.w, r.h),
                    style = Stroke(width = 2.5f)
                )
            }

            // 2. Floor decals (blood splatters & cracks)
            for (d in world.floor.decals) {
                when (d.kind) {
                    DecalKind.BLOOD -> {
                        drawCircle(
                            color = Color(0xFF5A1618).copy(alpha = d.alpha),
                            radius = d.radius,
                            center = Offset(d.x, d.y)
                        )
                        drawCircle(
                            color = Color(0xFF3E0E10).copy(alpha = d.alpha * 0.8f),
                            radius = d.radius * 0.55f,
                            center = Offset(d.x + cos(d.angle) * d.radius * 0.55f, d.y + sin(d.angle) * d.radius * 0.55f)
                        )
                    }
                    DecalKind.CRACK -> {
                        val ex = d.x + cos(d.angle) * d.radius
                        val ey = d.y + sin(d.angle) * d.radius
                        drawLine(Color(0xFF14110E), Offset(d.x, d.y), Offset(ex, ey), strokeWidth = 1.8f)
                        drawLine(
                            Color(0xFF14110E),
                            Offset((d.x + ex) * 0.5f, (d.y + ey) * 0.5f),
                            Offset((d.x + ex) * 0.5f + cos(d.angle + 0.9f) * d.radius * 0.45f, (d.y + ey) * 0.5f + sin(d.angle + 0.9f) * d.radius * 0.45f),
                            strokeWidth = 1.2f
                        )
                    }
                    DecalKind.SCORCH -> {
                        drawCircle(Color(0xFF0E0C0B).copy(alpha = 0.55f), d.radius, Offset(d.x, d.y))
                    }
                }
            }

            // 2b. Glowing arcane floor conduit lines connecting puzzle runes/plates to Runic Vault chest
            val propsById = world.floor.props.associateBy { it.id }
            for (prop in world.floor.props) {
                if (prop.kind != PropKind.PUZZLE_RUNE && prop.kind != PropKind.PUZZLE_PLATE) continue
                val chest = propsById[prop.linkedChestId] ?: continue
                val conduitColor = if (prop.puzzleActive) Color(0xFF6AD5FF) else Color(0xFF3B4854)
                drawLine(
                    color = if (prop.puzzleActive) conduitColor.copy(alpha = 0.42f) else conduitColor.copy(alpha = 0.5f),
                    start = Offset(prop.x, prop.y),
                    end = Offset(chest.x, chest.y),
                    strokeWidth = if (prop.puzzleActive) 8f else 4f,
                    cap = StrokeCap.Round
                )
                if (prop.puzzleActive) {
                    drawLine(
                        color = Color(0xFFD6F5FF).copy(alpha = 0.85f),
                        start = Offset(prop.x, prop.y),
                        end = Offset(chest.x, chest.y),
                        strokeWidth = 2.4f,
                        cap = StrokeCap.Round
                    )
                }
            }

            // 3. Stairs, Anvils, Chests, Crates, Pillars, Braziers, Secret Walls, Puzzle Runes/Plates
            val bossAlive = world.activeBoss != null
            val targetedId = world.interactPrompt?.targetId
            for (prop in world.floor.props) {
                val puzzleProgress = if (prop.isPuzzleChest) {
                    world.floor.puzzles.firstOrNull { it.roomId == prop.puzzleRoomId }?.progress ?: 0
                } else 0
                drawProp(prop, world.timeSec, bossAlive, prop.id == targetedId, puzzleProgress)
            }

            // 4. Wall segments (thick chamfered stone masonry bevel)
            for (seg in world.floor.walls) {
                drawLine(
                    color = Color(0xFF473E36),
                    start = Offset(seg.ax, seg.ay),
                    end = Offset(seg.bx, seg.by),
                    strokeWidth = 7f,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = Color(0xFF14110F),
                    start = Offset(seg.ax, seg.ay),
                    end = Offset(seg.bx, seg.by),
                    strokeWidth = 3f,
                    cap = StrokeCap.Round
                )
            }

            // 5. Ground loot — crisp real item models with rarity glow & active interact highlight ring
            for (loot in world.floor.groundLoot) {
                val bob = sin(loot.bobPhase) * 2.5f
                val glow = loot.item.rarity.color
                val isTargeted = loot.id == targetedId
                val center = Offset(loot.x, loot.y + bob)

                // Ground shadow
                drawOval(
                    color = Color(0x88000000),
                    topLeft = Offset(loot.x - 13f, loot.y + 6f),
                    size = Size(26f, 10f)
                )

                // Rarity ambient light halo
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(glow.copy(alpha = if (isTargeted) 0.58f else 0.42f), Color.Transparent),
                        center = center,
                        radius = if (isTargeted) 30f else 24f
                    ),
                    radius = if (isTargeted) 30f else 24f,
                    center = center
                )

                // Pulsing targeting ring when player is in pickup range
                if (isTargeted) {
                    val pulse = 0.65f + 0.35f * sin(world.timeSec * 8f)
                    drawCircle(
                        color = glow.copy(alpha = pulse),
                        radius = 19f,
                        center = center,
                        style = Stroke(width = 2.2f)
                    )
                }

                // Soft dark disc backing keeps intricate steel blades crisp on rough flagstones
                drawCircle(
                    color = Color(0x99120F0C),
                    radius = 13.5f,
                    center = center
                )
                drawCircle(
                    color = glow.copy(alpha = 0.72f),
                    radius = 13.5f,
                    center = center,
                    style = Stroke(width = 1.4f)
                )

                // Actual weapon / armor / shield / consumable silhouette!
                drawItemModel(item = loot.item, center = center, radius = 12.2f, isGround = true)

                // Enchanted / Epic+ shimmer glint orbiting subtly
                if (loot.item.rarity.ordinal >= 2 || loot.item.enchantment != EnchantmentType.NONE) {
                    val a = world.timeSec * 3.0f + loot.bobPhase
                    val sparkleColor = if (loot.item.enchantment != EnchantmentType.NONE) loot.item.enchantment.color else glow
                    drawCircle(
                        color = Color.White.copy(alpha = 0.85f),
                        radius = 1.8f,
                        center = center + Offset(cos(a) * 14f, sin(a) * 14f)
                    )
                    drawCircle(
                        color = sparkleColor.copy(alpha = 0.5f),
                        radius = 3.8f,
                        center = center + Offset(cos(a) * 14f, sin(a) * 14f)
                    )
                }
            }

            // 5b. Random Wandering Dungeon NPCs (Trader & Apothecary)
            for (npc in world.floor.npcs) {
                drawDungeonNpc(npc, world.timeSec, npc.id == targetedId, textPaint)
            }

            // 6. Enemies (rendered under player for clear combat readability)
            for (e in world.enemies) {
                if (e.isAlive) {
                    drawActor(e, world.timeSec)
                }
            }

            // 7. Player actor
            if (player.isAlive) {
                drawActor(player, world.timeSec)
            }

            // 8. Combat particles (sparks, blood droplets, embers, dust, shockwave rings)
            for (pt in world.particles) {
                val alpha = (pt.life / pt.maxLife).coerceIn(0f, 1f)
                if (pt.kind == ParticleKind.SHOCKWAVE) {
                    val progress = 1f - alpha
                    val rad = pt.size + progress * 98f
                    drawCircle(
                        color = Color(0xFFFF683B).copy(alpha = alpha * 0.8f),
                        radius = rad,
                        center = Offset(pt.x, pt.y),
                        style = Stroke(width = 4.5f * alpha + 1.5f)
                    )
                } else {
                    val c = when (pt.kind) {
                        ParticleKind.SPARK -> Color(0xFFFFD180).copy(alpha = alpha)
                        ParticleKind.EMBER -> Color(0xFFFF823A).copy(alpha = alpha * 0.9f)
                        ParticleKind.BLOOD -> Color(0xFFBA2C2E).copy(alpha = alpha)
                        ParticleKind.DUST -> Color(0xFF9C9082).copy(alpha = alpha * 0.65f)
                        ParticleKind.SHARD -> Color(0xFFF2B665).copy(alpha = alpha)
                        ParticleKind.SHOCKWAVE -> Color.Transparent
                    }
                    drawCircle(c, pt.size, Offset(pt.x, pt.y))
                }
            }

            // 9. Warm additive torchlight glow pools from braziers & player
            val flicker = 1f + sin(world.timeSec * 14f) * 0.032f + cos(world.timeSec * 23f) * 0.018f
            val playerTorchRadius = 320f * flicker
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x38F2A654), Color(0x14D98A3C), Color.Transparent),
                    center = Offset(player.x, player.y),
                    radius = playerTorchRadius
                ),
                radius = playerTorchRadius,
                center = Offset(player.x, player.y)
            )
            for (b in world.floor.props) {
                if (b.kind != PropKind.BRAZIER) continue
                val distSq = (b.x - camX) * (b.x - camX) + (b.y - camY) * (b.y - camY)
                if (distSq > 700f * 700f) continue
                val bf = 1f + sin(world.timeSec * 12f + b.x * 0.1f) * 0.06f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x52FF9A3C), Color(0x1FD9742B), Color.Transparent),
                        center = Offset(b.x, b.y),
                        radius = 155f * bf
                    ),
                    radius = 155f * bf,
                    center = Offset(b.x, b.y)
                )
            }

            // 10. Dynamic raycast shadows! Darkness mask punched open by player torch visibility polygon
            val visPoly = VisibilityShadowCaster.computeVisibilityPolygon(
                originX = player.x,
                originY = player.y,
                radius = playerTorchRadius,
                allWalls = world.floor.walls
            )
            if (visPoly.size >= 3) {
                val shadowPath = Path().apply {
                    fillType = PathFillType.EvenOdd
                    addRect(Rect(camX - 1000f, camY - 1000f, camX + 1000f, camY + 1000f))
                    moveTo(visPoly[0].x, visPoly[0].y)
                    for (i in 1 until visPoly.size) {
                        lineTo(visPoly[i].x, visPoly[i].y)
                    }
                    close()
                }
                drawPath(
                    path = shadowPath,
                    color = Color(0xBE090706)
                )
            }

            // Eerie glowing monster eyes piercing through torchlight shadows (close-to-mid range horror!)
            for (e in world.enemies) {
                if (!e.isAlive) continue
                val dx = e.x - player.x
                val dy = e.y - player.y
                val distSq = dx * dx + dy * dy
                if (distSq > 470f * 470f) continue
                val eyeColor = enemyEyeColor(e)
                if (eyeColor != Color.Transparent) {
                    val f = e.facingAngle
                    val fwdX = cos(f) * (e.radius * 0.30f)
                    val fwdY = sin(f) * (e.radius * 0.30f)
                    val sideX = -sin(f) * (e.radius * 0.20f)
                    val sideY = cos(f) * (e.radius * 0.20f)
                    val eyeR = if (e.isBoss) 3.4f else 2.2f
                    val glowR = if (e.isBoss) 11f else 6.5f
                    val leftEye = Offset(e.x + fwdX + sideX, e.y + fwdY + sideY)
                    val rightEye = Offset(e.x + fwdX - sideX, e.y + fwdY - sideY)
                    drawCircle(eyeColor.copy(alpha = 0.38f), glowR, leftEye)
                    drawCircle(eyeColor.copy(alpha = 0.38f), glowR, rightEye)
                    drawCircle(eyeColor, eyeR, leftEye)
                    drawCircle(eyeColor, eyeR, rightEye)
                }
            }

            // Soft vignette rim inside torch cone so light fades organically into darkness
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.Transparent, Color.Transparent, Color(0xA6080605)),
                    center = Offset(player.x, player.y),
                    radius = playerTorchRadius * 1.02f
                ),
                radius = playerTorchRadius * 1.02f,
                center = Offset(player.x, player.y)
            )

            // 11. Floating combat damage / PARRY / DOWN callouts
            for (f in world.floatingNumbers) {
                val alpha = ((f.life / f.maxLife) * 255f).toInt().coerceIn(0, 255)
                textPaint.color = f.colorArgb.toInt()
                textPaint.alpha = alpha
                textPaint.textSize = if (f.isCritical) 17f else 13.5f
                drawContext.canvas.nativeCanvas.drawText(f.text, f.x, f.y, textPaint)
            }
        }

        // Subtle atmospheric corner vignette on viewport edge
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(Color.Transparent, Color.Transparent, Color(0x88070605)),
                center = Offset(w * 0.5f, h * 0.48f),
                radius = maxOf(w, h) * 0.72f
            )
        )

        // Compact corner minimap radar (top-right safe area below HUD strip)
        val mapSize = 86.dp.toPx()
        val mapTop = 94.dp.toPx()
        val mapRightPad = 14.dp.toPx()
        drawMinimap(world, w - mapSize - mapRightPad, mapTop, mapSize)
    }
}

private fun DrawScope.drawProp(
    prop: WorldProp,
    timeSec: Float,
    bossAlive: Boolean,
    isTargeted: Boolean,
    puzzleProgress: Int = 0
) {
    when (prop.kind) {
        PropKind.PILLAR -> {
            val h = prop.radius
            drawRect(
                color = Color(0xFF0E0B09),
                topLeft = Offset(prop.x - h + 4f, prop.y - h + 4f),
                size = Size(h * 2f, h * 2f)
            )
            drawRect(
                color = Color(0xFF3E362F),
                topLeft = Offset(prop.x - h, prop.y - h),
                size = Size(h * 2f, h * 2f)
            )
            drawRect(
                color = Color(0xFF5A4F45),
                topLeft = Offset(prop.x - h + 3f, prop.y - h + 3f),
                size = Size(h * 2f - 6f, h * 2f - 6f),
                style = Stroke(width = 2f)
            )
        }
        PropKind.CRATE -> {
            if (prop.isOpen) return
            val s = prop.radius * 1.85f
            drawRect(Color(0xFF100D0B), Offset(prop.x - s * 0.5f + 3f, prop.y - s * 0.5f + 3f), Size(s, s))
            drawRect(Color(0xFF5C422B), Offset(prop.x - s * 0.5f, prop.y - s * 0.5f), Size(s, s))
            drawLine(Color(0xFF3D2A1A), Offset(prop.x - s * 0.5f, prop.y - s * 0.16f), Offset(prop.x + s * 0.5f, prop.y - s * 0.16f), 1.4f)
            drawLine(Color(0xFF3D2A1A), Offset(prop.x - s * 0.5f, prop.y + s * 0.18f), Offset(prop.x + s * 0.5f, prop.y + s * 0.18f), 1.4f)
            drawLine(Color(0xFF3A2818), Offset(prop.x - s * 0.5f, prop.y - s * 0.5f), Offset(prop.x + s * 0.5f, prop.y + s * 0.5f), 2f)
            drawRect(Color(0xFF2B1C10), Offset(prop.x - s * 0.5f, prop.y - s * 0.5f), Size(s, s), style = Stroke(2.2f))
        }
        PropKind.BRAZIER -> {
            val flick = sin(timeSec * 16f + prop.x) * 2f
            drawCircle(Color(0xFF1A1714), prop.radius, Offset(prop.x, prop.y))
            drawCircle(Color(0xFF473F37), prop.radius, Offset(prop.x, prop.y), style = Stroke(2.2f))
            drawCircle(Color(0xFFE06D2B), prop.radius * 0.58f + flick * 0.25f, Offset(prop.x, prop.y))
            drawCircle(Color(0xFFFFD180), prop.radius * 0.30f + flick * 0.15f, Offset(prop.x, prop.y))
        }
        PropKind.ANVIL -> {
            val c = Offset(prop.x, prop.y)
            val pulse = 0.26f + 0.10f * sin(timeSec * 4.5f)
            // Warm smithing glow halo & pulsing interact highlight ring
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFFFF9838).copy(alpha = if (isTargeted) 0.45f else pulse), Color.Transparent),
                    center = c,
                    radius = if (isTargeted) 38f else 32f
                ),
                radius = if (isTargeted) 38f else 32f,
                center = c
            )
            if (isTargeted) {
                drawCircle(Color(0xFFF2B665).copy(alpha = 0.78f), 27f, c, style = Stroke(2.2f))
            }
            // Ground shadow
            drawOval(Color(0x99000000), Offset(prop.x - 21f, prop.y - 10f), Size(44f, 30f))

            // Round oak chopping stump base beneath anvil
            drawCircle(Color(0xFF3E2918), 18f, Offset(prop.x, prop.y + 4f))
            drawCircle(Color(0xFF5A3D25), 14f, Offset(prop.x, prop.y + 3f))
            drawCircle(Color(0xFF21150C), 18f, Offset(prop.x, prop.y + 4f), style = Stroke(2f))
            // Iron retaining band around stump
            drawArc(
                color = Color(0xFF4F5459),
                startAngle = 20f,
                sweepAngle = 140f,
                useCenter = false,
                topLeft = Offset(prop.x - 18f, prop.y - 13f),
                size = Size(36f, 34f),
                style = Stroke(width = 2.4f)
            )

            // Classic Blacksmith's Horned Steel Anvil silhouette (flat heel left, waist, tapered horn right)
            val anvilPath = Path().apply {
                moveTo(prop.x - 17f, prop.y - 6f)  // back heel top-left
                lineTo(prop.x + 8f, prop.y - 6f)   // flat anvil face top-right
                lineTo(prop.x + 22f, prop.y - 1f)  // tapered pointed horn tip!
                lineTo(prop.x + 8f, prop.y + 5f)   // horn underside
                lineTo(prop.x - 15f, prop.y + 5f)  // heel bottom
                lineTo(prop.x - 17f, prop.y + 2f)  // heel corner
                close()
            }
            drawPath(anvilPath, Color(0xFF141210), style = Stroke(3.6f))
            drawPath(anvilPath, Color(0xFF525860))
            // Bright hammered steel working face bevel on top
            drawRoundRect(
                color = Color(0xFF9EA6AD),
                topLeft = Offset(prop.x - 15f, prop.y - 5f),
                size = Size(22f, 6.5f),
                cornerRadius = CornerRadius(1.5f, 1.5f)
            )
            // Specular edge glint along face & horn
            drawLine(Color(0xFFE0E6EB), Offset(prop.x - 14f, prop.y - 3.5f), Offset(prop.x + 7f, prop.y - 3.5f), 1.6f)
            drawLine(Color(0xFFC4CCD2), Offset(prop.x + 8f, prop.y - 3f), Offset(prop.x + 19f, prop.y - 1f), 1.5f, StrokeCap.Round)
            // Dark square hardy hole on heel
            drawRect(Color(0xFF161312), Offset(prop.x - 13f, prop.y - 3f), Size(4f, 4f))

            // Resting blacksmith hammer lying diagonally across stump edge
            drawLine(Color(0xFF14100D), Offset(prop.x - 12f, prop.y + 15f), Offset(prop.x + 6f, prop.y + 8f), 4.6f, StrokeCap.Round)
            drawLine(Color(0xFF8A5A32), Offset(prop.x - 12f, prop.y + 15f), Offset(prop.x + 6f, prop.y + 8f), 2.8f, StrokeCap.Round)
            rotate(degrees = -22f, pivot = Offset(prop.x + 7f, prop.y + 8f)) {
                drawRoundRect(Color(0xFF211E1C), Offset(prop.x + 3.5f, prop.y + 2f), Size(7f, 12f), CornerRadius(1.5f, 1.5f))
                drawRoundRect(Color(0xFF8C949B), Offset(prop.x + 4.5f, prop.y + 3f), Size(5f, 10f), CornerRadius(1f, 1f))
            }
            // Tiny glowing ember forge spark pulsing on anvil face
            drawCircle(Color(0xFFFFB74D).copy(alpha = 0.6f + 0.4f * sin(timeSec * 9f)), 2.2f, Offset(prop.x - 2f, prop.y - 1f))
        }
        PropKind.CHEST -> {
            val c = Offset(prop.x, prop.y)
            if (!prop.isOpen) {
                val glowAlpha = if (isTargeted) 0.56f else (0.30f + 0.12f * sin(timeSec * 3.8f))
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFFE8B04B).copy(alpha = glowAlpha), Color.Transparent),
                        center = c,
                        radius = if (isTargeted) 40f else 33f
                    ),
                    radius = if (isTargeted) 40f else 33f,
                    center = c
                )
                if (isTargeted) {
                    drawCircle(Color(0xFFF2C265).copy(alpha = 0.85f), 27f, c, style = Stroke(2.2f))
                }
            }
            // Contact shadow
            drawOval(Color(0x99000000), Offset(prop.x - 20f, prop.y - 10f), Size(42f, 28f))

            if (prop.isOpen) {
                // OPENED chest — flipped-back dark lid + shadowy empty interior
                drawRoundRect(Color(0xFF120D09), Offset(prop.x - 19f, prop.y - 20f), Size(38f, 14f), CornerRadius(3f, 3f))
                drawRoundRect(Color(0xFF3E291A), Offset(prop.x - 17f, prop.y - 18f), Size(34f, 10f), CornerRadius(2f, 2f))
                // Base box with dark interior cavity
                drawRoundRect(Color(0xFF140F0B), Offset(prop.x - 18f, prop.y - 8f), Size(36f, 22f), CornerRadius(3f, 3f))
                drawRoundRect(Color(0xFF422C1C), Offset(prop.x - 16f, prop.y - 6f), Size(32f, 18f), CornerRadius(2f, 2f))
                drawRect(Color(0xFF140E0A), Offset(prop.x - 13f, prop.y - 3f), Size(26f, 10f))
                // Muted iron side bands
                drawLine(Color(0xFF635B52), Offset(prop.x - 11f, prop.y - 6f), Offset(prop.x - 11f, prop.y + 12f), 2.6f)
                drawLine(Color(0xFF635B52), Offset(prop.x + 11f, prop.y - 6f), Offset(prop.x + 11f, prop.y + 12f), 2.6f)
            } else {
                // CLOSED Relic Chest — heavy oak planks, domed steel-banded lid, brass lock & rivets!
                drawRoundRect(Color(0xFF120D09), Offset(prop.x - 20f, prop.y - 15f), Size(40f, 30f), CornerRadius(4f, 4f))
                // Rich oak chest body
                drawRoundRect(Color(0xFF6E4726), Offset(prop.x - 18f, prop.y - 13f), Size(36f, 26f), CornerRadius(3f, 3f))
                // Curved domed lid sheen across upper half
                drawRoundRect(Color(0xFF8A5A32), Offset(prop.x - 18f, prop.y - 13f), Size(36f, 13f), CornerRadius(3f, 3f))
                drawLine(Color(0xFFB57C47), Offset(prop.x - 15f, prop.y - 10f), Offset(prop.x + 15f, prop.y - 10f), 2.2f, StrokeCap.Round)
                // Horizontal plank & lid seam
                drawLine(Color(0xFF2B190C), Offset(prop.x - 18f, prop.y + 1f), Offset(prop.x + 18f, prop.y + 1f), 2.6f)
                drawLine(Color(0xFF3E2614), Offset(prop.x - 18f, prop.y + 7f), Offset(prop.x + 18f, prop.y + 7f), 1.4f)

                // Forged vertical iron/brass binding straps
                for (sx in listOf(prop.x - 11f, prop.x + 11f)) {
                    drawLine(Color(0xFF3B352F), Offset(sx, prop.y - 13f), Offset(sx, prop.y + 13f), 4.6f)
                    drawLine(Color(0xFFD9A74E), Offset(sx, prop.y - 13f), Offset(sx, prop.y + 13f), 2.4f)
                    // Corner rivets
                    drawCircle(Color(0xFFFFE09A), 1.5f, Offset(sx, prop.y - 8f))
                    drawCircle(Color(0xFFFFE09A), 1.5f, Offset(sx, prop.y + 8f))
                }
                // Brass chest outer border
                drawRoundRect(Color(0xFFD9A74E), Offset(prop.x - 18f, prop.y - 13f), Size(36f, 26f), CornerRadius(3f, 3f), style = Stroke(2f))
                // Prominent front brass lock plate + dark keyhole
                val bodyTrim = when {
                    prop.isPuzzleChest -> if (prop.isLocked) Color(0xFF6AD5FF) else Color(0xFFA8F0FF)
                    prop.isSecretChest -> Color(0xFFFFCF6E)
                    else -> Color(0xFFD9A74E)
                }
                if (prop.isPuzzleChest || prop.isSecretChest) {
                    drawRoundRect(
                        bodyTrim.copy(alpha = 0.85f),
                        Offset(prop.x - 19f, prop.y - 14f),
                        Size(38f, 28f),
                        CornerRadius(3.5f, 3.5f),
                        style = Stroke(2.4f)
                    )
                }
                drawRoundRect(Color(0xFF1A130C), Offset(prop.x - 5.5f, prop.y - 3.5f), Size(11f, 11f), CornerRadius(2f, 2f))
                drawRoundRect(bodyTrim, Offset(prop.x - 4.5f, prop.y - 2.5f), Size(9f, 9f), CornerRadius(1.5f, 1.5f))
                drawCircle(Color(0xFF1F160E), 1.8f, Offset(prop.x, prop.y + 1f))
                drawLine(Color(0xFF1F160E), Offset(prop.x, prop.y + 1f), Offset(prop.x, prop.y + 4.8f), 1.6f)

                // Live 3-dot rune lock indicator above Runic Vault Chest
                if (prop.isPuzzleChest && prop.isLocked) {
                    val shieldPulse = 0.55f + 0.3f * sin(timeSec * 6f)
                    drawCircle(
                        Color(0xFF6AD5FF).copy(alpha = shieldPulse),
                        28f,
                        Offset(prop.x, prop.y),
                        style = Stroke(2.2f)
                    )
                    for (dot in 0 until 3) {
                        val dx = (dot - 1) * 9f
                        val lit = dot < puzzleProgress
                        drawCircle(
                            color = if (lit) Color(0xFF6AD5FF) else Color(0xFF1C232A),
                            radius = 3.2f,
                            center = Offset(prop.x + dx, prop.y - 21f)
                        )
                        drawCircle(
                            color = Color(0xFF6AD5FF).copy(alpha = 0.8f),
                            radius = 3.2f,
                            center = Offset(prop.x + dx, prop.y - 21f),
                            style = Stroke(1f)
                        )
                    }
                }
            }
        }
        PropKind.SECRET_WALL -> {
            if (prop.isOpen) {
                // Rubble chips along the breached doorway
                drawCircle(Color(0xFF473E36).copy(alpha = 0.6f), 5f, Offset(prop.x - 16f, prop.y - 8f))
                drawCircle(Color(0xFF3E362F).copy(alpha = 0.6f), 4f, Offset(prop.x + 15f, prop.y + 7f))
                drawCircle(Color(0xFF5A4F45).copy(alpha = 0.5f), 3.5f, Offset(prop.x - 6f, prop.y + 12f))
                return
            }
            val c = Offset(prop.x, prop.y)
            val w = if (prop.isHorizontal) 86f else 18f
            val h = if (prop.isHorizontal) 18f else 86f
            // Subtle warm amber draft glow peeking through cracks!
            val crackPulse = 0.35f + 0.2f * sin(timeSec * 4.2f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFFF2B665).copy(alpha = if (isTargeted) 0.45f else crackPulse * 0.6f), Color.Transparent),
                    center = c,
                    radius = 44f
                ),
                radius = 44f,
                center = c
            )
            if (isTargeted) {
                drawRoundRect(
                    Color(0xFFF2B665).copy(alpha = 0.85f),
                    Offset(prop.x - w * 0.5f - 4f, prop.y - h * 0.5f - 4f),
                    Size(w + 8f, h + 8f),
                    CornerRadius(4f, 4f),
                    style = Stroke(2.2f)
                )
            }
            // Cracked masonry barrier slab
            drawRoundRect(Color(0xFF14110F), Offset(prop.x - w * 0.5f - 1f, prop.y - h * 0.5f - 1f), Size(w + 2f, h + 2f), CornerRadius(3f, 3f))
            drawRoundRect(Color(0xFF594D41), Offset(prop.x - w * 0.5f, prop.y - h * 0.5f), Size(w, h), CornerRadius(2f, 2f))
            // Glowing jagged fracture cracks hinting that it can be broken!
            val crackColor = Color(0xFFF2C265).copy(alpha = 0.65f + 0.3f * sin(timeSec * 5f))
            if (prop.isHorizontal) {
                drawLine(Color(0xFF1C1612), Offset(prop.x - 18f, prop.y - 7f), Offset(prop.x - 4f, prop.y + 6f), 2.4f)
                drawLine(Color(0xFF1C1612), Offset(prop.x + 8f, prop.y - 7f), Offset(prop.x + 18f, prop.y + 6f), 2.4f)
                drawLine(crackColor, Offset(prop.x - 16f, prop.y - 5f), Offset(prop.x - 2f, prop.y + 4f), 1.4f)
                drawLine(crackColor, Offset(prop.x - 2f, prop.y + 4f), Offset(prop.x + 10f, prop.y - 3f), 1.4f)
                drawLine(crackColor, Offset(prop.x + 10f, prop.y - 3f), Offset(prop.x + 20f, prop.y + 4f), 1.4f)
            } else {
                drawLine(Color(0xFF1C1612), Offset(prop.x - 7f, prop.y - 18f), Offset(prop.x + 6f, prop.y - 4f), 2.4f)
                drawLine(Color(0xFF1C1612), Offset(prop.x - 7f, prop.y + 8f), Offset(prop.x + 6f, prop.y + 18f), 2.4f)
                drawLine(crackColor, Offset(prop.x - 5f, prop.y - 16f), Offset(prop.x + 4f, prop.y - 2f), 1.4f)
                drawLine(crackColor, Offset(prop.x + 4f, prop.y - 2f), Offset(prop.x - 3f, prop.y + 10f), 1.4f)
                drawLine(crackColor, Offset(prop.x - 3f, prop.y + 10f), Offset(prop.x + 4f, prop.y + 20f), 1.4f)
            }
        }
        PropKind.PUZZLE_RUNE -> {
            val c = Offset(prop.x, prop.y)
            val active = prop.puzzleActive
            val runeColor = if (active) Color(0xFF6AD5FF) else Color(0xFFE0B462)
            val glowAlpha = if (active) 0.55f else (0.24f + 0.1f * sin(timeSec * 4.5f + prop.puzzleIndex))
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(runeColor.copy(alpha = glowAlpha), Color.Transparent),
                    center = c,
                    radius = if (active) 36f else 28f
                ),
                radius = if (active) 36f else 28f,
                center = c
            )
            if (isTargeted && !active) {
                drawCircle(runeColor.copy(alpha = 0.85f), 23f, c, style = Stroke(2.2f))
            }
            // Carved stone pedestal base
            drawCircle(Color(0xFF12100E), 16f, c)
            drawCircle(if (active) Color(0xFF284252) else Color(0xFF3A3530), 14f, c)
            drawCircle(runeColor.copy(alpha = 0.85f), 14f, c, style = Stroke(2f))
            // 1, 2, or 3 glowing order diamonds indicating exact sequence I -> II -> III!
            val count = prop.puzzleIndex.coerceIn(1, 3)
            for (k in 0 until count) {
                val ox = (k - (count - 1) * 0.5f) * 7.5f
                val dc = Offset(prop.x + ox, prop.y)
                drawCircle(if (active) Color(0xFFD9FAFF) else runeColor, 2.7f, dc)
            }
        }
        PropKind.PUZZLE_PLATE -> {
            val c = Offset(prop.x, prop.y)
            val active = prop.puzzleActive
            val plateColor = if (active) Color(0xFF6AD5FF) else Color(0xFF8C7A65)
            // Floor stone pressure seal
            drawCircle(Color(0xFF161311), prop.radius + 2f, c)
            drawCircle(if (active) Color(0xFF1F3B4A) else Color(0xFF2E2A26), prop.radius, c)
            drawCircle(plateColor.copy(alpha = if (active) 0.95f else 0.65f), prop.radius, c, style = Stroke(2.4f))
            drawCircle(plateColor.copy(alpha = if (active) 0.6f else 0.25f), prop.radius * 0.56f, c, style = Stroke(1.8f))
            // Timer ring draining cleanly on active timed pressure plates
            if (active && prop.puzzleTimer < 100f) {
                val frac = (prop.puzzleTimer / 14f).coerceIn(0f, 1f)
                drawArc(
                    color = Color(0xFFBFF4FF),
                    startAngle = -90f,
                    sweepAngle = 360f * frac,
                    useCenter = false,
                    topLeft = Offset(prop.x - prop.radius - 4f, prop.y - prop.radius - 4f),
                    size = Size((prop.radius + 4f) * 2f, (prop.radius + 4f) * 2f),
                    style = Stroke(width = 3f, cap = StrokeCap.Round)
                )
            }
        }
        PropKind.NPC -> Unit
        PropKind.STAIRS -> {
            val pulse = 0.25f + 0.14f * sin(timeSec * 3.5f)
            val glowColor = if (bossAlive) Color(0xFFC93838) else Color(0xFFD98A3C)
            drawCircle(glowColor.copy(alpha = pulse), 38f, Offset(prop.x, prop.y))
            if (isTargeted) {
                drawCircle(glowColor.copy(alpha = 0.85f), 34f, Offset(prop.x, prop.y), style = Stroke(2.4f))
            }
            drawRect(Color(0xFF110F0D), Offset(prop.x - 24f, prop.y - 24f), Size(48f, 48f))
            drawRect(glowColor.copy(alpha = 0.85f), Offset(prop.x - 24f, prop.y - 24f), Size(48f, 48f), style = Stroke(3f))
            for (s in 0..3) {
                drawLine(
                    Color(0xFF473E35).copy(alpha = 1f - s * 0.2f),
                    Offset(prop.x - 22f, prop.y - 16f + s * 10f),
                    Offset(prop.x + 22f, prop.y - 16f + s * 10f),
                    strokeWidth = 3f
                )
            }
            if (bossAlive) {
                // Iron & blood-rune cross-seal locking the descent until floor boss dies
                drawLine(Color(0xFFE04B4B), Offset(prop.x - 20f, prop.y - 20f), Offset(prop.x + 20f, prop.y + 20f), 4f, StrokeCap.Round)
                drawLine(Color(0xFFE04B4B), Offset(prop.x + 20f, prop.y - 20f), Offset(prop.x - 20f, prop.y + 20f), 4f, StrokeCap.Round)
                drawCircle(Color(0xFFFF6E6E), 5f, Offset(prop.x, prop.y))
            }
        }
    }
}

private fun DrawScope.drawDungeonNpc(
    npc: DungeonNpc,
    timeSec: Float,
    isTargeted: Boolean,
    textPaint: Paint
) {
    val c = Offset(npc.x, npc.y)
    val accent = Color(npc.kind.accentArgb)
    val bob = sin(timeSec * 2.4f + npc.x) * 1.4f
    val bodyC = Offset(npc.x, npc.y + bob)

    // Warm merchant lantern halo
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(accent.copy(alpha = if (isTargeted) 0.45f else 0.24f), Color.Transparent),
            center = c,
            radius = if (isTargeted) 48f else 38f
        ),
        radius = if (isTargeted) 48f else 38f,
        center = c
    )
    if (isTargeted) {
        drawCircle(accent.copy(alpha = 0.85f), 25f, c, style = Stroke(2.2f))
    }

    // Contact shadow
    drawOval(Color(0x90000000), Offset(npc.x - 16f, npc.y - 8f), Size(32f, 22f))

    if (npc.kind == NpcKind.TRADER) {
        // Broad canvas pack on merchant's back + oiled cloak shoulders + brass lantern
        drawRoundRect(Color(0xFF140F0B), Offset(bodyC.x - 16f, bodyC.y - 10f), Size(32f, 20f), CornerRadius(6f, 6f))
        drawRoundRect(Color(0xFF6B4E31), Offset(bodyC.x - 14f, bodyC.y - 8f), Size(28f, 16f), CornerRadius(5f, 5f))
        drawLine(Color(0xFFD9A74E), Offset(bodyC.x - 8f, bodyC.y - 8f), Offset(bodyC.x - 8f, bodyC.y + 8f), 2.2f)
        drawLine(Color(0xFFD9A74E), Offset(bodyC.x + 8f, bodyC.y - 8f), Offset(bodyC.x + 8f, bodyC.y + 8f), 2.2f)
        // Hooded head
        drawCircle(Color(0xFF3E352D), 10f, bodyC)
        drawCircle(accent.copy(alpha = 0.85f), 10f, bodyC, style = Stroke(1.6f))
        // Glowing warm lantern at side
        drawCircle(Color(0xFFFFD885), 4.2f, Offset(bodyC.x + 15f, bodyC.y + 4f))
    } else {
        // Apothecary hooded green-dark cloak + potion satchel + staff with glowing glass vial
        drawOval(Color(0xFF1A2922), Offset(bodyC.x - 15f, bodyC.y - 11f), Size(30f, 22f))
        drawOval(accent.copy(alpha = 0.7f), Offset(bodyC.x - 15f, bodyC.y - 11f), Size(30f, 22f), style = Stroke(1.6f))
        // Tiny glowing green & crimson flasks on belt
        drawCircle(Color(0xFF6CD48B), 3.6f, Offset(bodyC.x - 11f, bodyC.y + 6f))
        drawCircle(Color(0xFFE05252), 3.4f, Offset(bodyC.x + 10f, bodyC.y + 6f))
        // Hooded head
        drawCircle(Color(0xFF283A31), 10f, bodyC)
        drawCircle(Color(0xFF9DF0B8), 10f, bodyC, style = Stroke(1.5f))
        // Apothecary phial hanging beside shoulder
        drawCircle(Color(0xFFB5FFCD), 3.8f, Offset(bodyC.x + 15f, bodyC.y - 5f))
    }

    // Floating compact role tag when player approaches
    textPaint.color = npc.kind.accentArgb.toInt()
    textPaint.alpha = if (isTargeted) 255 else 190
    textPaint.textSize = 10.5f
    drawContext.canvas.nativeCanvas.drawText(
        if (npc.kind == NpcKind.TRADER) "TRADER" else "POTIONS",
        npc.x,
        npc.y - 22f,
        textPaint
    )
}

private fun DrawScope.drawActor(actor: Actor, timeSec: Float) {
    val isPlayer = actor.isPlayer

    // Swing arc ribbon trail (sweet-spot visual readout)
    val trail = actor.trail
    if (trail.size >= 2) {
        val enchant = actor.weapon?.enchantment ?: EnchantmentType.NONE
        val trailBaseColor = when {
            enchant != EnchantmentType.NONE -> enchant.color
            !isPlayer -> Color(0xFFC94446)
            else -> actor.weapon?.rarity?.color ?: Color(0xFFF2B665)
        }
        for (i in 1 until trail.size) {
            val prev = trail[i - 1]
            val curr = trail[i]
            val alpha = curr.life * curr.speedNorm * (if (isPlayer) 0.58f else 0.42f)
            val quad = Path().apply {
                moveTo(prev.baseX, prev.baseY)
                lineTo(prev.tipX, prev.tipY)
                lineTo(curr.tipX, curr.tipY)
                lineTo(curr.baseX, curr.baseY)
                close()
            }
            drawPath(quad, color = trailBaseColor.copy(alpha = alpha))
        }
    }

    // Active Warrior Skill VFX (Whirlwind Cyclone, Breaker Lunge Lance, Earth Shatter Wave)
    val activeSkill = actor.activeSkillKind
    if (isPlayer && activeSkill != null) {
        val c = Offset(actor.x, actor.y)
        when (activeSkill) {
            SkillNode.WHIRLWIND_CLEAVE -> {
                val r = actor.weaponLength() + 38f
                val spinDeg = (actor.activeSkillTimer * 960f) % 360f
                drawCircle(
                    color = Color(0x28D14F5A),
                    radius = r,
                    center = c
                )
                drawArc(
                    color = Color(0xE8F2B665),
                    startAngle = spinDeg,
                    sweepAngle = 150f,
                    useCenter = false,
                    topLeft = Offset(c.x - r, c.y - r),
                    size = Size(r * 2f, r * 2f),
                    style = Stroke(width = 8f, cap = StrokeCap.Round)
                )
                drawArc(
                    color = Color(0xE8D14F5A),
                    startAngle = spinDeg + 180f,
                    sweepAngle = 150f,
                    useCenter = false,
                    topLeft = Offset(c.x - r, c.y - r),
                    size = Size(r * 2f, r * 2f),
                    style = Stroke(width = 8f, cap = StrokeCap.Round)
                )
            }
            SkillNode.VAULTING_LUNGE -> {
                val dx = cos(actor.attackBaseAngle)
                val dy = sin(actor.attackBaseAngle)
                val start = Offset(actor.x - dx * 20f, actor.y - dy * 20f)
                val end = Offset(actor.x + dx * (actor.weaponLength() + 44f), actor.y + dy * (actor.weaponLength() + 44f))
                drawLine(Color(0xAAF2B665), start, end, 11f, StrokeCap.Round)
                drawLine(Color.White.copy(alpha = 0.9f), start, end, 3.2f, StrokeCap.Round)
            }
            SkillNode.EARTH_SHATTER -> {
                val t = (actor.activeSkillTimer / 0.44f).coerceIn(0f, 1f)
                val r = 24f + t * 116f
                drawCircle(
                    color = Color(0xFF7CB86F).copy(alpha = (1f - t) * 0.55f),
                    radius = r,
                    center = c,
                    style = Stroke(width = 10f * (1f - t) + 2f)
                )
                drawCircle(
                    color = Color(0xFFF2B665).copy(alpha = (1f - t) * 0.4f),
                    radius = r * 0.72f,
                    center = c,
                    style = Stroke(width = 4f * (1f - t) + 1f)
                )
            }
            else -> Unit
        }
    }

    // Distinct per-weapon attack animation VFX (windup glint, thrust lance streak, slam wave, crescent arc)
    if (isPlayer && actor.attackPhase != AttackPhase.NONE) {
        val spec = WeaponAttackAnimations.specForKind(actor.attackMoveKind)
        val enchant = actor.weapon?.enchantment ?: EnchantmentType.NONE
        val fxColor = when {
            enchant != EnchantmentType.NONE -> enchant.color
            actor.weapon?.rarity != null && actor.weapon.rarity.ordinal >= 2 -> actor.weapon.rarity.color
            else -> Color(0xFFF2C88B)
        }
        val basePt = actor.weaponBasePos()
        val tipPt = actor.weaponTipPos()

        when (actor.attackPhase) {
            AttackPhase.WINDUP -> {
                // Crisp anticipation glint at blade tip / spear collar so each swing telegraphs its weight
                val glintR = if (spec.isSlam) 10f else if (spec.isThrust) 7f else 6f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color.White.copy(alpha = 0.65f), fxColor.copy(alpha = 0.25f), Color.Transparent),
                        center = Offset(tipPt.x, tipPt.y),
                        radius = glintR * 2f
                    ),
                    radius = glintR * 2f,
                    center = Offset(tipPt.x, tipPt.y)
                )
            }
            AttackPhase.ACTIVE -> {
                if (spec.isThrust) {
                    // Piercing lance streak shooting straight past tip + expanding speed collar
                    val dirX = cos(actor.weaponAngle)
                    val dirY = sin(actor.weaponAngle)
                    val perpX = -dirY
                    val perpY = dirX
                    val streakStart = Offset(basePt.x + dirX * (actor.weaponLength() * 0.4f), basePt.y + dirY * (actor.weaponLength() * 0.4f))
                    val streakEnd = Offset(tipPt.x + dirX * 26f, tipPt.y + dirY * 26f)
                    drawLine(fxColor.copy(alpha = 0.55f), streakStart, streakEnd, 7.5f * spec.trailWidthScale, StrokeCap.Round)
                    drawLine(Color.White.copy(alpha = 0.85f), Offset(tipPt.x - dirX * 14f, tipPt.y - dirY * 14f), streakEnd, 2.8f, StrokeCap.Round)
                    val collar = Offset(tipPt.x - dirX * 16f, tipPt.y - dirY * 16f)
                    drawLine(fxColor.copy(alpha = 0.72f), collar + Offset(perpX * 11f, perpY * 11f), collar - Offset(perpX * 11f, perpY * 11f), 2.4f, StrokeCap.Round)
                } else {
                    // Tapered crescent blade arc matching weapon's exact sweep & thickness
                    val r = actor.weaponLength() + actor.weaponThrustExt
                    val startDeg = (actor.attackBaseAngle + spec.startRelAngle) * 180f / PI.toFloat()
                    val endDeg = (actor.attackBaseAngle + spec.endRelAngle) * 180f / PI.toFloat()
                    val sweep = endDeg - startDeg
                    drawArc(
                        color = fxColor.copy(alpha = if (spec.isSlam) 0.62f else 0.48f),
                        startAngle = startDeg,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = Offset(basePt.x - r, basePt.y - r),
                        size = Size(r * 2f, r * 2f),
                        style = Stroke(width = (if (spec.isSlam) 12f else 7.5f) * spec.trailWidthScale, cap = StrokeCap.Round)
                    )
                    drawArc(
                        color = Color.White.copy(alpha = 0.65f),
                        startAngle = startDeg + sweep * 0.25f,
                        sweepAngle = sweep * 0.7f,
                        useCenter = false,
                        topLeft = Offset(basePt.x - r, basePt.y - r),
                        size = Size(r * 2f, r * 2f),
                        style = Stroke(width = 2.6f * spec.trailWidthScale.coerceAtMost(1.3f), cap = StrokeCap.Round)
                    )
                    if (spec.isSlam) {
                        drawCircle(fxColor.copy(alpha = 0.45f), 16f, Offset(tipPt.x, tipPt.y))
                    }
                }
            }
            else -> Unit
        }
    }

    // Contact shadow beneath feet
    drawOval(
        color = Color(0x90000000),
        topLeft = Offset(actor.x - actor.radius * 1.05f, actor.y - actor.radius * 0.75f + 4f),
        size = Size(actor.radius * 2.1f, actor.radius * 1.65f)
    )

    // Enemy windup telegraph ring
    if (!isPlayer && actor.aiPhase == AiPhase.WINDUP) {
        val pulse = 0.55f + 0.35f * sin(timeSec * 24f)
        drawCircle(
            color = Color(0xFFE05252).copy(alpha = pulse),
            radius = actor.radius + 9f,
            center = Offset(actor.x, actor.y),
            style = Stroke(width = 2.4f)
        )
    }

    // Stagger / Knockdown posture halo
    if (actor.isDowned || actor.isStaggered) {
        drawCircle(
            color = if (actor.isDowned) Color(0xFFE0A44D) else Color(0xFFC9A44C),
            radius = actor.radius + 6f,
            center = Offset(actor.x, actor.y),
            style = Stroke(width = 2f)
        )
    }

    // Low balance warning ring for player
    if (isPlayer && actor.balance / actor.maxBalance < 0.45f) {
        drawCircle(
            color = Color(0xFFD98A3C).copy(alpha = 0.65f),
            radius = actor.radius + 7f,
            center = Offset(actor.x, actor.y),
            style = Stroke(width = 1.8f)
        )
    }

    // Articulated Weapon (drawn from right shoulder pivot using real physics angle)
    val base = actor.weaponBasePos()
    val tip = actor.weaponTipPos()
    val arch = actor.weapon?.weaponArchetype ?: WeaponArchetype.ARMING_SWORD
    val enchant = actor.weapon?.enchantment ?: EnchantmentType.NONE
    drawPhysicsWeapon(base, tip, actor.weaponAngle, arch, enchant, actor.hitFlashTimer > 0f)

    // Directional Shield arc when guarding or carrying a shield
    actor.shield?.let { sh ->
        val leftAngle = actor.facingAngle - (PI * 0.42).toFloat()
        val sx = actor.x + cos(leftAngle) * (actor.radius * 0.92f)
        val sy = actor.y + sin(leftAngle) * (actor.radius * 0.92f)
        val shieldColor = if (actor.isGuarding) Color(0xFFD9A34E) else Color(0xFF7B6B5A)
        val shieldFace = if (actor.isGuarding) actor.facingAngle else leftAngle
        rotate(degrees = (shieldFace * 180f / PI).toFloat() + 90f, pivot = Offset(sx, sy)) {
            drawRoundRect(
                color = Color(0xFF3E342B),
                topLeft = Offset(sx - 12f, sy - 4f),
                size = Size(24f, 8f),
                cornerRadius = CornerRadius(3f, 3f)
            )
            drawRoundRect(
                color = shieldColor,
                topLeft = Offset(sx - 12f, sy - 4f),
                size = Size(24f, 8f),
                cornerRadius = CornerRadius(3f, 3f),
                style = Stroke(width = if (actor.isGuarding) 2.5f else 1.5f)
            )
        }
        if (actor.isGuarding) {
            val arc = sh.blockArcDeg
            val startDeg = (actor.facingAngle * 180f / PI).toFloat() - arc * 0.5f
            val isParryWindow = isPlayer && actor.guardActiveTime in 0f..0.28f
            drawArc(
                color = if (isParryWindow) Color(0xFFF2B665) else Color(0x99C9A44C),
                startAngle = startDeg,
                sweepAngle = arc,
                useCenter = false,
                topLeft = Offset(actor.x - actor.radius - 10f, actor.y - actor.radius - 10f),
                size = Size((actor.radius + 10f) * 2f, (actor.radius + 10f) * 2f),
                style = Stroke(width = if (isParryWindow) 3.4f else 2f, cap = StrokeCap.Round)
            )
        }
    }

    // Floor Boss ominous dread aura & special shockwave slam charge telegraph!
    if (actor.isBoss) {
        val auraPulse = 0.28f + 0.14f * sin(timeSec * (if (actor.bossPhase == 2) 10f else 4f))
        val auraColor = if (actor.bossPhase == 2) Color(0xFFE03E2D) else Color(0xFFC97832)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(auraColor.copy(alpha = auraPulse), Color.Transparent),
                center = Offset(actor.x, actor.y),
                radius = actor.radius * 2.2f
            ),
            radius = actor.radius * 2.2f,
            center = Offset(actor.x, actor.y)
        )
        if (actor.aiPhase == AiPhase.SPECIAL_CHARGE) {
            val blastRadius = actor.radius + 94f + (if (actor.bossPhase == 2) 18f else 0f)
            val chargePulse = (0.5f + 0.45f * sin(timeSec * 28f)).coerceIn(0f, 1f)
            drawCircle(
                color = Color(0x38E03E2D),
                radius = blastRadius,
                center = Offset(actor.x, actor.y)
            )
            drawCircle(
                color = Color(0xFFFF5252).copy(alpha = chargePulse),
                radius = blastRadius,
                center = Offset(actor.x, actor.y),
                style = Stroke(width = 3.2f)
            )
        }
    } else if (!isPlayer && actor.tier != EnemyTier.STANDARD) {
        // Veteran (green-steel) & Elite (amethyst) stronger variant aura rings
        val tierColor = if (actor.tier == EnemyTier.ELITE) Color(0xFFA26FD4) else Color(0xFF7CB86F)
        val p = 0.24f + 0.1f * sin(timeSec * 5f + actor.x)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(tierColor.copy(alpha = p), Color.Transparent),
                center = Offset(actor.x, actor.y),
                radius = actor.radius * (if (actor.tier == EnemyTier.ELITE) 1.75f else 1.45f)
            ),
            radius = actor.radius * (if (actor.tier == EnemyTier.ELITE) 1.75f else 1.45f),
            center = Offset(actor.x, actor.y)
        )
        drawCircle(
            color = tierColor.copy(alpha = 0.58f),
            radius = actor.radius + 3.5f,
            center = Offset(actor.x, actor.y),
            style = Stroke(width = if (actor.tier == EnemyTier.ELITE) 2.2f else 1.5f)
        )
    }

    // Body shoulders & torso (scary distinct overhead monster silhouettes)
    val torsoDeg = (actor.facingAngle * 180f / PI).toFloat() + 90f
    val kind = actor.archetype?.visualKind
    val armorColor = when {
        actor.hitFlashTimer > 0f -> Color(0xFFEAE0D0)
        isPlayer -> actor.chest?.rarity?.color?.copy(alpha = 0.85f)?.let {
            Color(
                red = it.red * 0.45f + 0.22f,
                green = it.green * 0.45f + 0.20f,
                blue = it.blue * 0.45f + 0.18f
            )
        } ?: Color(0xFF5A524A)
        kind == EnemyVisualKind.CRAWLER -> Color(0xFF6B6E5C)
        kind == EnemyVisualKind.ACOLYTE -> Color(0xFF4E1B20)
        kind == EnemyVisualKind.STALKER -> Color(0xFF28343C)
        kind == EnemyVisualKind.EXECUTIONER -> Color(0xFF2D2522)
        kind == EnemyVisualKind.SHIELDBEARER -> Color(0xFF3E464A)
        kind == EnemyVisualKind.BRUTE -> Color(0xFF4F362B)
        kind == EnemyVisualKind.BOSS_JAILER -> Color(0xFF3A2C24)
        kind == EnemyVisualKind.BOSS_BONE_REAPER -> Color(0xFF332D2A)
        kind == EnemyVisualKind.BOSS_IRON_TYRANT -> Color(0xFF2C2F33)
        kind == EnemyVisualKind.BOSS_ASH_WRAITH -> Color(0xFF22282F)
        kind == EnemyVisualKind.BOSS_DREAD_KNIGHT -> Color(0xFF46181A)
        else -> Color(0xFF443B34)
    }

    val squash = if (actor.isDowned) 1.25f else 1f
    val stepSway = sin(actor.stepPhase) * 2.4f
    rotate(degrees = torsoDeg, pivot = Offset(actor.x, actor.y)) {
        // Spectral trailing cloak tendrils on wraiths/stalkers/reapers
        if (kind == EnemyVisualKind.STALKER || kind == EnemyVisualKind.BOSS_ASH_WRAITH || kind == EnemyVisualKind.BOSS_BONE_REAPER) {
            val sway = sin(timeSec * 6f + actor.x) * 4f
            drawOval(
                color = Color(0xAA161A1E),
                topLeft = Offset(actor.x - actor.radius * 0.9f + sway * 0.4f, actor.y + actor.radius * 0.1f),
                size = Size(actor.radius * 1.8f, actor.radius * 1.25f)
            )
        } else {
            // Animated footsteps
            drawOval(Color(0xFF1D1916), Offset(actor.x - 10f, actor.y - 6f + stepSway), Size(7f, 11f))
            drawOval(Color(0xFF1D1916), Offset(actor.x + 3f, actor.y - 6f - stepSway), Size(7f, 11f))
        }

        // Claws reaching forward on hunched Crypt Ghouls
        if (kind == EnemyVisualKind.CRAWLER) {
            drawLine(Color(0xFF8C927A), Offset(actor.x - 12f, actor.y - 4f), Offset(actor.x - 15f, actor.y - 18f), 3.6f, StrokeCap.Round)
            drawLine(Color(0xFF8C927A), Offset(actor.x + 12f, actor.y - 4f), Offset(actor.x + 15f, actor.y - 18f), 3.6f, StrokeCap.Round)
        }

        // Shoulders & breastplate / hunched carapace
        drawOval(
            color = armorColor,
            topLeft = Offset(actor.x - actor.radius * 1.08f * squash, actor.y - actor.radius * 0.62f),
            size = Size(actor.radius * 2.16f * squash, actor.radius * 1.26f)
        )
        drawOval(
            color = Color(0xFF120E0C),
            topLeft = Offset(actor.x - actor.radius * 1.08f * squash, actor.y - actor.radius * 0.62f),
            size = Size(actor.radius * 2.16f * squash, actor.radius * 1.26f),
            style = Stroke(width = if (actor.isBoss) 2.6f else 1.8f)
        )

        // Spiked menacing pauldrons for Brutes, Executioners & Bosses!
        if (actor.isBoss || kind == EnemyVisualKind.BRUTE || kind == EnemyVisualKind.EXECUTIONER) {
            val spikeColor = if (actor.bossPhase == 2) Color(0xFFD9643A) else Color(0xFF8A7F74)
            val sr = actor.radius * 1.05f
            drawLine(spikeColor, Offset(actor.x - sr * 0.7f, actor.y), Offset(actor.x - sr - 9f, actor.y - 6f), 4f, StrokeCap.Round)
            drawLine(spikeColor, Offset(actor.x + sr * 0.7f, actor.y), Offset(actor.x + sr + 9f, actor.y - 6f), 4f, StrokeCap.Round)
            if (actor.isBoss) {
                // Jagged horned helm / dread crown!
                drawLine(spikeColor, Offset(actor.x - 9f, actor.y - 4f), Offset(actor.x - 19f, actor.y - 20f), 4.2f, StrokeCap.Round)
                drawLine(spikeColor, Offset(actor.x + 9f, actor.y - 4f), Offset(actor.x + 19f, actor.y - 20f), 4.2f, StrokeCap.Round)
            }
        }
    }

    // Helm / Skull Head
    val helmColor = when {
        actor.hitFlashTimer > 0f -> Color.White
        isPlayer -> if (actor.helm != null) Color(0xFF9C948A) else Color(0xFFB59479)
        kind == EnemyVisualKind.CRAWLER -> Color(0xFFA8AD95)
        kind == EnemyVisualKind.BOSS_BONE_REAPER -> Color(0xFFD8CFC0)
        kind == EnemyVisualKind.BOSS_ASH_WRAITH -> Color(0xFF5D7685)
        kind == EnemyVisualKind.BOSS_DREAD_KNIGHT -> Color(0xFF2B1C1C)
        kind == EnemyVisualKind.BOSS_IRON_TYRANT -> Color(0xFF7B828A)
        kind == EnemyVisualKind.ACOLYTE -> Color(0xFF2B1215)
        kind == EnemyVisualKind.EXECUTIONER -> Color(0xFF1F1917)
        else -> Color(0xFF6B6258)
    }
    drawCircle(helmColor, actor.radius * 0.52f, Offset(actor.x, actor.y))
    drawCircle(Color(0xFF140F0D), actor.radius * 0.52f, Offset(actor.x, actor.y), style = Stroke(if (actor.isBoss) 2.2f else 1.6f))

    // Visor slit indicating exact facing direction (player) or subtle eye sockets (monsters)
    val vx = actor.x + cos(actor.facingAngle) * (actor.radius * 0.36f)
    val vy = actor.y + sin(actor.facingAngle) * (actor.radius * 0.36f)
    drawCircle(Color(0xFF120F0D), if (actor.isBoss) 3.4f else 2.5f, Offset(vx, vy))

    // Compact enemy HP & posture bars (non-bosses; bosses get a dramatic HUD bar!)
    if (!isPlayer && !actor.isBoss && (actor.hp < actor.maxHp || actor.tier != EnemyTier.STANDARD)) {
        val bw = actor.radius * 2.2f
        val bx = actor.x - bw * 0.5f
        val by = actor.y - actor.radius - 13f
        drawRect(Color(0xCC120E0C), Offset(bx, by), Size(bw, 4.5f))
        val hpColor = when (actor.tier) {
            EnemyTier.ELITE -> Color(0xFFA26FD4)
            EnemyTier.VETERAN -> Color(0xFF7CB86F)
            EnemyTier.STANDARD -> Color(0xFFC94446)
        }
        drawRect(
            color = hpColor,
            topLeft = Offset(bx, by),
            size = Size(bw * (actor.hp / actor.maxHp).coerceIn(0f, 1f), 4.5f)
        )
        // Balance micro-strip underneath
        drawRect(
            color = Color(0xFFC9A44C),
            topLeft = Offset(bx, by + 5.2f),
            size = Size(bw * (actor.balance / actor.maxBalance).coerceIn(0f, 1f), 2f)
        )
    }
}

private fun enemyEyeColor(e: Actor): Color {
    if (e.isBoss) {
        return if (e.bossPhase == 2) Color(0xFFFF3D2E)
        else when (e.archetype?.visualKind) {
            EnemyVisualKind.BOSS_ASH_WRAITH -> Color(0xFF7CE8FF)
            EnemyVisualKind.BOSS_BONE_REAPER -> Color(0xFFA8FF78)
            else -> Color(0xFFFF9B38)
        }
    }
    return when (e.archetype?.visualKind) {
        EnemyVisualKind.CRAWLER -> Color(0xFFBCE66A)
        EnemyVisualKind.ACOLYTE -> Color(0xFFFF6D3B)
        EnemyVisualKind.STALKER -> Color(0xFF6AD5FF)
        EnemyVisualKind.EXECUTIONER, EnemyVisualKind.BRUTE -> Color(0xFFFF4B3E)
        else -> Color.Transparent
    }
}

private fun DrawScope.drawPhysicsWeapon(
    base: Vec2,
    tip: Vec2,
    angle: Float,
    archetype: WeaponArchetype,
    enchant: EnchantmentType,
    flashing: Boolean
) {
    val shaftColor = when (archetype) {
        WeaponArchetype.SPEAR, WeaponArchetype.HALBERD, WeaponArchetype.MACE, WeaponArchetype.WARHAMMER, WeaponArchetype.WAR_AXE -> Color(0xFF6B4E35)
        else -> Color(0xFF3E352E)
    }
    val steelColor = when {
        flashing -> Color.White
        enchant != EnchantmentType.NONE -> enchant.color
        else -> Color(0xFFC8C0B4)
    }
    val midX = base.x + (tip.x - base.x) * 0.65f
    val midY = base.y + (tip.y - base.y) * 0.65f
    val perpX = -sin(angle)
    val perpY = cos(angle)

    when (archetype) {
        WeaponArchetype.DAGGER, WeaponArchetype.ARMING_SWORD, WeaponArchetype.LONGSWORD -> {
            // Crossguard
            val guardPos = Offset(base.x + (tip.x - base.x) * 0.16f, base.y + (tip.y - base.y) * 0.16f)
            drawLine(Color(0xFF8C7A65), guardPos + Offset(perpX * 8f, perpY * 8f), guardPos - Offset(perpX * 8f, perpY * 8f), 3.4f, StrokeCap.Round)
            // Hilt
            drawLine(shaftColor, Offset(base.x, base.y), guardPos, 4f, StrokeCap.Round)
            // Blade
            drawLine(steelColor, guardPos, Offset(tip.x, tip.y), if (archetype == WeaponArchetype.LONGSWORD) 4.4f else 3.6f, StrokeCap.Round)
        }
        WeaponArchetype.SPEAR -> {
            drawLine(shaftColor, Offset(base.x, base.y), Offset(tip.x, tip.y), 3.8f, StrokeCap.Round)
            val headBase = Offset(base.x + (tip.x - base.x) * 0.78f, base.y + (tip.y - base.y) * 0.78f)
            drawLine(steelColor, headBase, Offset(tip.x, tip.y), 5.6f, StrokeCap.Round)
        }
        WeaponArchetype.HALBERD -> {
            drawLine(shaftColor, Offset(base.x, base.y), Offset(tip.x, tip.y), 4.2f, StrokeCap.Round)
            val head = Offset(base.x + (tip.x - base.x) * 0.74f, base.y + (tip.y - base.y) * 0.74f)
            drawLine(steelColor, head, Offset(tip.x, tip.y), 5f, StrokeCap.Round)
            drawLine(steelColor, head, head + Offset(perpX * 13f, perpY * 13f), 6.5f, StrokeCap.Round)
        }
        WeaponArchetype.WAR_AXE -> {
            drawLine(shaftColor, Offset(base.x, base.y), Offset(tip.x, tip.y), 4.2f, StrokeCap.Round)
            val axeHead = Offset(midX + (tip.x - base.x) * 0.16f, midY + (tip.y - base.y) * 0.16f)
            drawLine(steelColor, axeHead - Offset(perpX * 4f, perpY * 4f), axeHead + Offset(perpX * 13f, perpY * 13f), 7.5f, StrokeCap.Round)
        }
        WeaponArchetype.MACE, WeaponArchetype.WARHAMMER -> {
            drawLine(shaftColor, Offset(base.x, base.y), Offset(tip.x, tip.y), 4.2f, StrokeCap.Round)
            if (archetype == WeaponArchetype.MACE) {
                drawCircle(steelColor, 7f, Offset(tip.x, tip.y))
            } else {
                drawLine(steelColor, Offset(tip.x, tip.y) - Offset(perpX * 10f, perpY * 10f), Offset(tip.x, tip.y) + Offset(perpX * 10f, perpY * 10f), 7.5f, StrokeCap.Round)
            }
        }
    }

    // Subtle enchantment ember aura on blade tip
    if (enchant != EnchantmentType.NONE) {
        drawCircle(enchant.color.copy(alpha = 0.4f), 9f, Offset(tip.x, tip.y))
    }
}

private fun DrawScope.drawMinimap(world: GameWorldState, left: Float, top: Float, boxSize: Float) {
    val rooms = world.floor.rooms
    if (rooms.isEmpty()) return
    val minX = rooms.minOf { it.x } - 40f
    val maxX = rooms.maxOf { it.x + it.w } + 40f
    val minY = rooms.minOf { it.y } - 40f
    val maxY = rooms.maxOf { it.y + it.h } + 40f
    val span = maxOf(maxX - minX, maxY - minY).coerceAtLeast(100f)
    val scale = (boxSize - 10f) / span

    drawRoundRect(
        color = Color(0xAA14110E),
        topLeft = Offset(left, top),
        size = Size(boxSize, boxSize),
        cornerRadius = CornerRadius(8f, 8f)
    )
    drawRoundRect(
        color = Color(0x884A433C),
        topLeft = Offset(left, top),
        size = Size(boxSize, boxSize),
        cornerRadius = CornerRadius(8f, 8f),
        style = Stroke(1.5f)
    )

    val ox = left + 5f
    val oy = top + 5f
    for (r in rooms) {
        // Hide undiscovered Secret Rooms completely from the minimap!
        if (r.roomKind == RoomKind.SECRET && !r.isDiscovered) continue
        val mapColor = when {
            r.roomKind == RoomKind.SECRET -> Color(0xFF7A5A2B)
            r.roomKind == RoomKind.PUZZLE -> Color(0xFF2B4B59)
            else -> Color(0xFF3E362F)
        }
        drawRect(
            color = mapColor,
            topLeft = Offset(ox + (r.x - minX) * scale, oy + (r.y - minY) * scale),
            size = Size(r.w * scale, r.h * scale)
        )
    }
    // Random wandering merchant NPC markers (Gold = Trader, Emerald = Apothecary)
    for (npc in world.floor.npcs) {
        drawCircle(
            color = Color(npc.kind.accentArgb),
            radius = 2.9f,
            center = Offset(ox + (npc.x - minX) * scale, oy + (npc.y - minY) * scale)
        )
    }
    // Unsolved Runic Vault chest marker (cyan dot)
    for (pr in world.floor.props) {
        if (pr.isPuzzleChest && !pr.isOpen) {
            drawCircle(
                color = if (pr.isLocked) Color(0xFF6AD5FF) else Color(0xFFA8F5FF),
                radius = 2.5f,
                center = Offset(ox + (pr.x - minX) * scale, oy + (pr.y - minY) * scale)
            )
        } else if (pr.isSecretChest && !pr.isOpen && world.floor.secretsFound > 0) {
            drawCircle(
                color = Color(0xFFFFCF6E),
                radius = 2.6f,
                center = Offset(ox + (pr.x - minX) * scale, oy + (pr.y - minY) * scale)
            )
        }
    }
    // Stairs dot (crimson when sealed by boss, gold when unsealed!)
    val st = world.floor.stairsPoint
    val hasBoss = world.activeBoss != null
    drawCircle(
        if (hasBoss) Color(0xFFC94446) else Color(0xFFF2B665),
        3.4f,
        Offset(ox + (st.x - minX) * scale, oy + (st.y - minY) * scale)
    )
    // Enemies within broad awareness range
    for (e in world.enemies) {
        when {
            e.isBoss -> {
                drawCircle(Color(0xFFFF5252), 4.5f, Offset(ox + (e.x - minX) * scale, oy + (e.y - minY) * scale), style = Stroke(1.6f))
                drawCircle(Color(0xFFF2A93B), 2.5f, Offset(ox + (e.x - minX) * scale, oy + (e.y - minY) * scale))
            }
            e.tier == EnemyTier.ELITE -> {
                drawCircle(Color(0xFFA26FD4), 3.0f, Offset(ox + (e.x - minX) * scale, oy + (e.y - minY) * scale))
            }
            e.tier == EnemyTier.VETERAN -> {
                drawCircle(Color(0xFF7CB86F), 2.5f, Offset(ox + (e.x - minX) * scale, oy + (e.y - minY) * scale))
            }
            else -> {
                drawCircle(Color(0xFFC94446), 2.0f, Offset(ox + (e.x - minX) * scale, oy + (e.y - minY) * scale))
            }
        }
    }
    // Player marker
    drawCircle(Color(0xFFEAE0D0), 3.2f, Offset(ox + (world.player.x - minX) * scale, oy + (world.player.y - minY) * scale))
}
