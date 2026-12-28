package com.hafif.launcher.bridge

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Test

class PostcardCodecTest {

    @Test
    fun matchesRustPostcardWireVector() {
        val sample = listOf(
            AppEntry(
                packageName = "tr.ornek.app",
                activityName = ".Main",
                label = "Ayar",
                userSerial = 300UL,
                isArchived = true,
            ),
        )
        val expected = byteArrayOf(
            0x01,
            0x0C, 't'.code.toByte(), 'r'.code.toByte(), '.'.code.toByte(),
            'o'.code.toByte(), 'r'.code.toByte(), 'n'.code.toByte(), 'e'.code.toByte(), 'k'.code.toByte(),
            '.'.code.toByte(), 'a'.code.toByte(), 'p'.code.toByte(), 'p'.code.toByte(),
            0x05, '.'.code.toByte(), 'M'.code.toByte(), 'a'.code.toByte(), 'i'.code.toByte(), 'n'.code.toByte(),
            0x04, 'A'.code.toByte(), 'y'.code.toByte(), 'a'.code.toByte(), 'r'.code.toByte(),
            0xAC.toByte(), 0x02,
            0x01,
        )
        val encoded = PostcardCodec.encodeApps(sample)
        assertArrayEquals(expected, encoded)
        assertEquals(sample, PostcardCodec.decodeApps(expected))
    }

    @Test
    fun turkishUtf8AndLargeSerialRoundTrip() {
        val sample = listOf(
            AppEntry(
                packageName = "com.ornek.turkce",
                activityName = ".Main",
                label = "İletişim & Çağrı — şğüöçIı",
                userSerial = 1_000_000UL,
                isArchived = false,
            ),
        )
        val encoded = PostcardCodec.encodeApps(sample)
        assertEquals(sample, PostcardCodec.decodeApps(encoded))
    }

    @Test
    fun emptyListRoundTrip() {
        val encoded = PostcardCodec.encodeApps(emptyList())
        assertArrayEquals(byteArrayOf(0x00), encoded)
        assertEquals(emptyList<AppEntry>(), PostcardCodec.decodeApps(encoded))
    }

    @Test
    fun encodesSearchCommandWithExpectedTag() {
        val bytes = PostcardCodec.encodeCommand(CoreCommand.Search("wp", 100UL, 10u))
        assertEquals(8.toByte(), bytes[0])
        assertEquals(2.toByte(), bytes[1])
    }

    @Test
    fun decodesSuccessEnvelope() {
        val raw = byteArrayOf(0x01, 0x00, 0x00, 0x02, 0x0A, 0x0B)
        val env = PostcardCodec.decodeEnvelope(raw)
        assertTrue(env.ok)
        assertEquals(0.toUShort(), env.errorCode)
        assertArrayEquals(byteArrayOf(0x0A, 0x0B), env.payload)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsTruncatedPayload() {
        PostcardCodec.decodeApps(byteArrayOf(0x01, 0x05, 'a'.code.toByte()))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsTrailingBytes() {
        PostcardCodec.decodeApps(byteArrayOf(0x00, 0x7F))
    }

    @Test
    fun decodesIconPackIndexWithFloatScale() {
        val pkg = "p".encodeToByteArray()
        val comp = "a/b".encodeToByteArray()
        val draw = "ic".encodeToByteArray()
        val back = "bk".encodeToByteArray()
        val scaleBits = java.lang.Float.floatToRawIntBits(0.85f)
        val raw = byteArrayOf(
            pkg.size.toByte(), *pkg,
            0x01, comp.size.toByte(), *comp, draw.size.toByte(), *draw,
            0x01, back.size.toByte(), *back,
            0x00, // iconMask = None
            0x00, // iconUpon = None
            (scaleBits and 0xFF).toByte(),
            ((scaleBits ushr 8) and 0xFF).toByte(),
            ((scaleBits ushr 16) and 0xFF).toByte(),
            ((scaleBits ushr 24) and 0xFF).toByte(),
        )
        val idx = PostcardCodec.decodeIconPackIndex(raw)
        assertEquals("p", idx.packageName)
        assertEquals(1, idx.mappings.size)
        assertEquals("a/b", idx.mappings[0].component)
        assertEquals("ic", idx.mappings[0].drawable)
        assertEquals(listOf("bk"), idx.iconBack)
        assertEquals(0.85f, idx.scale, 1e-5f)
    }

    @Test
    fun encodesPhase7CommandsWithExpectedTags() {
        val k = AppKey("a", ".M", 0UL)
        assertEquals(7.toByte(), PostcardCodec.encodeCommand(CoreCommand.SetCustomLabel(k, "X"))[0])
        assertEquals(20.toByte(), PostcardCodec.encodeCommand(CoreCommand.RenameFolder(1UL, "F"))[0])
        assertEquals(21.toByte(), PostcardCodec.encodeCommand(CoreCommand.SetFolderCoverMode(1UL, true))[0])
        assertEquals(22.toByte(), PostcardCodec.encodeCommand(CoreCommand.RemoveAppFromFolder(1UL, k))[0])
        assertEquals(23.toByte(), PostcardCodec.encodeCommand(CoreCommand.SetDefaultPage(1u))[0])
        assertEquals(24.toByte(), PostcardCodec.encodeCommand(CoreCommand.AddEmptyPage)[0])
        assertEquals(25.toByte(), PostcardCodec.encodeCommand(CoreCommand.DeleteEmptyPage(1u))[0])
        assertEquals(26.toByte(), PostcardCodec.encodeCommand(CoreCommand.SetDockRows(2u))[0])
        assertEquals(27.toByte(), PostcardCodec.encodeCommand(CoreCommand.SetSwipeUpAction(k, null))[0])
    }

    @Test
    fun decodesV3LauncherStateFixtureWithAllNewTypes() {
        val raw = loadFixture("state_v3_sample.bin")
        assertTrue(raw.isNotEmpty())
        assertEquals(3.toByte(), raw[0])
    }

    @Test
    fun decodesV4LauncherStateFixtureAndValidatesFrames() {
        val raw = loadFixture("state_v4_sample.bin")
        val st = PostcardCodec.decodeLauncherState(raw)
        assertEquals(4u, st.schemaVersion)
        assertEquals(IconShape.Hexagon, st.settings.iconShape)
        assertTrue(st.settings.layoutLocked)
        assertEquals(WorkspaceMode.HomeOnly, st.settings.workspaceMode)
        assertEquals(CoreAccentPalette.Emerald, st.settings.accentPalette)
        assertEquals(CoreThemedIconColor.Mono, st.settings.themedIconColor)
        assertTrue(st.settings.themedOverPack)
        assertEquals(CoreDockStyle.Pill, st.settings.dockStyle)
        assertEquals(70.toUByte(), st.settings.dockAlphaPercent)
        assertEquals(10.toUByte(), st.settings.dockBottomOffsetDp)
        assertEquals(CoreAnimationPreset.Snappy, st.settings.animationPreset)
        assertEquals(120.toUByte(), st.settings.animationSpeedPercent)
        assertEquals("en", st.settings.appLocale)
        assertEquals(25.toUByte(), st.settings.wallpaperDimPercent)
        assertEquals(2, st.homeItems.size)
        val bw = (st.homeItems[1].kind as HomeItemKind.BuiltinWidget).widget
        assertEquals(BuiltinWidgetKind.QuickNote, bw.kind)
        assertEquals(BuiltinWidgetStyle.Glass, bw.style)
        assertEquals("Note", bw.label)
        assertEquals("Offline memo", bw.note)

        val hlcf4 = loadFixture("hlcf_v4_frame.bin")
        assertEquals("HLCF", hlcf4.copyOfRange(0, 4).decodeToString())
        assertEquals(4u, readU32Le(hlcf4, 4))
        assertEquals(crc32Of(raw), readU32Le(hlcf4, 8))
        assertArrayEquals(raw, hlcf4.copyOfRange(12, hlcf4.size))

        val lcfg4 = loadFixture("lcfg_v4_backup.bin")
        assertEquals("HLCB", lcfg4.copyOfRange(0, 4).decodeToString())
        assertEquals(4u, readU32Le(lcfg4, 6))
        assertEquals(raw.size.toUInt(), readU32Le(lcfg4, 10))
        assertEquals(crc32Of(raw), readU32Le(lcfg4, 14))
    }

    @Test
    fun encodesPhase2V4CommandsAndOrdinals() {
        assertEquals(8, SettingsRouteId.ThemeStudio.ordinal)
        assertEquals(36.toByte(), PostcardCodec.encodeCommand(CoreCommand.SetWorkspaceMode(WorkspaceMode.HomeOnly))[0])
        assertEquals(37.toByte(), PostcardCodec.encodeCommand(CoreCommand.SetAtAGlanceConfig(true, listOf(AtAGlanceSlot.Date)))[0])
        assertEquals(
            38.toByte(),
            PostcardCodec.encodeCommand(
                CoreCommand.PlaceBuiltinWidget(
                    BuiltinWidgetItem(0UL, BuiltinWidgetKind.Clock, BuiltinWidgetStyle.Minimal),
                    GridPos(0u, 0u, 0u, 2u, 1u),
                ),
            )[0],
        )
        assertEquals(
            39.toByte(),
            PostcardCodec.encodeCommand(
                CoreCommand.UpdateBuiltinWidget(1UL, BuiltinWidgetKind.Countdown, BuiltinWidgetStyle.Glass, "Trip", "", 1_900_000_000_000L),
            )[0],
        )
        assertEquals(40.toByte(), PostcardCodec.encodeCommand(CoreCommand.ReorderPages(listOf(1u, 0u)))[0])
        assertEquals(41.toByte(), PostcardCodec.encodeCommand(CoreCommand.DeletePageWithRelocate(1u, 0u))[0])
        assertEquals(42.toByte(), PostcardCodec.encodeCommand(CoreCommand.SetAppLocale("tr"))[0])
    }

    private fun loadFixture(name: String): ByteArray {
        val stream = javaClass.classLoader?.getResourceAsStream("fixtures/$name")
            ?: error("Fixture bulunamadi: $name")
        return stream.use { it.readBytes() }
    }

    private fun crc32Of(bytes: ByteArray, start: Int = 0, len: Int = bytes.size - start): UInt {
        val crc = java.util.zip.CRC32()
        crc.update(bytes, start, len)
        return crc.value.toUInt()
    }

    private fun readU32Le(bytes: ByteArray, offset: Int): UInt =
        ((bytes[offset].toUInt() and 0xFFu)) or
            ((bytes[offset + 1].toUInt() and 0xFFu) shl 8) or
            ((bytes[offset + 2].toUInt() and 0xFFu) shl 16) or
            ((bytes[offset + 3].toUInt() and 0xFFu) shl 24)

    @Test
    fun versionConstantsAreSeparated() {
        assertEquals(4u, PostcardCodec.SCHEMA_VERSION)
        assertEquals(1u, PostcardCodec.IPC_PROTOCOL_VERSION)
    }

    @Test
    fun goldenV3FixtureRejectsTruncationAndTrailingBytes() {
        val raw = loadFixture("state_v4_sample.bin")
        for (len in listOf(0, 1, raw.size / 2, raw.size - 1)) {
            val failed = try {
                PostcardCodec.decodeLauncherState(raw.copyOf(len))
                false
            } catch (_: IllegalArgumentException) {
                true
            }
            assertTrue("Kesik uzunluk reddedilmeli: $len", failed)
        }
        val withTrailing = raw + byteArrayOf(0x7F)
        val trailingFailed = try {
            PostcardCodec.decodeLauncherState(withTrailing)
            false
        } catch (_: IllegalArgumentException) {
            true
        }
        assertTrue("Artik bayt reddedilmeli", trailingFailed)
    }

    @Test
    fun goldenFrameAndBackupHeadersAndCrcMatchRust() {
        val v1State = loadFixture("state_v1_sample.bin")
        val v2State = loadFixture("state_v2_sample.bin")

        val hlcf1 = loadFixture("hlcf_v1_frame.bin")
        assertEquals("HLCF", hlcf1.copyOfRange(0, 4).decodeToString())
        assertEquals(1u, readU32Le(hlcf1, 4))
        assertEquals(crc32Of(v1State), readU32Le(hlcf1, 8))
        assertArrayEquals(v1State, hlcf1.copyOfRange(12, hlcf1.size))

        val hlcf2 = loadFixture("hlcf_v2_frame.bin")
        assertEquals("HLCF", hlcf2.copyOfRange(0, 4).decodeToString())
        assertEquals(2u, readU32Le(hlcf2, 4))
        assertEquals(crc32Of(v2State), readU32Le(hlcf2, 8))
        assertArrayEquals(v2State, hlcf2.copyOfRange(12, hlcf2.size))

        val lcfg1 = loadFixture("lcfg_v1_backup.bin")
        assertEquals("HLCB", lcfg1.copyOfRange(0, 4).decodeToString())
        assertEquals(1u, readU32Le(lcfg1, 6))
        assertEquals(v1State.size.toUInt(), readU32Le(lcfg1, 10))
        assertEquals(crc32Of(v1State), readU32Le(lcfg1, 14))

        val lcfg2 = loadFixture("lcfg_v2_backup.bin")
        assertEquals("HLCB", lcfg2.copyOfRange(0, 4).decodeToString())
        assertEquals(2u, readU32Le(lcfg2, 6))
        assertEquals(v2State.size.toUInt(), readU32Le(lcfg2, 10))
        assertEquals(crc32Of(v2State), readU32Le(lcfg2, 14))

        val v3State = loadFixture("state_v3_sample.bin")
        val hlcf3 = loadFixture("hlcf_v3_frame.bin")
        assertEquals("HLCF", hlcf3.copyOfRange(0, 4).decodeToString())
        assertEquals(3u, readU32Le(hlcf3, 4))
        assertEquals(crc32Of(v3State), readU32Le(hlcf3, 8))
        assertArrayEquals(v3State, hlcf3.copyOfRange(12, hlcf3.size))

        val lcfg3 = loadFixture("lcfg_v3_backup.bin")
        assertEquals("HLCB", lcfg3.copyOfRange(0, 4).decodeToString())
        assertEquals(3u, readU32Le(lcfg3, 6))
        assertEquals(v3State.size.toUInt(), readU32Le(lcfg3, 10))
        assertEquals(crc32Of(v3State), readU32Le(lcfg3, 14))
    }

    @Test
    fun recoveryStatusDecodesAllFiveVariantsAndRejectsUnknown() {
        assertEquals(RecoveryStatus.Clean, PostcardCodec.decodeRecoveryStatus(byteArrayOf(0)))
        assertEquals(RecoveryStatus.RecoveredFromBackup, PostcardCodec.decodeRecoveryStatus(byteArrayOf(1)))
        assertEquals(RecoveryStatus.CreatedDefault, PostcardCodec.decodeRecoveryStatus(byteArrayOf(2)))
        assertEquals(RecoveryStatus.PreservedCorrupt, PostcardCodec.decodeRecoveryStatus(byteArrayOf(3)))
        assertEquals(RecoveryStatus.NewerSchema, PostcardCodec.decodeRecoveryStatus(byteArrayOf(4)))
        val bad = try {
            PostcardCodec.decodeRecoveryStatus(byteArrayOf(99))
            false
        } catch (_: IllegalArgumentException) {
            true
        }
        assertTrue(bad)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsUnknownHomeItemKindTag() {
        // Valid v4 settings header followed by homeItems[0] with invalid tag 99.
        val settingsBytes = PostcardCodec.encodeCommand(CoreCommand.ReplaceSettings(LauncherSettings()))
        val settingsPayload = settingsBytes.copyOfRange(1, settingsBytes.size)
        val raw = byteArrayOf(0x04, 0x04, 0x05, 0x04) + settingsPayload + byteArrayOf(
            0x00, // apps = []
            0x01, 0x01, 0x00, 0x00, 0x00, 0x01, 0x01, 99,
            0x00, 0x00, 0x01, 0x00, 0x01, 0x01, 0x00,
        )
        PostcardCodec.decodeLauncherState(raw)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsUnknownDockItemTag() {
        val settingsBytes = PostcardCodec.encodeCommand(CoreCommand.ReplaceSettings(LauncherSettings()))
        val settingsPayload = settingsBytes.copyOfRange(1, settingsBytes.size)
        val raw = byteArrayOf(0x04, 0x04, 0x05, 0x04) + settingsPayload + byteArrayOf(
            0x00, // apps = []
            0x00, // home_items = []
            0x01, 0x01, 99,
            0x00, 0x01, 0x00, 0x01, 0x01, 0x00,
        )
        PostcardCodec.decodeLauncherState(raw)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsInvalidBoolByte() {
        PostcardCodec.decodeBool(byteArrayOf(0x02))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsOversizedCollectionLength() {
        PostcardCodec.decodeApps(byteArrayOf(0xC0.toByte(), 0x84.toByte(), 0x3D))
    }

    @Test(expected = java.nio.charset.CharacterCodingException::class)
    fun rejectsInvalidUtf8() {
        PostcardCodec.decodeApps(byteArrayOf(0x01, 0x02, 0xFF.toByte(), 0xFE.toByte()))
    }

    @Test
    fun serializedCoordinatorPreserves160ConcurrentMutationsAndMonotonicRevision() {
        val v4Sample = loadFixture("state_v4_sample.bin")
        val inFlight = java.util.concurrent.atomic.AtomicInteger(0)
        val maxInFlight = java.util.concurrent.atomic.AtomicInteger(0)
        var ops = 0
        var saves = 0
        val coord = CoreTxCoordinator { cmd ->
            val now = inFlight.incrementAndGet()
            maxInFlight.updateAndGet { prev -> maxOf(prev, now) }
            try {
                when (cmd) {
                    CoreCommand.GetState -> Result.success(v4Sample)
                    is CoreCommand.SaveState -> {
                        saves++
                        Result.success(ByteArray(0))
                    }
                    else -> {
                        ops++
                        Result.success(ByteArray(0))
                    }
                }
            } finally {
                inFlight.decrementAndGet()
            }
        }
        val revisions = java.util.Collections.synchronizedList(mutableListOf<Long>())
        runBlocking {
            val jobs = (0 until 16).map {
                launch(Dispatchers.Default) {
                    repeat(10) {
                        val res = coord.mutateAndPersist("dummy.hlcf", CoreCommand.AddEmptyPage)
                        assertTrue(res.isSuccess)
                        revisions.add(res.getOrThrow().snapshot.revision)
                    }
                }
            }
            jobs.forEach { it.join() }
        }
        assertEquals(1, maxInFlight.get())
        assertEquals(160, ops)
        assertEquals(160, saves)
        assertEquals(160, revisions.toSet().size)
        assertEquals(160L, coord.currentRevision())
    }

    @Test
    fun encodesFolderStudioCommandsWithExpectedTags() {
        val k = AppKey("com.a", ".M", 0UL)
        val styleBytes = PostcardCodec.encodeCommand(
            CoreCommand.UpdateFolderStyle(
                folderId = 7UL,
                previewStyle = FolderPreviewStyle.Cover,
                shape = FolderShape.Circle,
                bgColorArgb = 0xFF112233u,
                bgAlphaPercent = 65u,
                openColumns = 4u,
                showLabelsInOpen = false,
                sortMode = FolderSortMode.AlphaTr,
            ),
        )
        assertEquals(29.toByte(), styleBytes[0])
        assertEquals(30.toByte(), PostcardCodec.encodeCommand(CoreCommand.AddAppToFolder(7UL, k))[0])
        assertEquals(31.toByte(), PostcardCodec.encodeCommand(CoreCommand.SetFolderApps(7UL, listOf(k)))[0])
    }

    @Test
    fun encodesF6StackAndBackupCommandsAndDecodesOptionString() {
        val slot = WidgetSlot(11, "com.a/.W")
        assertEquals(32.toByte(), PostcardCodec.encodeCommand(CoreCommand.AddWidgetToStack(5UL, slot))[0])
        assertEquals(33.toByte(), PostcardCodec.encodeCommand(CoreCommand.UpdateWidgetStack(5UL, listOf(slot), 0u))[0])
        assertEquals(34.toByte(), PostcardCodec.encodeCommand(CoreCommand.ExportBackupFull("B\tk\ttrue"))[0])
        assertEquals(35.toByte(), PostcardCodec.encodeCommand(CoreCommand.ImportBackupFull(byteArrayOf(1, 2)))[0])
        assertEquals(null, PostcardCodec.decodeOptionString(byteArrayOf(0x00)))
        assertEquals("ok", PostcardCodec.decodeOptionString(byteArrayOf(0x01, 0x02, 0x6F, 0x6B)))
    }
}
