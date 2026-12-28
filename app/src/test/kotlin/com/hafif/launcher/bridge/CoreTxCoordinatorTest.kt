package com.hafif.launcher.bridge

import com.hafif.launcher.platform.UiPrefEntry
import com.hafif.launcher.platform.decodeUiPrefsBackupText
import com.hafif.launcher.platform.encodeUiPrefsBackupText
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.CRC32
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreTxCoordinatorTest {

    private class FakeStateEngine {
        var pageCount: UShort = 1u
        var apps: MutableList<AppCatalogEntry> = mutableListOf()
        var layoutLocked: Boolean = false
        var failNextSave: Boolean = false
        var persistedBytes: ByteArray = encodeMinimalState()
        val inFlight = AtomicInteger(0)
        val maxInFlight = AtomicInteger(0)

        fun dispatch(cmd: CoreCommand): Result<ByteArray> {
            val now = inFlight.incrementAndGet()
            maxInFlight.updateAndGet { prev -> maxOf(prev, now) }
            try {
                return when (cmd) {
                    is CoreCommand.LoadState -> {
                        Result.success(byteArrayOf(RecoveryStatus.Clean.ordinal.toByte()))
                    }
                    CoreCommand.GetState -> Result.success(encodeMinimalState())
                    is CoreCommand.SaveState -> {
                        if (failNextSave) {
                            failNextSave = false
                            Result.failure(IllegalStateException("disk dolu"))
                        } else {
                            persistedBytes = encodeMinimalState()
                            Result.success(ByteArray(0))
                        }
                    }
                    is CoreCommand.SyncCatalog -> {
                        val added = cmd.incoming.size.toUInt()
                        apps = cmd.incoming.map {
                            AppCatalogEntry(
                                key = AppKey(it.packageName, it.activityName, it.userSerial),
                                label = it.label,
                                customLabel = null,
                                isArchived = it.isArchived,
                                isHidden = false,
                                lastUpdateTimeMs = cmd.nowMs,
                            )
                        }.toMutableList()
                        val out = ByteArrayOutputStream()
                        writeVarint(out, added.toULong())
                        writeVarint(out, 0UL)
                        writeVarint(out, 0UL)
                        Result.success(out.toByteArray())
                    }
                    CoreCommand.AddEmptyPage -> {
                        pageCount = (pageCount + 1u).toUShort()
                        val out = ByteArrayOutputStream()
                        writeVarint(out, pageCount.toULong())
                        Result.success(out.toByteArray())
                    }
                    is CoreCommand.ReplaceSettings -> {
                        layoutLocked = cmd.settings.layoutLocked
                        Result.success(ByteArray(0))
                    }
                    is CoreCommand.ExportBackupFull -> {
                        val stateBytes = encodeMinimalState()
                        val prefsBytes = cmd.uiPrefsBlob.encodeToByteArray()
                        val payload = ByteArrayOutputStream()
                        writeU32Le(payload, stateBytes.size.toUInt())
                        payload.write(stateBytes)
                        writeU32Le(payload, prefsBytes.size.toUInt())
                        payload.write(prefsBytes)
                        val payloadBytes = payload.toByteArray()
                        val crc = CRC32().apply { update(payloadBytes) }.value.toUInt()

                        val packet = ByteArrayOutputStream()
                        packet.write("HLCB".encodeToByteArray())
                        writeU16Le(packet, 2u)
                        writeU32Le(packet, 4u)
                        writeU32Le(packet, 1u)
                        writeU32Le(packet, payloadBytes.size.toUInt())
                        writeU32Le(packet, crc)
                        packet.write(payloadBytes)
                        val rawPacket = packet.toByteArray()

                        val out = ByteArrayOutputStream()
                        writeVarint(out, rawPacket.size.toULong())
                        out.write(rawPacket)
                        Result.success(out.toByteArray())
                    }
                    is CoreCommand.ImportBackupFull -> {
                        val raw = cmd.bytes
                        if (raw.size < 22 || raw.copyOfRange(0, 4).decodeToString() != "HLCB") {
                            return Result.failure(IllegalArgumentException("gecersiz baslik"))
                        }
                        val payloadLen = readU32Le(raw, 14).toInt()
                        val storedCrc = readU32Le(raw, 18)
                        val payload = raw.copyOfRange(22, raw.size)
                        if (payload.size != payloadLen) {
                            return Result.failure(IllegalArgumentException("uzunluk uyumsuz"))
                        }
                        val actualCrc = CRC32().apply { update(payload) }.value.toUInt()
                        if (actualCrc != storedCrc) {
                            return Result.failure(IllegalArgumentException("crc bozuk"))
                        }
                        val stateLen = readU32Le(payload, 0).toInt()
                        val stateBytes = payload.copyOfRange(4, 4 + stateLen)
                        val prefsLen = readU32Le(payload, 4 + stateLen).toInt()
                        val prefsBytes = payload.copyOfRange(8 + stateLen, 8 + stateLen + prefsLen)
                        val restored = PostcardCodec.decodeLauncherState(stateBytes)
                        pageCount = restored.pageCount
                        layoutLocked = restored.settings.layoutLocked
                        apps = restored.apps.toMutableList()
                        val out = ByteArrayOutputStream()
                        out.write(1)
                        writeVarint(out, prefsBytes.size.toULong())
                        out.write(prefsBytes)
                        Result.success(out.toByteArray())
                    }
                    else -> Result.success(ByteArray(0))
                }
            } finally {
                inFlight.decrementAndGet()
            }
        }

        fun encodeMinimalState(): ByteArray {
            val out = ByteArrayOutputStream()
            writeVarint(out, 4UL) // schemaVersion
            // GridConfig(4, 5, 4)
            out.write(4)
            out.write(5)
            out.write(4)
            // LauncherSettings (v3 + v4 fields)
            writeVarint(out, 0UL) // themeMode
            out.write(1) // useDynamicColor
            writeVarint(out, 0UL) // iconShape
            out.write(88) // iconScalePercent
            out.write(1) // showHomeLabels
            out.write(1) // showDrawerLabels
            out.write(1) // themedIcons
            out.write(1) // blurEnabled
            out.write(0) // searchBarBottom
            out.write(0) // iconPackPackage = None
            out.write(0) // notificationDots
            out.write(0) // doubleTapLock
            out.write(if (layoutLocked) 1 else 0) // layoutLocked
            writeVarint(out, 0UL) // defaultFolderPreview
            writeVarint(out, 0UL) // defaultFolderShape
            out.write(4) // defaultFolderColumns
            writeVarint(out, 0UL) // workspaceMode = Drawer
            writeVarint(out, 0UL) // accentPalette = Blue
            writeVarint(out, 0UL) // themedIconColor = Auto
            out.write(0) // themedOverPack
            writeVarint(out, 0UL) // uiDensityScale = Compact
            writeVarint(out, 0UL) // dockStyle = Glass
            out.write(55) // dockAlphaPercent
            out.write(6) // dockBottomOffsetDp
            writeVarint(out, 1UL) // animationPreset = Fluid
            out.write(100) // animationSpeedPercent
            out.write(1) // adaptiveNormalizeIcons
            out.write(0) // hideAllLabels
            out.write(0) // showFolderChromeInOpen
            out.write(1) // splitSwipeDownEnabled
            out.write(1) // atAGlanceEnabled
            writeVarint(out, 4UL) // atAGlanceSlots.len
            writeVarint(out, 0UL) // Date
            writeVarint(out, 1UL) // Battery
            writeVarint(out, 2UL) // NextAlarm
            writeVarint(out, 3UL) // Flashlight
            writeString(out, "") // appLocale
            out.write(0) // wallpaperDimPercent
            // apps
            writeVarint(out, apps.size.toULong())
            for (app in apps) {
                writeString(out, app.key.packageName)
                writeString(out, app.key.activityName)
                writeVarint(out, app.key.userSerial)
                writeString(out, app.label)
                out.write(0) // customLabel = None
                out.write(if (app.isArchived) 1 else 0)
                out.write(if (app.isHidden) 1 else 0)
                writeVarint(out, app.lastUpdateTimeMs)
            }
            writeVarint(out, 0UL) // homeItems
            writeVarint(out, 0UL) // dockItems
            writeVarint(out, 0UL) // usage
            writeVarint(out, 1UL) // nextId
            writeVarint(out, 0UL) // defaultPage
            writeVarint(out, pageCount.toULong())
            out.write(1) // dockRows
            writeVarint(out, 0UL) // swipeUpActions
            return out.toByteArray()
        }

        private fun writeString(out: ByteArrayOutputStream, s: String) {
            val b = s.encodeToByteArray()
            writeVarint(out, b.size.toULong())
            out.write(b)
        }

        private fun writeVarint(out: ByteArrayOutputStream, value: ULong) {
            var v = value
            while (v >= 0x80UL) {
                out.write(((v and 0x7FUL) or 0x80UL).toInt())
                v = v shr 7
            }
            out.write(v.toInt())
        }

        private fun writeU16Le(out: ByteArrayOutputStream, v: UShort) {
            out.write(v.toInt() and 0xFF)
            out.write((v.toInt() ushr 8) and 0xFF)
        }

        private fun writeU32Le(out: ByteArrayOutputStream, v: UInt) {
            out.write((v and 0xFFu).toInt())
            out.write(((v shr 8) and 0xFFu).toInt())
            out.write(((v shr 16) and 0xFFu).toInt())
            out.write(((v shr 24) and 0xFFu).toInt())
        }

        private fun readU32Le(bytes: ByteArray, offset: Int): UInt =
            (bytes[offset].toUInt() and 0xFFu) or
                ((bytes[offset + 1].toUInt() and 0xFFu) shl 8) or
                ((bytes[offset + 2].toUInt() and 0xFFu) shl 16) or
                ((bytes[offset + 3].toUInt() and 0xFFu) shl 24)
    }

    @Test
    fun concurrent100CatalogSyncsAnd100UserMutationsStayConsistentWithDisk() {
        val engine = FakeStateEngine()
        val coord = CoreTxCoordinator(engine::dispatch)
        var latestPublishedRev = -1L
        var latestUiState: LauncherState? = null
        val revLock = Any()

        runBlocking {
            val jobs = ArrayList<kotlinx.coroutines.Job>()
            repeat(10) { worker ->
                jobs.add(
                    launch(Dispatchers.Default) {
                        repeat(10) { iter ->
                            val syncRes = coord.syncCatalogAndMaybeSeed(
                                path = "state.hlcf",
                                incoming = listOf(
                                    AppEntry("com.test.w$worker", ".Main$iter", "App $worker-$iter", 0UL, false),
                                ),
                                nowMs = 1000L + iter,
                                persistenceBlocked = false,
                            ).getOrThrow()
                            val snap = syncRes.snapshot
                            assertNotNull(snap)
                            synchronized(revLock) {
                                if (snap!!.revision > latestPublishedRev) {
                                    latestPublishedRev = snap.revision
                                    latestUiState = snap.state
                                }
                            }
                        }
                    },
                )
                jobs.add(
                    launch(Dispatchers.Default) {
                        repeat(10) {
                            val tx = coord.mutateAndPersist("state.hlcf", CoreCommand.AddEmptyPage).getOrThrow()
                            synchronized(revLock) {
                                if (tx.snapshot.revision > latestPublishedRev) {
                                    latestPublishedRev = tx.snapshot.revision
                                    latestUiState = tx.snapshot.state
                                }
                            }
                        }
                    },
                )
            }
            jobs.forEach { it.join() }
        }

        assertEquals(1, engine.maxInFlight.get())
        assertEquals(200L, coord.currentRevision())
        assertEquals(101.toUShort(), engine.pageCount)
        val diskState = PostcardCodec.decodeLauncherState(engine.persistedBytes)
        val sessionState = PostcardCodec.decodeLauncherState(engine.encodeMinimalState())
        assertEquals(sessionState, diskState)
        assertEquals(sessionState, latestUiState)
        assertEquals(200L, latestPublishedRev)
    }

    @Test
    fun backupExportImportAndPageMutationSerializeCleanly() {
        val engine = FakeStateEngine()
        val coord = CoreTxCoordinator(engine::dispatch)

        runBlocking {
            coord.mutateAndPersist("state.hlcf", CoreCommand.AddEmptyPage).getOrThrow().let {
                assertEquals(2.toUShort(), it.snapshot.state.pageCount)
            }
            val backupBytes = coord.exportBackupFull("B\tdrawer_bottom_aligned\ttrue").getOrThrow()
            assertEquals("HLCB", backupBytes.copyOfRange(0, 4).decodeToString())
            assertEquals(2, backupBytes[4].toInt() or (backupBytes[5].toInt() shl 8))

            // Concurrent page add + export + import
            val j1 = launch(Dispatchers.Default) {
                repeat(20) {
                    val tx = coord.mutateAndPersist("state.hlcf", CoreCommand.AddEmptyPage).getOrThrow()
                    assertTrue(tx.snapshot.revision > 0L)
                }
            }
            val j2 = launch(Dispatchers.Default) {
                repeat(5) {
                    val imported = coord.importBackupFullAtomic(
                        path = "state.hlcf",
                        backupBytes = backupBytes,
                        rollbackPrefsBlob = "B\tdrawer_bottom_aligned\tfalse",
                    ).getOrThrow()
                    assertEquals("B\tdrawer_bottom_aligned\ttrue", imported.restoredPrefsBlob)
                }
            }
            j1.join()
            j2.join()
        }

        assertEquals(1, engine.maxInFlight.get())
        val diskState = PostcardCodec.decodeLauncherState(engine.persistedBytes)
        val sessionState = PostcardCodec.decodeLauncherState(engine.encodeMinimalState())
        assertEquals(sessionState, diskState)
    }

    @Test
    fun saveFailureReturnsPersistStateExceptionAndBackupImportRollsBackAtomically() {
        val engine = FakeStateEngine()
        val coord = CoreTxCoordinator(engine::dispatch)

        runBlocking {
            val initialSnap = coord.mutateAndPersist("state.hlcf", CoreCommand.AddEmptyPage).getOrThrow().snapshot
            assertEquals(2.toUShort(), initialSnap.state.pageCount)
            val validBackup = coord.exportBackupFull("B\tdrawer_bottom_aligned\tfalse").getOrThrow()

            // Normal mutation save failure -> PersistStateException carries snapshot
            engine.failNextSave = true
            val mutErr = coord.mutateAndPersist("state.hlcf", CoreCommand.AddEmptyPage).exceptionOrNull()
            assertTrue(mutErr is PersistStateException)
            assertEquals(3.toUShort(), (mutErr as PersistStateException).snapshot?.state?.pageCount)

            // Sync disk & session back to 3 pages
            val lockedSnap = coord.mutateAndPersist(
                "state.hlcf",
                CoreCommand.ReplaceSettings(LauncherSettings(layoutLocked = true)),
            ).getOrThrow().snapshot
            assertEquals(3.toUShort(), lockedSnap.state.pageCount)
            assertTrue(engine.layoutLocked)

            // Now backup import tries to restore 2 pages (layoutLocked=false), but SaveState fails -> rollback to 3 pages + layoutLocked=true!
            engine.failNextSave = true
            val importRes = coord.importBackupFullAtomic(
                path = "state.hlcf",
                backupBytes = validBackup,
                rollbackPrefsBlob = "B\tdrawer_bottom_aligned\ttrue",
            )
            assertTrue(importRes.isFailure)
            assertEquals(3.toUShort(), engine.pageCount)
            assertTrue(engine.layoutLocked)
            val diskState = PostcardCodec.decodeLauncherState(engine.persistedBytes)
            assertEquals(3.toUShort(), diskState.pageCount)
            assertTrue(diskState.settings.layoutLocked)
        }
    }

    @Test
    fun uiPreferencesBase64RoundTripPreservesTurkishUtf8AndFiltersUnknownKeys() {
        val source = mapOf(
            "drawer_bottom_aligned" to true,
            "drawer_columns" to 5,
            "drawer_tags_v1" to "t1\tİletişim & Çağrı\tff2563eb\nt2\tOyunlar şğüöç\tff10b981",
            "dock_style" to "dark",
            "unknown_key" to "ignored",
            "unsupported_float" to 1.5f,
        )
        val blob = encodeUiPrefsBackupText(source)
        val decoded = decodeUiPrefsBackupText(blob)
        assertEquals(4, decoded.size)
        assertTrue(UiPrefEntry.BoolVal("drawer_bottom_aligned", true) in decoded)
        assertTrue(UiPrefEntry.IntVal("drawer_columns", 5) in decoded)
        assertTrue(
            UiPrefEntry.StrVal(
                "drawer_tags_v1",
                "t1\tİletişim & Çağrı\tff2563eb\nt2\tOyunlar şğüöç\tff10b981",
            ) in decoded,
        )
        assertTrue(UiPrefEntry.StrVal("dock_style", "dark") in decoded)

        // Malformed base64 is safely skipped without throwing
        val withCorrupt = "$blob\nS\tdock_style\t!!!not-base64!!!"
        val decodedCorrupt = decodeUiPrefsBackupText(withCorrupt)
        assertEquals(4, decodedCorrupt.size)
    }

    @Test
    fun streamBackupReaderAcceptsExactLimitAndRejectsOverflow() {
        val exact = ByteArray(BACKUP_MAX_FILE_BYTES) { 0x2A }
        val ok = readBackupBytesWithLimit(ByteArrayInputStream(exact))
        assertArrayEquals(exact, ok)

        val tooBig = ByteArray(BACKUP_MAX_FILE_BYTES + 1) { 0x2A }
        val rejected = try {
            readBackupBytesWithLimit(ByteArrayInputStream(tooBig))
            false
        } catch (_: BackupTooLargeException) {
            true
        }
        assertTrue("8 MiB + 22 B + 1 B sınırı aşınca reddedilmeli", rejected)
    }
}
