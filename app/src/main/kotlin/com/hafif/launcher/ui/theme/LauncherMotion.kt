package com.hafif.launcher.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import com.hafif.launcher.platform.AnimationPreset
import kotlin.math.roundToInt

/** Pure math configuration derived from [AnimationPreset] and speed multiplier. */
@Immutable
data class MotionProfile(
    val preset: AnimationPreset,
    val speedPercent: Int,
    val dampingRatio: Float,
    val stiffness: Float,
    val baseDurationMs: Int,
    val scaleAmount: Float,
    val reduced: Boolean,
) {
    /** Effective duration scaled by speedPercent (50..150%), where higher speed = shorter duration. */
    fun durationMs(multiplier: Float = 1f): Int {
        if (reduced) return 0
        val speed = speedPercent.coerceIn(50, 150) / 100f
        return ((baseDurationMs * multiplier) / speed).roundToInt().coerceIn(40, 650)
    }

    fun <T> springSpec(
        dampingMultiplier: Float = 1f,
        stiffnessMultiplier: Float = 1f,
    ): SpringSpec<T> {
        if (reduced) {
            return spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = 10_000f,
            )
        }
        val speed = speedPercent.coerceIn(50, 150) / 100f
        val effectiveStiffness = (stiffness * stiffnessMultiplier * speed * speed).coerceIn(120f, 3600f)
        val effectiveDamping = (dampingRatio * dampingMultiplier).coerceIn(0.60f, 1.0f)
        return spring(dampingRatio = effectiveDamping, stiffness = effectiveStiffness)
    }

    fun <T> tweenSpec(
        multiplier: Float = 1f,
        easing: Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f),
    ): TweenSpec<T> = tween(
        durationMillis = durationMs(multiplier),
        easing = easing,
    )
}

fun resolveMotionProfile(
    preset: AnimationPreset,
    speedPercent: Int = 100,
): MotionProfile {
    val clampedSpeed = speedPercent.coerceIn(50, 150)
    return when (preset) {
        AnimationPreset.Snappy -> MotionProfile(
            preset = preset,
            speedPercent = clampedSpeed,
            dampingRatio = 0.90f,
            stiffness = 780f,
            baseDurationMs = 150,
            scaleAmount = 0.96f,
            reduced = false,
        )
        AnimationPreset.Fluid -> MotionProfile(
            preset = preset,
            speedPercent = clampedSpeed,
            dampingRatio = 0.84f,
            stiffness = 430f,
            baseDurationMs = 220,
            scaleAmount = 0.94f,
            reduced = false,
        )
        AnimationPreset.Minimal -> MotionProfile(
            preset = preset,
            speedPercent = clampedSpeed,
            dampingRatio = 0.96f,
            stiffness = 620f,
            baseDurationMs = 120,
            scaleAmount = 0.985f,
            reduced = false,
        )
        AnimationPreset.Reduced -> MotionProfile(
            preset = preset,
            speedPercent = clampedSpeed,
            dampingRatio = 1.0f,
            stiffness = 10_000f,
            baseDurationMs = 0,
            scaleAmount = 1.0f,
            reduced = true,
        )
    }
}

val LocalMotionProfile = staticCompositionLocalOf { resolveMotionProfile(AnimationPreset.Fluid, 100) }
