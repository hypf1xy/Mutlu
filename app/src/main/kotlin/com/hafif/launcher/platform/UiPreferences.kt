package com.hafif.launcher.platform

import android.content.Context
import androidx.core.content.edit

enum class GestureAction { None, Search, Drawer, Notifications, ControlPanel, LockScreen, Flashlight }
enum class PageTransitionEffect { Standard, Depth, Scale }
enum class DockStyle { Glass, Dark, Transparent, Pill, Hidden }
enum class UiDensityScale(val scale: Float, val percent: Int) {
    Compact(0.85f, 85),
    Balanced(0.92f, 92),
    Default(1.0f, 100),
}
enum class AnimationPreset { Snappy, Fluid, Minimal, Reduced }
enum class AccentPalette { Blue, Teal, Emerald, Amber, Rose, Violet, Slate }
enum class ThemedIconColor { Auto, Blue, Emerald, Amber, Rose, Violet, Mono }
enum class NotificationBadgeMode { Off, Dot, Count }

val DEFAULT_CONTROL_PANEL_TILES: List<String> = listOf(
    "torch",
    "wifi",
    "bluetooth",
    "sound",
    "dnd",
    "display",
    "settings",
    "lock",
    "search",
    "restart",
)

val ALL_CONTROL_PANEL_TILES: List<String> = listOf(
    "torch",
    "wifi",
    "bluetooth",
    "sound",
    "dnd",
    "display",
    "battery",
    "settings",
    "notifications",
    "lock",
    "search",
    "drawer",
    "restart",
)

internal fun parseStringListCsv(raw: String?, allowed: Set<String>? = null): List<String> {
    if (raw.isNullOrBlank()) return emptyList()
    val seen = LinkedHashSet<String>()
    raw.split(",").forEach { token ->
        val clean = token.trim()
        if (clean.isNotEmpty() && (allowed == null || clean in allowed)) {
            seen.add(clean)
        }
    }
    return seen.toList()
}

internal fun encodeStringListCsv(items: List<String>): String = items
    .map { it.replace(",", "").replace("\n", "").replace("\t", "").trim() }
    .filter { it.isNotEmpty() }
    .distinct()
    .joinToString(",")

data class DrawerTag(
    val id: String,
    val name: String,
    val colorArgb: Int,
)

class UiPreferences(context: Context) {
    private val prefs = context.getSharedPreferences("launcher_ui_prefs", Context.MODE_PRIVATE)

    var showAtAGlance: Boolean
        get() = prefs.getBoolean("show_at_a_glance", true)
        set(value) { prefs.edit { putBoolean("show_at_a_glance", value) } }

    var doubleTapAction: GestureAction
        get() = readGesture("double_tap_action", GestureAction.None)
        set(value) { prefs.edit { putString("double_tap_action", value.name) } }

    var swipeDownAction: GestureAction
        get() = readGesture("swipe_down_action", GestureAction.Notifications)
        set(value) { prefs.edit { putString("swipe_down_action", value.name) } }

    var swipeUpAction: GestureAction
        get() = readGesture("swipe_up_action", GestureAction.Drawer)
        set(value) { prefs.edit { putString("swipe_up_action", value.name) } }

    var splitSwipeDownEnabled: Boolean
        get() = prefs.getBoolean("split_swipe_down_enabled", true)
        set(value) { prefs.edit { putBoolean("split_swipe_down_enabled", value) } }

    var swipeDownLeftAction: GestureAction
        get() = readGesture("swipe_down_left_action", GestureAction.Notifications)
        set(value) { prefs.edit { putString("swipe_down_left_action", value.name) } }

    var swipeDownRightAction: GestureAction
        get() = readGesture("swipe_down_right_action", GestureAction.ControlPanel)
        set(value) { prefs.edit { putString("swipe_down_right_action", value.name) } }

    var swipeLeftAction: GestureAction
        get() = readGesture("swipe_left_action", GestureAction.None)
        set(value) { prefs.edit { putString("swipe_left_action", value.name) } }

    var swipeRightAction: GestureAction
        get() = readGesture("swipe_right_action", GestureAction.None)
        set(value) { prefs.edit { putString("swipe_right_action", value.name) } }

    var gesturesV2Migrated: Boolean
        get() = prefs.getBoolean("gestures_v2_migrated", false)
        set(value) { prefs.edit { putBoolean("gestures_v2_migrated", value) } }

    private fun readGesture(key: String, default: GestureAction): GestureAction {
        val raw = prefs.getString(key, null) ?: return default
        return GestureAction.entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: default
    }

    /** 0 = Otomatik (Adaptive), 3..6 = Sabit sütun sayısı. */
    var drawerColumns: Int
        get() = prefs.getInt("drawer_columns", 0).let { if (it in 3..6) it else 0 }
        set(value) {
            val safe = if (value in 3..6) value else 0
            prefs.edit { putInt("drawer_columns", safe) }
        }

    var showDrawerSuggested: Boolean
        get() = prefs.getBoolean("show_drawer_suggested", true)
        set(value) { prefs.edit { putBoolean("show_drawer_suggested", value) } }

    var showDrawerRecent: Boolean
        get() = prefs.getBoolean("show_drawer_recent", true)
        set(value) { prefs.edit { putBoolean("show_drawer_recent", value) } }

    var drawerRowSpacingDp: Int
        get() = prefs.getInt("drawer_row_spacing_dp", 16).coerceIn(8, 28)
        set(value) { prefs.edit { putInt("drawer_row_spacing_dp", value.coerceIn(8, 28)) } }

    var drawerLabelSizeSp: Int
        get() = prefs.getInt("drawer_label_size_sp", 12).coerceIn(10, 15)
        set(value) { prefs.edit { putInt("drawer_label_size_sp", value.coerceIn(10, 15)) } }

    var drawerBottomAligned: Boolean
        get() = prefs.getBoolean("drawer_bottom_aligned", false)
        set(value) { prefs.edit { putBoolean("drawer_bottom_aligned", value) } }

    var pageTransitionEffect: PageTransitionEffect
        get() = when (prefs.getString("page_transition_effect", "standard")) {
            "depth" -> PageTransitionEffect.Depth
            "scale" -> PageTransitionEffect.Scale
            else -> PageTransitionEffect.Standard
        }
        set(value) {
            val raw = when (value) {
                PageTransitionEffect.Standard -> "standard"
                PageTransitionEffect.Depth -> "depth"
                PageTransitionEffect.Scale -> "scale"
            }
            prefs.edit { putString("page_transition_effect", raw) }
        }

    var dockStyle: DockStyle
        get() = when (prefs.getString("dock_style", "glass")) {
            "dark" -> DockStyle.Dark
            "transparent" -> DockStyle.Transparent
            "pill" -> DockStyle.Pill
            "hidden" -> DockStyle.Hidden
            else -> DockStyle.Glass
        }
        set(value) {
            val raw = when (value) {
                DockStyle.Glass -> "glass"
                DockStyle.Dark -> "dark"
                DockStyle.Transparent -> "transparent"
                DockStyle.Pill -> "pill"
                DockStyle.Hidden -> "hidden"
            }
            prefs.edit { putString("dock_style", raw) }
        }

    var dockAlphaPercent: Int
        get() = prefs.getInt("dock_alpha_percent", 55).coerceIn(0, 100)
        set(value) { prefs.edit { putInt("dock_alpha_percent", value.coerceIn(0, 100)) } }

    var dockBottomOffsetDp: Int
        get() = prefs.getInt("dock_bottom_offset_dp", 6).coerceIn(0, 32)
        set(value) { prefs.edit { putInt("dock_bottom_offset_dp", value.coerceIn(0, 32)) } }

    var uiDensityScale: UiDensityScale
        get() = UiDensityScale.entries.firstOrNull {
            it.name.equals(prefs.getString("ui_density_scale", UiDensityScale.Compact.name), ignoreCase = true)
        } ?: UiDensityScale.Compact
        set(value) { prefs.edit { putString("ui_density_scale", value.name) } }

    var showFolderChromeInOpen: Boolean
        get() = prefs.getBoolean("show_folder_chrome_in_open", false)
        set(value) { prefs.edit { putBoolean("show_folder_chrome_in_open", value) } }

    var hideAllLabels: Boolean
        get() = prefs.getBoolean("hide_all_labels", false)
        set(value) { prefs.edit { putBoolean("hide_all_labels", value) } }

    var animationPreset: AnimationPreset
        get() = AnimationPreset.entries.firstOrNull {
            it.name.equals(prefs.getString("animation_preset", AnimationPreset.Fluid.name), ignoreCase = true)
        } ?: AnimationPreset.Fluid
        set(value) { prefs.edit { putString("animation_preset", value.name) } }

    var animationSpeedPercent: Int
        get() = prefs.getInt("animation_speed_percent", 100).coerceIn(50, 150)
        set(value) { prefs.edit { putInt("animation_speed_percent", value.coerceIn(50, 150)) } }

    var adaptiveNormalizeIcons: Boolean
        get() = prefs.getBoolean("adaptive_normalize_icons", true)
        set(value) { prefs.edit { putBoolean("adaptive_normalize_icons", value) } }

    var controlPanelTiles: List<String>
        get() = parseStringListCsv(
            prefs.getString("control_panel_tiles", null),
            ALL_CONTROL_PANEL_TILES.toSet(),
        ).ifEmpty { DEFAULT_CONTROL_PANEL_TILES }
        set(value) { prefs.edit { putString("control_panel_tiles", encodeStringListCsv(value)) } }

    var controlPanelApps: List<String>
        get() = parseStringListCsv(prefs.getString("control_panel_apps", null))
        set(value) { prefs.edit { putString("control_panel_apps", encodeStringListCsv(value)) } }

    var inLauncherIslandEnabled: Boolean
        get() = prefs.getBoolean("in_launcher_island_enabled", false)
        set(value) { prefs.edit { putBoolean("in_launcher_island_enabled", value) } }

    var inLauncherAssistiveEnabled: Boolean
        get() = prefs.getBoolean("in_launcher_assistive_enabled", false)
        set(value) { prefs.edit { putBoolean("in_launcher_assistive_enabled", value) } }

    var inLauncherBubbleEnabled: Boolean
        get() = prefs.getBoolean("in_launcher_bubble_enabled", false)
        set(value) { prefs.edit { putBoolean("in_launcher_bubble_enabled", value) } }

    var assistiveTouchEdgeRight: Boolean
        get() = prefs.getBoolean("assistive_touch_edge_right", true)
        set(value) { prefs.edit { putBoolean("assistive_touch_edge_right", value) } }

    var assistiveTouchYFractionPercent: Int
        get() = prefs.getInt("assistive_touch_y_fraction_pct", 55).coerceIn(12, 85)
        set(value) { prefs.edit { putInt("assistive_touch_y_fraction_pct", value.coerceIn(12, 85)) } }

    var showHomeSearchBar: Boolean
        get() = prefs.getBoolean("show_home_search_bar", true)
        set(value) { prefs.edit { putBoolean("show_home_search_bar", value) } }

    var wallpaperDimPercent: Int
        get() = prefs.getInt("wallpaper_dim_percent", 0).coerceIn(0, 60)
        set(value) { prefs.edit { putInt("wallpaper_dim_percent", value.coerceIn(0, 60)) } }

    var accentPalette: AccentPalette
        get() = AccentPalette.entries.firstOrNull {
            it.name.equals(prefs.getString("accent_palette", "Blue"), ignoreCase = true)
        } ?: AccentPalette.Blue
        set(value) { prefs.edit { putString("accent_palette", value.name) } }

    var themedIconColor: ThemedIconColor
        get() = ThemedIconColor.entries.firstOrNull {
            it.name.equals(prefs.getString("themed_icon_color", "Auto"), ignoreCase = true)
        } ?: ThemedIconColor.Auto
        set(value) { prefs.edit { putString("themed_icon_color", value.name) } }

    var themedOverPack: Boolean
        get() = prefs.getBoolean("themed_over_pack", false)
        set(value) { prefs.edit { putBoolean("themed_over_pack", value) } }

    var notificationBadgeMode: NotificationBadgeMode
        get() = NotificationBadgeMode.entries.firstOrNull {
            it.name.equals(prefs.getString("notification_badge_mode", "Dot"), ignoreCase = true)
        } ?: NotificationBadgeMode.Dot
        set(value) { prefs.edit { putString("notification_badge_mode", value.name) } }

    var coreV4PrefsSeeded: Boolean
        get() = prefs.getBoolean("core_v4_prefs_seeded", false)
        set(value) { prefs.edit { putBoolean("core_v4_prefs_seeded", value) } }

    /** Synchronous startup cache for API 29-32 attachBaseContext before Rust core loads. */
    var appLocaleCache: String
        get() = prefs.getString("app_locale_cache", "")?.takeIf { it == "en" || it == "tr" } ?: ""
        set(value) {
            val safe = if (value == "en" || value == "tr") value else ""
            prefs.edit { putString("app_locale_cache", safe) }
        }

    fun hasCustomizedKey(key: String): Boolean = prefs.contains(key)

    fun loadDrawerTags(): List<DrawerTag> {
        val raw = prefs.getString("drawer_tags_v1", null) ?: return emptyList()
        return raw.lineSequence()
            .filter { it.isNotBlank() }
            .mapNotNull { line ->
                val parts = line.split("\t")
                if (parts.size != 3) return@mapNotNull null
                val color = parts[2].toLongOrNull(16)?.toInt() ?: 0xFF2563EB.toInt()
                DrawerTag(id = parts[0], name = parts[1], colorArgb = color)
            }
            .toList()
    }

    fun saveDrawerTags(tags: List<DrawerTag>) {
        val serialized = tags.joinToString("\n") { tag ->
            val safeId = tag.id.replace("\t", "").replace("\n", "")
            val safeName = tag.name.replace("\t", " ").replace("\n", " ").trim()
            val hex = tag.colorArgb.toUInt().toString(16)
            "$safeId\t$safeName\t$hex"
        }
        prefs.edit { putString("drawer_tags_v1", serialized) }
    }

    fun loadAppTagAssignments(): Map<String, Set<String>> {
        val raw = prefs.getString("drawer_tag_map_v1", null) ?: return emptyMap()
        val out = LinkedHashMap<String, Set<String>>()
        raw.lineSequence()
            .filter { it.isNotBlank() }
            .forEach { line ->
                val parts = line.split("\t")
                if (parts.size == 2 && parts[1].isNotBlank()) {
                    val ids = parts[1].split(",").filter { it.isNotBlank() }.toSet()
                    if (ids.isNotEmpty()) out[parts[0]] = ids
                }
            }
        return out
    }

    fun saveAppTagAssignments(map: Map<String, Set<String>>) {
        val serialized = map.entries
            .filter { it.value.isNotEmpty() }
            .joinToString("\n") { (stableId, ids) ->
                val safeKey = stableId.replace("\t", "").replace("\n", "")
                val cleanIds = ids.joinToString(",") { it.replace(",", "").replace("\t", "").replace("\n", "") }
                "$safeKey\t$cleanIds"
            }
        prefs.edit { putString("drawer_tag_map_v1", serialized) }
    }

    fun exportAllAsMap(): Map<String, String> = prefs.all.mapNotNull { (k, v) ->
        if (v == null) null else k to "${v::class.java.simpleName}:$v"
    }.toMap()

    fun exportAsBackupText(): String = encodeUiPrefsBackupText(prefs.all)

    fun importFromBackupText(blob: String) {
        val entries = decodeUiPrefsBackupText(blob)
        if (entries.isEmpty()) return
        prefs.edit {
            for (entry in entries) {
                when (entry) {
                    is UiPrefEntry.BoolVal -> putBoolean(entry.key, entry.value)
                    is UiPrefEntry.IntVal -> putInt(entry.key, entry.value)
                    is UiPrefEntry.StrVal -> putString(entry.key, entry.value)
                }
            }
        }
    }
}

internal sealed interface UiPrefEntry {
    val key: String
    data class BoolVal(override val key: String, val value: Boolean) : UiPrefEntry
    data class IntVal(override val key: String, val value: Int) : UiPrefEntry
    data class StrVal(override val key: String, val value: String) : UiPrefEntry
}

internal fun encodeUiPrefsBackupText(allPrefs: Map<String, *>): String = allPrefs.entries
    .mapNotNull { (k, v) ->
        when (v) {
            is Boolean -> "B\t$k\t$v"
            is Int -> "I\t$k\t$v"
            is String -> {
                val b64 = java.util.Base64.getEncoder().encodeToString(v.encodeToByteArray())
                "S\t$k\t$b64"
            }
            else -> null
        }
    }
    .joinToString("\n")

internal fun decodeUiPrefsBackupText(blob: String): List<UiPrefEntry> {
    if (blob.isBlank()) return emptyList()
    val allowedBool = setOf(
        "show_at_a_glance", "gestures_v2_migrated", "show_drawer_suggested",
        "show_drawer_recent", "drawer_bottom_aligned", "show_home_search_bar", "themed_over_pack",
        "show_folder_chrome_in_open", "hide_all_labels", "adaptive_normalize_icons",
        "split_swipe_down_enabled", "in_launcher_island_enabled",
        "in_launcher_assistive_enabled", "in_launcher_bubble_enabled", "assistive_touch_edge_right",
        "core_v4_prefs_seeded",
    )
    val allowedInt = setOf(
        "drawer_columns", "drawer_row_spacing_dp", "drawer_label_size_sp", "wallpaper_dim_percent",
        "dock_alpha_percent", "dock_bottom_offset_dp", "animation_speed_percent",
        "assistive_touch_y_fraction_pct",
    )
    val allowedStr = setOf(
        "double_tap_action", "swipe_down_action", "swipe_up_action",
        "swipe_down_left_action", "swipe_down_right_action", "swipe_left_action", "swipe_right_action",
        "page_transition_effect", "dock_style", "ui_density_scale", "animation_preset",
        "accent_palette", "themed_icon_color", "drawer_tags_v1", "drawer_tag_map_v1",
        "notification_badge_mode", "control_panel_tiles", "control_panel_apps", "app_locale_cache",
    )
    val out = ArrayList<UiPrefEntry>()
    blob.lineSequence().forEach { line ->
        val parts = line.split("\t", limit = 3)
        if (parts.size != 3) return@forEach
        val type = parts[0]
        val key = parts[1]
        val raw = parts[2]
        when (type) {
            "B" -> if (key in allowedBool) raw.toBooleanStrictOrNull()?.let { out.add(UiPrefEntry.BoolVal(key, it)) }
            "I" -> if (key in allowedInt) raw.toIntOrNull()?.let { out.add(UiPrefEntry.IntVal(key, it)) }
            "S" -> if (key in allowedStr) {
                runCatching {
                    String(java.util.Base64.getDecoder().decode(raw), Charsets.UTF_8)
                }.onSuccess { out.add(UiPrefEntry.StrVal(key, it)) }
            }
        }
    }
    return out
}
