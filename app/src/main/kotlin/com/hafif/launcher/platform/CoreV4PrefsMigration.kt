package com.hafif.launcher.platform

import com.hafif.launcher.bridge.CoreAccentPalette
import com.hafif.launcher.bridge.CoreAnimationPreset
import com.hafif.launcher.bridge.CoreCommand
import com.hafif.launcher.bridge.CoreDockStyle
import com.hafif.launcher.bridge.CoreThemedIconColor
import com.hafif.launcher.bridge.CoreUiDensityScale
import com.hafif.launcher.bridge.LauncherSettings
import com.hafif.launcher.bridge.RecoveryStatus

fun AccentPalette.toCore(): CoreAccentPalette = CoreAccentPalette.entries.getOrElse(ordinal) { CoreAccentPalette.Blue }
fun CoreAccentPalette.toPlatform(): AccentPalette = AccentPalette.entries.getOrElse(ordinal) { AccentPalette.Blue }

fun ThemedIconColor.toCore(): CoreThemedIconColor = CoreThemedIconColor.entries.getOrElse(ordinal) { CoreThemedIconColor.Auto }
fun CoreThemedIconColor.toPlatform(): ThemedIconColor = ThemedIconColor.entries.getOrElse(ordinal) { ThemedIconColor.Auto }

fun UiDensityScale.toCore(): CoreUiDensityScale = CoreUiDensityScale.entries.getOrElse(ordinal) { CoreUiDensityScale.Compact }
fun CoreUiDensityScale.toPlatform(): UiDensityScale = UiDensityScale.entries.getOrElse(ordinal) { UiDensityScale.Compact }

fun DockStyle.toCore(): CoreDockStyle = CoreDockStyle.entries.getOrElse(ordinal) { CoreDockStyle.Glass }
fun CoreDockStyle.toPlatform(): DockStyle = DockStyle.entries.getOrElse(ordinal) { DockStyle.Glass }

fun AnimationPreset.toCore(): CoreAnimationPreset = CoreAnimationPreset.entries.getOrElse(ordinal) { CoreAnimationPreset.Fluid }
fun CoreAnimationPreset.toPlatform(): AnimationPreset = AnimationPreset.entries.getOrElse(ordinal) { AnimationPreset.Fluid }

data class LegacyCoreV4PrefsSnapshot(
    val accentPalette: AccentPalette,
    val themedIconColor: ThemedIconColor,
    val themedOverPack: Boolean,
    val uiDensityScale: UiDensityScale,
    val dockStyle: DockStyle,
    val dockAlphaPercent: Int,
    val dockBottomOffsetDp: Int,
    val animationPreset: AnimationPreset,
    val animationSpeedPercent: Int,
    val adaptiveNormalizeIcons: Boolean,
    val hideAllLabels: Boolean,
    val showFolderChromeInOpen: Boolean,
    val splitSwipeDownEnabled: Boolean,
    val showAtAGlance: Boolean,
    val wallpaperDimPercent: Int,
)

/**
 * Pure one-time migration planner: seeds Phase 1 UiPreferences into core v4 LauncherSettings
 * once after upgrading from schema v1/v2/v3. Fresh installs (`CreatedDefault`) keep 2027 defaults.
 */
internal fun planCoreV4SeedCommands(
    loadStatus: RecoveryStatus?,
    alreadySeeded: Boolean,
    currentSettings: LauncherSettings,
    legacy: LegacyCoreV4PrefsSnapshot,
): Pair<Boolean, List<CoreCommand>> {
    if (alreadySeeded || loadStatus == null || loadStatus == RecoveryStatus.NewerSchema) {
        return alreadySeeded to emptyList()
    }
    if (loadStatus == RecoveryStatus.CreatedDefault) {
        return true to emptyList()
    }
    val next = currentSettings.copy(
        accentPalette = legacy.accentPalette.toCore(),
        themedIconColor = legacy.themedIconColor.toCore(),
        themedOverPack = legacy.themedOverPack,
        uiDensityScale = legacy.uiDensityScale.toCore(),
        dockStyle = legacy.dockStyle.toCore(),
        dockAlphaPercent = legacy.dockAlphaPercent.coerceIn(0, 100).toUByte(),
        dockBottomOffsetDp = legacy.dockBottomOffsetDp.coerceIn(0, 32).toUByte(),
        animationPreset = legacy.animationPreset.toCore(),
        animationSpeedPercent = legacy.animationSpeedPercent.coerceIn(50, 150).toUByte(),
        adaptiveNormalizeIcons = legacy.adaptiveNormalizeIcons,
        hideAllLabels = legacy.hideAllLabels,
        showFolderChromeInOpen = legacy.showFolderChromeInOpen,
        splitSwipeDownEnabled = legacy.splitSwipeDownEnabled,
        atAGlanceEnabled = legacy.showAtAGlance,
        wallpaperDimPercent = legacy.wallpaperDimPercent.coerceIn(0, 60).toUByte(),
    )
    return true to listOf(
        CoreCommand.ReplaceSettings(next),
        CoreCommand.SetAtAGlanceConfig(legacy.showAtAGlance, currentSettings.atAGlanceSlots),
    )
}
