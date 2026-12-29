package com.hafif.launcher.extended.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hafif.launcher.R
import com.hafif.launcher.extended.overlay.OverlayController
import com.hafif.launcher.extended.overlay.OverlaySurface
import com.hafif.launcher.ui.settings.SettingsGroupCard

@Composable
internal fun SystemOverlaySettingsCard(
    controller: OverlayController,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val state by controller.state.collectAsStateWithLifecycle()
    var pendingConsentSurface by remember { mutableStateOf<OverlaySurface?>(null) }
    val onToggle: (OverlaySurface, Boolean) -> Unit = { surface, enable ->
        if (!controller.setSurfaceEnabled(surface, enable)) {
            pendingConsentSurface = surface
        }
    }

    Box(modifier = modifier) {
        SettingsGroupCard {
            Text(
                text = stringResource(R.string.ext_overlay_title),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = stringResource(R.string.ext_overlay_privacy_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            OverlayToggleRow(
                label = stringResource(R.string.ext_overlay_dynamic_island),
                checked = state.toggles.isEnabled(OverlaySurface.DynamicIsland),
                onCheckedChange = { onToggle(OverlaySurface.DynamicIsland, it) },
            )
            OverlayToggleRow(
                label = stringResource(R.string.ext_overlay_assistive_touch),
                checked = state.toggles.isEnabled(OverlaySurface.AssistiveTouch),
                onCheckedChange = { onToggle(OverlaySurface.AssistiveTouch, it) },
            )
            OverlayToggleRow(
                label = stringResource(R.string.ext_overlay_notification_bubble),
                checked = state.toggles.isEnabled(OverlaySurface.NotificationBubble),
                onCheckedChange = { onToggle(OverlaySurface.NotificationBubble, it) },
            )

            if (state.permissionRequired) {
                Text(
                    text = stringResource(R.string.ext_overlay_perm_required),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
                FilledTonalButton(onClick = { openOverlayPermissionSettings(context) }) {
                    Text(stringResource(R.string.ext_overlay_open_permission))
                }
            }

            if (state.toggles.notificationBubble && !state.listenerAccessGranted) {
                Text(
                    text = stringResource(R.string.ext_overlay_listener_needed),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(onClick = {
                    runCatching {
                        context.startActivity(
                            Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    }
                }) {
                    Text(stringResource(R.string.ext_overlay_open_listener))
                }
            }

            val activeLabels = state.activeSurfaces.map { surface ->
                when (surface) {
                    OverlaySurface.DynamicIsland -> stringResource(R.string.ext_overlay_surface_island)
                    OverlaySurface.AssistiveTouch -> stringResource(R.string.ext_overlay_surface_assistive)
                    OverlaySurface.NotificationBubble -> stringResource(R.string.ext_overlay_surface_bubble)
                }
            }
            val statusText = if (state.serviceRunning && activeLabels.isNotEmpty()) {
                stringResource(R.string.ext_overlay_status_active, activeLabels.joinToString(", "))
            } else {
                stringResource(R.string.ext_overlay_status_stopped)
            }
            Text(
                text = statusText,
                style = MaterialTheme.typography.bodySmall,
                color = if (state.serviceRunning) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
            state.errorMessage?.let {
                Text(
                    text = stringResource(R.string.ext_overlay_start_failed),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            if (state.toggles.anyEnabled || state.serviceRunning) {
                OutlinedButton(onClick = { controller.stopAll() }) {
                    Text(stringResource(R.string.ext_overlay_stop))
                }
            }
        }
    }

    val consentSurface = pendingConsentSurface
    if (consentSurface != null) {
        AlertDialog(
            onDismissRequest = { pendingConsentSurface = null },
            title = { Text(stringResource(R.string.ext_overlay_consent_title)) },
            text = { Text(stringResource(R.string.ext_overlay_consent_body)) },
            confirmButton = {
                Button(onClick = {
                    pendingConsentSurface = null
                    controller.setSurfaceEnabled(consentSurface, true, consentConfirmed = true)
                    if (controller.state.value.permissionRequired) {
                        openOverlayPermissionSettings(context)
                    }
                }) {
                    Text(stringResource(R.string.ext_overlay_consent_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingConsentSurface = null }) {
                    Text(stringResource(R.string.ext_overlay_consent_cancel))
                }
            },
        )
    }
}

@Composable
private fun OverlayToggleRow(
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

private fun openOverlayPermissionSettings(context: Context) {
    val packageUri = Uri.parse("package:${context.packageName}")
    val primary = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, packageUri)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (runCatching { context.startActivity(primary) }.isSuccess) return
    val fallback = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(fallback) }
}
