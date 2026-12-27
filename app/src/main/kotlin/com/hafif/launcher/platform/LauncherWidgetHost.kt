package com.hafif.launcher.platform

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Build
import android.os.Process
import android.util.SizeF
import kotlin.math.ceil

data class WidgetProviderOption(
    val info: AppWidgetProviderInfo,
    val appLabel: String,
    val widgetLabel: String,
    val spanX: Int,
    val spanY: Int,
)

class LauncherWidgetHost(private val context: Context) {
    private val hostId = 0x48414649 // "HAFI"
    val appWidgetHost: AppWidgetHost = AppWidgetHost(context.applicationContext, hostId)
    val appWidgetManager: AppWidgetManager = AppWidgetManager.getInstance(context.applicationContext)

    fun startListening() {
        try {
            appWidgetHost.startListening()
        } catch (_: Throwable) {
            // Sistem servisi geçici olarak meşgulse çökme.
        }
    }

    fun stopListening() {
        try {
            appWidgetHost.stopListening()
        } catch (_: Throwable) {
            // Güvenli kapanış.
        }
    }

    fun allocateWidgetId(): Int = appWidgetHost.allocateAppWidgetId()

    fun deleteWidgetId(widgetId: Int) {
        try {
            appWidgetHost.deleteAppWidgetId(widgetId)
        } catch (_: Throwable) {
            // Geçersiz veya zaten silinmiş ID.
        }
    }

    fun tryBindWidget(widgetId: Int, provider: ComponentName): Boolean = try {
        appWidgetManager.bindAppWidgetIdIfAllowed(widgetId, provider)
    } catch (_: SecurityException) {
        false
    }

    fun createBindIntent(widgetId: Int, provider: ComponentName): Intent =
        Intent(AppWidgetManager.ACTION_APPWIDGET_BIND).apply {
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, provider)
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, Process.myUserHandle())
        }

    fun createConfigureIntent(widgetId: Int, info: AppWidgetProviderInfo): Intent? {
        val cfg = info.configure ?: return null
        return Intent(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE).apply {
            component = cfg
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
        }
    }

    fun getWidgetInfo(widgetId: Int): AppWidgetProviderInfo? = try {
        appWidgetManager.getAppWidgetInfo(widgetId)
    } catch (_: Throwable) {
        null
    }

    fun createHostView(
        hostContext: Context,
        widgetId: Int,
        spanX: Int,
        spanY: Int,
        cellWidthDp: Int,
        cellHeightDp: Int,
    ): AppWidgetHostView? {
        val info = getWidgetInfo(widgetId) ?: return null
        return try {
            appWidgetHost.createView(hostContext, widgetId, info).also { view ->
                view.setAppWidget(widgetId, info)
                updateSizeOptions(view, spanX, spanY, cellWidthDp, cellHeightDp)
            }
        } catch (_: Throwable) {
            null
        }
    }

    fun updateSizeOptions(
        view: AppWidgetHostView,
        spanX: Int,
        spanY: Int,
        cellWidthDp: Int,
        cellHeightDp: Int,
    ) {
        val widthDp = (spanX * cellWidthDp).coerceAtLeast(56)
        val heightDp = (spanY * cellHeightDp).coerceAtLeast(56)
        val opts = Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, widthDp)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, widthDp)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, heightDp)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, heightDp)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                putParcelableArrayList(
                    AppWidgetManager.OPTION_APPWIDGET_SIZES,
                    arrayListOf(SizeF(widthDp.toFloat(), heightDp.toFloat())),
                )
            }
        }
        try {
            view.updateAppWidgetOptions(opts)
        } catch (_: Throwable) {
            // Bazı eski widget'lar dinamik boyut güncellemesini yok sayar.
        }
    }

    fun listInstalledWidgets(gridCols: Int, gridRows: Int): List<WidgetProviderOption> {
        val pm = context.packageManager
        val providers = try {
            appWidgetManager.installedProviders
        } catch (_: Throwable) {
            emptyList()
        }
        return providers.mapNotNull { info ->
            val pkg = info.provider.packageName
            val appLabel = try {
                val ai = pm.getApplicationInfo(pkg, 0)
                pm.getApplicationLabel(ai).toString()
            } catch (_: Throwable) {
                pkg
            }
            val widgetLabel = try {
                info.loadLabel(pm).ifBlank { appLabel }
            } catch (_: Throwable) {
                appLabel
            }
            val spanX = ceil((info.minWidth + 30.0) / 70.0).toInt().coerceIn(1, gridCols.coerceAtLeast(1))
            val spanY = ceil((info.minHeight + 30.0) / 70.0).toInt().coerceIn(1, gridRows.coerceAtLeast(1))
            WidgetProviderOption(info, appLabel, widgetLabel, spanX, spanY)
        }.sortedWith(compareBy({ it.appLabel.lowercase() }, { it.widgetLabel.lowercase() }))
    }
}
