package com.hafif.launcher.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import com.hafif.launcher.platform.UiDensityScale

/** Pure compact dimension tokens (in dp/sp numeric values) scaled by [UiDensityScale]. */
@Immutable
data class LauncherDensitySpec(
    val densityScale: UiDensityScale,
    val factor: Float,
    val iconScaleMultiplier: Float,
    val homeCellPaddingHorizontalDp: Float,
    val homeCellPaddingVerticalDp: Float,
    val homeLabelSizeSp: Float,
    val drawerItemPaddingDp: Float,
    val drawerRowSpacingFactor: Float,
    val drawerIconSizeDp: Float,
    val folderIconSpacingDp: Float,
    val folderPaddingDp: Float,
    val dockHorizontalPaddingDp: Float,
    val dockVerticalPaddingDp: Float,
    val dockCornerRadiusDp: Float,
    val dockBottomMarginDp: Float,
    val dockItemVerticalBiasDp: Float,
    val menuRowHorizontalPaddingDp: Float,
    val menuRowVerticalPaddingDp: Float,
    val menuMinWidthDp: Float,
    val menuMaxWidthDp: Float,
    val menuCornerRadiusDp: Float,
    val menuIconSizeDp: Float,
    val menuFontSizeSp: Float,
)

fun resolveDensitySpec(
    densityScale: UiDensityScale,
    dockBottomOffsetDp: Int = 6,
): LauncherDensitySpec {
    val f = densityScale.scale.coerceIn(0.80f, 1.05f)
    val clampedOffset = dockBottomOffsetDp.coerceIn(0, 32).toFloat()
    return LauncherDensitySpec(
        densityScale = densityScale,
        factor = f,
        iconScaleMultiplier = f,
        homeCellPaddingHorizontalDp = (3f * f).coerceIn(2f, 4f),
        homeCellPaddingVerticalDp = (4f * f).coerceIn(2f, 6f),
        homeLabelSizeSp = (11.5f * f).coerceIn(9.5f, 12.5f),
        drawerItemPaddingDp = (6f * f).coerceIn(4f, 8f),
        drawerRowSpacingFactor = f,
        drawerIconSizeDp = (52f * f).coerceIn(42f, 56f),
        folderIconSpacingDp = (8f * f).coerceIn(5f, 10f),
        folderPaddingDp = (14f * f).coerceIn(10f, 18f),
        dockHorizontalPaddingDp = (12f * f).coerceIn(8f, 14f),
        dockVerticalPaddingDp = (6f * f).coerceIn(4f, 8f),
        dockCornerRadiusDp = (26f * f).coerceIn(20f, 30f),
        dockBottomMarginDp = clampedOffset,
        // Negative offset nudges icons slightly upward inside container to counter font/padding sink.
        dockItemVerticalBiasDp = -1f,
        menuRowHorizontalPaddingDp = (12f * f).coerceIn(10f, 14f),
        menuRowVerticalPaddingDp = (8f * f).coerceIn(6f, 10f),
        menuMinWidthDp = (210f * f).coerceIn(185f, 232f),
        menuMaxWidthDp = (268f * f).coerceIn(238f, 290f),
        menuCornerRadiusDp = (18f * f).coerceIn(14f, 22f),
        menuIconSizeDp = (18f * f).coerceIn(16f, 20f),
        menuFontSizeSp = (13.5f * f).coerceIn(12f, 14.5f),
    )
}

fun clampDockAlphaPercent(alphaPercent: Int): Int = alphaPercent.coerceIn(0, 100)
fun clampDockBottomOffsetDp(offsetDp: Int): Int = offsetDp.coerceIn(0, 32)
fun clampAnimationSpeedPercent(speedPercent: Int): Int = speedPercent.coerceIn(50, 150)

val LocalLauncherDensity = staticCompositionLocalOf { resolveDensitySpec(UiDensityScale.Compact, 6) }
