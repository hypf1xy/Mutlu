package com.hafif.launcher.platform

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Resources
import android.os.Build
import android.os.Bundle
import android.os.DeadObjectException
import android.os.Process
import android.util.Log
import android.util.SizeF
import kotlin.math.ceil

data class WidgetProviderOption(
    val info: AppWidgetProviderInfo,
    val appLabel: String,
    val widgetLabel: String,
    val spanX: Int,
    val spanY: Int,
)

/**
 * Widget [minWidthPx]/[minHeightPx] (px) ve varsa Android 12+ [targetCellWidth]/[targetCellHeight]
 * degerlerinden guvenli hucre span'i hesaplar.
 */
internal fun computeWidgetSpan(
    minWidthPx: Int,
    minHeightPx: Int,
    targetCellWidth: Int,
    targetCellHeight: Int,
    density: Float,
    gridCols: Int,
    gridRows: Int,
    cellWidthDp: Float? = null,
    cellHeightDp: Float? = null,
): Pair<Int, Int> {
    val safeCols = gridCols.coerceAtLeast(1)
    val safeRows = gridRows.coerceAtLeast(1)
    val safeDensity = if (density > 0f && density.isFinite()) density else 1f

    val spanX = if (targetCellWidth > 0) {
        targetCellWidth
    } else {
        val widthDp = minWidthPx.coerceAtLeast(0) / safeDensity
        if (cellWidthDp != null && cellWidthDp > 0f && cellWidthDp.isFinite()) {
            ceil((widthDp / cellWidthDp).toDouble()).toInt()
        } else {
            ceil((widthDp + 30.0) / 70.0).toInt()
        }
    }

    val spanY = if (targetCellHeight > 0) {
        targetCellHeight
    } else {
        val heightDp = minHeightPx.coerceAtLeast(0) / safeDensity
        if (cellHeightDp != null && cellHeightDp > 0f && cellHeightDp.isFinite()) {
            ceil((heightDp / cellHeightDp).toDouble()).toInt()
        } else {
            ceil((heightDp + 30.0) / 70.0).toInt()
        }
    }

    return spanX.coerceIn(1, safeCols) to spanY.coerceIn(1, safeRows)
}

class LauncherWidgetHost(private val context: Context) {
    private val tag = "LauncherWidgetHost"
    private val hostId = 0x48414649 // "HAFI" - mevcut widget ID'lerini korumak icin sabit
    val appWidgetHost: AppWidgetHost = AppWidgetHost(context.applicationContext, hostId)
    val appWidgetManager: AppWidgetManager = AppWidgetManager.getInstance(context.applicationContext)

    fun startListening() {
        try {
            appWidgetHost.startListening()
        } catch (e: RuntimeException) {
            // Sistem servisi gecici olarak mesgulse veya DeadSystemException sarmalanmissa cokme.
            Log.w(tag, "startListening basarisiz", e)
        }
    }

    fun stopListening() {
        try {
            appWidgetHost.stopListening()
        } catch (e: RuntimeException) {
            Log.w(tag, "stopListening basarisiz", e)
        }
    }

    fun allocateWidgetId(): Int = appWidgetHost.allocateAppWidgetId()

    fun deleteWidgetId(widgetId: Int) {
        try {
            appWidgetHost.deleteAppWidgetId(widgetId)
        } catch (e: IllegalArgumentException) {
            Log.d(tag, "deleteWidgetId gecersiz id=$widgetId", e)
        } catch (e: RuntimeException) {
            Log.w(tag, "deleteWidgetId basarisiz id=$widgetId", e)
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
    } catch (e: SecurityException) {
        Log.w(tag, "getWidgetInfo SecurityException id=$widgetId", e)
        null
    } catch (e: RuntimeException) {
        if (e.cause is DeadObjectException) {
            Log.w(tag, "getWidgetInfo DeadObjectException id=$widgetId", e)
        } else {
            Log.w(tag, "getWidgetInfo hatasi id=$widgetId", e)
        }
        null
    }

    fun computeSpanForProvider(
        info: AppWidgetProviderInfo,
        gridCols: Int,
        gridRows: Int,
        cellWidthDp: Float? = null,
        cellHeightDp: Float? = null,
    ): Pair<Int, Int> {
        val targetW = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) info.targetCellWidth else 0
        val targetH = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) info.targetCellHeight else 0
        return computeWidgetSpan(
            minWidthPx = info.minWidth,
            minHeightPx = info.minHeight,
            targetCellWidth = targetW,
            targetCellHeight = targetH,
            density = context.resources.displayMetrics.density,
            gridCols = gridCols,
            gridRows = gridRows,
            cellWidthDp = cellWidthDp,
            cellHeightDp = cellHeightDp,
        )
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
        } catch (e: Resources.NotFoundException) {
            Log.w(tag, "createHostView kaynak bulunamadi id=$widgetId", e)
            null
        } catch (e: SecurityException) {
            Log.w(tag, "createHostView yetki hatasi id=$widgetId", e)
            null
        } catch (e: RuntimeException) {
            Log.w(tag, "createHostView hatasi id=$widgetId", e)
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
        } catch (e: RuntimeException) {
            Log.d(tag, "updateSizeOptions yoksayildi", e)
        }
    }

    fun listInstalledWidgets(
        gridCols: Int,
        gridRows: Int,
        cellWidthDp: Float? = null,
        cellHeightDp: Float? = null,
    ): List<WidgetProviderOption> {
        val pm = context.packageManager
        val providers = try {
            appWidgetManager.installedProviders
        } catch (e: SecurityException) {
            Log.w(tag, "installedProviders SecurityException", e)
            emptyList()
        } catch (e: RuntimeException) {
            Log.w(tag, "installedProviders RuntimeException", e)
            emptyList()
        }
        return providers.mapNotNull { info ->
            val pkg = info.provider.packageName
            val appLabel = try {
                val ai = pm.getApplicationInfo(pkg, 0)
                pm.getApplicationLabel(ai).toString()
            } catch (_: PackageManager.NameNotFoundException) {
                pkg
            }
            val widgetLabel = try {
                info.loadLabel(pm).ifBlank { appLabel }
            } catch (_: Resources.NotFoundException) {
                appLabel
            } catch (_: RuntimeException) {
                appLabel
            }
            val (spanX, spanY) = computeSpanForProvider(
                info = info,
                gridCols = gridCols,
                gridRows = gridRows,
                cellWidthDp = cellWidthDp,
                cellHeightDp = cellHeightDp,
            )
            WidgetProviderOption(info, appLabel, widgetLabel, spanX, spanY)
        }.sortedWith(compareBy({ it.appLabel.lowercase() }, { it.widgetLabel.lowercase() }))
    }
}
