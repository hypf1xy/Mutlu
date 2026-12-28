package com.hafif.launcher.bridge

import java.io.ByteArrayOutputStream

data class AppEntry(
    val packageName: String,
    val activityName: String,
    val label: String,
    val userSerial: ULong,
    val isArchived: Boolean,
)

data class AppKey(
    val packageName: String,
    val activityName: String,
    val userSerial: ULong,
) {
    val stableId: String get() = "$packageName/$activityName#$userSerial"
}

data class AppCatalogEntry(
    val key: AppKey,
    val label: String,
    val customLabel: String?,
    val isArchived: Boolean,
    val isHidden: Boolean,
    val lastUpdateTimeMs: ULong,
) {
    val displayLabel: String get() = customLabel?.takeIf { it.isNotBlank() } ?: label
}

data class CatalogDiff(val added: UInt, val updated: UInt, val removed: UInt)

data class GridConfig(val columns: UByte, val rows: UByte, val dockSlots: UByte)

data class GridPos(
    val page: UShort,
    val col: UByte,
    val row: UByte,
    val spanX: UByte = 1u,
    val spanY: UByte = 1u,
)

enum class FolderPreviewStyle { Grid2x2, Grid3x3, Cover }
enum class FolderShape { System, MatchIconShape, Circle, RoundedSquare, Transparent }
enum class FolderSortMode { Custom, AlphaTr, MostUsed }

data class FolderItem(
    val id: ULong,
    val title: String,
    val apps: List<AppKey>,
    val coverMode: Boolean = false,
    val previewStyle: FolderPreviewStyle = FolderPreviewStyle.Grid2x2,
    val shape: FolderShape = FolderShape.System,
    val bgColorArgb: UInt? = null,
    val bgAlphaPercent: UByte = 85u,
    val openColumns: UByte = 0u,
    val showLabelsInOpen: Boolean? = null,
    val sortMode: FolderSortMode = FolderSortMode.Custom,
)

data class ShortcutRef(
    val packageName: String,
    val shortcutId: String,
    val userSerial: ULong,
    val label: String,
)

data class WidgetSlot(
    val widgetId: Int,
    val providerComponent: String,
)

data class WidgetStackItem(
    val id: ULong,
    val widgets: List<WidgetSlot>,
    val activeIndex: UShort,
)

data class SwipeUpBinding(
    val source: AppKey,
    val target: AppKey,
)

enum class WorkspaceMode { Drawer, HomeOnly }

enum class AtAGlanceSlot {
    Date,
    Battery,
    NextAlarm,
    Flashlight,
    DigitalClock,
    DayProgress,
    SearchShortcut,
}

enum class BuiltinWidgetKind {
    Clock,
    Calendar,
    Battery,
    Countdown,
    QuickNote,
    FlashlightTile,
}

enum class BuiltinWidgetStyle { Minimal, Tonal, Glass }

data class BuiltinWidgetItem(
    val id: ULong,
    val kind: BuiltinWidgetKind,
    val style: BuiltinWidgetStyle = BuiltinWidgetStyle.Tonal,
    val label: String = "",
    val note: String = "",
    val targetEpochMs: Long? = null,
)

sealed interface HomeItemKind {
    data class App(val key: AppKey) : HomeItemKind
    data class Folder(val folder: FolderItem) : HomeItemKind
    data class Widget(val widgetId: Int, val providerComponent: String) : HomeItemKind
    data class Shortcut(val shortcut: ShortcutRef) : HomeItemKind
    data class WidgetStack(val stack: WidgetStackItem) : HomeItemKind
    data class BuiltinWidget(val widget: BuiltinWidgetItem) : HomeItemKind
}

data class HomeItem(val id: ULong, val pos: GridPos, val kind: HomeItemKind)

sealed interface DockItem {
    data class App(val key: AppKey) : DockItem
    data class Folder(val folder: FolderItem) : DockItem
}

enum class ThemeMode { System, Light, Dark, Amoled }
enum class IconShape {
    System,
    Circle,
    Squircle,
    RoundedSquare,
    Teardrop,
    Hexagon,
    Cookie,
    Flower,
    Shield,
    PillSquare,
}
enum class RecoveryStatus { Clean, RecoveredFromBackup, CreatedDefault, PreservedCorrupt, NewerSchema }
enum class SearchMatchKind { ExactOrPrefix, Acronym, FuzzyLabel, Package }

enum class CoreAccentPalette { Blue, Teal, Emerald, Amber, Rose, Violet, Slate }
enum class CoreThemedIconColor { Auto, Blue, Emerald, Amber, Rose, Violet, Mono }
enum class CoreUiDensityScale { Compact, Balanced, Default }
enum class CoreDockStyle { Glass, Dark, Transparent, Pill, Hidden }
enum class CoreAnimationPreset { Snappy, Fluid, Minimal, Reduced }

data class LauncherSettings(
    val themeMode: ThemeMode = ThemeMode.System,
    val useDynamicColor: Boolean = true,
    val iconShape: IconShape = IconShape.System,
    val iconScalePercent: UByte = 88u,
    val showHomeLabels: Boolean = true,
    val showDrawerLabels: Boolean = true,
    val themedIcons: Boolean = true,
    val blurEnabled: Boolean = true,
    val searchBarBottom: Boolean = false,
    val iconPackPackage: String? = null,
    val notificationDots: Boolean = false,
    val doubleTapLock: Boolean = false,
    val layoutLocked: Boolean = false,
    val defaultFolderPreview: FolderPreviewStyle = FolderPreviewStyle.Grid2x2,
    val defaultFolderShape: FolderShape = FolderShape.System,
    val defaultFolderColumns: UByte = 4u,
    val workspaceMode: WorkspaceMode = WorkspaceMode.Drawer,
    val accentPalette: CoreAccentPalette = CoreAccentPalette.Blue,
    val themedIconColor: CoreThemedIconColor = CoreThemedIconColor.Auto,
    val themedOverPack: Boolean = false,
    val uiDensityScale: CoreUiDensityScale = CoreUiDensityScale.Compact,
    val dockStyle: CoreDockStyle = CoreDockStyle.Glass,
    val dockAlphaPercent: UByte = 55u,
    val dockBottomOffsetDp: UByte = 6u,
    val animationPreset: CoreAnimationPreset = CoreAnimationPreset.Fluid,
    val animationSpeedPercent: UByte = 100u,
    val adaptiveNormalizeIcons: Boolean = true,
    val hideAllLabels: Boolean = false,
    val showFolderChromeInOpen: Boolean = false,
    val splitSwipeDownEnabled: Boolean = true,
    val atAGlanceEnabled: Boolean = true,
    val atAGlanceSlots: List<AtAGlanceSlot> = DEFAULT_AT_A_GLANCE_SLOTS,
    val appLocale: String = "",
    val wallpaperDimPercent: UByte = 0u,
)

val DEFAULT_AT_A_GLANCE_SLOTS: List<AtAGlanceSlot> = listOf(
    AtAGlanceSlot.Date,
    AtAGlanceSlot.Battery,
    AtAGlanceSlot.NextAlarm,
    AtAGlanceSlot.Flashlight,
)

data class UsageStat(val key: AppKey, val score: Double, val lastLaunchMs: ULong)

data class LauncherState(
    val schemaVersion: UInt,
    val grid: GridConfig,
    val settings: LauncherSettings,
    val apps: List<AppCatalogEntry>,
    val homeItems: List<HomeItem>,
    val dockItems: List<DockItem?>,
    val usage: List<UsageStat>,
    val nextId: ULong,
    val defaultPage: UShort = 0u,
    val pageCount: UShort = 1u,
    val dockRows: UByte = 1u,
    val swipeUpActions: List<SwipeUpBinding> = emptyList(),
)

data class SearchHit(val key: AppKey, val score: UInt, val matchKind: SearchMatchKind)
data class CalcResult(val expression: String, val value: Double, val formatted: String)
data class SearchResponse(val hits: List<SearchHit>, val calc: CalcResult?)

enum class SettingsRouteId {
    HomeScreen,
    Drawer,
    Icons,
    Search,
    Gestures,
    Wallpaper,
    Backup,
    About,
    ThemeStudio,
}

enum class SettingsMatchKind {
    ExactTitle,
    PrefixTitle,
    Keyword,
    Fuzzy,
    Description,
    Related,
}

data class SettingsSearchHit(
    val id: String,
    val route: SettingsRouteId,
    val title: String,
    val description: String,
    val section: String,
    val matchedReason: String?,
    val score: UInt,
    val matchKind: SettingsMatchKind,
)

data class SettingsSearchResponse(
    val hits: List<SettingsSearchHit>,
    val related: List<SettingsSearchHit>,
)

data class IconMapping(val component: String, val drawable: String)

data class IconPackIndex(
    val packageName: String,
    val mappings: List<IconMapping>,
    val iconBack: List<String>,
    val iconMask: String?,
    val iconUpon: String?,
    val scale: Float,
)

data class ResponseEnvelope(
    val ok: Boolean,
    val errorCode: UShort,
    val errorMessage: String,
    val payload: ByteArray,
)

sealed interface CoreCommand {
    data object Ping : CoreCommand
    data class LoadState(val path: String) : CoreCommand
    data class SaveState(val path: String) : CoreCommand
    data object GetState : CoreCommand
    data class ReplaceSettings(val settings: LauncherSettings) : CoreCommand
    data class SyncCatalog(val incoming: List<AppEntry>, val nowMs: ULong) : CoreCommand
    data class SetAppHidden(val key: AppKey, val hidden: Boolean) : CoreCommand
    data class SetCustomLabel(val key: AppKey, val customLabel: String?) : CoreCommand
    data class Search(val query: String, val nowMs: ULong, val limit: UShort) : CoreCommand
    data class RecordLaunch(val key: AppKey, val nowMs: ULong) : CoreCommand
    data class TopApps(val nowMs: ULong, val limit: UShort) : CoreCommand
    data class PlaceHomeItem(val kind: HomeItemKind, val preferred: GridPos) : CoreCommand
    data class MoveHomeItem(val itemId: ULong, val target: GridPos) : CoreCommand
    data class RemoveHomeItem(val itemId: ULong) : CoreCommand
    data class CreateFolderFromPair(val firstId: ULong, val secondId: ULong, val title: String) : CoreCommand
    data class ResizeGrid(val newGrid: GridConfig) : CoreCommand
    data class SetDockItem(val slot: UByte, val item: DockItem?) : CoreCommand
    data class ParseIconPackXml(val packageName: String, val xml: String) : CoreCommand
    data object ExportBackup : CoreCommand
    data class ImportBackup(val bytes: ByteArray) : CoreCommand
    data class RenameFolder(val folderId: ULong, val title: String) : CoreCommand
    data class SetFolderCoverMode(val folderId: ULong, val enabled: Boolean) : CoreCommand
    data class RemoveAppFromFolder(val folderId: ULong, val appKey: AppKey) : CoreCommand
    data class SetDefaultPage(val page: UShort) : CoreCommand
    data object AddEmptyPage : CoreCommand
    data class DeleteEmptyPage(val page: UShort) : CoreCommand
    data class SetDockRows(val rows: UByte) : CoreCommand
    data class SetSwipeUpAction(val source: AppKey, val target: AppKey?) : CoreCommand
    data class SearchSettings(val query: String, val limit: UShort) : CoreCommand
    data class UpdateFolderStyle(
        val folderId: ULong,
        val previewStyle: FolderPreviewStyle,
        val shape: FolderShape,
        val bgColorArgb: UInt?,
        val bgAlphaPercent: UByte,
        val openColumns: UByte,
        val showLabelsInOpen: Boolean?,
        val sortMode: FolderSortMode,
    ) : CoreCommand
    data class AddAppToFolder(val folderId: ULong, val appKey: AppKey) : CoreCommand
    data class SetFolderApps(val folderId: ULong, val apps: List<AppKey>) : CoreCommand
    data class AddWidgetToStack(val homeItemId: ULong, val slot: WidgetSlot) : CoreCommand
    data class UpdateWidgetStack(val homeItemId: ULong, val widgets: List<WidgetSlot>, val activeIndex: UShort) : CoreCommand
    data class ExportBackupFull(val uiPrefsBlob: String) : CoreCommand
    data class ImportBackupFull(val bytes: ByteArray) : CoreCommand
    data class SetWorkspaceMode(val mode: WorkspaceMode) : CoreCommand
    data class SetAtAGlanceConfig(val enabled: Boolean, val slots: List<AtAGlanceSlot>) : CoreCommand
    data class PlaceBuiltinWidget(val widget: BuiltinWidgetItem, val preferred: GridPos) : CoreCommand
    data class UpdateBuiltinWidget(
        val homeItemId: ULong,
        val kind: BuiltinWidgetKind,
        val style: BuiltinWidgetStyle,
        val label: String,
        val note: String,
        val targetEpochMs: Long?,
    ) : CoreCommand
    data class ReorderPages(val order: List<UShort>) : CoreCommand
    data class DeletePageWithRelocate(val page: UShort, val targetPage: UShort?) : CoreCommand
    data class SetAppLocale(val localeTag: String) : CoreCommand
}

object PostcardCodec {
    const val SCHEMA_VERSION: UInt = 4u
    const val IPC_PROTOCOL_VERSION: UInt = 1u
    private const val MAX_COLLECTION_SIZE = 100_000

    fun encodeApps(entries: List<AppEntry>): ByteArray {
        val out = ByteArrayOutputStream(entries.size * 48 + 4)
        writeApps(out, entries)
        return out.toByteArray()
    }

    fun decodeApps(bytes: ByteArray): List<AppEntry> {
        val r = Reader(bytes)
        val count = r.readCount()
        val list = ArrayList<AppEntry>(minOf(count, 1024))
        repeat(count) {
            list.add(
                AppEntry(
                    packageName = r.readString(),
                    activityName = r.readString(),
                    label = r.readString(),
                    userSerial = r.readVarintULong(),
                    isArchived = r.readBool(),
                ),
            )
        }
        r.requireEnd()
        return list
    }

    fun encodeCommand(cmd: CoreCommand): ByteArray {
        val out = ByteArrayOutputStream(64)
        when (cmd) {
            CoreCommand.Ping -> writeVarintULong(out, 0UL)
            is CoreCommand.LoadState -> {
                writeVarintULong(out, 1UL)
                writeString(out, cmd.path)
            }
            is CoreCommand.SaveState -> {
                writeVarintULong(out, 2UL)
                writeString(out, cmd.path)
            }
            CoreCommand.GetState -> writeVarintULong(out, 3UL)
            is CoreCommand.ReplaceSettings -> {
                writeVarintULong(out, 4UL)
                writeSettings(out, cmd.settings)
            }
            is CoreCommand.SyncCatalog -> {
                writeVarintULong(out, 5UL)
                writeApps(out, cmd.incoming)
                writeVarintULong(out, cmd.nowMs)
            }
            is CoreCommand.SetAppHidden -> {
                writeVarintULong(out, 6UL)
                writeAppKey(out, cmd.key)
                writeBool(out, cmd.hidden)
            }
            is CoreCommand.SetCustomLabel -> {
                writeVarintULong(out, 7UL)
                writeAppKey(out, cmd.key)
                writeOptionString(out, cmd.customLabel)
            }
            is CoreCommand.Search -> {
                writeVarintULong(out, 8UL)
                writeString(out, cmd.query)
                writeVarintULong(out, cmd.nowMs)
                writeVarintULong(out, cmd.limit.toULong())
            }
            is CoreCommand.RecordLaunch -> {
                writeVarintULong(out, 9UL)
                writeAppKey(out, cmd.key)
                writeVarintULong(out, cmd.nowMs)
            }
            is CoreCommand.TopApps -> {
                writeVarintULong(out, 10UL)
                writeVarintULong(out, cmd.nowMs)
                writeVarintULong(out, cmd.limit.toULong())
            }
            is CoreCommand.PlaceHomeItem -> {
                writeVarintULong(out, 11UL)
                writeHomeItemKind(out, cmd.kind)
                writeGridPos(out, cmd.preferred)
            }
            is CoreCommand.MoveHomeItem -> {
                writeVarintULong(out, 12UL)
                writeVarintULong(out, cmd.itemId)
                writeGridPos(out, cmd.target)
            }
            is CoreCommand.RemoveHomeItem -> {
                writeVarintULong(out, 13UL)
                writeVarintULong(out, cmd.itemId)
            }
            is CoreCommand.CreateFolderFromPair -> {
                writeVarintULong(out, 14UL)
                writeVarintULong(out, cmd.firstId)
                writeVarintULong(out, cmd.secondId)
                writeString(out, cmd.title)
            }
            is CoreCommand.ResizeGrid -> {
                writeVarintULong(out, 15UL)
                writeGridConfig(out, cmd.newGrid)
            }
            is CoreCommand.SetDockItem -> {
                writeVarintULong(out, 16UL)
                writeU8(out, cmd.slot)
                if (cmd.item == null) {
                    out.write(0)
                } else {
                    out.write(1)
                    writeDockItem(out, cmd.item)
                }
            }
            is CoreCommand.ParseIconPackXml -> {
                writeVarintULong(out, 17UL)
                writeString(out, cmd.packageName)
                writeString(out, cmd.xml)
            }
            CoreCommand.ExportBackup -> writeVarintULong(out, 18UL)
            is CoreCommand.ImportBackup -> {
                writeVarintULong(out, 19UL)
                writeByteSlice(out, cmd.bytes)
            }
            is CoreCommand.RenameFolder -> {
                writeVarintULong(out, 20UL)
                writeVarintULong(out, cmd.folderId)
                writeString(out, cmd.title)
            }
            is CoreCommand.SetFolderCoverMode -> {
                writeVarintULong(out, 21UL)
                writeVarintULong(out, cmd.folderId)
                writeBool(out, cmd.enabled)
            }
            is CoreCommand.RemoveAppFromFolder -> {
                writeVarintULong(out, 22UL)
                writeVarintULong(out, cmd.folderId)
                writeAppKey(out, cmd.appKey)
            }
            is CoreCommand.SetDefaultPage -> {
                writeVarintULong(out, 23UL)
                writeVarintULong(out, cmd.page.toULong())
            }
            CoreCommand.AddEmptyPage -> writeVarintULong(out, 24UL)
            is CoreCommand.DeleteEmptyPage -> {
                writeVarintULong(out, 25UL)
                writeVarintULong(out, cmd.page.toULong())
            }
            is CoreCommand.SetDockRows -> {
                writeVarintULong(out, 26UL)
                writeU8(out, cmd.rows)
            }
            is CoreCommand.SetSwipeUpAction -> {
                writeVarintULong(out, 27UL)
                writeAppKey(out, cmd.source)
                if (cmd.target == null) {
                    out.write(0)
                } else {
                    out.write(1)
                    writeAppKey(out, cmd.target)
                }
            }
            is CoreCommand.SearchSettings -> {
                writeVarintULong(out, 28UL)
                writeString(out, cmd.query)
                writeVarintULong(out, cmd.limit.toULong())
            }
            is CoreCommand.UpdateFolderStyle -> {
                writeVarintULong(out, 29UL)
                writeVarintULong(out, cmd.folderId)
                writeVarintULong(out, cmd.previewStyle.ordinal.toULong())
                writeVarintULong(out, cmd.shape.ordinal.toULong())
                writeOptionU32(out, cmd.bgColorArgb)
                writeU8(out, cmd.bgAlphaPercent)
                writeU8(out, cmd.openColumns)
                writeOptionBool(out, cmd.showLabelsInOpen)
                writeVarintULong(out, cmd.sortMode.ordinal.toULong())
            }
            is CoreCommand.AddAppToFolder -> {
                writeVarintULong(out, 30UL)
                writeVarintULong(out, cmd.folderId)
                writeAppKey(out, cmd.appKey)
            }
            is CoreCommand.SetFolderApps -> {
                writeVarintULong(out, 31UL)
                writeVarintULong(out, cmd.folderId)
                writeVarintULong(out, cmd.apps.size.toULong())
                for (k in cmd.apps) writeAppKey(out, k)
            }
            is CoreCommand.AddWidgetToStack -> {
                writeVarintULong(out, 32UL)
                writeVarintULong(out, cmd.homeItemId)
                writeZigZagI32(out, cmd.slot.widgetId)
                writeString(out, cmd.slot.providerComponent)
            }
            is CoreCommand.UpdateWidgetStack -> {
                writeVarintULong(out, 33UL)
                writeVarintULong(out, cmd.homeItemId)
                writeVarintULong(out, cmd.widgets.size.toULong())
                for (slot in cmd.widgets) {
                    writeZigZagI32(out, slot.widgetId)
                    writeString(out, slot.providerComponent)
                }
                writeVarintULong(out, cmd.activeIndex.toULong())
            }
            is CoreCommand.ExportBackupFull -> {
                writeVarintULong(out, 34UL)
                writeString(out, cmd.uiPrefsBlob)
            }
            is CoreCommand.ImportBackupFull -> {
                writeVarintULong(out, 35UL)
                writeByteSlice(out, cmd.bytes)
            }
            is CoreCommand.SetWorkspaceMode -> {
                writeVarintULong(out, 36UL)
                writeVarintULong(out, cmd.mode.ordinal.toULong())
            }
            is CoreCommand.SetAtAGlanceConfig -> {
                writeVarintULong(out, 37UL)
                writeBool(out, cmd.enabled)
                writeVarintULong(out, cmd.slots.size.toULong())
                for (slot in cmd.slots) {
                    writeVarintULong(out, slot.ordinal.toULong())
                }
            }
            is CoreCommand.PlaceBuiltinWidget -> {
                writeVarintULong(out, 38UL)
                writeBuiltinWidget(out, cmd.widget)
                writeGridPos(out, cmd.preferred)
            }
            is CoreCommand.UpdateBuiltinWidget -> {
                writeVarintULong(out, 39UL)
                writeVarintULong(out, cmd.homeItemId)
                writeVarintULong(out, cmd.kind.ordinal.toULong())
                writeVarintULong(out, cmd.style.ordinal.toULong())
                writeString(out, cmd.label)
                writeString(out, cmd.note)
                writeOptionI64(out, cmd.targetEpochMs)
            }
            is CoreCommand.ReorderPages -> {
                writeVarintULong(out, 40UL)
                writeVarintULong(out, cmd.order.size.toULong())
                for (p in cmd.order) {
                    writeVarintULong(out, p.toULong())
                }
            }
            is CoreCommand.DeletePageWithRelocate -> {
                writeVarintULong(out, 41UL)
                writeVarintULong(out, cmd.page.toULong())
                if (cmd.targetPage == null) {
                    out.write(0)
                } else {
                    out.write(1)
                    writeVarintULong(out, cmd.targetPage.toULong())
                }
            }
            is CoreCommand.SetAppLocale -> {
                writeVarintULong(out, 42UL)
                writeString(out, cmd.localeTag)
            }
        }
        return out.toByteArray()
    }

    fun decodeEnvelope(bytes: ByteArray): ResponseEnvelope {
        val r = Reader(bytes)
        val ok = r.readBool()
        val code = r.readVarintULong().toUShort()
        val msg = r.readString()
        val payload = r.readByteSlice()
        r.requireEnd()
        return ResponseEnvelope(ok, code, msg, payload)
    }

    fun decodeRecoveryStatus(bytes: ByteArray): RecoveryStatus {
        val r = Reader(bytes)
        val idx = r.readVarintULong().toInt()
        r.requireEnd()
        return RecoveryStatus.entries.getOrElse(idx) {
            throw IllegalArgumentException("Geçersiz RecoveryStatus: $idx")
        }
    }

    fun decodeCatalogDiff(bytes: ByteArray): CatalogDiff {
        val r = Reader(bytes)
        val diff = CatalogDiff(
            added = r.readVarintULong().toUInt(),
            updated = r.readVarintULong().toUInt(),
            removed = r.readVarintULong().toUInt(),
        )
        r.requireEnd()
        return diff
    }

    fun decodeLauncherState(bytes: ByteArray): LauncherState {
        val r = Reader(bytes)
        val schemaVersion = r.readVarintULong().toUInt()
        val grid = readGridConfig(r)
        val settings = readSettings(r)

        val appCount = r.readCount()
        val apps = ArrayList<AppCatalogEntry>(minOf(appCount, 512))
        repeat(appCount) {
            apps.add(
                AppCatalogEntry(
                    key = readAppKey(r),
                    label = r.readString(),
                    customLabel = r.readOptionString(),
                    isArchived = r.readBool(),
                    isHidden = r.readBool(),
                    lastUpdateTimeMs = r.readVarintULong(),
                ),
            )
        }

        val homeCount = r.readCount()
        val homeItems = ArrayList<HomeItem>(minOf(homeCount, 128))
        repeat(homeCount) {
            homeItems.add(
                HomeItem(
                    id = r.readVarintULong(),
                    pos = readGridPos(r),
                    kind = readHomeItemKind(r),
                ),
            )
        }

        val dockCount = r.readCount()
        val dockItems = ArrayList<DockItem?>(minOf(dockCount, 16))
        repeat(dockCount) {
            dockItems.add(if (r.readBool()) readDockItem(r) else null)
        }

        val usageCount = r.readCount()
        val usage = ArrayList<UsageStat>(minOf(usageCount, 256))
        repeat(usageCount) {
            usage.add(
                UsageStat(
                    key = readAppKey(r),
                    score = r.readF64Le(),
                    lastLaunchMs = r.readVarintULong(),
                ),
            )
        }

        val nextId = r.readVarintULong()
        val defaultPage = r.readVarintULong().toUShort()
        val pageCount = r.readVarintULong().toUShort()
        val dockRows = r.readU8()
        val swipeUpCount = r.readCount()
        val swipeUpActions = ArrayList<SwipeUpBinding>(minOf(swipeUpCount, 64))
        repeat(swipeUpCount) {
            swipeUpActions.add(
                SwipeUpBinding(
                    source = readAppKey(r),
                    target = readAppKey(r),
                ),
            )
        }
        r.requireEnd()
        return LauncherState(
            schemaVersion = schemaVersion,
            grid = grid,
            settings = settings,
            apps = apps,
            homeItems = homeItems,
            dockItems = dockItems,
            usage = usage,
            nextId = nextId,
            defaultPage = defaultPage,
            pageCount = pageCount,
            dockRows = dockRows,
            swipeUpActions = swipeUpActions,
        )
    }

    fun decodeSearchResponse(bytes: ByteArray): SearchResponse {
        val r = Reader(bytes)
        val hitCount = r.readCount()
        val hits = ArrayList<SearchHit>(minOf(hitCount, 64))
        repeat(hitCount) {
            val key = readAppKey(r)
            val score = r.readVarintULong().toUInt()
            val kindIdx = r.readVarintULong().toInt()
            val kind = SearchMatchKind.entries.getOrElse(kindIdx) { SearchMatchKind.FuzzyLabel }
            hits.add(SearchHit(key, score, kind))
        }
        val calc = if (r.readBool()) {
            CalcResult(
                expression = r.readString(),
                value = r.readF64Le(),
                formatted = r.readString(),
            )
        } else {
            null
        }
        r.requireEnd()
        return SearchResponse(hits, calc)
    }

    fun decodeSettingsSearchResponse(bytes: ByteArray): SettingsSearchResponse {
        val r = Reader(bytes)
        val hits = readSettingsHitList(r)
        val related = readSettingsHitList(r)
        r.requireEnd()
        return SettingsSearchResponse(hits, related)
    }

    private fun readSettingsHitList(r: Reader): List<SettingsSearchHit> {
        val count = r.readCount()
        val list = ArrayList<SettingsSearchHit>(minOf(count, 64))
        repeat(count) {
            val id = r.readString()
            val routeIdx = r.readVarintULong().toInt()
            val route = SettingsRouteId.entries.getOrElse(routeIdx) { SettingsRouteId.HomeScreen }
            val title = r.readString()
            val description = r.readString()
            val section = r.readString()
            val matchedReason = r.readOptionString()
            val score = r.readVarintULong().toUInt()
            val kindIdx = r.readVarintULong().toInt()
            val matchKind = SettingsMatchKind.entries.getOrElse(kindIdx) { SettingsMatchKind.Related }
            list.add(
                SettingsSearchHit(
                    id = id,
                    route = route,
                    title = title,
                    description = description,
                    section = section,
                    matchedReason = matchedReason,
                    score = score,
                    matchKind = matchKind,
                ),
            )
        }
        return list
    }

    fun decodePlacedResult(bytes: ByteArray): Pair<ULong, GridPos> {
        val r = Reader(bytes)
        val id = r.readVarintULong()
        val pos = readGridPos(r)
        r.requireEnd()
        return id to pos
    }

    fun decodeGridPos(bytes: ByteArray): GridPos {
        val r = Reader(bytes)
        val pos = readGridPos(r)
        r.requireEnd()
        return pos
    }

    fun decodeIconPackIndex(bytes: ByteArray): IconPackIndex {
        val r = Reader(bytes)
        val pkg = r.readString()
        val mappingCount = r.readCount()
        val mappings = ArrayList<IconMapping>(minOf(mappingCount, 4096))
        repeat(mappingCount) {
            mappings.add(IconMapping(component = r.readString(), drawable = r.readString()))
        }
        val backCount = r.readCount()
        val iconBack = ArrayList<String>(minOf(backCount, 16))
        repeat(backCount) { iconBack.add(r.readString()) }
        val iconMask = r.readOptionString()
        val iconUpon = r.readOptionString()
        val scale = r.readF32Le()
        r.requireEnd()
        return IconPackIndex(pkg, mappings, iconBack, iconMask, iconUpon, scale)
    }

    fun decodeAppKeyList(bytes: ByteArray): List<AppKey> {
        val r = Reader(bytes)
        val count = r.readCount()
        val list = ArrayList<AppKey>(minOf(count, 32))
        repeat(count) { list.add(readAppKey(r)) }
        r.requireEnd()
        return list
    }

    fun decodeByteArray(bytes: ByteArray): ByteArray {
        val r = Reader(bytes)
        val out = r.readByteSlice()
        r.requireEnd()
        return out
    }

    fun decodeULong(bytes: ByteArray): ULong {
        val r = Reader(bytes)
        val v = r.readVarintULong()
        r.requireEnd()
        return v
    }

    fun decodeUShort(bytes: ByteArray): UShort {
        val r = Reader(bytes)
        val v = r.readVarintULong().toUShort()
        r.requireEnd()
        return v
    }

    fun decodeOptionString(bytes: ByteArray): String? {
        val r = Reader(bytes)
        val out = r.readOptionString()
        r.requireEnd()
        return out
    }

    fun decodeBool(bytes: ByteArray): Boolean {
        val r = Reader(bytes)
        val v = r.readBool()
        r.requireEnd()
        return v
    }

    private fun writeApps(out: ByteArrayOutputStream, entries: List<AppEntry>) {
        writeVarintULong(out, entries.size.toULong())
        for (e in entries) {
            writeString(out, e.packageName)
            writeString(out, e.activityName)
            writeString(out, e.label)
            writeVarintULong(out, e.userSerial)
            writeBool(out, e.isArchived)
        }
    }

    private fun writeAppKey(out: ByteArrayOutputStream, k: AppKey) {
        writeString(out, k.packageName)
        writeString(out, k.activityName)
        writeVarintULong(out, k.userSerial)
    }

    private fun readAppKey(r: Reader): AppKey = AppKey(
        packageName = r.readString(),
        activityName = r.readString(),
        userSerial = r.readVarintULong(),
    )

    private fun writeGridConfig(out: ByteArrayOutputStream, g: GridConfig) {
        writeU8(out, g.columns)
        writeU8(out, g.rows)
        writeU8(out, g.dockSlots)
    }

    private fun readGridConfig(r: Reader): GridConfig = GridConfig(
        columns = r.readU8(),
        rows = r.readU8(),
        dockSlots = r.readU8(),
    )

    private fun writeGridPos(out: ByteArrayOutputStream, p: GridPos) {
        writeVarintULong(out, p.page.toULong())
        writeU8(out, p.col)
        writeU8(out, p.row)
        writeU8(out, p.spanX)
        writeU8(out, p.spanY)
    }

    private fun readGridPos(r: Reader): GridPos = GridPos(
        page = r.readVarintULong().toUShort(),
        col = r.readU8(),
        row = r.readU8(),
        spanX = r.readU8(),
        spanY = r.readU8(),
    )

    private fun writeFolder(out: ByteArrayOutputStream, f: FolderItem) {
        writeVarintULong(out, f.id)
        writeString(out, f.title)
        writeVarintULong(out, f.apps.size.toULong())
        for (k in f.apps) writeAppKey(out, k)
        writeBool(out, f.coverMode)
        writeVarintULong(out, f.previewStyle.ordinal.toULong())
        writeVarintULong(out, f.shape.ordinal.toULong())
        writeOptionU32(out, f.bgColorArgb)
        writeU8(out, f.bgAlphaPercent)
        writeU8(out, f.openColumns)
        writeOptionBool(out, f.showLabelsInOpen)
        writeVarintULong(out, f.sortMode.ordinal.toULong())
    }

    private fun readFolder(r: Reader): FolderItem {
        val id = r.readVarintULong()
        val title = r.readString()
        val count = r.readCount()
        val apps = ArrayList<AppKey>(minOf(count, 64))
        repeat(count) { apps.add(readAppKey(r)) }
        val coverMode = r.readBool()
        val previewIdx = r.readVarintULong().toInt()
        val shapeIdx = r.readVarintULong().toInt()
        val bgColorArgb = r.readOptionU32()
        val bgAlphaPercent = r.readU8()
        val openColumns = r.readU8()
        val showLabelsInOpen = r.readOptionBool()
        val sortIdx = r.readVarintULong().toInt()
        return FolderItem(
            id = id,
            title = title,
            apps = apps,
            coverMode = coverMode,
            previewStyle = FolderPreviewStyle.entries.getOrElse(previewIdx) { FolderPreviewStyle.Grid2x2 },
            shape = FolderShape.entries.getOrElse(shapeIdx) { FolderShape.System },
            bgColorArgb = bgColorArgb,
            bgAlphaPercent = bgAlphaPercent,
            openColumns = openColumns,
            showLabelsInOpen = showLabelsInOpen,
            sortMode = FolderSortMode.entries.getOrElse(sortIdx) { FolderSortMode.Custom },
        )
    }

    private fun writeShortcutRef(out: ByteArrayOutputStream, sc: ShortcutRef) {
        writeString(out, sc.packageName)
        writeString(out, sc.shortcutId)
        writeVarintULong(out, sc.userSerial)
        writeString(out, sc.label)
    }

    private fun readShortcutRef(r: Reader): ShortcutRef = ShortcutRef(
        packageName = r.readString(),
        shortcutId = r.readString(),
        userSerial = r.readVarintULong(),
        label = r.readString(),
    )

    private fun writeWidgetStack(out: ByteArrayOutputStream, st: WidgetStackItem) {
        writeVarintULong(out, st.id)
        writeVarintULong(out, st.widgets.size.toULong())
        for (slot in st.widgets) {
            writeZigZagI32(out, slot.widgetId)
            writeString(out, slot.providerComponent)
        }
        writeVarintULong(out, st.activeIndex.toULong())
    }

    private fun readWidgetStack(r: Reader): WidgetStackItem {
        val id = r.readVarintULong()
        val count = r.readCount()
        val widgets = ArrayList<WidgetSlot>(minOf(count, 16))
        repeat(count) {
            widgets.add(WidgetSlot(r.readZigZagI32(), r.readString()))
        }
        val activeIndex = r.readVarintULong().toUShort()
        return WidgetStackItem(id, widgets, activeIndex)
    }

    private fun writeBuiltinWidget(out: ByteArrayOutputStream, bw: BuiltinWidgetItem) {
        writeVarintULong(out, bw.id)
        writeVarintULong(out, bw.kind.ordinal.toULong())
        writeVarintULong(out, bw.style.ordinal.toULong())
        writeString(out, bw.label)
        writeString(out, bw.note)
        writeOptionI64(out, bw.targetEpochMs)
    }

    private fun readBuiltinWidget(r: Reader): BuiltinWidgetItem {
        val id = r.readVarintULong()
        val kindIdx = r.readVarintULong().toInt()
        val styleIdx = r.readVarintULong().toInt()
        val label = r.readString()
        val note = r.readString()
        val targetEpochMs = r.readOptionI64()
        return BuiltinWidgetItem(
            id = id,
            kind = BuiltinWidgetKind.entries.getOrElse(kindIdx) { BuiltinWidgetKind.Clock },
            style = BuiltinWidgetStyle.entries.getOrElse(styleIdx) { BuiltinWidgetStyle.Tonal },
            label = label,
            note = note,
            targetEpochMs = targetEpochMs,
        )
    }

    private fun writeHomeItemKind(out: ByteArrayOutputStream, kind: HomeItemKind) {
        when (kind) {
            is HomeItemKind.App -> {
                writeVarintULong(out, 0UL)
                writeAppKey(out, kind.key)
            }
            is HomeItemKind.Folder -> {
                writeVarintULong(out, 1UL)
                writeFolder(out, kind.folder)
            }
            is HomeItemKind.Widget -> {
                writeVarintULong(out, 2UL)
                writeZigZagI32(out, kind.widgetId)
                writeString(out, kind.providerComponent)
            }
            is HomeItemKind.Shortcut -> {
                writeVarintULong(out, 3UL)
                writeShortcutRef(out, kind.shortcut)
            }
            is HomeItemKind.WidgetStack -> {
                writeVarintULong(out, 4UL)
                writeWidgetStack(out, kind.stack)
            }
            is HomeItemKind.BuiltinWidget -> {
                writeVarintULong(out, 5UL)
                writeBuiltinWidget(out, kind.widget)
            }
        }
    }

    private fun readHomeItemKind(r: Reader): HomeItemKind = when (val tag = r.readVarintULong().toInt()) {
        0 -> HomeItemKind.App(readAppKey(r))
        1 -> HomeItemKind.Folder(readFolder(r))
        2 -> HomeItemKind.Widget(r.readZigZagI32(), r.readString())
        3 -> HomeItemKind.Shortcut(readShortcutRef(r))
        4 -> HomeItemKind.WidgetStack(readWidgetStack(r))
        5 -> HomeItemKind.BuiltinWidget(readBuiltinWidget(r))
        else -> throw IllegalArgumentException("Geçersiz HomeItemKind tag: $tag")
    }

    private fun writeDockItem(out: ByteArrayOutputStream, item: DockItem) {
        when (item) {
            is DockItem.App -> {
                writeVarintULong(out, 0UL)
                writeAppKey(out, item.key)
            }
            is DockItem.Folder -> {
                writeVarintULong(out, 1UL)
                writeFolder(out, item.folder)
            }
        }
    }

    private fun readDockItem(r: Reader): DockItem = when (val tag = r.readVarintULong().toInt()) {
        0 -> DockItem.App(readAppKey(r))
        1 -> DockItem.Folder(readFolder(r))
        else -> throw IllegalArgumentException("Geçersiz DockItem tag: $tag")
    }

    private fun writeSettings(out: ByteArrayOutputStream, s: LauncherSettings) {
        writeVarintULong(out, s.themeMode.ordinal.toULong())
        writeBool(out, s.useDynamicColor)
        writeVarintULong(out, s.iconShape.ordinal.toULong())
        writeU8(out, s.iconScalePercent)
        writeBool(out, s.showHomeLabels)
        writeBool(out, s.showDrawerLabels)
        writeBool(out, s.themedIcons)
        writeBool(out, s.blurEnabled)
        writeBool(out, s.searchBarBottom)
        writeOptionString(out, s.iconPackPackage)
        writeBool(out, s.notificationDots)
        writeBool(out, s.doubleTapLock)
        writeBool(out, s.layoutLocked)
        writeVarintULong(out, s.defaultFolderPreview.ordinal.toULong())
        writeVarintULong(out, s.defaultFolderShape.ordinal.toULong())
        writeU8(out, s.defaultFolderColumns)
        writeVarintULong(out, s.workspaceMode.ordinal.toULong())
        writeVarintULong(out, s.accentPalette.ordinal.toULong())
        writeVarintULong(out, s.themedIconColor.ordinal.toULong())
        writeBool(out, s.themedOverPack)
        writeVarintULong(out, s.uiDensityScale.ordinal.toULong())
        writeVarintULong(out, s.dockStyle.ordinal.toULong())
        writeU8(out, s.dockAlphaPercent)
        writeU8(out, s.dockBottomOffsetDp)
        writeVarintULong(out, s.animationPreset.ordinal.toULong())
        writeU8(out, s.animationSpeedPercent)
        writeBool(out, s.adaptiveNormalizeIcons)
        writeBool(out, s.hideAllLabels)
        writeBool(out, s.showFolderChromeInOpen)
        writeBool(out, s.splitSwipeDownEnabled)
        writeBool(out, s.atAGlanceEnabled)
        writeVarintULong(out, s.atAGlanceSlots.size.toULong())
        for (slot in s.atAGlanceSlots) {
            writeVarintULong(out, slot.ordinal.toULong())
        }
        writeString(out, s.appLocale)
        writeU8(out, s.wallpaperDimPercent)
    }

    private fun readSettings(r: Reader): LauncherSettings {
        val themeIdx = r.readVarintULong().toInt()
        val useDynamic = r.readBool()
        val shapeIdx = r.readVarintULong().toInt()
        val iconScale = r.readU8()
        val showHome = r.readBool()
        val showDrawer = r.readBool()
        val themed = r.readBool()
        val blur = r.readBool()
        val searchBottom = r.readBool()
        val packPkg = r.readOptionString()
        val notifDots = r.readBool()
        val doubleTap = r.readBool()
        val layoutLocked = r.readBool()
        val defPrevIdx = r.readVarintULong().toInt()
        val defShapeIdx = r.readVarintULong().toInt()
        val defCols = r.readU8()
        val wsModeIdx = r.readVarintULong().toInt()
        val accentIdx = r.readVarintULong().toInt()
        val themedColorIdx = r.readVarintULong().toInt()
        val themedOverPack = r.readBool()
        val densityIdx = r.readVarintULong().toInt()
        val dockStyleIdx = r.readVarintULong().toInt()
        val dockAlpha = r.readU8()
        val dockBottomOffset = r.readU8()
        val animPresetIdx = r.readVarintULong().toInt()
        val animSpeed = r.readU8()
        val adaptiveNorm = r.readBool()
        val hideAllLabels = r.readBool()
        val showFolderChrome = r.readBool()
        val splitSwipeDown = r.readBool()
        val atAGlanceEnabled = r.readBool()
        val slotCount = r.readCount()
        val slots = ArrayList<AtAGlanceSlot>(minOf(slotCount, 8))
        repeat(slotCount) {
            val sIdx = r.readVarintULong().toInt()
            AtAGlanceSlot.entries.getOrNull(sIdx)?.let { slots.add(it) }
        }
        val appLocale = r.readString()
        val wallpaperDim = r.readU8()
        return LauncherSettings(
            themeMode = ThemeMode.entries.getOrElse(themeIdx) { ThemeMode.System },
            useDynamicColor = useDynamic,
            iconShape = IconShape.entries.getOrElse(shapeIdx) { IconShape.System },
            iconScalePercent = iconScale,
            showHomeLabels = showHome,
            showDrawerLabels = showDrawer,
            themedIcons = themed,
            blurEnabled = blur,
            searchBarBottom = searchBottom,
            iconPackPackage = packPkg,
            notificationDots = notifDots,
            doubleTapLock = doubleTap,
            layoutLocked = layoutLocked,
            defaultFolderPreview = FolderPreviewStyle.entries.getOrElse(defPrevIdx) { FolderPreviewStyle.Grid2x2 },
            defaultFolderShape = FolderShape.entries.getOrElse(defShapeIdx) { FolderShape.System },
            defaultFolderColumns = defCols,
            workspaceMode = WorkspaceMode.entries.getOrElse(wsModeIdx) { WorkspaceMode.Drawer },
            accentPalette = CoreAccentPalette.entries.getOrElse(accentIdx) { CoreAccentPalette.Blue },
            themedIconColor = CoreThemedIconColor.entries.getOrElse(themedColorIdx) { CoreThemedIconColor.Auto },
            themedOverPack = themedOverPack,
            uiDensityScale = CoreUiDensityScale.entries.getOrElse(densityIdx) { CoreUiDensityScale.Compact },
            dockStyle = CoreDockStyle.entries.getOrElse(dockStyleIdx) { CoreDockStyle.Glass },
            dockAlphaPercent = dockAlpha,
            dockBottomOffsetDp = dockBottomOffset,
            animationPreset = CoreAnimationPreset.entries.getOrElse(animPresetIdx) { CoreAnimationPreset.Fluid },
            animationSpeedPercent = animSpeed,
            adaptiveNormalizeIcons = adaptiveNorm,
            hideAllLabels = hideAllLabels,
            showFolderChromeInOpen = showFolderChrome,
            splitSwipeDownEnabled = splitSwipeDown,
            atAGlanceEnabled = atAGlanceEnabled,
            atAGlanceSlots = slots,
            appLocale = appLocale,
            wallpaperDimPercent = wallpaperDim,
        )
    }

    private fun writeBool(out: ByteArrayOutputStream, v: Boolean) {
        out.write(if (v) 1 else 0)
    }

    private fun writeU8(out: ByteArrayOutputStream, v: UByte) {
        out.write(v.toInt() and 0xFF)
    }

    private fun writeString(out: ByteArrayOutputStream, value: String) {
        writeByteSlice(out, value.encodeToByteArray())
    }

    private fun writeOptionString(out: ByteArrayOutputStream, value: String?) {
        if (value == null) {
            out.write(0)
        } else {
            out.write(1)
            writeString(out, value)
        }
    }

    private fun writeOptionU32(out: ByteArrayOutputStream, value: UInt?) {
        if (value == null) {
            out.write(0)
        } else {
            out.write(1)
            writeVarintULong(out, value.toULong())
        }
    }

    private fun writeOptionBool(out: ByteArrayOutputStream, value: Boolean?) {
        if (value == null) {
            out.write(0)
        } else {
            out.write(1)
            writeBool(out, value)
        }
    }

    private fun writeOptionI64(out: ByteArrayOutputStream, value: Long?) {
        if (value == null) {
            out.write(0)
        } else {
            out.write(1)
            val zz = ((value shl 1) xor (value shr 63)).toULong()
            writeVarintULong(out, zz)
        }
    }

    private fun writeByteSlice(out: ByteArrayOutputStream, bytes: ByteArray) {
        writeVarintULong(out, bytes.size.toULong())
        out.write(bytes)
    }

    private fun writeZigZagI32(out: ByteArrayOutputStream, value: Int) {
        val zz = ((value shl 1) xor (value shr 31)).toUInt().toULong()
        writeVarintULong(out, zz)
    }

    private fun writeVarintULong(out: ByteArrayOutputStream, value: ULong) {
        var v = value
        while (v >= 0x80UL) {
            out.write(((v and 0x7FUL) or 0x80UL).toInt())
            v = v shr 7
        }
        out.write(v.toInt())
    }

    private class Reader(private val data: ByteArray) {
        private var offset: Int = 0

        fun requireEnd() {
            require(offset == data.size) { "Payload sonunda artık bayt var (${data.size - offset})" }
        }

        fun readU8(): UByte {
            require(offset < data.size) { "Beklenmeyen veri sonu (u8)" }
            return data[offset++].toUByte()
        }

        fun readBool(): Boolean = when (val b = readU8().toInt()) {
            0 -> false
            1 -> true
            else -> throw IllegalArgumentException("Geçersiz bool baytı: $b")
        }

        fun readCount(): Int {
            val v = readVarintULong()
            require(v <= MAX_COLLECTION_SIZE.toULong()) { "Geçersiz liste uzunluğu: $v" }
            return v.toInt()
        }

        fun readByteSlice(): ByteArray {
            val lenULong = readVarintULong()
            val remaining = data.size - offset
            require(lenULong <= remaining.toULong()) { "Geçersiz bayt uzunluğu: $lenULong" }
            val len = lenULong.toInt()
            val out = data.copyOfRange(offset, offset + len)
            offset += len
            return out
        }

        fun readString(): String {
            val lenULong = readVarintULong()
            val remaining = data.size - offset
            require(lenULong <= remaining.toULong()) { "Geçersiz string uzunluğu: $lenULong" }
            val len = lenULong.toInt()
            val start = offset
            offset += len
            return data.decodeToString(start, offset, throwOnInvalidSequence = true)
        }

        fun readOptionString(): String? = if (readBool()) readString() else null

        fun readOptionU32(): UInt? = if (readBool()) readVarintULong().toUInt() else null

        fun readOptionBool(): Boolean? = if (readBool()) readBool() else null

        fun readOptionI64(): Long? {
            if (!readBool()) return null
            val zz = readVarintULong()
            return ((zz shr 1) xor (0UL - (zz and 1UL))).toLong()
        }

        fun readZigZagI32(): Int {
            val zz = readVarintULong().toUInt()
            return ((zz shr 1) xor (0u - (zz and 1u))).toInt()
        }

        fun readF32Le(): Float {
            require(data.size - offset >= 4) { "Beklenmeyen veri sonu (f32)" }
            var bits = 0
            for (i in 0 until 4) {
                bits = bits or ((data[offset++].toInt() and 0xFF) shl (i * 8))
            }
            return java.lang.Float.intBitsToFloat(bits)
        }

        fun readF64Le(): Double {
            require(data.size - offset >= 8) { "Beklenmeyen veri sonu (f64)" }
            var bits = 0L
            for (i in 0 until 8) {
                bits = bits or ((data[offset++].toLong() and 0xFFL) shl (i * 8))
            }
            return java.lang.Double.longBitsToDouble(bits)
        }

        fun readVarintULong(): ULong {
            var result = 0UL
            var shift = 0
            while (shift <= 63) {
                require(offset < data.size) { "Beklenmeyen veri sonu (varint)" }
                val b = data[offset++].toInt() and 0xFF
                val low = (b and 0x7F).toULong()
                if (shift == 63 && low > 1UL) throw IllegalArgumentException("Varint u64 taşması")
                result = result or (low shl shift)
                if ((b and 0x80) == 0) return result
                shift += 7
            }
            throw IllegalArgumentException("Varint u64 10 baytı aştı")
        }
    }
}
