package com.example.game

import com.example.data.WeaponArchetype
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

data class AttackMoveSpec(
    val kind: AttackMoveKind,
    val label: String,
    val windupSec: Float,
    val activeSec: Float,
    val recoverSec: Float,
    val startRelAngle: Float,   // relative to attackBaseAngle
    val endRelAngle: Float,     // relative to attackBaseAngle
    val recoverRelAngle: Float, // angle weapon settles into after swing
    val thrustPeak: Float,      // extra reach at peak of active phase
    val lungeImpulse: Float,    // crisp footwork forward impulse on release
    val staminaCost: Float,
    val hitTipSpeed: Float,     // guaranteed effective velocity during ACTIVE
    val impactMult: Float,      // poise/knockback scaling for heavy slams/cleaves
    val isThrust: Boolean = false,
    val isSlam: Boolean = false,
    val trailWidthScale: Float = 1.0f
) {
    val totalDuration: Float get() = windupSec + activeSec + recoverSec
}

data class AttackSample(
    val phase: AttackPhase,
    val phaseProgress: Float,
    val relAngle: Float,
    val angVel: Float,
    val thrustExt: Float,
    val trailSpeedNorm: Float,
    val activeNormalized: Float // 0..1 across active window
)

object WeaponAttackAnimations {

    private fun deg(d: Float): Float = (d * PI / 180.0).toFloat()

    fun comboCount(archetype: WeaponArchetype?): Int = when (archetype) {
        WeaponArchetype.DAGGER -> 3
        WeaponArchetype.ARMING_SWORD -> 3
        WeaponArchetype.LONGSWORD -> 3
        WeaponArchetype.MACE -> 2
        WeaponArchetype.WAR_AXE -> 2
        WeaponArchetype.SPEAR -> 2
        WeaponArchetype.HALBERD -> 2
        WeaponArchetype.WARHAMMER -> 2
        null -> 2
    }

    fun buttonLabel(archetype: WeaponArchetype?, comboStep: Int): String {
        val spec = moveFor(archetype, comboStep)
        return spec.label
    }

    fun moveFor(archetype: WeaponArchetype?, comboStep: Int): AttackMoveSpec {
        val count = comboCount(archetype)
        val step = ((comboStep % count) + count) % count
        return when (archetype) {
            WeaponArchetype.DAGGER -> when (step) {
                0 -> AttackMoveSpec(
                    kind = AttackMoveKind.DAGGER_SLASH_L,
                    label = "SLASH",
                    windupSec = 0.055f, activeSec = 0.095f, recoverSec = 0.105f,
                    startRelAngle = deg(62f), endRelAngle = deg(-58f), recoverRelAngle = deg(-36f),
                    thrustPeak = 8f, lungeImpulse = 155f, staminaCost = 7f,
                    hitTipSpeed = 460f, impactMult = 0.85f, trailWidthScale = 0.72f
                )
                1 -> AttackMoveSpec(
                    kind = AttackMoveKind.DAGGER_SLASH_R,
                    label = "FLURRY",
                    windupSec = 0.050f, activeSec = 0.095f, recoverSec = 0.100f,
                    startRelAngle = deg(-66f), endRelAngle = deg(62f), recoverRelAngle = deg(38f),
                    thrustPeak = 10f, lungeImpulse = 175f, staminaCost = 7f,
                    hitTipSpeed = 480f, impactMult = 0.9f, trailWidthScale = 0.76f
                )
                else -> AttackMoveSpec(
                    kind = AttackMoveKind.DAGGER_STAB,
                    label = "STAB",
                    windupSec = 0.075f, activeSec = 0.105f, recoverSec = 0.140f,
                    startRelAngle = deg(16f), endRelAngle = deg(-4f), recoverRelAngle = deg(26f),
                    thrustPeak = 24f, lungeImpulse = 260f, staminaCost = 9f,
                    hitTipSpeed = 540f, impactMult = 1.05f, isThrust = true, trailWidthScale = 0.65f
                )
            }

            WeaponArchetype.ARMING_SWORD, null -> when (step) {
                0 -> AttackMoveSpec(
                    kind = AttackMoveKind.SWORD_CLEAVE_R,
                    label = "SLASH",
                    windupSec = 0.095f, activeSec = 0.135f, recoverSec = 0.155f,
                    startRelAngle = deg(82f), endRelAngle = deg(-78f), recoverRelAngle = deg(-48f),
                    thrustPeak = 6f, lungeImpulse = 165f, staminaCost = 10f,
                    hitTipSpeed = 470f, impactMult = 1.0f, trailWidthScale = 1.0f
                )
                1 -> AttackMoveSpec(
                    kind = AttackMoveKind.SWORD_CLEAVE_L,
                    label = "BACKHAND",
                    windupSec = 0.088f, activeSec = 0.135f, recoverSec = 0.150f,
                    startRelAngle = deg(-86f), endRelAngle = deg(80f), recoverRelAngle = deg(46f),
                    thrustPeak = 8f, lungeImpulse = 175f, staminaCost = 11f,
                    hitTipSpeed = 490f, impactMult = 1.08f, trailWidthScale = 1.05f
                )
                else -> AttackMoveSpec(
                    kind = AttackMoveKind.SWORD_THRUST,
                    label = "THRUST",
                    windupSec = 0.115f, activeSec = 0.125f, recoverSec = 0.190f,
                    startRelAngle = deg(18f), endRelAngle = deg(-4f), recoverRelAngle = deg(34f),
                    thrustPeak = 28f, lungeImpulse = 285f, staminaCost = 13f,
                    hitTipSpeed = 560f, impactMult = 1.24f, isThrust = true, trailWidthScale = 0.85f
                )
            }

            WeaponArchetype.MACE -> when (step) {
                0 -> AttackMoveSpec(
                    kind = AttackMoveKind.MACE_OVERHEAD,
                    label = "CRUSH",
                    windupSec = 0.155f, activeSec = 0.150f, recoverSec = 0.215f,
                    startRelAngle = deg(108f), endRelAngle = deg(-68f), recoverRelAngle = deg(-42f),
                    thrustPeak = 10f, lungeImpulse = 215f, staminaCost = 15f,
                    hitTipSpeed = 530f, impactMult = 1.48f, isSlam = true, trailWidthScale = 1.28f
                )
                else -> AttackMoveSpec(
                    kind = AttackMoveKind.MACE_BACKHAND,
                    label = "BASH",
                    windupSec = 0.130f, activeSec = 0.145f, recoverSec = 0.205f,
                    startRelAngle = deg(-96f), endRelAngle = deg(86f), recoverRelAngle = deg(44f),
                    thrustPeak = 8f, lungeImpulse = 190f, staminaCost = 14f,
                    hitTipSpeed = 510f, impactMult = 1.38f, trailWidthScale = 1.22f
                )
            }

            WeaponArchetype.WAR_AXE -> when (step) {
                0 -> AttackMoveSpec(
                    kind = AttackMoveKind.AXE_CHOP,
                    label = "CLEAVE",
                    windupSec = 0.150f, activeSec = 0.155f, recoverSec = 0.215f,
                    startRelAngle = deg(112f), endRelAngle = deg(-86f), recoverRelAngle = deg(-50f),
                    thrustPeak = 9f, lungeImpulse = 210f, staminaCost = 15f,
                    hitTipSpeed = 540f, impactMult = 1.42f, trailWidthScale = 1.38f
                )
                else -> AttackMoveSpec(
                    kind = AttackMoveKind.AXE_HOOK,
                    label = "RIP",
                    windupSec = 0.135f, activeSec = 0.155f, recoverSec = 0.210f,
                    startRelAngle = deg(-106f), endRelAngle = deg(94f), recoverRelAngle = deg(46f),
                    thrustPeak = 12f, lungeImpulse = 205f, staminaCost = 16f,
                    hitTipSpeed = 550f, impactMult = 1.46f, isSlam = true, trailWidthScale = 1.42f
                )
            }

            WeaponArchetype.SPEAR -> when (step) {
                0 -> AttackMoveSpec(
                    kind = AttackMoveKind.SPEAR_THRUST,
                    label = "THRUST",
                    windupSec = 0.105f, activeSec = 0.130f, recoverSec = 0.165f,
                    startRelAngle = deg(10f), endRelAngle = deg(-2f), recoverRelAngle = deg(24f),
                    thrustPeak = 38f, lungeImpulse = 240f, staminaCost = 12f,
                    hitTipSpeed = 580f, impactMult = 1.15f, isThrust = true, trailWidthScale = 0.9f
                )
                else -> AttackMoveSpec(
                    kind = AttackMoveKind.SPEAR_SWEEP,
                    label = "IMPALE",
                    windupSec = 0.125f, activeSec = 0.140f, recoverSec = 0.200f,
                    startRelAngle = deg(66f), endRelAngle = deg(-52f), recoverRelAngle = deg(20f),
                    thrustPeak = 24f, lungeImpulse = 265f, staminaCost = 14f,
                    hitTipSpeed = 560f, impactMult = 1.25f, isThrust = true, trailWidthScale = 1.05f
                )
            }

            WeaponArchetype.LONGSWORD -> when (step) {
                0 -> AttackMoveSpec(
                    kind = AttackMoveKind.LONGSWORD_SWEEP_R,
                    label = "SWEEP",
                    windupSec = 0.125f, activeSec = 0.155f, recoverSec = 0.180f,
                    startRelAngle = deg(98f), endRelAngle = deg(-94f), recoverRelAngle = deg(-54f),
                    thrustPeak = 8f, lungeImpulse = 195f, staminaCost = 13f,
                    hitTipSpeed = 520f, impactMult = 1.18f, trailWidthScale = 1.25f
                )
                1 -> AttackMoveSpec(
                    kind = AttackMoveKind.LONGSWORD_SWEEP_L,
                    label = "ARC",
                    windupSec = 0.118f, activeSec = 0.155f, recoverSec = 0.175f,
                    startRelAngle = deg(-102f), endRelAngle = deg(96f), recoverRelAngle = deg(52f),
                    thrustPeak = 10f, lungeImpulse = 205f, staminaCost = 14f,
                    hitTipSpeed = 535f, impactMult = 1.24f, trailWidthScale = 1.28f
                )
                else -> AttackMoveSpec(
                    kind = AttackMoveKind.LONGSWORD_THRUST,
                    label = "LUNGE",
                    windupSec = 0.145f, activeSec = 0.140f, recoverSec = 0.220f,
                    startRelAngle = deg(16f), endRelAngle = deg(-4f), recoverRelAngle = deg(34f),
                    thrustPeak = 34f, lungeImpulse = 320f, staminaCost = 16f,
                    hitTipSpeed = 600f, impactMult = 1.42f, isThrust = true, trailWidthScale = 1.0f
                )
            }

            WeaponArchetype.HALBERD -> when (step) {
                0 -> AttackMoveSpec(
                    kind = AttackMoveKind.HALBERD_REAP,
                    label = "REAP",
                    windupSec = 0.185f, activeSec = 0.180f, recoverSec = 0.245f,
                    startRelAngle = deg(118f), endRelAngle = deg(-104f), recoverRelAngle = deg(-52f),
                    thrustPeak = 10f, lungeImpulse = 215f, staminaCost = 18f,
                    hitTipSpeed = 570f, impactMult = 1.56f, trailWidthScale = 1.55f
                )
                else -> AttackMoveSpec(
                    kind = AttackMoveKind.HALBERD_THRUST,
                    label = "PIKE",
                    windupSec = 0.165f, activeSec = 0.150f, recoverSec = 0.230f,
                    startRelAngle = deg(12f), endRelAngle = deg(-4f), recoverRelAngle = deg(26f),
                    thrustPeak = 40f, lungeImpulse = 275f, staminaCost = 17f,
                    hitTipSpeed = 610f, impactMult = 1.48f, isThrust = true, trailWidthScale = 1.15f
                )
            }

            WeaponArchetype.WARHAMMER -> when (step) {
                0 -> AttackMoveSpec(
                    kind = AttackMoveKind.HAMMER_SLAM,
                    label = "SLAM",
                    windupSec = 0.215f, activeSec = 0.165f, recoverSec = 0.270f,
                    startRelAngle = deg(128f), endRelAngle = deg(-76f), recoverRelAngle = deg(-44f),
                    thrustPeak = 14f, lungeImpulse = 250f, staminaCost = 21f,
                    hitTipSpeed = 610f, impactMult = 1.85f, isSlam = true, trailWidthScale = 1.65f
                )
                else -> AttackMoveSpec(
                    kind = AttackMoveKind.HAMMER_SWEEP,
                    label = "SMASH",
                    windupSec = 0.190f, activeSec = 0.175f, recoverSec = 0.255f,
                    startRelAngle = deg(-116f), endRelAngle = deg(104f), recoverRelAngle = deg(48f),
                    thrustPeak = 12f, lungeImpulse = 235f, staminaCost = 20f,
                    hitTipSpeed = 590f, impactMult = 1.72f, isSlam = true, trailWidthScale = 1.60f
                )
            }
        }
    }

    fun specForKind(kind: AttackMoveKind): AttackMoveSpec {
        return when (kind) {
            AttackMoveKind.DAGGER_SLASH_L -> moveFor(WeaponArchetype.DAGGER, 0)
            AttackMoveKind.DAGGER_SLASH_R -> moveFor(WeaponArchetype.DAGGER, 1)
            AttackMoveKind.DAGGER_STAB -> moveFor(WeaponArchetype.DAGGER, 2)
            AttackMoveKind.SWORD_CLEAVE_R -> moveFor(WeaponArchetype.ARMING_SWORD, 0)
            AttackMoveKind.SWORD_CLEAVE_L -> moveFor(WeaponArchetype.ARMING_SWORD, 1)
            AttackMoveKind.SWORD_THRUST -> moveFor(WeaponArchetype.ARMING_SWORD, 2)
            AttackMoveKind.MACE_OVERHEAD -> moveFor(WeaponArchetype.MACE, 0)
            AttackMoveKind.MACE_BACKHAND -> moveFor(WeaponArchetype.MACE, 1)
            AttackMoveKind.AXE_CHOP -> moveFor(WeaponArchetype.WAR_AXE, 0)
            AttackMoveKind.AXE_HOOK -> moveFor(WeaponArchetype.WAR_AXE, 1)
            AttackMoveKind.SPEAR_THRUST -> moveFor(WeaponArchetype.SPEAR, 0)
            AttackMoveKind.SPEAR_SWEEP -> moveFor(WeaponArchetype.SPEAR, 1)
            AttackMoveKind.LONGSWORD_SWEEP_R -> moveFor(WeaponArchetype.LONGSWORD, 0)
            AttackMoveKind.LONGSWORD_SWEEP_L -> moveFor(WeaponArchetype.LONGSWORD, 1)
            AttackMoveKind.LONGSWORD_THRUST -> moveFor(WeaponArchetype.LONGSWORD, 2)
            AttackMoveKind.HALBERD_REAP -> moveFor(WeaponArchetype.HALBERD, 0)
            AttackMoveKind.HALBERD_THRUST -> moveFor(WeaponArchetype.HALBERD, 1)
            AttackMoveKind.HAMMER_SLAM -> moveFor(WeaponArchetype.WARHAMMER, 0)
            AttackMoveKind.HAMMER_SWEEP -> moveFor(WeaponArchetype.WARHAMMER, 1)
        }
    }

    fun sample(spec: AttackMoveSpec, elapsed: Float): AttackSample {
        val wEnd = spec.windupSec
        val aEnd = wEnd + spec.activeSec
        val rEnd = aEnd + spec.recoverSec
        return when {
            elapsed < wEnd -> {
                val t = (elapsed / wEnd.coerceAtLeast(0.001f)).coerceIn(0f, 1f)
                // Ease-out coil back into windup pose
                val eased = 1f - (1f - t) * (1f - t)
                val neutralAngle = deg(39f)
                val rel = lerp(neutralAngle, spec.startRelAngle, eased)
                val thrust = if (spec.isThrust) lerp(0f, -12f, eased) else 0f
                AttackSample(AttackPhase.WINDUP, t, rel, 0f, thrust, 0f, 0f)
            }
            elapsed < aEnd -> {
                val t = ((elapsed - wEnd) / spec.activeSec.coerceAtLeast(0.001f)).coerceIn(0f, 1f)
                // Snappy cubic acceleration-deceleration whip through target arc
                val whip = if (t < 0.5f) 4f * t * t * t else 1f - (-2f * t + 2f) * (-2f * t + 2f) * (-2f * t + 2f) * 0.5f
                val rel = lerp(spec.startRelAngle, spec.endRelAngle, whip)
                val arcSpan = spec.endRelAngle - spec.startRelAngle
                val approxVel = (arcSpan / spec.activeSec.coerceAtLeast(0.01f)) * sin(t * PI.toFloat()).coerceAtLeast(0.2f) * 1.4f
                val thrust = if (spec.isThrust) {
                    // Rapid jab forward, brief peak hold
                    val extCurve = sin((t * 0.92f).coerceAtMost(1f) * PI.toFloat() * 0.65f)
                    lerp(-10f, spec.thrustPeak, extCurve)
                } else {
                    sin(t * PI.toFloat()) * spec.thrustPeak
                }
                AttackSample(AttackPhase.ACTIVE, t, rel, approxVel, thrust, 0.72f + 0.28f * sin(t * PI.toFloat()), t)
            }
            elapsed < rEnd -> {
                val t = ((elapsed - aEnd) / spec.recoverSec.coerceAtLeast(0.001f)).coerceIn(0f, 1f)
                val eased = 1f - (1f - t) * (1f - t)
                val rel = lerp(spec.endRelAngle, spec.recoverRelAngle, eased)
                val thrust = lerp(if (spec.isThrust) spec.thrustPeak * 0.65f else 0f, 0f, eased)
                AttackSample(AttackPhase.RECOVER, t, rel, 0f, thrust, (1f - t) * 0.22f, 1f)
            }
            else -> {
                AttackSample(AttackPhase.NONE, 1f, spec.recoverRelAngle, 0f, 0f, 0f, 1f)
            }
        }
    }

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t
}
