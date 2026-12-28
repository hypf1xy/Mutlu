package com.hafif.launcher.extended

import com.hafif.launcher.bridge.CoreCommand
import com.hafif.launcher.bridge.CoreSnapshot
import com.hafif.launcher.bridge.CoreTxCoordinator
import com.hafif.launcher.bridge.SearchResponse
import com.hafif.launcher.bridge.SettingsSearchResponse
import com.hafif.launcher.bridge.WorkspaceMode
import com.hafif.launcher.extended.core.MAX_HTTP_BODY_BYTES
import com.hafif.launcher.extended.core.MiniJson
import com.hafif.launcher.extended.core.TokenVault
import com.hafif.launcher.extended.core.optBoolean
import com.hafif.launcher.extended.core.optList
import com.hafif.launcher.extended.core.optObject
import com.hafif.launcher.extended.core.optString
import com.hafif.launcher.extended.mcp.McpHttpServer
import com.hafif.launcher.extended.mcp.McpToolDispatcher
import java.io.ByteArrayOutputStream
import java.net.Socket
import java.util.concurrent.atomic.AtomicInteger
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExtendedMcpServerTest {

    private var server: McpHttpServer? = null

    @After
    fun tearDown() {
        server?.stop()
        server = null
    }

    private fun writeVarint(out: ByteArrayOutputStream, value: ULong) {
        var v = value
        while (v >= 0x80UL) {
            out.write(((v and 0x7FUL) or 0x80UL).toInt())
            v = v shr 7
        }
        out.write(v.toInt())
    }

    private fun writeString(out: ByteArrayOutputStream, s: String) {
        val b = s.encodeToByteArray()
        writeVarint(out, b.size.toULong())
        out.write(b)
    }

    private fun encodeMinimalV4State(mode: WorkspaceMode = WorkspaceMode.Drawer): ByteArray {
        val out = ByteArrayOutputStream()
        writeVarint(out, 4UL) // schemaVersion
        out.write(4); out.write(5); out.write(4) // GridConfig(4, 5, 4)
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
        out.write(0) // layoutLocked
        writeVarint(out, 0UL) // defaultFolderPreview
        writeVarint(out, 0UL) // defaultFolderShape
        out.write(4) // defaultFolderColumns
        writeVarint(out, mode.ordinal.toULong()) // workspaceMode
        writeVarint(out, 0UL) // accentPalette
        writeVarint(out, 0UL) // themedIconColor
        out.write(0) // themedOverPack
        writeVarint(out, 0UL) // uiDensityScale
        writeVarint(out, 0UL) // dockStyle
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
        writeVarint(out, 0UL); writeVarint(out, 1UL); writeVarint(out, 2UL); writeVarint(out, 3UL)
        writeString(out, "") // appLocale
        out.write(0) // wallpaperDimPercent
        // apps (1)
        writeVarint(out, 1UL)
        writeString(out, "com.example.app")
        writeString(out, ".Main")
        writeVarint(out, 0UL)
        writeString(out, "Example")
        out.write(0) // customLabel = None
        out.write(0) // isArchived
        out.write(0) // isHidden
        writeVarint(out, 1UL) // lastUpdateTimeMs
        writeVarint(out, 0UL) // homeItems
        writeVarint(out, 0UL) // dockItems
        writeVarint(out, 0UL) // usage
        writeVarint(out, 1UL) // nextId
        writeVarint(out, 0UL) // defaultPage
        writeVarint(out, 1UL) // pageCount
        out.write(1) // dockRows
        writeVarint(out, 0UL) // swipeUpActions
        return out.toByteArray()
    }

    private fun rawPost(
        port: Int,
        body: String,
        host: String = "127.0.0.1:$port",
        origin: String? = null,
        token: String? = null,
        method: String = "POST",
        path: String = "/mcp",
        overrideContentLength: Int? = null,
    ): Pair<Int, String> {
        val bytes = body.toByteArray(Charsets.UTF_8)
        Socket("127.0.0.1", port).use { sock ->
            sock.soTimeout = 5000
            val req = buildString {
                append("$method $path HTTP/1.1\r\n")
                append("Host: $host\r\n")
                if (origin != null) append("Origin: $origin\r\n")
                if (token != null) append("Authorization: Bearer $token\r\n")
                append("Content-Type: application/json\r\n")
                append("Content-Length: ${overrideContentLength ?: bytes.size}\r\n")
                append("Connection: close\r\n\r\n")
            }
            val out = sock.getOutputStream()
            out.write(req.toByteArray(Charsets.US_ASCII))
            if (overrideContentLength == null || overrideContentLength == bytes.size) {
                out.write(bytes)
            }
            out.flush()
            val raw = sock.getInputStream().use { inp ->
                val buf = ByteArrayOutputStream()
                val tmp = ByteArray(4096)
                while (true) {
                    val r = inp.read(tmp)
                    if (r <= 0) break
                    buf.write(tmp, 0, r)
                }
                buf.toString(Charsets.UTF_8.name())
            }
            val statusLine = raw.substringBefore("\r\n")
            val code = statusLine.split(' ').getOrNull(1)?.toIntOrNull() ?: 0
            val respBody = raw.substringAfter("\r\n\r\n", "")
            return code to respBody
        }
    }

    @Test(expected = IllegalArgumentException::class)
    fun refusesNonLoopbackBindHost() {
        val coord = CoreTxCoordinator { Result.success(ByteArray(0)) }
        val disp = McpToolDispatcher(coord, "/tmp/unused", {})
        McpHttpServer(disp, { true }, bindHost = "0.0.0.0", requestedPort = 47821).start()
    }

    @Test(expected = IllegalArgumentException::class)
    fun refusesInvalidPort() {
        val coord = CoreTxCoordinator { Result.success(ByteArray(0)) }
        val disp = McpToolDispatcher(coord, "/tmp/unused", {})
        McpHttpServer(disp, { true }, bindHost = "127.0.0.1", requestedPort = 80).start()
    }

    @Test
    fun endToEndAuthHostOriginSizeAndCoreTxCoordinatorRoundTrip() {
        var mode = WorkspaceMode.Drawer
        var saveCount = 0
        val snapshotNotified = AtomicInteger(0)

        val coord = CoreTxCoordinator { cmd ->
            when (cmd) {
                CoreCommand.GetState -> Result.success(encodeMinimalV4State(mode))
                is CoreCommand.SetWorkspaceMode -> {
                    mode = cmd.mode
                    Result.success(ByteArray(0))
                }
                is CoreCommand.SaveState -> {
                    saveCount++
                    Result.success(ByteArray(0))
                }
                else -> Result.failure(IllegalArgumentException("Unexpected command: $cmd"))
            }
        }

        val store = InMemoryKeyValueStore()
        val vault = TokenVault(store, FakeTokenCipher)
        val initialToken = vault.getOrCreateToken()
        val disp = McpToolDispatcher(
            coordinator = coord,
            stateFilePath = "/tmp/fake_state.hlcf",
            onExternalSnapshot = { _: CoreSnapshot -> snapshotNotified.incrementAndGet() },
            searchAppsFn = { _, _, _ -> Result.success(SearchResponse(emptyList(), null)) },
            searchSettingsFn = { _, _ -> Result.success(SettingsSearchResponse(emptyList(), emptyList())) },
        )

        val srv = McpHttpServer(
            dispatcher = disp,
            verifyToken = vault::verifyBearerToken,
            bindHost = "127.0.0.1",
            requestedPort = 0,
            allowEphemeralPortForTests = true,
        )
        server = srv
        val port = srv.start()
        assertTrue(port > 0)

        // 401 missing/bad token
        assertEquals(401, rawPost(port, """{"jsonrpc":"2.0","id":1,"method":"ping"}""").first)
        assertEquals(401, rawPost(port, """{"jsonrpc":"2.0","id":1,"method":"ping"}""", token = "bad").first)

        // 403 DNS rebinding Host / Origin / OPTIONS
        assertEquals(403, rawPost(port, "{}", host = "evil.example:$port", token = initialToken).first)
        assertEquals(403, rawPost(port, "{}", origin = "https://evil.example", token = initialToken).first)
        assertEquals(403, rawPost(port, "", method = "OPTIONS", token = initialToken).first)

        // 413 oversized payload
        assertEquals(
            413,
            rawPost(port, "{}", token = initialToken, overrideContentLength = MAX_HTTP_BODY_BYTES + 1).first,
        )

        // initialize -> notifications/initialized -> tools/list
        val (initCode, initBody) = rawPost(
            port,
            """{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2025-03-26"}}""",
            token = initialToken,
        )
        assertEquals(200, initCode)
        val initResult = MiniJson.parseObject(initBody).optObject("result")!!
        assertEquals("2025-03-26", initResult.optString("protocolVersion"))

        val (notifCode, _) = rawPost(
            port,
            """{"jsonrpc":"2.0","method":"notifications/initialized"}""",
            token = initialToken,
        )
        assertEquals(202, notifCode)

        val (listCode, listBody) = rawPost(
            port,
            """{"jsonrpc":"2.0","id":2,"method":"tools/list"}""",
            token = initialToken,
        )
        assertEquals(200, listCode)
        val tools = MiniJson.parseObject(listBody).optObject("result")!!.optList("tools")!!
        assertEquals(18, tools.size)
        val toolNames = tools.map {
            @Suppress("UNCHECKED_CAST")
            (it as Map<String, Any?>).optString("name")
        }.toSet()
        assertFalse("load_state" in toolNames)
        assertFalse("import_backup" in toolNames)
        assertFalse("export_backup_full" in toolNames)

        // tools/call write via CoreTxCoordinator
        val (callCode, callBody) = rawPost(
            port,
            """{"jsonrpc":"2.0","id":3,"method":"tools/call","params":{"name":"launcher_set_workspace_mode","arguments":{"mode":"HomeOnly"}}}""",
            token = initialToken,
        )
        assertEquals(200, callCode)
        val callResult = MiniJson.parseObject(callBody).optObject("result")!!
        assertEquals(false, callResult.optBoolean("isError"))
        assertEquals(WorkspaceMode.HomeOnly, mode)
        assertEquals(1, saveCount)
        assertEquals(1, snapshotNotified.get())

        // Reject unexposed command
        val (badCallCode, badCallBody) = rawPost(
            port,
            """{"jsonrpc":"2.0","id":4,"method":"tools/call","params":{"name":"load_state","arguments":{"path":"/etc/passwd"}}}""",
            token = initialToken,
        )
        assertEquals(200, badCallCode)
        assertEquals(true, MiniJson.parseObject(badCallBody).optObject("result")!!.optBoolean("isError"))

        // Token rotation invalidates old token immediately
        val newToken = vault.rotateToken()
        assertEquals(401, rawPost(port, """{"jsonrpc":"2.0","id":5,"method":"ping"}""", token = initialToken).first)
        assertEquals(200, rawPost(port, """{"jsonrpc":"2.0","id":6,"method":"ping"}""", token = newToken).first)
    }
}
