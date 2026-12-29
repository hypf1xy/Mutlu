package com.hafif.launcher.extended.overlay

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.hafif.launcher.extended.core.AndroidKeystoreTokenCipher
import com.hafif.launcher.extended.core.ExtendedPreferences
import com.hafif.launcher.extended.core.SharedPrefsKeyValueStore
import com.hafif.launcher.extended.core.TokenVault

class OverlayBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null || intent?.action != Intent.ACTION_BOOT_COMPLETED) return
        val appCtx = context.applicationContext
        val store = SharedPrefsKeyValueStore(appCtx)
        val prefs = ExtendedPreferences(store, TokenVault(store, AndroidKeystoreTokenCipher))
        val hasPermission = runCatching { Settings.canDrawOverlays(appCtx) }.getOrDefault(false)
        if (!OverlayPolicy.bootRestoreEligible(prefs.overlayToggles, prefs.overlayConsentGiven, hasPermission)) {
            return
        }
        val serviceIntent = Intent(appCtx, SystemOverlayService::class.java)
            .setAction(OverlayServicePolicy.ACTION_START)
        try {
            ContextCompat.startForegroundService(appCtx, serviceIntent)
        } catch (_: Exception) {
            // Foreground-service background start restrictions are best-effort on boot;
            // settings resume will re-sync and restore when allowed.
        }
    }
}
