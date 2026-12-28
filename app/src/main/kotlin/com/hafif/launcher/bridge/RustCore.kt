package com.hafif.launcher.bridge

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class RustCoreException(val code: UShort, message: String) : RuntimeException(message)

class PersistStateException(
    val snapshot: CoreSnapshot?,
    cause: Throwable,
) : RuntimeException(cause.message ?: "Durum kaydedilemedi", cause)

class BackupTooLargeException(maxBytes: Int) :
    IllegalArgumentException("Yedek dosyası boyut sınırını ($maxBytes bayt) aşıyor")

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

data class CoreSyncResult(
    val diff: CatalogDiff,
    val seeded: Boolean,
    val saveError: Throwable?,
    val snapshot: CoreSnapshot?,
)

data class CoreBackupImportResult(
    val restoredPrefsBlob: String?,
    val snapshot: CoreSnapshot,
)

internal const val BACKUP_HEADER_V2_LEN = 22
internal const val BACKUP_MAX_PAYLOAD_BYTES = 8 * 1024 * 1024
internal const val BACKUP_MAX_FILE_BYTES = BACKUP_HEADER_V2_LEN + BACKUP_MAX_PAYLOAD_BYTES

internal fun readBackupBytesWithLimit(
    input: InputStream,
    maxBytes: Int = BACKUP_MAX_FILE_BYTES,
): ByteArray {
    val buffer = ByteArray(8192)
    val out = ByteArrayOutputStream()
    var total = 0
    while (true) {
        val remainingAllowed = (maxBytes + 1) - total
        val toRead = minOf(buffer.size, remainingAllowed)
        if (toRead <= 0) {
            throw BackupTooLargeException(maxBytes)
        }
        val read = input.read(buffer, 0, toRead)
        if (read <= 0) break
        total += read
        if (total > maxBytes) {
            throw BackupTooLargeException(maxBytes)
        }
        out.write(buffer, 0, read)
    }
    return out.toByteArray()
}

/**
 * JVM testlerinde native .so yuklemeden test edilebilen sirali islem koordinatoru.
 * Tum durum mutasyonlarini tek Mutex altinda siralar ve tektip revision uretir.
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

    suspend fun syncCatalogAndMaybeSeed(
        path: String,
        incoming: List<AppEntry>,
        nowMs: Long,
        persistenceBlocked: Boolean,
        seedPlanner: ((LauncherState, List<AppEntry>) -> List<CoreCommand>)? = null,
    ): Result<CoreSyncResult> = txMutex.withLock {
        val diff = dispatchFn(CoreCommand.SyncCatalog(incoming, nowMs.toULong()))
            .mapCatching(PostcardCodec::decodeCatalogDiff)
            .getOrElse { err ->
                if (err is CancellationException) throw err
                return@withLock Result.failure(err)
            }
        var seeded = false
        if (seedPlanner != null && !persistenceBlocked) {
            val preSeed = dispatchFn(CoreCommand.GetState)
                .mapCatching(PostcardCodec::decodeLauncherState)
                .getOrNull()
            if (preSeed != null) {
                val seedCmds = seedPlanner(preSeed, incoming)
                for (cmd in seedCmds) {
                    val err = dispatchFn(cmd).exceptionOrNull()
                    if (err is CancellationException) throw err
                }
                if (seedCmds.isNotEmpty()) {
                    seeded = true
                }
            }
        }
        val hasChanges = seeded || diff.added > 0u || diff.updated > 0u || diff.removed > 0u
        val saveErr = if (hasChanges && !persistenceBlocked) {
            dispatchFn(CoreCommand.SaveState(path)).exceptionOrNull().also { err ->
                if (err is CancellationException) throw err
            }
        } else {
            null
        }
        val snapshot = dispatchFn(CoreCommand.GetState)
            .mapCatching(PostcardCodec::decodeLauncherState)
            .map { CoreSnapshot(it, revisionCounter.incrementAndGet()) }
            .getOrNull()
        Result.success(CoreSyncResult(diff, seeded, saveErr, snapshot))
    }

    suspend fun recordLaunchInMemory(key: AppKey, nowMs: Long): Result<Unit> = txMutex.withLock {
        val res = dispatchFn(CoreCommand.RecordLaunch(key, nowMs.toULong())).map { }
        val err = res.exceptionOrNull()
        if (err is CancellationException) throw err
        res
    }

    suspend fun exportBackupFull(uiPrefsBlob: String): Result<ByteArray> = txMutex.withLock {
        val res = dispatchFn(CoreCommand.ExportBackupFull(uiPrefsBlob))
            .mapCatching(PostcardCodec::decodeByteArray)
        val err = res.exceptionOrNull()
        if (err is CancellationException) throw err
        res
    }

    suspend fun importBackupFullAtomic(
        path: String,
        backupBytes: ByteArray,
        rollbackPrefsBlob: String,
    ): Result<CoreBackupImportResult> = txMutex.withLock {
        val rollbackBytes = dispatchFn(CoreCommand.ExportBackupFull(rollbackPrefsBlob))
            .mapCatching(PostcardCodec::decodeByteArray)
            .getOrNull()
        try {
            val payload = dispatchFn(CoreCommand.ImportBackupFull(backupBytes)).getOrThrow()
            val restoredPrefs = PostcardCodec.decodeOptionString(payload)
            val saveRes = dispatchFn(CoreCommand.SaveState(path))
            saveRes.exceptionOrNull()?.let { throw it }
            val restoredState = dispatchFn(CoreCommand.GetState)
                .mapCatching(PostcardCodec::decodeLauncherState)
                .getOrThrow()
            val rev = revisionCounter.incrementAndGet()
            Result.success(CoreBackupImportResult(restoredPrefs, CoreSnapshot(restoredState, rev)))
        } catch (err: Throwable) {
            if (err is VirtualMachineError || err is LinkageError) throw err
            if (rollbackBytes != null) {
                try {
                    val _rb = dispatchFn(CoreCommand.ImportBackupFull(rollbackBytes)).getOrThrow()
                    val _sv = dispatchFn(CoreCommand.SaveState(path)).getOrThrow()
                    check(_rb.size >= 0 && _sv == Unit)
                } catch (_: Exception) {
                    // En iyi caba rollback; asil hata korunur.
                }
            }
            if (err is CancellationException) throw err
            Result.failure(err)
        }
    }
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

    internal val txCoordinator: CoreTxCoordinator
        get() = coordinator

    fun isLoaded(): Boolean = loadError == null

    fun currentRevision(): Long = coordinator.currentRevision()

    suspend fun loadStateSnapshot(path: String): Result<CoreLoadResult> =
        withContext(Dispatchers.IO) { coordinator.loadStateSnapshot(path) }

    suspend fun getStateSnapshot(): Result<CoreSnapshot> =
        withContext(Dispatchers.IO) { coordinator.getStateSnapshot() }

    suspend fun mutateAndPersist(path: String, command: CoreCommand): Result<CoreTransactionResult> =
        withContext(Dispatchers.IO) { coordinator.mutateAndPersist(path, command) }

    suspend fun syncCatalogAndMaybeSeed(
        path: String,
        incoming: List<AppEntry>,
        nowMs: Long,
        persistenceBlocked: Boolean,
        seedPlanner: ((LauncherState, List<AppEntry>) -> List<CoreCommand>)? = null,
    ): Result<CoreSyncResult> = withContext(Dispatchers.IO) {
        coordinator.syncCatalogAndMaybeSeed(path, incoming, nowMs, persistenceBlocked, seedPlanner)
    }

    suspend fun recordLaunchInMemory(key: AppKey, nowMs: Long): Result<Unit> =
        withContext(Dispatchers.IO) { coordinator.recordLaunchInMemory(key, nowMs) }

    suspend fun exportBackupFull(uiPrefsBlob: String): Result<ByteArray> =
        withContext(Dispatchers.IO) { coordinator.exportBackupFull(uiPrefsBlob) }

    suspend fun importBackupFullAtomic(
        path: String,
        backupBytes: ByteArray,
        rollbackPrefsBlob: String,
    ): Result<CoreBackupImportResult> = withContext(Dispatchers.IO) {
        coordinator.importBackupFullAtomic(path, backupBytes, rollbackPrefsBlob)
    }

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

    private fun dispatch(command: CoreCommand): Result<ByteArray> {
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

    fun search(query: String, nowMs: Long, limit: Int = 24): Result<SearchResponse> =
        dispatch(CoreCommand.Search(query, nowMs.toULong(), limit.toUShort())).mapCatching(PostcardCodec::decodeSearchResponse)

    fun searchSettings(query: String, limit: Int = 20): Result<SettingsSearchResponse> =
        dispatch(CoreCommand.SearchSettings(query, limit.coerceIn(1, 50).toUShort()))
            .mapCatching(PostcardCodec::decodeSettingsSearchResponse)

    fun topApps(nowMs: Long, limit: Int = 4): Result<List<AppKey>> =
        dispatch(CoreCommand.TopApps(nowMs.toULong(), limit.toUShort())).mapCatching(PostcardCodec::decodeAppKeyList)

    fun parseIconPackXml(packageName: String, xml: String): Result<IconPackIndex> =
        dispatch(CoreCommand.ParseIconPackXml(packageName, xml)).mapCatching(PostcardCodec::decodeIconPackIndex)

    @JvmStatic
    private external fun nativePing(): String

    @JvmStatic
    private external fun nativeEchoAppsPostcard(payload: ByteArray): ByteArray?

    @JvmStatic
    private external fun nativeDispatch(payload: ByteArray): ByteArray
}
