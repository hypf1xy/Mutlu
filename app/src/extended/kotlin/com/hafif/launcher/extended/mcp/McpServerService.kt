package com.hafif.launcher.extended.mcp

import android.app.ForegroundServiceStartNotAllowedException
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.hafif.launcher.R
import com.hafif.launcher.extended.core.ExtendedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

internal data class McpUiState(
    val enabled: Boolean = false,
    val running: Boolean = false,
    val consentGiven: Boolean = false,
    val port: Int = ExtendedPreferences.DEFAULT_MCP_PORT,
    val maskedToken: String = "",
    val hasToken: Boolean = false,
    val errorMessage: String? = null,
) {
    val endpointUrl: String get() = "http://127.0.0.1:$port/mcp"
}

internal object McpRuntimeBridge {
    @Volatile
    var serverFactory: ((Int) -> McpHttpServer)? = null

    @Volatile
    private var activeServer: McpHttpServer? = null

    @Volatile
    var onStateChanged: ((running: Boolean, port: Int, error: String?) -> Unit)? = null

    fun startServer(port: Int): Result<Int> {
        stopServer()
        val factory = serverFactory ?: return Result.failure(IllegalStateException("MCP not initialized"))
        return runCatching {
            val server = factory(port)
            val bound = server.start()
            activeServer = server
            onStateChanged?.invoke(true, bound, null)
            bound
        }.onFailure { err ->
            onStateChanged?.invoke(false, port, err.message ?: "Failed to start MCP server")
        }
    }

    fun stopServer() {
        val existing = activeServer
        activeServer = null
        existing?.stop()
        onStateChanged?.invoke(false, -1, null)
    }

    fun isRunning(): Boolean = activeServer?.isRunning() == true
}

internal class McpServerController(
    private val context: Context,
    private val prefs: ExtendedPreferences,
    private val dispatcher: McpToolDispatcher,
) {
    private val _state = MutableStateFlow(buildState(running = false, error = null))
    val state: StateFlow<McpUiState> = _state.asStateFlow()

    init {
        McpRuntimeBridge.serverFactory = { port ->
            McpHttpServer(
                dispatcher = dispatcher,
                verifyToken = prefs.tokenVault::verifyBearerToken,
                bindHost = McpHttpServer.LOOPBACK_HOST,
                requestedPort = port,
            )
        }
        McpRuntimeBridge.onStateChanged = { running, port, error ->
            if (!running && error != null) {
                prefs.mcpEnabled = false
            }
            _state.value = buildState(
                running = running,
                overridePort = if (port > 0) port else null,
                error = error,
            )
        }
    }

    private fun buildState(
        running: Boolean,
        overridePort: Int? = null,
        error: String? = null,
    ): McpUiState {
        val token = prefs.tokenVault.peekToken()
        return McpUiState(
            enabled = prefs.mcpEnabled,
            running = running,
            consentGiven = prefs.mcpConsentGiven,
            port = overridePort ?: prefs.mcpPort,
            maskedToken = maskToken(token),
            hasToken = !token.isNullOrBlank(),
            errorMessage = error,
        )
    }

    fun enableWithConsent(): Boolean {
        prefs.mcpConsentGiven = true
        prefs.tokenVault.getOrCreateToken()
        prefs.mcpEnabled = true
        return startService()
    }

    fun disable() {
        prefs.mcpEnabled = false
        McpRuntimeBridge.stopServer()
        val stopIntent = Intent(context, McpServerService::class.java).setAction(McpServerService.ACTION_STOP)
        runCatching { context.stopService(stopIntent) }
        _state.value = buildState(running = false, error = null)
    }

    fun setPort(raw: String): Boolean {
        val parsed = raw.trim().toIntOrNull() ?: return false
        if (parsed !in ExtendedPreferences.MIN_MCP_PORT..ExtendedPreferences.MAX_MCP_PORT) return false
        prefs.mcpPort = parsed
        val wasRunning = McpRuntimeBridge.isRunning()
        if (wasRunning) {
            McpRuntimeBridge.stopServer()
            startService()
        } else {
            _state.value = buildState(running = false, error = null)
        }
        return true
    }

    fun getPlainTokenForCopy(): String = prefs.tokenVault.getOrCreateToken().also {
        _state.value = buildState(running = McpRuntimeBridge.isRunning(), error = null)
    }

    fun rotateToken() {
        prefs.tokenVault.rotateToken()
        _state.value = buildState(running = McpRuntimeBridge.isRunning(), error = null)
    }

    fun revokeToken() {
        prefs.tokenVault.revokeToken()
        disable()
    }

    private fun startService(): Boolean {
        val intent = Intent(context, McpServerService::class.java)
            .setAction(McpServerService.ACTION_START)
            .putExtra(McpServerService.EXTRA_PORT, prefs.mcpPort)
        return try {
            context.startForegroundService(intent)
            _state.value = buildState(running = McpRuntimeBridge.isRunning(), error = null)
            true
        } catch (e: Exception) {
            val fgsDenied = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                e is ForegroundServiceStartNotAllowedException
            val msg = if (fgsDenied) {
                "Background start denied; open Mutlu Launcher to start MCP."
            } else {
                e.message ?: "Failed to start MCP service"
            }
            prefs.mcpEnabled = false
            _state.value = buildState(running = false, error = msg)
            false
        }
    }

    fun shutdown() {
        // Service manages its own lifecycle; stop only when user disables MCP.
    }

    private fun maskToken(token: String?): String {
        if (token.isNullOrBlank()) return ""
        if (token.length <= 8) return "••••••••"
        return "${token.take(4)}••••••••${token.takeLast(4)}"
    }
}

class McpServerService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                McpRuntimeBridge.stopServer()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_START -> {
                val port = intent.getIntExtra(EXTRA_PORT, ExtendedPreferences.DEFAULT_MCP_PORT)
                    .coerceIn(ExtendedPreferences.MIN_MCP_PORT, ExtendedPreferences.MAX_MCP_PORT)
                ensureChannel()
                startForeground(NOTIFICATION_ID, buildNotification(port))
                val started = McpRuntimeBridge.startServer(port)
                if (started.isFailure) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
                return START_NOT_STICKY
            }
            else -> {
                stopSelf()
                return START_NOT_STICKY
            }
        }
    }

    override fun onDestroy() {
        McpRuntimeBridge.stopServer()
        super.onDestroy()
    }

    private fun ensureChannel() {
        val mgr = getSystemService(NotificationManager::class.java) ?: return
        val existing = mgr.getNotificationChannel(CHANNEL_ID)
        if (existing == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.ext_mcp_notif_channel),
                NotificationManager.IMPORTANCE_LOW,
            )
            mgr.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(port: Int): Notification {
        val stopIntent = Intent(this, McpServerService::class.java).setAction(ACTION_STOP)
        val stopPending = PendingIntent.getService(
            this,
            101,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_settings)
            .setContentTitle(getString(R.string.ext_mcp_notif_title))
            .setContentText(getString(R.string.ext_mcp_notif_body, port))
            .setOngoing(true)
            .addAction(0, getString(R.string.ext_mcp_stop), stopPending)
            .build()
    }

    companion object {
        const val ACTION_START = "com.hafif.launcher.extended.mcp.START"
        const val ACTION_STOP = "com.hafif.launcher.extended.mcp.STOP"
        const val EXTRA_PORT = "extra_port"
        private const val CHANNEL_ID = "mutlu_mcp_server"
        private const val NOTIFICATION_ID = 47821
    }
}
