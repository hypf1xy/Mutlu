package com.hafif.launcher.extended.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.res.Configuration
import android.os.Build
import android.os.IBinder
import android.util.DisplayMetrics
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.NotificationCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hafif.launcher.MainActivity
import com.hafif.launcher.R
import com.hafif.launcher.bridge.AppKey
import com.hafif.launcher.bridge.ThemeMode
import com.hafif.launcher.extended.core.AndroidKeystoreTokenCipher
import com.hafif.launcher.extended.core.ExtendedPreferences
import com.hafif.launcher.extended.core.SharedPrefsKeyValueStore
import com.hafif.launcher.extended.core.TokenVault
import com.hafif.launcher.extended.media.ExtendedMediaController
import com.hafif.launcher.platform.LauncherAction
import com.hafif.launcher.platform.LauncherActionDispatcher
import com.hafif.launcher.platform.LauncherAppsManager
import com.hafif.launcher.platform.NotificationDotService
import com.hafif.launcher.platform.TorchController
import com.hafif.launcher.ui.theme.LauncherTheme
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal object OverlayRuntimeState {
    @Volatile
    var isRunning: Boolean = false
        private set

    @Volatile
    var activeSurfaces: Set<OverlaySurface> = emptySet()
        private set

    fun updateRunning(running: Boolean) {
        isRunning = running
    }

    fun updateActive(surfaces: Set<OverlaySurface>) {
        activeSurfaces = surfaces
    }

    fun resetForTest() {
        isRunning = false
        activeSurfaces = emptySet()
    }
}

class SystemOverlayService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var prefs: ExtendedPreferences? = null
    private var host: OverlayWindowHost? = null
    private var torchController: TorchController? = null
    private var mediaController: ExtendedMediaController? = null
    private var appsManager: LauncherAppsManager? = null
    private val appTargets = MutableStateFlow<List<OverlayAppTarget>>(emptyList())
    private val assistiveExpanded = MutableStateFlow(false)
    private var startedForeground = false
    private var stopping = false
    private var assistiveX = 0
    private var assistiveY = 0
    private var bubbleX = 0
    private var bubbleY = 0
    private var bubblePlaced = false
    private var lastListenerGranted = false
    private var prefsListener: SharedPreferences.OnSharedPreferenceChangeListener? = null
    private var prefsChangeJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        stopping = false
        OverlayRuntimeState.updateRunning(true)
        val appCtx = applicationContext
        val store = SharedPrefsKeyValueStore(appCtx)
        val preferences = ExtendedPreferences(store, TokenVault(store, AndroidKeystoreTokenCipher))
        prefs = preferences
        host = OverlayWindowHost(appCtx)
        appsManager = LauncherAppsManager(appCtx).also { mgr ->
            mgr.registerPackageCallback {
                serviceScope.launch {
                    refreshAppTargets()
                    syncBubble()
                }
            }
        }
        torchController = TorchController(appCtx).also { it.start() }
        mediaController = ExtendedMediaController(appCtx, preferences)
        lastListenerGranted = runCatching { NotificationDotService.isPermissionGranted(appCtx) }.getOrDefault(false)
        ensureChannel()
        registerPrefsListener()
        serviceScope.launch {
            NotificationDotService.activePackageCounts.collect {
                syncBubble()
            }
        }
        serviceScope.launch {
            while (isActive) {
                delay(1_000L)
                if (stopping) break
                val h = host ?: continue
                if (OverlayRuntimeState.activeSurfaces.isNotEmpty() && !h.hasPermission()) {
                    shutdownService(clearToggles = false)
                    break
                }
                val granted = runCatching { NotificationDotService.isPermissionGranted(appCtx) }.getOrDefault(false)
                if (granted != lastListenerGranted) {
                    lastListenerGranted = granted
                    mediaController?.onResume()
                    syncBubble()
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (OverlayServicePolicy.parseCommand(intent?.action)) {
            OverlayServiceCommand.Stop -> {
                shutdownService(clearToggles = true)
                return START_NOT_STICKY
            }
            OverlayServiceCommand.Start -> {
                stopping = false
                handleStartOrRefresh()
                return START_NOT_STICKY
            }
        }
    }

    private fun handleStartOrRefresh() {
        if (stopping) return
        val p = prefs ?: return
        val h = host ?: return
        val hasPermission = h.hasPermission()
        val active = OverlayPolicy.activeSurfaces(p.overlayToggles, p.overlayConsentGiven, hasPermission)
        if (!ensureForeground(active)) {
            shutdownService(clearToggles = false)
            return
        }
        if (!OverlayServicePolicy.shouldRun(active, hasPermission)) {
            shutdownService(clearToggles = false)
            return
        }
        OverlayRuntimeState.updateActive(active)
        updateOverlayCounting(active)
        mediaController?.onResume()
        if (appTargets.value.isEmpty()) {
            serviceScope.launch {
                refreshAppTargets()
                syncBubble()
            }
        }
        syncWindows(active)
        if (!h.hasPermission()) {
            shutdownService(clearToggles = false)
        }
    }

    private fun syncWindows(active: Set<OverlaySurface>, forcePositions: Boolean = false) {
        val h = host ?: return
        if (OverlaySurface.DynamicIsland !in active) {
            h.remove(KEY_ISLAND)
        }
        if (OverlaySurface.AssistiveTouch !in active) {
            assistiveExpanded.value = false
            h.remove(KEY_ASSISTIVE_BUTTON)
            h.remove(KEY_ASSISTIVE_PANEL)
        }
        if (OverlaySurface.NotificationBubble !in active) {
            h.remove(KEY_BUBBLE)
            bubblePlaced = false
        }
        if (OverlaySurface.DynamicIsland in active) {
            attachIsland(h)
        }
        if (OverlaySurface.AssistiveTouch in active) {
            attachAssistive(h, forcePositions)
        }
        if (OverlaySurface.NotificationBubble in active) {
            syncBubble(forcePosition = forcePositions)
        }
    }

    private fun updateOverlayCounting(active: Set<OverlaySurface>) {
        NotificationDotService.setOverlayCountingEnabled(
            OverlaySurface.DynamicIsland in active || OverlaySurface.NotificationBubble in active,
        )
    }

    private fun attachIsland(h: OverlayWindowHost) {
        val torch = torchController ?: return
        val media = mediaController ?: return
        h.addOrUpdate(
            KEY_ISLAND,
            OverlayWindowSpecs.island(topMarginPx = dpToPx(10f)),
        ) {
            OverlayTheme {
                SystemDynamicIslandOverlay(
                    torchController = torch,
                    mediaController = media,
                    onOpenControlPanel = { dispatchLauncherAction(LauncherAction.ControlPanel) },
                    onOpenSearch = { dispatchLauncherAction(LauncherAction.Search) },
                    onToggleTorch = {
                        if (torchController?.toggle() != true) showTorchUnavailable()
                    },
                )
            }
        }
    }

    private fun attachAssistive(h: OverlayWindowHost, forcePosition: Boolean) {
        val p = prefs ?: return
        val buttonPx = dpToPx(44f)
        val marginPx = dpToPx(8f)
        if (!h.isAttached(KEY_ASSISTIVE_BUTTON) || forcePosition) {
            val (sw, sh) = screenSize()
            val saved = p.overlayAssistivePosition()
            assistiveX = OverlayGeometry.xForEdge(saved.edge, sw, buttonPx, marginPx)
            assistiveY = OverlayGeometry.yForPercent(saved.yFractionPercent, sh, buttonPx, marginPx)
        }
        val added = h.addOrUpdate(
            KEY_ASSISTIVE_BUTTON,
            OverlayWindowSpecs.draggable(assistiveX, assistiveY),
        ) {
            OverlayTheme {
                val expanded by assistiveExpanded.collectAsStateWithLifecycle()
                SystemAssistiveTouchButton(
                    expanded = expanded,
                    onExpandedChange = { next ->
                        assistiveExpanded.value = next
                        syncAssistivePanel()
                    },
                    onDragDelta = { dx, dy -> dragAssistiveBy(dx, dy) },
                    onDragEnd = { finishAssistiveDrag() },
                )
            }
        }
        if (!added) {
            h.remove(KEY_ASSISTIVE_BUTTON)
            h.remove(KEY_ASSISTIVE_PANEL)
            return
        }
        if (assistiveExpanded.value) {
            syncAssistivePanel()
        } else {
            h.remove(KEY_ASSISTIVE_PANEL)
        }
    }

    private fun dragAssistiveBy(dx: Float, dy: Float) {
        val h = host ?: return
        val (sw, sh) = screenSize()
        val buttonPx = dpToPx(44f)
        assistiveX = OverlayGeometry.clampWindowX(assistiveX + dx.roundToInt(), sw, buttonPx)
        assistiveY = OverlayGeometry.clampWindowY(assistiveY + dy.roundToInt(), sh, buttonPx)
        h.updatePosition(KEY_ASSISTIVE_BUTTON, assistiveX, assistiveY)
        if (assistiveExpanded.value) {
            syncAssistivePanel()
        }
    }

    private fun finishAssistiveDrag() {
        val h = host ?: return
        val p = prefs ?: return
        val (sw, sh) = screenSize()
        val buttonPx = dpToPx(44f)
        val marginPx = dpToPx(8f)
        val centerX = assistiveX + buttonPx / 2f
        val centerY = assistiveY + buttonPx / 2f
        val snapped = OverlayGeometry.snapPosition(centerX, centerY, sw.toFloat(), sh.toFloat())
        p.setOverlayAssistivePosition(snapped)
        assistiveX = OverlayGeometry.xForEdge(snapped.edge, sw, buttonPx, marginPx)
        assistiveY = OverlayGeometry.yForPercent(snapped.yFractionPercent, sh, buttonPx, marginPx)
        h.updatePosition(KEY_ASSISTIVE_BUTTON, assistiveX, assistiveY)
        if (assistiveExpanded.value) {
            syncAssistivePanel()
        }
    }

    private fun syncAssistivePanel() {
        val h = host ?: return
        if (!assistiveExpanded.value || !h.isAttached(KEY_ASSISTIVE_BUTTON)) {
            h.remove(KEY_ASSISTIVE_PANEL)
            return
        }
        val p = prefs ?: return
        val (sw, sh) = screenSize()
        val buttonPx = dpToPx(44f)
        val panelWidth = dpToPx(230f)
        val panelHeight = dpToPx(152f)
        val (px, py) = OverlayGeometry.panelPosition(
            buttonX = assistiveX,
            buttonY = assistiveY,
            buttonSize = buttonPx,
            panelWidth = panelWidth,
            panelHeight = panelHeight,
            containerWidth = sw,
            containerHeight = sh,
            edge = p.overlayAssistivePosition().edge,
            gap = dpToPx(8f),
            margin = dpToPx(8f),
        )
        h.addOrUpdate(
            KEY_ASSISTIVE_PANEL,
            OverlayWindowSpecs.draggable(px, py),
        ) {
            OverlayTheme {
                SystemAssistiveTouchPanel(
                    onAction = { action -> handleAssistiveAction(action) },
                )
            }
        }
    }

    private fun handleAssistiveAction(action: SystemOverlayAction) {
        assistiveExpanded.value = false
        host?.remove(KEY_ASSISTIVE_PANEL)
        if (action == SystemOverlayAction.Torch) {
            if (torchController?.toggle() != true) showTorchUnavailable()
            return
        }
        val target = action.toLauncherAction() ?: return
        dispatchLauncherAction(target)
    }

    private fun dispatchLauncherAction(action: LauncherAction) {
        val intent = LauncherActionDispatcher.createIntent(this, action)
        runCatching { startActivity(intent) }
    }

    private fun showTorchUnavailable() {
        runCatching {
            Toast.makeText(this, R.string.torch_unavailable, Toast.LENGTH_SHORT).show()
        }
    }

    private suspend fun refreshAppTargets() {
        val mgr = appsManager ?: return
        val loaded = withContext(Dispatchers.IO) {
            runCatching {
                mgr.loadAllApps().map { entry ->
                    OverlayAppTarget(
                        packageName = entry.packageName,
                        activityName = entry.activityName,
                        label = entry.label,
                        userSerial = entry.userSerial,
                        isArchived = entry.isArchived,
                    )
                }
            }.getOrDefault(emptyList())
        }
        appTargets.value = loaded
    }

    private fun syncBubble(forcePosition: Boolean = false) {
        val p = prefs ?: return
        val h = host ?: return
        if (stopping) return
        if (OverlaySurface.NotificationBubble !in OverlayRuntimeState.activeSurfaces) {
            h.remove(KEY_BUBBLE)
            bubblePlaced = false
            return
        }
        val granted = runCatching { NotificationDotService.isPermissionGranted(this) }.getOrDefault(false)
        val counts = NotificationDotService.activePackageCounts.value
        val target = if (granted) NotificationBubblePolicy.summarize(counts, appTargets.value) else null
        if (target == null) {
            h.remove(KEY_BUBBLE)
            bubblePlaced = false
            return
        }
        val marginPx = dpToPx(8f)
        val wasAttached = h.isAttached(KEY_BUBBLE)
        if (!wasAttached) {
            bubblePlaced = false
        }
        if (!bubblePlaced || forcePosition) {
            val (sw, sh) = screenSize()
            val saved = p.overlayBubblePosition()
            val width = h.sizeOf(KEY_BUBBLE)?.first?.takeIf { it > 0 } ?: dpToPx(140f)
            val height = h.sizeOf(KEY_BUBBLE)?.second?.takeIf { it > 0 } ?: dpToPx(36f)
            bubbleX = OverlayGeometry.xForEdge(saved.edge, sw, width, marginPx)
            bubbleY = OverlayGeometry.yForPercent(saved.yFractionPercent, sh, height, marginPx)
            bubblePlaced = true
        }
        val appsFlow = appTargets
        val added = h.addOrUpdate(
            KEY_BUBBLE,
            OverlayWindowSpecs.draggable(bubbleX, bubbleY),
        ) {
            OverlayTheme {
                val context = LocalContext.current
                val countsState by NotificationDotService.activePackageCounts.collectAsStateWithLifecycle()
                val appsState by appsFlow.collectAsStateWithLifecycle()
                val liveGranted = NotificationDotService.isPermissionGranted(context)
                val liveTarget = if (liveGranted) {
                    NotificationBubblePolicy.summarize(countsState, appsState)
                } else {
                    null
                }
                if (liveTarget != null) {
                    SystemNotificationBubbleOverlay(
                        target = liveTarget,
                        onLaunch = { launchAppTarget(liveTarget) },
                        onDragDelta = { dx, dy -> dragBubbleBy(dx, dy) },
                        onDragEnd = { finishBubbleDrag() },
                    )
                }
            }
        }
        if (!added) {
            h.remove(KEY_BUBBLE)
            bubblePlaced = false
            return
        }
        if (!wasAttached) {
            h.afterFirstLayout(KEY_BUBBLE) { width, height ->
                if (stopping) return@afterFirstLayout
                val currentPrefs = prefs ?: return@afterFirstLayout
                val (sw, sh) = screenSize()
                val saved = currentPrefs.overlayBubblePosition()
                bubbleX = OverlayGeometry.xForEdge(saved.edge, sw, width, marginPx)
                bubbleY = OverlayGeometry.yForPercent(saved.yFractionPercent, sh, height, marginPx)
                h.updatePosition(KEY_BUBBLE, bubbleX, bubbleY)
            }
        }
    }

    private fun dragBubbleBy(dx: Float, dy: Float) {
        val h = host ?: return
        val (sw, sh) = screenSize()
        val width = h.sizeOf(KEY_BUBBLE)?.first?.takeIf { it > 0 } ?: dpToPx(140f)
        val height = h.sizeOf(KEY_BUBBLE)?.second?.takeIf { it > 0 } ?: dpToPx(36f)
        bubbleX = OverlayGeometry.clampWindowX(bubbleX + dx.roundToInt(), sw, width)
        bubbleY = OverlayGeometry.clampWindowY(bubbleY + dy.roundToInt(), sh, height)
        h.updatePosition(KEY_BUBBLE, bubbleX, bubbleY)
    }

    private fun finishBubbleDrag() {
        val h = host ?: return
        val p = prefs ?: return
        val (sw, sh) = screenSize()
        val marginPx = dpToPx(8f)
        val width = h.sizeOf(KEY_BUBBLE)?.first?.takeIf { it > 0 } ?: dpToPx(140f)
        val height = h.sizeOf(KEY_BUBBLE)?.second?.takeIf { it > 0 } ?: dpToPx(36f)
        val centerX = bubbleX + width / 2f
        val centerY = bubbleY + height / 2f
        val snapped = OverlayGeometry.snapPosition(centerX, centerY, sw.toFloat(), sh.toFloat())
        p.setOverlayBubblePosition(snapped)
        bubbleX = OverlayGeometry.xForEdge(snapped.edge, sw, width, marginPx)
        bubbleY = OverlayGeometry.yForPercent(snapped.yFractionPercent, sh, height, marginPx)
        h.updatePosition(KEY_BUBBLE, bubbleX, bubbleY)
    }

    private fun launchAppTarget(target: OverlayBubbleTarget) {
        val mgr = appsManager ?: return
        val key = AppKey(target.packageName, target.activityName, target.userSerial)
        val result = runCatching { mgr.launchApp(key, target.isArchived) }.getOrNull()
        if (result == null || result.isFailure) {
            serviceScope.launch {
                refreshAppTargets()
                syncBubble()
            }
        }
    }

    private fun registerPrefsListener() {
        val sharedPrefs = getSharedPreferences(SharedPrefsKeyValueStore.PREFS_NAME, Context.MODE_PRIVATE)
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key != null && key in WATCHED_PREFS && !stopping) {
                prefsChangeJob?.cancel()
                prefsChangeJob = serviceScope.launch {
                    delay(80L)
                    handlePreferenceChange()
                }
            }
        }
        sharedPrefs.registerOnSharedPreferenceChangeListener(listener)
        prefsListener = listener
    }

    private fun handlePreferenceChange() {
        if (stopping) return
        val p = prefs ?: return
        val h = host ?: return
        mediaController?.onResume()
        val hasPermission = h.hasPermission()
        val active = OverlayPolicy.activeSurfaces(p.overlayToggles, p.overlayConsentGiven, hasPermission)
        if (!OverlayServicePolicy.shouldRun(active, hasPermission)) {
            shutdownService(clearToggles = false)
            return
        }
        if (!ensureForeground(active)) {
            shutdownService(clearToggles = false)
            return
        }
        OverlayRuntimeState.updateActive(active)
        updateOverlayCounting(active)
        syncWindows(active)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (stopping) return
        val p = prefs ?: return
        val h = host ?: return
        val hasPermission = h.hasPermission()
        val active = OverlayPolicy.activeSurfaces(p.overlayToggles, p.overlayConsentGiven, hasPermission)
        if (!OverlayServicePolicy.shouldRun(active, hasPermission)) {
            shutdownService(clearToggles = false)
            return
        }
        OverlayRuntimeState.updateActive(active)
        updateOverlayCounting(active)
        syncWindows(active, forcePositions = true)
    }

    private fun ensureForeground(active: Set<OverlaySurface>): Boolean =
        try {
            // Re-posting through startForeground updates the persistent summary without
            // requiring POST_NOTIFICATIONS (not in the extended allowlist).
            startForeground(NOTIFICATION_ID, buildNotification(active))
            startedForeground = true
            true
        } catch (_: Exception) {
            false
        }

    private fun ensureChannel() {
        val mgr = getSystemService(NotificationManager::class.java) ?: return
        if (mgr.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.ext_overlay_notif_channel),
                NotificationManager.IMPORTANCE_LOW,
            )
            mgr.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(active: Set<OverlaySurface>): Notification {
        val summary = OverlayServicePolicy.notificationSummary(active, ::surfaceLabel)
        val body = if (summary.isBlank()) {
            getString(R.string.ext_overlay_notif_body_none)
        } else {
            getString(R.string.ext_overlay_notif_body, summary)
        }
        val stopIntent = Intent(this, SystemOverlayService::class.java)
            .setAction(OverlayServicePolicy.ACTION_STOP)
        val stopPending = PendingIntent.getService(
            this,
            201,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val openIntent = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val openPending = PendingIntent.getActivity(
            this,
            202,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_settings)
            .setContentTitle(getString(R.string.ext_overlay_notif_title))
            .setContentText(body)
            .setContentIntent(openPending)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .addAction(0, getString(R.string.ext_overlay_stop_action), stopPending)
            .build()
    }

    private fun surfaceLabel(surface: OverlaySurface): String = when (surface) {
        OverlaySurface.DynamicIsland -> getString(R.string.ext_overlay_surface_island)
        OverlaySurface.AssistiveTouch -> getString(R.string.ext_overlay_surface_assistive)
        OverlaySurface.NotificationBubble -> getString(R.string.ext_overlay_surface_bubble)
    }

    private fun shutdownService(clearToggles: Boolean) {
        if (stopping) return
        stopping = true
        prefsChangeJob?.cancel()
        if (clearToggles) {
            prefs?.overlayToggles = OverlayServicePolicy.stopResetsToggles()
        }
        host?.removeAll()
        OverlayRuntimeState.updateActive(emptySet())
        OverlayRuntimeState.updateRunning(false)
        NotificationDotService.setOverlayCountingEnabled(false)
        assistiveExpanded.value = false
        bubblePlaced = false
        if (startedForeground) {
            runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
            startedForeground = false
        }
        runCatching { stopSelf() }
    }

    override fun onDestroy() {
        stopping = true
        prefsChangeJob?.cancel()
        prefsListener?.let { listener ->
            runCatching {
                getSharedPreferences(SharedPrefsKeyValueStore.PREFS_NAME, Context.MODE_PRIVATE)
                    .unregisterOnSharedPreferenceChangeListener(listener)
            }
        }
        prefsListener = null
        appsManager?.unregisterPackageCallback()
        host?.removeAll()
        OverlayRuntimeState.updateActive(emptySet())
        OverlayRuntimeState.updateRunning(false)
        NotificationDotService.setOverlayCountingEnabled(false)
        assistiveExpanded.value = false
        bubblePlaced = false
        serviceScope.cancel()
        torchController?.stop()
        mediaController?.shutdown()
        if (startedForeground) {
            runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
            startedForeground = false
        }
        super.onDestroy()
    }

    private fun screenSize(): Pair<Int, Int> {
        val wm = getSystemService(WindowManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = wm?.currentWindowMetrics?.bounds
            if (bounds != null && bounds.width() > 0 && bounds.height() > 0) {
                return bounds.width() to bounds.height()
            }
        }
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        wm?.defaultDisplay?.getRealMetrics(metrics)
        if (metrics.widthPixels > 0 && metrics.heightPixels > 0) {
            return metrics.widthPixels to metrics.heightPixels
        }
        val fallback = resources.displayMetrics
        return fallback.widthPixels to fallback.heightPixels
    }

    private fun dpToPx(dp: Float): Int = (dp * resources.displayMetrics.density).roundToInt()

    companion object {
        private const val CHANNEL_ID = "mutlu_system_overlays"
        private const val NOTIFICATION_ID = 47900
        private const val KEY_ISLAND = "overlay_dynamic_island"
        private const val KEY_ASSISTIVE_BUTTON = "overlay_assistive_button"
        private const val KEY_ASSISTIVE_PANEL = "overlay_assistive_panel"
        private const val KEY_BUBBLE = "overlay_notification_bubble"
        private const val PREF_MEDIA_ENABLED = "media_player_enabled"
        private val WATCHED_PREFS = setOf(
            ExtendedPreferences.KEY_OVERLAY_CONSENT,
            ExtendedPreferences.KEY_OVERLAY_DYNAMIC_ISLAND,
            ExtendedPreferences.KEY_OVERLAY_ASSISTIVE_TOUCH,
            ExtendedPreferences.KEY_OVERLAY_NOTIFICATION_BUBBLE,
            PREF_MEDIA_ENABLED,
        )
    }
}

@Composable
private fun OverlayTheme(content: @Composable () -> Unit) {
    LauncherTheme(
        themeMode = ThemeMode.System,
        useDynamicColor = true,
        content = content,
    )
}
