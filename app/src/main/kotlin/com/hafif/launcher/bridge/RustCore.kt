package com.hafif.launcher.bridge

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicLong

class RustCoreException(val code: UShort, message: String) : RuntimeException(message)

class PersistStateException(
    val snapshot: CoreSnapshot?,
    cause: Throwable,
) : RuntimeException(cause.message ?: "Durum kaydedilemedi", cause)

data class CoreSnapshot(
    val state: LauncherState,
    val revision: Long,
)

data class CoreLoadResult(
    val status: RecoveryStatus,
    val snapshot: CoreSnapshot,
)

data class CoreTransactionResult(
    val payload: ByteArray,
    val snapshot: CoreSnapshot,
)

/**
 * JVM testlerinde native .so yuklemeden test edilebilen sirali islem koordinatoru.
 * Mutasyon -> saveState -> getState -> revision++ adimlarini tek Mutex altinda calistirir.
 */
internal class CoreTxCoordinator(
    private val dispatchFn: (CoreCommand) -> Result<ByteArray>,
) {
    private val txMutex = Mutex()
    private val revisionCounter = AtomicLong(0L)

    fun currentRevision(): Long = revisionCounter.get()

    suspend fun loadStateSnapshot(path: String): Result<CoreLoadResult> = txMutex.withLock {
        val statusRes = dispatchFn(CoreCommand.LoadState(path))
            .mapCatching(PostcardCodec::decodeRecoveryStatus)
        val status = statusRes.getOrElse { err ->
            if (err is CancellationException) throw err
            return@withLock Result.failure(err)
        }
        val stateRes = dispatchFn(CoreCommand.GetState)
            .mapCatching(PostcardCodec::decodeLauncherState)
        val state = stateRes.getOrElse { err ->
            if (err is CancellationException) throw err
            return@withLock Result.failure(err)
        }
        val rev = revisionCounter.incrementAndGet()
        Result.success(CoreLoadResult(status, CoreSnapshot(state, rev)))
    }

    suspend fun getStateSnapshot(): Result<CoreSnapshot> = txMutex.withLock {
        dispatchFn(CoreCommand.GetState)
            .mapCatching(PostcardCodec::decodeLauncherState)
            .map { CoreSnapshot(it, revisionCounter.get()) }
    }

    suspend fun mutateAndPersist(
        path: String,
        command: CoreCommand,
    ): Result<CoreTransactionResult> = txMutex.withLock {
        val payload = dispatchFn(command).getOrElse { err ->
            if (err is CancellationException) throw err
            return@withLock Result.failure(err)
        }
        val snapshot = dispatchFn(CoreCommand.GetState)
            .mapCatching(PostcardCodec::decodeLauncherState)
            .map { CoreSnapshot(it, revisionCounter.incrementAndGet()) }
            .getOrNull()
        val saveErr = dispatchFn(CoreCommand.SaveState(path)).exceptionOrNull()
        if (saveErr != null) {
            if (saveErr is CancellationException) throw saveErr
            return@withLock Result.failure(PersistStateException(snapshot, saveErr))
        }
        if (snapshot == null) {
            return@withLock Result.failure(IllegalStateException("Guncel durum okunamadi"))
        }
        Result.success(CoreTransactionResult(payload, snapshot))
    }

    suspend fun <T> withLockedDispatch(block: ((CoreCommand) -> Result<ByteArray>) -> T): T =
        txMutex.withLock { block(dispatchFn) }
}

object RustCore {
    private val loadError: Throwable? = try {
        System.loadLibrary("launcher_core")
        null
    } catch (t: UnsatisfiedLinkError) {
        t
    } catch (t: SecurityException) {
        t
    }

    private val coordinator = CoreTxCoordinator(::dispatch)

    fun isLoaded(): Boolean = loadError == null

    fun currentRevision(): Long = coordinator.currentRevision()

    suspend fun loadStateSnapshot(path: String): Result<CoreLoadResult> =
        withContext(Dispatchers.IO) { coordinator.loadStateSnapshot(path) }

    suspend fun getStateSnapshot(): Result<CoreSnapshot> =
        withContext(Dispatchers.IO) { coordinator.getStateSnapshot() }

    suspend fun mutateAndPersist(path: String, command: CoreCommand): Result<CoreTransactionResult> =
        withContext(Dispatchers.IO) { coordinator.mutateAndPersist(path, command) }

    fun ping(): Result<String> {
        loadError?.let { return Result.failure(it) }
        return runCatching { nativePing() }
    }

    fun echoApps(entries: List<AppEntry>): Result<Pair<List<AppEntry>, Int>> {
        loadError?.let { return Result.failure(it) }
        return runCatching {
            val payload = PostcardCodec.encodeApps(entries)
            val echoed = nativeEchoAppsPostcard(payload)
                ?: error("Rust nativeEchoAppsPostcard null dondurdu")
            PostcardCodec.decodeApps(echoed) to echoed.size
        }
    }

    fun dispatch(command: CoreCommand): Result<ByteArray> {
        loadError?.let { return Result.failure(it) }
        return runCatching {
            val encoded = PostcardCodec.encodeCommand(command)
            val rawEnvelope = nativeDispatch(encoded)
            val envelope = PostcardCodec.decodeEnvelope(rawEnvelope)
            if (!envelope.ok) {
                throw RustCoreException(envelope.errorCode, envelope.errorMessage)
            }
            envelope.payload
        }
    }

    fun loadState(path: String): Result<RecoveryStatus> =
        dispatch(CoreCommand.LoadState(path)).mapCatching(PostcardCodec::decodeRecoveryStatus)

    fun saveState(path: String): Result<Unit> =
        dispatch(CoreCommand.SaveState(path)).map { }

    fun getState(): Result<LauncherState> =
        dispatch(CoreCommand.GetState).mapCatching(PostcardCodec::decodeLauncherState)

    fun replaceSettings(settings: LauncherSettings): Result<Unit> =
        dispatch(CoreCommand.ReplaceSettings(settings)).map { }

    fun syncCatalog(incoming: List<AppEntry>, nowMs: Long): Result<CatalogDiff> =
        dispatch(CoreCommand.SyncCatalog(incoming, nowMs.toULong())).mapCatching(PostcardCodec::decodeCatalogDiff)

    fun setAppHidden(key: AppKey, hidden: Boolean): Result<Unit> =
        dispatch(CoreCommand.SetAppHidden(key, hidden)).map { }

    fun setCustomLabel(key: AppKey, customLabel: String?): Result<Unit> =
        dispatch(CoreCommand.SetCustomLabel(key, customLabel)).map { }

    fun search(query: String, nowMs: Long, limit: Int = 24): Result<SearchResponse> =
        dispatch(CoreCommand.Search(query, nowMs.toULong(), limit.toUShort())).mapCatching(PostcardCodec::decodeSearchResponse)

    fun searchSettings(query: String, limit: Int = 20): Result<SettingsSearchResponse> =
        dispatch(CoreCommand.SearchSettings(query, limit.coerceIn(1, 50).toUShort()))
            .mapCatching(PostcardCodec::decodeSettingsSearchResponse)

    fun topApps(nowMs: Long, limit: Int = 4): Result<List<AppKey>> =
        dispatch(CoreCommand.TopApps(nowMs.toULong(), limit.toUShort())).mapCatching(PostcardCodec::decodeAppKeyList)

    fun recordLaunch(key: AppKey, nowMs: Long): Result<Unit> =
        dispatch(CoreCommand.RecordLaunch(key, nowMs.toULong())).map { }

    fun placeHomeItem(kind: HomeItemKind, preferred: GridPos): Result<Pair<ULong, GridPos>> =
        dispatch(CoreCommand.PlaceHomeItem(kind, preferred)).mapCatching(PostcardCodec::decodePlacedResult)

    fun moveHomeItem(itemId: ULong, target: GridPos): Result<GridPos> =
        dispatch(CoreCommand.MoveHomeItem(itemId, target)).mapCatching(PostcardCodec::decodeGridPos)

    fun removeHomeItem(itemId: ULong): Result<Unit> =
        dispatch(CoreCommand.RemoveHomeItem(itemId)).map { }

    fun createFolderFromPair(firstId: ULong, secondId: ULong, title: String): Result<ULong> =
        dispatch(CoreCommand.CreateFolderFromPair(firstId, secondId, title)).mapCatching(PostcardCodec::decodeULong)

    fun renameFolder(folderId: ULong, title: String): Result<Unit> =
        dispatch(CoreCommand.RenameFolder(folderId, title)).map { }

    fun setFolderCoverMode(folderId: ULong, enabled: Boolean): Result<Unit> =
        dispatch(CoreCommand.SetFolderCoverMode(folderId, enabled)).map { }

    fun removeAppFromFolder(folderId: ULong, appKey: AppKey): Result<Boolean> =
        dispatch(CoreCommand.RemoveAppFromFolder(folderId, appKey)).mapCatching(PostcardCodec::decodeBool)

    fun setDefaultPage(page: Int): Result<Unit> =
        dispatch(CoreCommand.SetDefaultPage(page.toUShort())).map { }

    fun addEmptyPage(): Result<Int> =
        dispatch(CoreCommand.AddEmptyPage).mapCatching { PostcardCodec.decodeUShort(it).toInt() }

    fun deleteEmptyPage(page: Int): Result<Int> =
        dispatch(CoreCommand.DeleteEmptyPage(page.toUShort())).mapCatching { PostcardCodec.decodeUShort(it).toInt() }

    fun setDockRows(rows: Int): Result<Unit> =
        dispatch(CoreCommand.SetDockRows(rows.toUByte())).map { }

    fun setSwipeUpAction(source: AppKey, target: AppKey?): Result<Unit> =
        dispatch(CoreCommand.SetSwipeUpAction(source, target)).map { }

    fun resizeGrid(grid: GridConfig): Result<Unit> =
        dispatch(CoreCommand.ResizeGrid(grid)).map { }

    fun parseIconPackXml(packageName: String, xml: String): Result<IconPackIndex> =
        dispatch(CoreCommand.ParseIconPackXml(packageName, xml)).mapCatching(PostcardCodec::decodeIconPackIndex)

    fun exportBackup(): Result<ByteArray> =
        dispatch(CoreCommand.ExportBackup).mapCatching(PostcardCodec::decodeByteArray)

    fun importBackup(bytes: ByteArray): Result<Unit> =
        dispatch(CoreCommand.ImportBackup(bytes)).map { }

    fun setDockItem(slot: Int, item: DockItem?): Result<Unit> =
        dispatch(CoreCommand.SetDockItem(slot.toUByte(), item)).map { }

    @JvmStatic
    private external fun nativePing(): String

    @JvmStatic
    private external fun nativeEchoAppsPostcard(payload: ByteArray): ByteArray?

    @JvmStatic
    private external fun nativeDispatch(payload: ByteArray): ByteArray
}
