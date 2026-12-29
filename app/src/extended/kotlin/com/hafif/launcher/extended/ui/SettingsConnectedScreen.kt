package com.hafif.launcher.extended.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hafif.launcher.R
import com.hafif.launcher.extended.LocalExtendedFeatureProvider
import com.hafif.launcher.extended.mcp.McpServerController
import com.hafif.launcher.extended.media.ExtendedMediaController
import com.hafif.launcher.extended.update.UpdateCheckerController
import com.hafif.launcher.extended.update.UpdateStatusKind
import com.hafif.launcher.extended.weather.WeatherRepository
import com.hafif.launcher.ui.components.LauncherIcons
import com.hafif.launcher.ui.settings.SettingsCategoryRow
import com.hafif.launcher.ui.settings.SettingsGroupCard
import com.hafif.launcher.ui.settings.SettingsPageScaffold
import java.text.DateFormat
import java.util.Date

@Composable
internal fun ConnectedEntryCard(onOpenConnected: () -> Unit) {
    SettingsCategoryRow(
        icon = LauncherIcons.Settings,
        badgeBg = MaterialTheme.colorScheme.primaryContainer,
        badgeFg = MaterialTheme.colorScheme.onPrimaryContainer,
        title = stringResource(R.string.ext_settings_title),
        subtitle = stringResource(R.string.ext_settings_sub),
        shape = RoundedCornerShape(24.dp),
        onClick = onOpenConnected,
    )
}

@Composable
internal fun AboutExtendedSection(updateController: UpdateCheckerController) {
    val context = LocalContext.current
    val upd by updateController.state.collectAsStateWithLifecycle()

    SettingsGroupCard {
        Surface(
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ) {
            Text(
                text = stringResource(R.string.ext_edition_badge),
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }
        Text(
            text = stringResource(R.string.ext_edition_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
        UpdateCheckerContent(context, upd, updateController)
    }
}

@Composable
internal fun SettingsConnectedScreen(
    updateController: UpdateCheckerController,
    weatherRepo: WeatherRepository,
    mediaController: ExtendedMediaController,
    mcpController: McpServerController,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val upd by updateController.state.collectAsStateWithLifecycle()
    val weather by weatherRepo.state.collectAsStateWithLifecycle()
    val media by mediaController.state.collectAsStateWithLifecycle()
    val mcp by mcpController.state.collectAsStateWithLifecycle()

    var cityQuery by remember { mutableStateOf("") }
    var latInput by remember { mutableStateOf(weather.location?.latitude?.toString().orEmpty()) }
    var lonInput by remember { mutableStateOf(weather.location?.longitude?.toString().orEmpty()) }
    var labelInput by remember { mutableStateOf(weather.location?.name.orEmpty()) }
    var coordsError by remember { mutableStateOf(false) }

    var portInput by remember(mcp.port) { mutableStateOf(mcp.port.toString()) }
    var portError by remember { mutableStateOf(false) }
    var showMcpConsent by remember { mutableStateOf(false) }

    SettingsPageScaffold(title = stringResource(R.string.ext_settings_title), onBack = onBack) {
        // 1. Update Checker
        SettingsGroupCard {
            Text(stringResource(R.string.ext_update_title), style = MaterialTheme.typography.titleMedium)
            UpdateCheckerContent(context, upd, updateController)
        }

        // 2. Weather (Open-Meteo, manual location only)
        SettingsGroupCard {
            Text(stringResource(R.string.ext_weather_title), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.ext_weather_privacy_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ToggleRow(
                label = stringResource(R.string.ext_weather_enable),
                checked = weather.enabled,
                onCheckedChange = weatherRepo::setEnabled,
            )
            ToggleRow(
                label = stringResource(R.string.ext_weather_unit_f),
                checked = weather.useFahrenheit,
                onCheckedChange = weatherRepo::setUseFahrenheit,
            )
            weather.location?.let { loc ->
                Text(
                    text = stringResource(R.string.ext_weather_selected, loc.name),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = cityQuery,
                    onValueChange = { cityQuery = it },
                    placeholder = { Text(stringResource(R.string.ext_weather_city_hint)) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                FilledTonalButton(onClick = {
                    val lang = configuration.locales[0]?.language ?: "en"
                    weatherRepo.searchCities(cityQuery, lang)
                }) {
                    Text(stringResource(R.string.ext_weather_search))
                }
            }
            weather.cityResults.forEach { city ->
                TextButton(
                    onClick = {
                        weatherRepo.selectCity(city)
                        latInput = city.latitude.toString()
                        lonInput = city.longitude.toString()
                        labelInput = city.displayName
                        cityQuery = ""
                        coordsError = false
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(city.displayName, modifier = Modifier.fillMaxWidth())
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = latInput,
                    onValueChange = { latInput = it; coordsError = false },
                    label = { Text(stringResource(R.string.ext_weather_manual_lat)) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = lonInput,
                    onValueChange = { lonInput = it; coordsError = false },
                    label = { Text(stringResource(R.string.ext_weather_manual_lon)) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }
            OutlinedTextField(
                value = labelInput,
                onValueChange = { labelInput = it },
                label = { Text(stringResource(R.string.ext_weather_manual_name)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            if (coordsError) {
                Text(
                    stringResource(R.string.ext_weather_invalid_coords),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    coordsError = !weatherRepo.saveManualCoordinates(labelInput, latInput, lonInput)
                }) {
                    Text(stringResource(R.string.ext_weather_save_coords))
                }
                if (weather.enabled && weather.location != null) {
                    TextButton(onClick = { weatherRepo.refresh() }) {
                        Text(stringResource(R.string.ext_weather_refresh))
                    }
                }
            }
        }

        // 3. Modern Media Player
        SettingsGroupCard {
            Text(stringResource(R.string.ext_media_title), style = MaterialTheme.typography.titleMedium)
            ToggleRow(
                label = stringResource(R.string.ext_media_enable),
                checked = media.enabled,
                onCheckedChange = mediaController::setEnabled,
            )
            if (media.enabled && !media.hasNotificationPermission) {
                Text(
                    stringResource(R.string.ext_media_perm_needed),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FilledTonalButton(onClick = {
                    runCatching {
                        context.startActivity(
                            Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    }
                }) {
                    Text(stringResource(R.string.ext_media_open_access))
                }
            }
        }

        // 4. Loopback Streamable HTTP MCP Server
        SettingsGroupCard {
            Text(stringResource(R.string.ext_mcp_title), style = MaterialTheme.typography.titleMedium)
            ToggleRow(
                label = stringResource(R.string.ext_mcp_toggle),
                checked = mcp.running || mcp.enabled,
                onCheckedChange = { enable ->
                    if (enable) {
                        showMcpConsent = true
                    } else {
                        mcpController.disable()
                    }
                },
            )
            Text(
                text = if (mcp.running) {
                    stringResource(R.string.ext_mcp_status_running, mcp.endpointUrl)
                } else {
                    stringResource(R.string.ext_mcp_status_stopped)
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (mcp.running) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            mcp.errorMessage?.let { err ->
                Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = portInput,
                    onValueChange = { portInput = it; portError = false },
                    label = { Text(stringResource(R.string.ext_mcp_port_label)) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedButton(onClick = { portError = !mcpController.setPort(portInput) }) {
                    Text(stringResource(R.string.ext_mcp_port_save))
                }
            }
            if (portError) {
                Text(
                    stringResource(R.string.ext_mcp_port_invalid),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            if (mcp.hasToken) {
                Text(stringResource(R.string.ext_mcp_token_label), style = MaterialTheme.typography.labelMedium)
                Text(
                    text = mcp.maskedToken,
                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = {
                        val plain = mcpController.getPlainTokenForCopy()
                        copyToClipboard(context, "Mutlu MCP Token", plain)
                    }) {
                        Text(stringResource(R.string.ext_mcp_copy_token))
                    }
                    OutlinedButton(onClick = { mcpController.rotateToken() }) {
                        Text(stringResource(R.string.ext_mcp_rotate_token))
                    }
                    TextButton(onClick = { mcpController.revokeToken() }) {
                        Text(stringResource(R.string.ext_mcp_revoke_token), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
            Text(stringResource(R.string.ext_mcp_snippet_label), style = MaterialTheme.typography.labelSmall)
            Text(
                text = mcp.endpointUrl,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(onClick = { copyToClipboard(context, "Mutlu MCP Endpoint", mcp.endpointUrl) }) {
                Text(stringResource(R.string.ext_mcp_copy_endpoint))
            }
        }

        // 5. System-wide overlays (opt-in, default off)
        LocalExtendedFeatureProvider.current.SystemOverlaySettingsSection(Modifier.fillMaxWidth())
    }

    if (showMcpConsent) {
        AlertDialog(
            onDismissRequest = { showMcpConsent = false },
            title = { Text(stringResource(R.string.ext_mcp_consent_title)) },
            text = { Text(stringResource(R.string.ext_mcp_consent_body, mcp.port)) },
            confirmButton = {
                Button(onClick = {
                    showMcpConsent = false
                    mcpController.enableWithConsent()
                }) {
                    Text(stringResource(R.string.ext_mcp_consent_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showMcpConsent = false }) {
                    Text(stringResource(R.string.ext_mcp_consent_cancel))
                }
            },
        )
    }
}

@Composable
private fun UpdateCheckerContent(
    context: Context,
    upd: com.hafif.launcher.extended.update.UpdateUiState,
    controller: UpdateCheckerController,
) {
    ToggleRow(
        label = stringResource(R.string.ext_update_auto_toggle),
        checked = upd.autoCheckEnabled,
        onCheckedChange = controller::setAutoCheckEnabled,
    )
    val statusText = when (upd.statusKind) {
        UpdateStatusKind.Idle -> stringResource(R.string.ext_update_idle, upd.currentVersion)
        UpdateStatusKind.Checking -> stringResource(R.string.ext_update_checking)
        UpdateStatusKind.UpToDate -> stringResource(R.string.ext_update_up_to_date, upd.currentVersion)
        UpdateStatusKind.UpdateAvailable -> stringResource(R.string.ext_update_available, upd.availableVersion.orEmpty())
        UpdateStatusKind.RateLimited -> stringResource(R.string.ext_update_rate_limited)
        UpdateStatusKind.NoRelease -> stringResource(R.string.ext_update_no_release)
        UpdateStatusKind.Error -> stringResource(R.string.ext_update_error, upd.errorDetail.orEmpty())
    }
    Text(
        text = statusText,
        style = MaterialTheme.typography.bodySmall,
        color = if (upd.showBanner) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (upd.lastCheckedMs > 0L) {
        val formatted = remember(upd.lastCheckedMs) {
            DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(upd.lastCheckedMs))
        }
        Text(
            text = stringResource(R.string.ext_update_last_checked, formatted),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
            onClick = { controller.checkNow() },
            enabled = upd.statusKind != UpdateStatusKind.Checking,
        ) {
            Text(stringResource(R.string.ext_update_check_now))
        }
        if (upd.showBanner) {
            Button(onClick = { controller.openReleaseInBrowser(context) }) {
                Text(stringResource(R.string.ext_update_open_release))
            }
            TextButton(onClick = { controller.dismissCurrentUpdate() }) {
                Text(stringResource(R.string.ext_update_dismiss))
            }
        }
    }
}

@Composable
private fun ToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(ClipboardManager::class.java) ?: return
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(context, context.getString(R.string.ext_mcp_copied), Toast.LENGTH_SHORT).show()
}
