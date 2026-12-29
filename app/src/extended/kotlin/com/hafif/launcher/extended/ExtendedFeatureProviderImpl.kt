package com.hafif.launcher.extended

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.hafif.launcher.bridge.CoreSnapshot
import com.hafif.launcher.bridge.CoreTxCoordinator
import com.hafif.launcher.extended.core.AndroidKeystoreTokenCipher
import com.hafif.launcher.extended.core.ExtendedPreferences
import com.hafif.launcher.extended.core.SharedPrefsKeyValueStore
import com.hafif.launcher.extended.core.TokenVault
import com.hafif.launcher.extended.mcp.McpServerController
import com.hafif.launcher.extended.mcp.McpToolDispatcher
import com.hafif.launcher.extended.media.ExtendedMediaController
import com.hafif.launcher.extended.overlay.AndroidOverlayPlatform
import com.hafif.launcher.extended.overlay.OverlayController
import com.hafif.launcher.extended.ui.AboutExtendedSection
import com.hafif.launcher.extended.ui.AtAGlanceWeatherPill
import com.hafif.launcher.extended.ui.ConnectedEntryCard
import com.hafif.launcher.extended.ui.ControlPanelMediaCard
import com.hafif.launcher.extended.ui.ControlPanelWeatherCard
import com.hafif.launcher.extended.ui.DynamicIslandMediaStrip
import com.hafif.launcher.extended.ui.SettingsConnectedScreen as ExtendedSettingsConnectedScreen
import com.hafif.launcher.extended.ui.SystemOverlaySettingsCard
import com.hafif.launcher.extended.update.UpdateCheckerController
import com.hafif.launcher.extended.weather.WeatherRepository
import java.io.File

internal class RealExtendedFeatureProvider : ExtendedFeatureProvider {
    override val isExtended: Boolean = true
    override val editionId: String = "extended"

    private var updateController: UpdateCheckerController? = null
    private var weatherRepo: WeatherRepository? = null
    private var mediaController: ExtendedMediaController? = null
    private var mcpController: McpServerController? = null
    private var overlayController: OverlayController? = null

    override fun initialize(
        context: Context,
        coordinator: CoreTxCoordinator,
        stateFile: File,
        onExternalSnapshot: (CoreSnapshot) -> Unit,
    ) {
        if (updateController != null) return
        val appCtx = context.applicationContext
        val store = SharedPrefsKeyValueStore(appCtx)
        val prefs = ExtendedPreferences(store, TokenVault(store, AndroidKeystoreTokenCipher))
        val versionName = runCatching {
            appCtx.packageManager.getPackageInfo(appCtx.packageName, 0).versionName ?: "0.0.0"
        }.getOrDefault("0.0.0")

        val upd = UpdateCheckerController(appCtx, prefs, versionName)
        upd.syncSchedule()
        val weather = WeatherRepository(prefs)
        val media = ExtendedMediaController(appCtx, prefs)
        val dispatcher = McpToolDispatcher(
            coordinator = coordinator,
            stateFilePath = stateFile.absolutePath,
            onExternalSnapshot = onExternalSnapshot,
        )
        val mcp = McpServerController(appCtx, prefs, dispatcher)
        val overlay = OverlayController(prefs, AndroidOverlayPlatform(appCtx))

        updateController = upd
        weatherRepo = weather
        mediaController = media
        mcpController = mcp
        overlayController = overlay
    }

    override fun onResume() {
        weatherRepo?.refreshIfStale()
        mediaController?.onResume()
        overlayController?.onResume()
    }

    override fun shutdown() {
        overlayController?.shutdown()
        mediaController?.shutdown()
        updateController?.shutdown()
        mcpController?.shutdown()
    }

    @Composable
    override fun AtAGlanceWeatherSlot(modifier: Modifier) {
        val repo = weatherRepo ?: return
        AtAGlanceWeatherPill(repo, modifier)
    }

    @Composable
    override fun ControlPanelExtendedSection(modifier: Modifier) {
        val repo = weatherRepo
        val media = mediaController
        if (repo == null && media == null) return
        Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (repo != null) ControlPanelWeatherCard(repo)
            if (media != null) ControlPanelMediaCard(media)
        }
    }

    @Composable
    override fun DynamicIslandMediaChip(modifier: Modifier) {
        val media = mediaController ?: return
        DynamicIslandMediaStrip(media, modifier)
    }

    @Composable
    override fun SettingsConnectedEntryCard(onOpenConnected: () -> Unit) {
        ConnectedEntryCard(onOpenConnected)
    }

    @Composable
    override fun SettingsConnectedScreen(onBack: () -> Unit) {
        val upd = updateController ?: return
        val weather = weatherRepo ?: return
        val media = mediaController ?: return
        val mcp = mcpController ?: return
        ExtendedSettingsConnectedScreen(upd, weather, media, mcp, onBack)
    }

    @Composable
    override fun SystemOverlaySettingsSection(modifier: Modifier) {
        val controller = overlayController ?: return
        SystemOverlaySettingsCard(controller, modifier)
    }

    @Composable
    override fun SettingsAboutExtendedSection() {
        val upd = updateController ?: return
        AboutExtendedSection(upd)
    }
}

internal fun createExtendedFeatureProvider(): ExtendedFeatureProvider = RealExtendedFeatureProvider()
