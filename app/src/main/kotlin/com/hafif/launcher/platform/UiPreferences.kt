package com.hafif.launcher.platform

import android.content.Context
import androidx.core.content.edit

enum class GestureAction { None, Search, Drawer, Notifications, LockScreen, Flashlight }
enum class PageTransitionEffect { Standard, Depth, Scale }
enum class DockStyle { Glass, Dark, Hidden }
enum class AccentPalette { Blue, Teal, Emerald, Amber, Rose, Violet, Slate }
enum class ThemedIconColor { Auto, Blue, Emerald, Amber, Rose, Violet, Mono }
enum class NotificationBadgeMode { Off, Dot, Count }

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
        get() = readGesture("swipe_down_action", GestureAction.Search)
        set(value) { prefs.edit { putString("swipe_down_action", value.name) } }

    var swipeUpAction: GestureAction
        get() = readGesture("swipe_up_action", GestureAction.Drawer)
        set(value) { prefs.edit { putString("swipe_up_action", value.name) } }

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
            "hidden" -> DockStyle.Hidden
            else -> DockStyle.Glass
        }
        set(value) {
            val raw = when (value) {
                DockStyle.Glass -> "glass"
                DockStyle.Dark -> "dark"
                DockStyle.Hidden -> "hidden"
            }
            prefs.edit { putString("dock_style", raw) }
        }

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
    )
    val allowedInt = setOf(
        "drawer_columns", "drawer_row_spacing_dp", "drawer_label_size_sp", "wallpaper_dim_percent",
    )
    val allowedStr = setOf(
        "double_tap_action", "swipe_down_action", "swipe_up_action", "page_transition_effect",
        "dock_style", "accent_palette", "themed_icon_color", "drawer_tags_v1", "drawer_tag_map_v1", "notification_badge_mode",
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
