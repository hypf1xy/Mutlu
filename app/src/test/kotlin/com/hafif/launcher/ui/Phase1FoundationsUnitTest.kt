package com.hafif.launcher.ui

import com.hafif.launcher.platform.ALL_CONTROL_PANEL_TILES
import com.hafif.launcher.platform.AnimationPreset
import com.hafif.launcher.platform.DEFAULT_CONTROL_PANEL_TILES
import com.hafif.launcher.platform.DockStyle
import com.hafif.launcher.platform.GestureAction
import com.hafif.launcher.platform.UiDensityScale
import com.hafif.launcher.platform.UiPrefEntry
import com.hafif.launcher.platform.decodeUiPrefsBackupText
import com.hafif.launcher.platform.encodeStringListCsv
import com.hafif.launcher.platform.encodeUiPrefsBackupText
import com.hafif.launcher.platform.parseStringListCsv
import com.hafif.launcher.platform.shouldExecuteRestart
import com.hafif.launcher.ui.theme.clampAnimationSpeedPercent
import com.hafif.launcher.ui.theme.clampDockAlphaPercent
import com.hafif.launcher.ui.theme.clampDockBottomOffsetDp
import com.hafif.launcher.ui.theme.resolveDensitySpec
import com.hafif.launcher.ui.theme.resolveMotionProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase1FoundationsUnitTest {

    @Test
    fun uiPrefsBackupRoundTripPreservesAllPhase1Keys() {
        val original = linkedMapOf<String, Any>(
            "ui_density_scale" to UiDensityScale.Compact.name,
            "show_folder_chrome_in_open" to false,
            "hide_all_labels" to true,
            "dock_style" to "transparent",
            "dock_alpha_percent" to 35,
            "dock_bottom_offset_dp" to 12,
            "animation_preset" to AnimationPreset.Snappy.name,
            "animation_speed_percent" to 125,
            "adaptive_normalize_icons" to true,
            "split_swipe_down_enabled" to true,
            "swipe_down_left_action" to GestureAction.Notifications.name,
            "swipe_down_right_action" to GestureAction.ControlPanel.name,
            "swipe_left_action" to GestureAction.Search.name,
            "swipe_right_action" to GestureAction.None.name,
            "control_panel_tiles" to "torch,wifi,lock,restart",
            "control_panel_apps" to "com.a/.Main,com.b/.Main",
            "in_launcher_island_enabled" to true,
            "in_launcher_assistive_enabled" to false,
            "in_launcher_bubble_enabled" to true,
            "assistive_touch_edge_right" to false,
            "assistive_touch_y_fraction_pct" to 42,
        )

        val encoded = encodeUiPrefsBackupText(original)
        val decoded = decodeUiPrefsBackupText(encoded)
        assertEquals(original.size, decoded.size)

        val byKey = decoded.associateBy { it.key }
        assertEquals(UiPrefEntry.StrVal("ui_density_scale", "Compact"), byKey["ui_density_scale"])
        assertEquals(UiPrefEntry.BoolVal("hide_all_labels", true), byKey["hide_all_labels"])
        assertEquals(UiPrefEntry.IntVal("dock_alpha_percent", 35), byKey["dock_alpha_percent"])
        assertEquals(UiPrefEntry.IntVal("dock_bottom_offset_dp", 12), byKey["dock_bottom_offset_dp"])
        assertEquals(UiPrefEntry.StrVal("dock_style", "transparent"), byKey["dock_style"])
        assertEquals(UiPrefEntry.StrVal("swipe_down_right_action", "ControlPanel"), byKey["swipe_down_right_action"])
        assertEquals(UiPrefEntry.StrVal("control_panel_tiles", "torch,wifi,lock,restart"), byKey["control_panel_tiles"])
        assertEquals(UiPrefEntry.IntVal("assistive_touch_y_fraction_pct", 42), byKey["assistive_touch_y_fraction_pct"])
    }

    @Test
    fun uiPrefsDecodeIgnoresUnknownKeysAndPreservesExistingV2Compatibility() {
        val mixed = encodeUiPrefsBackupText(
            mapOf(
                "show_at_a_glance" to false,
                "drawer_columns" to 5,
                "unknown_key" to "drop-me",
            ),
        )
        val decoded = decodeUiPrefsBackupText(mixed)
        assertEquals(2, decoded.size)
        assertTrue(decoded.contains(UiPrefEntry.BoolVal("show_at_a_glance", false)))
        assertTrue(decoded.contains(UiPrefEntry.IntVal("drawer_columns", 5)))
    }

    @Test
    fun csvControlPanelHelpersDeduplicateAndFilterAllowed() {
        val parsed = parseStringListCsv(
            "torch, wifi, unknown, torch, lock, restart",
            ALL_CONTROL_PANEL_TILES.toSet(),
        )
        assertEquals(listOf("torch", "wifi", "lock", "restart"), parsed)
        assertEquals("torch,wifi,lock", encodeStringListCsv(listOf("torch", "wifi", "torch", "lock", "")))
        assertTrue(DEFAULT_CONTROL_PANEL_TILES.contains("torch"))
        assertTrue(DEFAULT_CONTROL_PANEL_TILES.contains("restart"))
        assertTrue(DockStyle.entries.containsAll(listOf(DockStyle.Transparent, DockStyle.Pill, DockStyle.Hidden)))
    }

    @Test
    fun motionProfileScalesSpeedAndDisablesMovementWhenReduced() {
        val fluid = resolveMotionProfile(AnimationPreset.Fluid, 100)
        val fluidFast = resolveMotionProfile(AnimationPreset.Fluid, 150)
        val snappy = resolveMotionProfile(AnimationPreset.Snappy, 100)
        val reduced = resolveMotionProfile(AnimationPreset.Reduced, 100)

        assertTrue(snappy.durationMs() < fluid.durationMs())
        assertTrue(fluidFast.durationMs() < fluid.durationMs())
        assertEquals(0, reduced.durationMs())
        assertTrue(reduced.reduced)
        assertEquals(50, clampAnimationSpeedPercent(10))
        assertEquals(150, clampAnimationSpeedPercent(240))
    }

    @Test
    fun densitySpecScalesDownCompactlyAndClampsDockBounds() {
        val compact = resolveDensitySpec(UiDensityScale.Compact, dockBottomOffsetDp = -8)
        val balanced = resolveDensitySpec(UiDensityScale.Balanced, dockBottomOffsetDp = 6)
        val normal = resolveDensitySpec(UiDensityScale.Default, dockBottomOffsetDp = 99)

        assertTrue(compact.drawerIconSizeDp < balanced.drawerIconSizeDp)
        assertTrue(balanced.drawerIconSizeDp < normal.drawerIconSizeDp)
        assertTrue(compact.menuRowVerticalPaddingDp <= normal.menuRowVerticalPaddingDp)
        assertEquals(0f, compact.dockBottomMarginDp, 0.001f)
        assertEquals(32f, normal.dockBottomMarginDp, 0.001f)
        assertEquals(0, clampDockAlphaPercent(-20))
        assertEquals(100, clampDockAlphaPercent(140))
        assertEquals(0, clampDockBottomOffsetDp(-4))
        assertEquals(32, clampDockBottomOffsetDp(50))
    }

    @Test
    fun restartGuardPreventsDuplicateInvocations() {
        var flag = false
        val first = shouldExecuteRestart(flag) {
            if (!flag) {
                flag = true
                true
            } else {
                false
            }
        }
        val second = shouldExecuteRestart(flag) { true }
        assertTrue(first)
        assertFalse(second)
    }
}
