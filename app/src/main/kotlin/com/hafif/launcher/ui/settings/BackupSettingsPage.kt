package com.hafif.launcher.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.hafif.launcher.R
import com.hafif.launcher.extended.LocalExtendedFeatureProvider
import com.hafif.launcher.platform.CrashRecorder
import com.hafif.launcher.ui.LauncherStateHolder

@Composable
internal fun BackupSettingsPage(
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    highlightedId: String?,
    highlightNonce: Int,
    onBack: () -> Unit,
) {
    SettingsPageScaffold(stringResource(R.string.settings_backup), onBack) {
        SettingsGroupCard {
            Text(
                text = stringResource(R.string.backup_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 12.dp),
            )
            HighlightableTarget("backup.export", highlightedId, highlightNonce) {
                Button(
                    onClick = onExportBackup,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.backup_export))
                }
            }
            HighlightableTarget("backup.import", highlightedId, highlightNonce) {
                OutlinedButton(
                    onClick = onImportBackup,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.backup_import))
                }
            }
        }
    }
}

@Composable
internal fun AboutSettingsPage(
    stateHolder: LauncherStateHolder,
    highlightedId: String?,
    highlightNonce: Int,
    onBack: () -> Unit,
) {
    val aboutContext = LocalContext.current
    var crashText by remember { mutableStateOf(CrashRecorder.read(aboutContext)) }
    SettingsPageScaffold(stringResource(R.string.settings_about), onBack) {
        SettingsGroupCard {
            HighlightableTarget("about.info", highlightedId, highlightNonce) {
                Column {
                    Text(
                        text = stringResource(R.string.about_version),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(bottom = 6.dp),
                    )
                    Text(
                        text = stringResource(R.string.about_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 14.dp),
                    )
                }
            }
            HighlightableTarget("about.default_home", highlightedId, highlightNonce) {
                Button(onClick = stateHolder::openHomeSettings) {
                    Text(stringResource(R.string.about_open_home_settings))
                }
            }
        }
        LocalExtendedFeatureProvider.current.SettingsAboutExtendedSection()
        if (!crashText.isNullOrBlank()) {
            SettingsGroupCard {
                val crashCopiedMsg = stringResource(R.string.crash_log_copied)
                Text(
                    text = stringResource(R.string.crash_log_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.error,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        CrashRecorder.copyToClipboard(aboutContext, crashText.orEmpty())
                        stateHolder.notifyStatus(crashCopiedMsg)
                    }) {
                        Text(stringResource(R.string.crash_log_copy))
                    }
                    TextButton(onClick = {
                        CrashRecorder.clear(aboutContext)
                        crashText = null
                    }) {
                        Text(stringResource(R.string.crash_log_clear))
                    }
                }
                Text(
                    text = crashText.orEmpty().take(2500),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
