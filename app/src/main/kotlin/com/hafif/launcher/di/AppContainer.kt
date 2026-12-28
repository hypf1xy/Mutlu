package com.hafif.launcher.di

import android.content.Context
import com.hafif.launcher.bridge.RustCore
import com.hafif.launcher.cache.IconCache
import com.hafif.launcher.extended.ExtendedFeatureProvider
import com.hafif.launcher.extended.createExtendedFeatureProvider
import com.hafif.launcher.platform.IconPackManager
import com.hafif.launcher.platform.LauncherAppsManager
import com.hafif.launcher.platform.LauncherWidgetHost
import com.hafif.launcher.platform.TorchController
import com.hafif.launcher.platform.UiPreferences
import java.io.File

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    val rustCore: RustCore = RustCore
    val iconCache: IconCache = IconCache(appContext)
    val iconPackManager: IconPackManager = IconPackManager(appContext, rustCore)
    val appsManager: LauncherAppsManager = LauncherAppsManager(appContext)
    val widgetHost: LauncherWidgetHost = LauncherWidgetHost(appContext)
    val uiPrefs: UiPreferences = UiPreferences(appContext)
    val torchController: TorchController = TorchController(appContext)
    val stateFile: File = File(appContext.filesDir, "launcher_state.hlcf")
    internal val extendedFeatures: ExtendedFeatureProvider = createExtendedFeatureProvider()
}
