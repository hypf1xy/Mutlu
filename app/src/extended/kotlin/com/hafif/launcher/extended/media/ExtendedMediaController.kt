package com.hafif.launcher.extended.media

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.hafif.launcher.extended.core.ExtendedPreferences
import com.hafif.launcher.platform.NotificationDotService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

internal data class MediaSessionDescriptor(
    val id: String,
    val packageName: String,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val positionMs: Long,
    val isPlaying: Boolean,
    val canSeek: Boolean,
    val artwork: Bitmap? = null,
)

internal data class MediaPlayerUiState(
    val enabled: Boolean = false,
    val hasNotificationPermission: Boolean = false,
    val active: MediaSessionDescriptor? = null,
    val sessionCount: Int = 0,
    val activeIndex: Int = 0,
)

internal object MediaSessionSelector {
    fun pickPreferredIndex(
        sessions: List<MediaSessionDescriptor>,
        preferredId: String?,
    ): Int {
        if (sessions.isEmpty()) return 0
        val playingIdx = sessions.indexOfFirst { it.isPlaying }
        if (playingIdx >= 0) return playingIdx
        if (preferredId != null) {
            val savedIdx = sessions.indexOfFirst { it.id == preferredId }
            if (savedIdx >= 0) return savedIdx
        }
        return 0
    }

    fun nextIndex(current: Int, size: Int): Int =
        if (size <= 1) 0 else (current + 1) % size

    fun downscaleDimensions(width: Int, height: Int, maxDim: Int = 256): Pair<Int, Int> {
        if (width <= 0 || height <= 0) return 0 to 0
        val longest = maxOf(width, height)
        if (longest <= maxDim) return width to height
        val scale = maxDim.toFloat() / longest.toFloat()
        return (width * scale).toInt().coerceAtLeast(1) to (height * scale).toInt().coerceAtLeast(1)
    }
}

internal class ExtendedMediaController(
    private val context: Context,
    private val prefs: ExtendedPreferences,
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val mediaSessionManager: MediaSessionManager? =
        context.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
    private val listenerComponent = ComponentName(context, NotificationDotService::class.java)

    private var activeControllers: List<MediaController> = emptyList()
    private var selectedController: MediaController? = null
    private var preferredSessionId: String? = null
    private var listenerRegistered = false

    private val _state = MutableStateFlow(
        MediaPlayerUiState(
            enabled = prefs.mediaPlayerEnabled,
            hasNotificationPermission = NotificationDotService.isPermissionGranted(context),
        ),
    )
    val state: StateFlow<MediaPlayerUiState> = _state.asStateFlow()

    private val sessionsChangedListener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
        updateControllers(controllers.orEmpty())
    }

    private val controllerCallback = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) {
            publishSnapshot()
        }

        override fun onMetadataChanged(metadata: MediaMetadata?) {
            publishSnapshot()
        }

        override fun onSessionDestroyed() {
            refreshSessions()
        }
    }

    fun setEnabled(enabled: Boolean) {
        prefs.mediaPlayerEnabled = enabled
        if (enabled) {
            refreshSessions()
        } else {
            clearAndUnregister()
            _state.value = MediaPlayerUiState(
                enabled = false,
                hasNotificationPermission = NotificationDotService.isPermissionGranted(context),
            )
        }
    }

    fun onResume() {
        if (prefs.mediaPlayerEnabled) {
            refreshSessions()
        } else {
            clearAndUnregister()
            _state.value = MediaPlayerUiState(
                enabled = false,
                hasNotificationPermission = NotificationDotService.isPermissionGranted(context),
            )
        }
    }

    fun refreshSessions() {
        if (!prefs.mediaPlayerEnabled) {
            clearAndUnregister()
            _state.value = MediaPlayerUiState(
                enabled = false,
                hasNotificationPermission = NotificationDotService.isPermissionGranted(context),
            )
            return
        }
        val granted = NotificationDotService.isPermissionGranted(context)
        if (!granted) {
            clearAndUnregister()
            _state.value = MediaPlayerUiState(
                enabled = true,
                hasNotificationPermission = false,
                active = null,
                sessionCount = 0,
                activeIndex = 0,
            )
            return
        }
        val mgr = mediaSessionManager ?: return
        try {
            if (!listenerRegistered) {
                mgr.addOnActiveSessionsChangedListener(sessionsChangedListener, listenerComponent, mainHandler)
                listenerRegistered = true
            }
            val list = mgr.getActiveSessions(listenerComponent)
            updateControllers(list)
        } catch (_: SecurityException) {
            clearAndUnregister()
            _state.value = MediaPlayerUiState(
                enabled = true,
                hasNotificationPermission = false,
            )
        }
    }

    private fun updateControllers(list: List<MediaController>) {
        selectedController?.unregisterCallback(controllerCallback)
        activeControllers = list
        if (list.isEmpty()) {
            selectedController = null
            publishSnapshot()
            return
        }
        val descriptors = list.map { toDescriptor(it, includeArtwork = false) }
        val idx = MediaSessionSelector.pickPreferredIndex(descriptors, preferredSessionId)
        val chosen = list[idx]
        selectedController = chosen
        preferredSessionId = chosen.packageName
        chosen.registerCallback(controllerCallback, mainHandler)
        publishSnapshot()
    }

    fun switchSession() {
        if (activeControllers.size <= 1) return
        val currentIdx = activeControllers.indexOf(selectedController).coerceAtLeast(0)
        val nextIdx = MediaSessionSelector.nextIndex(currentIdx, activeControllers.size)
        selectedController?.unregisterCallback(controllerCallback)
        val next = activeControllers[nextIdx]
        selectedController = next
        preferredSessionId = next.packageName
        next.registerCallback(controllerCallback, mainHandler)
        publishSnapshot()
    }

    fun togglePlayPause() {
        val ctrl = selectedController ?: return
        val state = ctrl.playbackState?.state
        if (state == PlaybackState.STATE_PLAYING) {
            ctrl.transportControls.pause()
        } else {
            ctrl.transportControls.play()
        }
    }

    fun skipNext() {
        selectedController?.transportControls?.skipToNext()
    }

    fun skipPrevious() {
        selectedController?.transportControls?.skipToPrevious()
    }

    fun seekTo(positionMs: Long) {
        val ctrl = selectedController ?: return
        ctrl.transportControls.seekTo(positionMs.coerceAtLeast(0L))
    }

    private fun publishSnapshot() {
        val granted = NotificationDotService.isPermissionGranted(context)
        if (!prefs.mediaPlayerEnabled || !granted) {
            clearAndUnregister()
            _state.value = MediaPlayerUiState(enabled = prefs.mediaPlayerEnabled, hasNotificationPermission = granted)
            return
        }
        val chosen = selectedController
        val activeIdx = if (chosen != null) activeControllers.indexOf(chosen).coerceAtLeast(0) else 0
        val desc = chosen?.let { toDescriptor(it, includeArtwork = true) }
        _state.value = MediaPlayerUiState(
            enabled = true,
            hasNotificationPermission = true,
            active = desc,
            sessionCount = activeControllers.size,
            activeIndex = activeIdx,
        )
    }

    private fun toDescriptor(ctrl: MediaController, includeArtwork: Boolean): MediaSessionDescriptor {
        val meta = ctrl.metadata
        val pb = ctrl.playbackState
        val title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
            ?: ctrl.packageName
        val artist = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: ""
        val duration = meta?.getLong(MediaMetadata.METADATA_KEY_DURATION)?.coerceAtLeast(0L) ?: 0L
        val rawPos = pb?.position?.coerceAtLeast(0L) ?: 0L
        val isPlaying = pb?.state == PlaybackState.STATE_PLAYING
        val pos = if (isPlaying && pb != null && pb.lastPositionUpdateTime > 0L) {
            val delta = ((SystemClock.elapsedRealtime() - pb.lastPositionUpdateTime) * pb.playbackSpeed).toLong()
            (rawPos + delta).let { if (duration > 0L) it.coerceIn(0L, duration) else it.coerceAtLeast(0L) }
        } else {
            if (duration > 0L) rawPos.coerceIn(0L, duration) else rawPos
        }
        val canSeek = pb != null && (pb.actions and PlaybackState.ACTION_SEEK_TO) != 0L && duration > 0L
        val art = if (includeArtwork) {
            val raw = meta?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_ART)
            raw?.let { downscaleArt(it) }
        } else {
            null
        }
        return MediaSessionDescriptor(
            id = ctrl.packageName,
            packageName = ctrl.packageName,
            title = title,
            artist = artist,
            durationMs = duration,
            positionMs = pos,
            isPlaying = isPlaying,
            canSeek = canSeek,
            artwork = art,
        )
    }

    private fun downscaleArt(src: Bitmap): Bitmap {
        val (tw, th) = MediaSessionSelector.downscaleDimensions(src.width, src.height, 256)
        if (tw <= 0 || th <= 0 || (tw == src.width && th == src.height)) return src
        return Bitmap.createScaledBitmap(src, tw, th, true)
    }

    private fun clearAndUnregister() {
        selectedController?.unregisterCallback(controllerCallback)
        selectedController = null
        activeControllers = emptyList()
        if (listenerRegistered) {
            runCatching { mediaSessionManager?.removeOnActiveSessionsChangedListener(sessionsChangedListener) }
            listenerRegistered = false
        }
    }

    fun shutdown() {
        clearAndUnregister()
    }
}
