package com.hafif.launcher.extended.mcp

import com.hafif.launcher.bridge.AppKey
import com.hafif.launcher.bridge.AtAGlanceSlot
import com.hafif.launcher.bridge.BuiltinWidgetItem
import com.hafif.launcher.bridge.BuiltinWidgetKind
import com.hafif.launcher.bridge.BuiltinWidgetStyle
import com.hafif.launcher.bridge.CoreCommand
import com.hafif.launcher.bridge.CoreSnapshot
import com.hafif.launcher.bridge.CoreTxCoordinator
import com.hafif.launcher.bridge.DockItem
import com.hafif.launcher.bridge.GridPos
import com.hafif.launcher.bridge.HomeItemKind
import com.hafif.launcher.bridge.LauncherState
import com.hafif.launcher.bridge.PostcardCodec
import com.hafif.launcher.bridge.RustCore
import com.hafif.launcher.bridge.SearchResponse
import com.hafif.launcher.bridge.SettingsSearchResponse
import com.hafif.launcher.bridge.WorkspaceMode
import com.hafif.launcher.extended.core.optBoolean
import com.hafif.launcher.extended.core.optInt
import com.hafif.launcher.extended.core.optList
import com.hafif.launcher.extended.core.optLong
import com.hafif.launcher.extended.core.optString
import kotlinx.coroutines.runBlocking

internal data class McpToolSpec(
    val name: String,
    val description: String,
    val inputSchema: Map<String, Any?>,
    val readOnly: Boolean,
) {
    fun toJsonMap(): Map<String, Any?> = linkedMapOf(
        "name" to name,
        "description" to description,
        "inputSchema" to inputSchema,
    )
}

internal data class McpToolOutcome(
    val isError: Boolean,
    val payload: Map<String, Any?>,
)

internal class McpToolDispatcher(
    private val coordinator: CoreTxCoordinator,
    private val stateFilePath: String,
    private val onExternalSnapshot: (CoreSnapshot) -> Unit,
    private val searchAppsFn: (String, Long, Int) -> Result<SearchResponse> = { q, now, lim ->
        RustCore.search(q, now, lim)
    },
    private val searchSettingsFn: (String, Int) -> Result<SettingsSearchResponse> = { q, lim ->
        RustCore.searchSettings(q, lim)
    },
    private val clockMs: () -> Long = System::currentTimeMillis,
) {
    fun listTools(): List<McpToolSpec> = TOOL_SPECS

    fun callTool(name: String, args: Map<String, Any?>): McpToolOutcome {
        val spec = TOOL_BY_NAME[name]
            ?: return errorOutcome("Unknown or disallowed tool: $name")
        return runBlocking {
            try {
                when (spec.name) {
                    "launcher_get_state" -> handleGetState()
                    "launcher_search_apps" -> handleSearchApps(args)
                    "launcher_search_settings" -> handleSearchSettings(args)
                    "launcher_list_pages" -> handleListPages()
                    "launcher_set_workspace_mode" -> handleSetWorkspaceMode(args)
                    "launcher_set_app_hidden" -> handleSetAppHidden(args)
                    "launcher_set_custom_label" -> handleSetCustomLabel(args)
                    "launcher_place_home_item" -> handlePlaceHomeItem(args)
                    "launcher_move_home_item" -> handleMoveHomeItem(args)
                    "launcher_remove_home_item" -> handleRemoveHomeItem(args)
                    "launcher_create_folder" -> handleCreateFolder(args)
                    "launcher_rename_folder" -> handleRenameFolder(args)
                    "launcher_set_dock_item" -> handleSetDockItem(args)
                    "launcher_set_at_a_glance" -> handleSetAtAGlance(args)
                    "launcher_place_builtin_widget" -> handlePlaceBuiltinWidget(args)
                    "launcher_update_builtin_widget" -> handleUpdateBuiltinWidget(args)
                    "launcher_reorder_pages" -> handleReorderPages(args)
                    "launcher_set_app_locale" -> handleSetAppLocale(args)
                    else -> errorOutcome("Unhandled tool: $name")
                }
            } catch (e: IllegalArgumentException) {
                errorOutcome(e.message ?: "Invalid arguments")
            } catch (e: Exception) {
                errorOutcome(e.message ?: "Tool execution failed")
            }
        }
    }

    private suspend fun handleGetState(): McpToolOutcome {
        val snap = coordinator.getStateSnapshot().getOrElse {
            return errorOutcome(it.message ?: "Failed to read state")
        }
        return okOutcome(stateSummary(snap))
    }

    private fun handleSearchApps(args: Map<String, Any?>): McpToolOutcome {
        val query = requireString(args, "query")
        val limit = (args.optInt("limit") ?: 16).coerceIn(1, 50)
        val res = searchAppsFn(query, clockMs(), limit).getOrElse {
            return errorOutcome(it.message ?: "Search failed")
        }
        return okOutcome(
            linkedMapOf(
                "hits" to res.hits.map { hit ->
                    linkedMapOf(
                        "packageName" to hit.key.packageName,
                        "activityName" to hit.key.activityName,
                        "userSerial" to hit.key.userSerial.toLong(),
                        "score" to hit.score.toLong(),
                        "matchKind" to hit.matchKind.name,
                    )
                },
                "calc" to res.calc?.let { c ->
                    linkedMapOf("expression" to c.expression, "value" to c.value, "formatted" to c.formatted)
                },
            ),
        )
    }

    private fun handleSearchSettings(args: Map<String, Any?>): McpToolOutcome {
        val query = requireString(args, "query")
        val limit = (args.optInt("limit") ?: 16).coerceIn(1, 50)
        val res = searchSettingsFn(query, limit).getOrElse {
            return errorOutcome(it.message ?: "Settings search failed")
        }
        return okOutcome(
            linkedMapOf(
                "hits" to res.hits.map { h ->
                    linkedMapOf(
                        "id" to h.id,
                        "route" to h.route.name,
                        "title" to h.title,
                        "section" to h.section,
                        "score" to h.score.toLong(),
                    )
                },
            ),
        )
    }

    private suspend fun handleListPages(): McpToolOutcome {
        val snap = coordinator.getStateSnapshot().getOrElse {
            return errorOutcome(it.message ?: "Failed to read state")
        }
        val s = snap.state
        val pages = (0 until s.pageCount.toInt()).map { p ->
            val items = s.homeItems.filter { it.pos.page.toInt() == p }
            linkedMapOf(
                "page" to p,
                "isDefault" to (p == s.defaultPage.toInt()),
                "itemCount" to items.size,
                "itemIds" to items.map { it.id.toLong() },
            )
        }
        return okOutcome(linkedMapOf("pageCount" to s.pageCount.toInt(), "defaultPage" to s.defaultPage.toInt(), "pages" to pages))
    }

    private suspend fun mutate(cmd: CoreCommand, extra: Map<String, Any?> = emptyMap()): McpToolOutcome {
        val tx = coordinator.mutateAndPersist(stateFilePath, cmd).getOrElse {
            return errorOutcome(it.message ?: "Mutation failed")
        }
        onExternalSnapshot(tx.snapshot)
        val out = LinkedHashMap<String, Any?>()
        out["ok"] = true
        out["revision"] = tx.snapshot.revision
        out.putAll(extra)
        return okOutcome(out)
    }

    private suspend fun handleSetWorkspaceMode(args: Map<String, Any?>): McpToolOutcome {
        val raw = requireString(args, "mode")
        val mode = parseEnum<WorkspaceMode>(raw, "mode")
        return mutate(CoreCommand.SetWorkspaceMode(mode), mapOf("mode" to mode.name))
    }

    private suspend fun handleSetAppHidden(args: Map<String, Any?>): McpToolOutcome {
        val key = requireAppKey(args)
        val hidden = args.optBoolean("hidden") ?: throw IllegalArgumentException("Missing boolean 'hidden'")
        return mutate(CoreCommand.SetAppHidden(key, hidden), mapOf("hidden" to hidden))
    }

    private suspend fun handleSetCustomLabel(args: Map<String, Any?>): McpToolOutcome {
        val key = requireAppKey(args)
        val label = args.optString("label")?.takeIf { it.isNotBlank() }
        return mutate(CoreCommand.SetCustomLabel(key, label), mapOf("label" to label))
    }

    private suspend fun handlePlaceHomeItem(args: Map<String, Any?>): McpToolOutcome {
        val key = requireAppKey(args)
        val pos = requireGridPos(args)
        return mutate(CoreCommand.PlaceHomeItem(HomeItemKind.App(key), pos))
    }

    private suspend fun handleMoveHomeItem(args: Map<String, Any?>): McpToolOutcome {
        val itemId = requireULong(args, "itemId")
        val pos = requireGridPos(args)
        return mutate(CoreCommand.MoveHomeItem(itemId, pos), mapOf("itemId" to itemId.toLong()))
    }

    private suspend fun handleRemoveHomeItem(args: Map<String, Any?>): McpToolOutcome {
        val itemId = requireULong(args, "itemId")
        return mutate(CoreCommand.RemoveHomeItem(itemId), mapOf("itemId" to itemId.toLong()))
    }

    private suspend fun handleCreateFolder(args: Map<String, Any?>): McpToolOutcome {
        val firstId = requireULong(args, "firstItemId")
        val secondId = requireULong(args, "secondItemId")
        val title = requireString(args, "title").take(64)
        return mutate(CoreCommand.CreateFolderFromPair(firstId, secondId, title), mapOf("title" to title))
    }

    private suspend fun handleRenameFolder(args: Map<String, Any?>): McpToolOutcome {
        val folderId = requireULong(args, "folderId")
        val title = requireString(args, "title").take(64)
        return mutate(CoreCommand.RenameFolder(folderId, title), mapOf("folderId" to folderId.toLong(), "title" to title))
    }

    private suspend fun handleSetDockItem(args: Map<String, Any?>): McpToolOutcome {
        val slot = (args.optInt("slot") ?: throw IllegalArgumentException("Missing 'slot'")).coerceIn(0, 15).toUByte()
        val pkg = args.optString("packageName")
        val item = if (pkg.isNullOrBlank()) {
            null
        } else {
            DockItem.App(requireAppKey(args))
        }
        return mutate(CoreCommand.SetDockItem(slot, item), mapOf("slot" to slot.toInt()))
    }

    private suspend fun handleSetAtAGlance(args: Map<String, Any?>): McpToolOutcome {
        val enabled = args.optBoolean("enabled") ?: throw IllegalArgumentException("Missing boolean 'enabled'")
        val slotNames = args.optList("slots")?.mapNotNull { it as? String }
            ?: throw IllegalArgumentException("Missing string array 'slots'")
        val slots = slotNames.map { parseEnum<AtAGlanceSlot>(it, "slots") }
        return mutate(
            CoreCommand.SetAtAGlanceConfig(enabled, slots),
            mapOf("enabled" to enabled, "slots" to slots.map { it.name }),
        )
    }

    private suspend fun handlePlaceBuiltinWidget(args: Map<String, Any?>): McpToolOutcome {
        val kind = parseEnum<BuiltinWidgetKind>(requireString(args, "kind"), "kind")
        val style = args.optString("style")?.let { parseEnum<BuiltinWidgetStyle>(it, "style") }
            ?: BuiltinWidgetStyle.Tonal
        val label = args.optString("label").orEmpty().take(80)
        val note = args.optString("note").orEmpty().take(512)
        val targetEpochMs = args.optLong("targetEpochMs")
        val pos = requireGridPos(args, defaultSpanX = 2, defaultSpanY = 1)
        val widget = BuiltinWidgetItem(
            id = 0uL,
            kind = kind,
            style = style,
            label = label,
            note = note,
            targetEpochMs = targetEpochMs,
        )
        return mutate(CoreCommand.PlaceBuiltinWidget(widget, pos), mapOf("kind" to kind.name))
    }

    private suspend fun handleUpdateBuiltinWidget(args: Map<String, Any?>): McpToolOutcome {
        val homeItemId = requireULong(args, "homeItemId")
        val kind = parseEnum<BuiltinWidgetKind>(requireString(args, "kind"), "kind")
        val style = parseEnum<BuiltinWidgetStyle>(requireString(args, "style"), "style")
        val label = args.optString("label").orEmpty().take(80)
        val note = args.optString("note").orEmpty().take(512)
        val targetEpochMs = args.optLong("targetEpochMs")
        return mutate(
            CoreCommand.UpdateBuiltinWidget(homeItemId, kind, style, label, note, targetEpochMs),
            mapOf("homeItemId" to homeItemId.toLong()),
        )
    }

    private suspend fun handleReorderPages(args: Map<String, Any?>): McpToolOutcome {
        val rawList = args.optList("order") ?: throw IllegalArgumentException("Missing array 'order'")
        val order = rawList.map { item ->
            val v = (item as? Number)?.toInt() ?: throw IllegalArgumentException("Order values must be integers")
            require(v >= 0) { "Page index must be >= 0" }
            v.toUShort()
        }
        return mutate(CoreCommand.ReorderPages(order), mapOf("order" to order.map { it.toInt() }))
    }

    private suspend fun handleSetAppLocale(args: Map<String, Any?>): McpToolOutcome {
        val tag = requireString(args, "localeTag")
        require(tag in setOf("", "en", "tr")) { "localeTag must be '', 'en', or 'tr'" }
        return mutate(CoreCommand.SetAppLocale(tag), mapOf("localeTag" to tag))
    }

    private fun stateSummary(snap: CoreSnapshot): Map<String, Any?> {
        val s: LauncherState = snap.state
        return linkedMapOf(
            "schemaVersion" to PostcardCodec.SCHEMA_VERSION.toInt(),
            "revision" to snap.revision,
            "workspaceMode" to s.settings.workspaceMode.name,
            "appLocale" to s.settings.appLocale,
            "atAGlanceEnabled" to s.settings.atAGlanceEnabled,
            "atAGlanceSlots" to s.settings.atAGlanceSlots.map { it.name },
            "grid" to linkedMapOf(
                "columns" to s.grid.columns.toInt(),
                "rows" to s.grid.rows.toInt(),
                "dockSlots" to s.grid.dockSlots.toInt(),
            ),
            "pageCount" to s.pageCount.toInt(),
            "defaultPage" to s.defaultPage.toInt(),
            "appCount" to s.apps.size,
            "hiddenAppCount" to s.apps.count { it.isHidden },
            "homeItemCount" to s.homeItems.size,
            "dockItemCount" to s.dockItems.count { it != null },
        )
    }

    private fun okOutcome(payload: Map<String, Any?>) = McpToolOutcome(isError = false, payload = payload)
    private fun errorOutcome(message: String) = McpToolOutcome(isError = true, payload = mapOf("error" to message))

    private fun requireString(args: Map<String, Any?>, key: String): String =
        args.optString(key) ?: throw IllegalArgumentException("Missing string '$key'")

    private fun requireULong(args: Map<String, Any?>, key: String): ULong {
        val v = args.optLong(key) ?: throw IllegalArgumentException("Missing integer '$key'")
        require(v >= 0L) { "'$key' must be >= 0" }
        return v.toULong()
    }

    private fun requireAppKey(args: Map<String, Any?>): AppKey = AppKey(
        packageName = requireString(args, "packageName"),
        activityName = requireString(args, "activityName"),
        userSerial = (args.optLong("userSerial") ?: 0L).coerceAtLeast(0L).toULong(),
    )

    private fun requireGridPos(
        args: Map<String, Any?>,
        defaultSpanX: Int = 1,
        defaultSpanY: Int = 1,
    ): GridPos = GridPos(
        page = (args.optInt("page") ?: 0).coerceAtLeast(0).toUShort(),
        col = (args.optInt("col") ?: 0).coerceIn(0, 12).toUByte(),
        row = (args.optInt("row") ?: 0).coerceIn(0, 12).toUByte(),
        spanX = (args.optInt("spanX") ?: defaultSpanX).coerceIn(1, 6).toUByte(),
        spanY = (args.optInt("spanY") ?: defaultSpanY).coerceIn(1, 6).toUByte(),
    )

    private inline fun <reified E : Enum<E>> parseEnum(raw: String, field: String): E =
        enumValues<E>().firstOrNull { it.name.equals(raw, ignoreCase = true) }
            ?: throw IllegalArgumentException(
                "Invalid '$field': '$raw'. Allowed: ${enumValues<E>().joinToString { it.name }}",
            )

    companion object {
        private fun objSchema(
            props: Map<String, Any?>,
            required: List<String> = emptyList(),
        ): Map<String, Any?> = linkedMapOf(
            "type" to "object",
            "properties" to props,
            "required" to required,
            "additionalProperties" to false,
        )

        private fun prop(type: String, desc: String): Map<String, Any?> =
            linkedMapOf("type" to type, "description" to desc)

        val TOOL_SPECS: List<McpToolSpec> = listOf(
            McpToolSpec("launcher_get_state", "Read launcher schema version, revision, grid, mode, and counts.", objSchema(emptyMap()), readOnly = true),
            McpToolSpec(
                "launcher_search_apps",
                "Search installed apps using Rust core fuzzy search.",
                objSchema(mapOf("query" to prop("string", "Search query"), "limit" to prop("integer", "Max results (1..50)")), listOf("query")),
                readOnly = true,
            ),
            McpToolSpec(
                "launcher_search_settings",
                "Search launcher settings entries using Rust core index.",
                objSchema(mapOf("query" to prop("string", "Search query"), "limit" to prop("integer", "Max results (1..50)")), listOf("query")),
                readOnly = true,
            ),
            McpToolSpec("launcher_list_pages", "List home pages and item IDs on each page.", objSchema(emptyMap()), readOnly = true),
            McpToolSpec(
                "launcher_set_workspace_mode",
                "Set workspace mode (Drawer or HomeOnly).",
                objSchema(mapOf("mode" to prop("string", "Drawer or HomeOnly")), listOf("mode")),
                readOnly = false,
            ),
            McpToolSpec(
                "launcher_set_app_hidden",
                "Hide or unhide an app in the launcher.",
                objSchema(
                    mapOf(
                        "packageName" to prop("string", "Package name"),
                        "activityName" to prop("string", "Activity name"),
                        "userSerial" to prop("integer", "User serial (default 0)"),
                        "hidden" to prop("boolean", "Hidden flag"),
                    ),
                    listOf("packageName", "activityName", "hidden"),
                ),
                readOnly = false,
            ),
            McpToolSpec(
                "launcher_set_custom_label",
                "Set or clear a custom display label for an app.",
                objSchema(
                    mapOf(
                        "packageName" to prop("string", "Package name"),
                        "activityName" to prop("string", "Activity name"),
                        "userSerial" to prop("integer", "User serial (default 0)"),
                        "label" to prop("string", "Custom label, empty to clear"),
                    ),
                    listOf("packageName", "activityName"),
                ),
                readOnly = false,
            ),
            McpToolSpec(
                "launcher_place_home_item",
                "Place an app icon onto a home screen grid cell.",
                objSchema(
                    mapOf(
                        "packageName" to prop("string", "Package name"),
                        "activityName" to prop("string", "Activity name"),
                        "userSerial" to prop("integer", "User serial (default 0)"),
                        "page" to prop("integer", "Page index"),
                        "col" to prop("integer", "Column index"),
                        "row" to prop("integer", "Row index"),
                    ),
                    listOf("packageName", "activityName"),
                ),
                readOnly = false,
            ),
            McpToolSpec(
                "launcher_move_home_item",
                "Move an existing home item by ID to a target cell.",
                objSchema(
                    mapOf(
                        "itemId" to prop("integer", "Home item ID"),
                        "page" to prop("integer", "Target page"),
                        "col" to prop("integer", "Target col"),
                        "row" to prop("integer", "Target row"),
                        "spanX" to prop("integer", "Column span"),
                        "spanY" to prop("integer", "Row span"),
                    ),
                    listOf("itemId", "page", "col", "row"),
                ),
                readOnly = false,
            ),
            McpToolSpec(
                "launcher_remove_home_item",
                "Remove an existing home item by ID.",
                objSchema(mapOf("itemId" to prop("integer", "Home item ID")), listOf("itemId")),
                readOnly = false,
            ),
            McpToolSpec(
                "launcher_create_folder",
                "Group two home items into a new named folder.",
                objSchema(
                    mapOf(
                        "firstItemId" to prop("integer", "First home item ID"),
                        "secondItemId" to prop("integer", "Second home item ID"),
                        "title" to prop("string", "Folder title"),
                    ),
                    listOf("firstItemId", "secondItemId", "title"),
                ),
                readOnly = false,
            ),
            McpToolSpec(
                "launcher_rename_folder",
                "Rename an existing folder.",
                objSchema(
                    mapOf("folderId" to prop("integer", "Folder ID"), "title" to prop("string", "New title")),
                    listOf("folderId", "title"),
                ),
                readOnly = false,
            ),
            McpToolSpec(
                "launcher_set_dock_item",
                "Assign or clear a dock slot.",
                objSchema(
                    mapOf(
                        "slot" to prop("integer", "Dock slot index"),
                        "packageName" to prop("string", "Package name (omit to clear)"),
                        "activityName" to prop("string", "Activity name"),
                        "userSerial" to prop("integer", "User serial (default 0)"),
                    ),
                    listOf("slot"),
                ),
                readOnly = false,
            ),
            McpToolSpec(
                "launcher_set_at_a_glance",
                "Configure At-a-Glance visibility and ordered slots.",
                objSchema(
                    mapOf(
                        "enabled" to prop("boolean", "At-a-Glance enabled"),
                        "slots" to mapOf("type" to "array", "items" to mapOf("type" to "string"), "description" to "Ordered AtAGlanceSlot names"),
                    ),
                    listOf("enabled", "slots"),
                ),
                readOnly = false,
            ),
            McpToolSpec(
                "launcher_place_builtin_widget",
                "Place a built-in launcher widget.",
                objSchema(
                    mapOf(
                        "kind" to prop("string", "BuiltinWidgetKind"),
                        "style" to prop("string", "Minimal, Tonal, or Glass"),
                        "label" to prop("string", "Widget label"),
                        "note" to prop("string", "Quick note body"),
                        "targetEpochMs" to prop("integer", "Countdown target epoch ms"),
                        "page" to prop("integer", "Page index"),
                        "col" to prop("integer", "Column index"),
                        "row" to prop("integer", "Row index"),
                        "spanX" to prop("integer", "Column span"),
                        "spanY" to prop("integer", "Row span"),
                    ),
                    listOf("kind"),
                ),
                readOnly = false,
            ),
            McpToolSpec(
                "launcher_update_builtin_widget",
                "Update an existing built-in widget.",
                objSchema(
                    mapOf(
                        "homeItemId" to prop("integer", "Home item ID"),
                        "kind" to prop("string", "BuiltinWidgetKind"),
                        "style" to prop("string", "Minimal, Tonal, or Glass"),
                        "label" to prop("string", "Widget label"),
                        "note" to prop("string", "Quick note body"),
                        "targetEpochMs" to prop("integer", "Countdown target epoch ms"),
                    ),
                    listOf("homeItemId", "kind", "style"),
                ),
                readOnly = false,
            ),
            McpToolSpec(
                "launcher_reorder_pages",
                "Reorder home screen pages using a permutation array.",
                objSchema(
                    mapOf("order" to mapOf("type" to "array", "items" to mapOf("type" to "integer"), "description" to "New page order indices")),
                    listOf("order"),
                ),
                readOnly = false,
            ),
            McpToolSpec(
                "launcher_set_app_locale",
                "Set app locale tag ('', 'en', or 'tr').",
                objSchema(mapOf("localeTag" to prop("string", "Locale tag: '', 'en', or 'tr'")), listOf("localeTag")),
                readOnly = false,
            ),
        )

        val TOOL_BY_NAME: Map<String, McpToolSpec> = TOOL_SPECS.associateBy { it.name }
    }
}
