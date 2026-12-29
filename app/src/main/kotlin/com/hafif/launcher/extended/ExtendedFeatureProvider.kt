package com.hafif.launcher.extended

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import com.hafif.launcher.bridge.CoreSnapshot
import com.hafif.launcher.bridge.CoreTxCoordinator
import java.io.File

internal interface ExtendedFeatureProvider {
    val isExtended: Boolean
    val editionId: String

    fun initialize(
        context: Context,
        coordinator: CoreTxCoordinator,
        stateFile: File,
        onExternalSnapshot: (CoreSnapshot) -> Unit,
    )

    fun onResume()
    fun shutdown()

    @Composable
    fun AtAGlanceWeatherSlot(modifier: Modifier)

    @Composable
    fun ControlPanelExtendedSection(modifier: Modifier)

    @Composable
    fun DynamicIslandMediaChip(modifier: Modifier)

    @Composable
    fun SettingsConnectedEntryCard(onOpenConnected: () -> Unit)

    @Composable
    fun SettingsConnectedScreen(onBack: () -> Unit)

    @Composable
    fun SystemOverlaySettingsSection(modifier: Modifier)

    @Composable
    fun SettingsAboutExtendedSection()
}

internal object NoOpExtendedFeatureProvider : ExtendedFeatureProvider {
    override val isExtended: Boolean = false
    override val editionId: String = "offline"

    override fun initialize(
        context: Context,
        coordinator: CoreTxCoordinator,
        stateFile: File,
        onExternalSnapshot: (CoreSnapshot) -> Unit,
    ) = Unit

    override fun onResume() = Unit
    override fun shutdown() = Unit

    @Composable
    override fun AtAGlanceWeatherSlot(modifier: Modifier) = Unit

    @Composable
    override fun ControlPanelExtendedSection(modifier: Modifier) = Unit

    @Composable
    override fun DynamicIslandMediaChip(modifier: Modifier) = Unit

    @Composable
    override fun SettingsConnectedEntryCard(onOpenConnected: () -> Unit) = Unit

    @Composable
    override fun SettingsConnectedScreen(onBack: () -> Unit) = Unit

    @Composable
    override fun SystemOverlaySettingsSection(modifier: Modifier) = Unit

    @Composable
    override fun SettingsAboutExtendedSection() = Unit
}

internal val LocalExtendedFeatureProvider = staticCompositionLocalOf<ExtendedFeatureProvider> {
    NoOpExtendedFeatureProvider
}
