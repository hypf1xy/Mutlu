package com.hafif.launcher.platform

import com.hafif.launcher.bridge.CoreAccentPalette
import com.hafif.launcher.bridge.CoreAnimationPreset
import com.hafif.launcher.bridge.CoreCommand
import com.hafif.launcher.bridge.CoreDockStyle
import com.hafif.launcher.bridge.CoreUiDensityScale
import com.hafif.launcher.bridge.LauncherSettings
import com.hafif.launcher.bridge.RecoveryStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreV4PrefsMigrationTest {

    private fun customizedLegacy() = LegacyCoreV4PrefsSnapshot(
        accentPalette = AccentPalette.Rose,
        themedIconColor = ThemedIconColor.Mono,
        themedOverPack = true,
        uiDensityScale = UiDensityScale.Balanced,
        dockStyle = DockStyle.Pill,
        dockAlphaPercent = 72,
        dockBottomOffsetDp = 12,
        animationPreset = AnimationPreset.Snappy,
        animationSpeedPercent = 125,
        adaptiveNormalizeIcons = false,
        hideAllLabels = true,
        showFolderChromeInOpen = true,
        splitSwipeDownEnabled = false,
        showAtAGlance = false,
        wallpaperDimPercent = 30,
    )

    @Test
    fun freshInstallKeeps2027DefaultsAndMarksSeeded() {
        val (markSeeded, cmds) = planCoreV4SeedCommands(
            loadStatus = RecoveryStatus.CreatedDefault,
            alreadySeeded = false,
            currentSettings = LauncherSettings(),
            legacy = customizedLegacy(),
        )
        assertTrue(markSeeded)
        assertTrue(cmds.isEmpty())
    }

    @Test
    fun upgradeFromPriorSchemaSeedsOnceAndSkipsSubsequentRuns() {
        val (markSeeded, cmds) = planCoreV4SeedCommands(
            loadStatus = RecoveryStatus.Clean,
            alreadySeeded = false,
            currentSettings = LauncherSettings(),
            legacy = customizedLegacy(),
        )
        assertTrue(markSeeded)
        assertEquals(2, cmds.size)
        val replace = cmds[0] as CoreCommand.ReplaceSettings
        assertEquals(CoreAccentPalette.Rose, replace.settings.accentPalette)
        assertEquals(CoreDockStyle.Pill, replace.settings.dockStyle)
        assertEquals(CoreAnimationPreset.Snappy, replace.settings.animationPreset)
        assertEquals(CoreUiDensityScale.Balanced, replace.settings.uiDensityScale)
        assertEquals(72.toUByte(), replace.settings.dockAlphaPercent)
        assertEquals(30.toUByte(), replace.settings.wallpaperDimPercent)
        val glance = cmds[1] as CoreCommand.SetAtAGlanceConfig
        assertEquals(false, glance.enabled)

        // Second run must not emit any seed commands
        val (markAgain, cmdsAgain) = planCoreV4SeedCommands(
            loadStatus = RecoveryStatus.Clean,
            alreadySeeded = true,
            currentSettings = replace.settings,
            legacy = customizedLegacy(),
        )
        assertTrue(markAgain)
        assertTrue(cmdsAgain.isEmpty())
    }
}
