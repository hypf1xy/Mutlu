package com.hafif.launcher.platform

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class NotificationDotService : NotificationListenerService() {
    private val handler = Handler(Looper.getMainLooper())
    private val syncRunnable = Runnable { syncActiveNow() }

    override fun onListenerConnected() {
        super.onListenerConnected()
        scheduleSync()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        scheduleSync()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        scheduleSync()
    }

    private fun scheduleSync() {
        if (!countingEnabled) {
            if (_activePackageCounts.value.isNotEmpty()) {
                _activePackageCounts.value = emptyMap()
                _activePackages.value = emptySet()
            }
            return
        }
        handler.removeCallbacks(syncRunnable)
        handler.postDelayed(syncRunnable, 120L)
    }

    private fun syncActiveNow() {
        if (!countingEnabled) {
            if (_activePackageCounts.value.isNotEmpty()) {
                _activePackageCounts.value = emptyMap()
                _activePackages.value = emptySet()
            }
            return
        }
        val counts = try {
            val map = HashMap<String, Int>()
            activeNotifications?.forEach { sbn ->
                val flags = sbn.notification.flags
                if ((flags and Notification.FLAG_GROUP_SUMMARY) == 0 && !sbn.isOngoing) {
                    val pkg = sbn.packageName
                    // Yalnizca paket adi sayilir; bildirim basligi/icerigi ASLA okunmaz.
                    map[pkg] = (map[pkg] ?: 0) + 1
                }
            }
            map
        } catch (_: SecurityException) {
            emptyMap()
        } catch (_: RuntimeException) {
            emptyMap()
        }
        if (counts != _activePackageCounts.value) {
            _activePackageCounts.value = counts
            _activePackages.value = counts.keys
        }
    }

    override fun onListenerDisconnected() {
        handler.removeCallbacks(syncRunnable)
        _activePackageCounts.value = emptyMap()
        _activePackages.value = emptySet()
        super.onListenerDisconnected()
    }

    override fun onDestroy() {
        handler.removeCallbacks(syncRunnable)
        super.onDestroy()
    }

    companion object {
        @Volatile
        private var countingEnabled: Boolean = true

        private val _activePackageCounts = MutableStateFlow<Map<String, Int>>(emptyMap())
        val activePackageCounts: StateFlow<Map<String, Int>> = _activePackageCounts.asStateFlow()

        private val _activePackages = MutableStateFlow<Set<String>>(emptySet())
        val activePackages: StateFlow<Set<String>> = _activePackages.asStateFlow()

        fun setCountingEnabled(enabled: Boolean) {
            countingEnabled = enabled
            if (!enabled) {
                _activePackageCounts.value = emptyMap()
                _activePackages.value = emptySet()
            }
        }

        internal fun diffNotificationCounts(
            previous: Map<String, Int>,
            next: Map<String, Int>,
        ): Boolean = previous != next

        fun isPermissionGranted(context: Context): Boolean {
            val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners")
                ?: return false
            val target = ComponentName(context, NotificationDotService::class.java).flattenToString()
            return flat.split(0x3A.toChar()).any { it.equals(target, ignoreCase = true) }
        }
    }
}
