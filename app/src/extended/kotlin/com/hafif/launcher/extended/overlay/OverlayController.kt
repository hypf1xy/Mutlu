package com.hafif.launcher.extended.overlay

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.hafif.launcher.extended.core.ExtendedPreferences
import com.hafif.launcher.extended.core.SharedPrefsKeyValueStore
import com.hafif.launcher.platform.NotificationDotService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

internal interface OverlayPlatform {
    fun hasOverlayPermission(): Boolean
    fun hasNotificationListenerAccess(): Boolean
    fun isServiceRunning(): Boolean
    fun startService(): Boolean
    fun stopService()
    fun registerPreferenceListener(onChanged: () -> Unit): (() -> Unit)? = null
}

internal class AndroidOverlayPlatform(
    context: Context,
) : OverlayPlatform {
    private val appContext = context.applicationContext

    override fun hasOverlayPermission(): Boolean =
        runCatching { Settings.canDrawOverlays(appContext) }.getOrDefault(false)

    override fun hasNotificationListenerAccess(): Boolean =
        runCatching { NotificationDotService.isPermissionGranted(appContext) }.getOrDefault(false)

    override fun isServiceRunning(): Boolean = OverlayRuntimeState.isRunning

    override fun startService(): Boolean {
        val intent = Intent(appContext, SystemOverlayService::class.java)
            .setAction(OverlayServicePolicy.ACTION_START)
        return try {
            ContextCompat.startForegroundService(appContext, intent)
            true
        } catch (_: Exception) {
            // If the foreground service is already alive, a background-start restriction
            // should not make us report failure to the UI.
            OverlayRuntimeState.isRunning
        }
    }

    override fun stopService() {
        try {
            appContext.stopService(Intent(appContext, SystemOverlayService::class.java))
        } catch (_: Exception) {
            // Stopping an already-dead service is a no-op for the UI.
        }
    }

    override fun registerPreferenceListener(onChanged: () -> Unit): (() -> Unit)? {
        val sharedPrefs = appContext.getSharedPreferences(SharedPrefsKeyValueStore.PREFS_NAME, Context.MODE_PRIVATE)
        val mainHandler = Handler(Looper.getMainLooper())
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            // Defer until a multi-key toggle update (and notification Stop clearing all toggles)
            // finishes so the controller never reacts to a half-written preference state.
            if (key == null || key in WATCHED_PREFS) mainHandler.post(onChanged)
        }
        sharedPrefs.registerOnSharedPreferenceChangeListener(listener)
        return {
            sharedPrefs.unregisterOnSharedPreferenceChangeListener(listener)
            mainHandler.removeCallbacksAndMessages(null)
        }
    }

    companion object {
        private val WATCHED_PREFS = setOf(
            ExtendedPreferences.KEY_OVERLAY_CONSENT,
            ExtendedPreferences.KEY_OVERLAY_DYNAMIC_ISLAND,
            ExtendedPreferences.KEY_OVERLAY_ASSISTIVE_TOUCH,
            ExtendedPreferences.KEY_OVERLAY_NOTIFICATION_BUBBLE,
        )
    }
}

internal data class OverlayUiState(
    val consentGiven: Boolean = false,
    val toggles: OverlayToggles = OverlayToggles(),
    val hasOverlayPermission: Boolean = false,
    val listenerAccessGranted: Boolean = false,
    val permissionRequired: Boolean = false,
    val activeSurfaces: Set<OverlaySurface> = emptySet(),
    val serviceRunning: Boolean = false,
    val errorMessage: String? = null,
)

internal class OverlayController(
    private val prefs: ExtendedPreferences,
    private val platform: OverlayPlatform,
) {
    private val _state = MutableStateFlow(buildState())
    val state: StateFlow<OverlayUiState> = _state.asStateFlow()

    private val unregisterPrefsListener: (() -> Unit)? =
        platform.registerPreferenceListener { sync() }

    fun shutdown() {
        unregisterPrefsListener?.invoke()
    }

    private fun buildState(
        consent: Boolean = prefs.overlayConsentGiven,
        toggles: OverlayToggles = prefs.overlayToggles,
        hasPermission: Boolean = platform.hasOverlayPermission(),
        active: Set<OverlaySurface> = OverlayPolicy.activeSurfaces(toggles, consent, hasPermission),
        running: Boolean = platform.isServiceRunning(),
        error: String? = null,
    ): OverlayUiState = OverlayUiState(
        consentGiven = consent,
        toggles = toggles,
        hasOverlayPermission = hasPermission,
        listenerAccessGranted = platform.hasNotificationListenerAccess(),
        permissionRequired = OverlayPolicy.shouldShowPermissionRequired(toggles, consent, hasPermission),
        activeSurfaces = active,
        serviceRunning = running,
        errorMessage = error,
    )

    fun onResume(): OverlayUiState = sync()

    @Synchronized
    fun sync(): OverlayUiState {
        val previous = _state.value
        val consent = prefs.overlayConsentGiven
        val toggles = prefs.overlayToggles
        val hasPermission = platform.hasOverlayPermission()
        val active = OverlayPolicy.activeSurfaces(toggles, consent, hasPermission)
        var running = platform.isServiceRunning()
        var error: String? = null
        if (active.isNotEmpty()) {
            val needsStart = !running ||
                !previous.serviceRunning ||
                previous.activeSurfaces != active ||
                previous.errorMessage != null
            if (needsStart) {
                val requested = platform.startService()
                running = platform.isServiceRunning() || requested
            }
            if (!running) {
                error = ERROR_START_FAILED
            }
        } else if (running) {
            platform.stopService()
            running = false
        }
        val next = buildState(
            consent = consent,
            toggles = toggles,
            hasPermission = hasPermission,
            active = active,
            running = running,
            error = error,
        )
        _state.value = next
        return next
    }

    /**
     * Returns false when enabling requires explicit consent and [consentConfirmed] was not passed.
     * Toggles are never persisted in that case so the caller can show the consent dialog first.
     */
    @Synchronized
    fun setSurfaceEnabled(
        surface: OverlaySurface,
        enabled: Boolean,
        consentConfirmed: Boolean = false,
    ): Boolean {
        if (enabled && !prefs.overlayConsentGiven) {
            if (!consentConfirmed) {
                _state.value = buildState()
                return false
            }
            prefs.overlayConsentGiven = true
        }
        prefs.overlayToggles = prefs.overlayToggles.with(surface, enabled)
        sync()
        return true
    }

    @Synchronized
    fun stopAll() {
        prefs.overlayToggles = OverlayPolicy.stopResetsToggles()
        platform.stopService()
        _state.value = buildState(
            consent = prefs.overlayConsentGiven,
            toggles = prefs.overlayToggles,
            hasPermission = platform.hasOverlayPermission(),
            active = emptySet(),
            running = false,
        )
    }

    fun positionFor(surface: OverlaySurface): OverlayPosition = when (surface) {
        OverlaySurface.AssistiveTouch -> prefs.overlayAssistivePosition()
        OverlaySurface.NotificationBubble -> prefs.overlayBubblePosition()
        OverlaySurface.DynamicIsland -> OverlayPosition(OverlayEdge.Right, OverlayGeometry.DEFAULT_Y_PERCENT)
    }

    fun setPosition(surface: OverlaySurface, position: OverlayPosition) {
        when (surface) {
            OverlaySurface.AssistiveTouch -> prefs.setOverlayAssistivePosition(position)
            OverlaySurface.NotificationBubble -> prefs.setOverlayBubblePosition(position)
            OverlaySurface.DynamicIsland -> Unit
        }
    }

    companion object {
        internal const val ERROR_START_FAILED = "start_failed"
    }
}
