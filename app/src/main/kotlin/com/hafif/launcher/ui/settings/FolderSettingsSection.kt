package com.hafif.launcher.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.hafif.launcher.R
import com.hafif.launcher.bridge.FolderPreviewStyle
import com.hafif.launcher.bridge.FolderShape
import com.hafif.launcher.bridge.LauncherSettings
import com.hafif.launcher.ui.LauncherStateHolder

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FolderSettingsSection(
    settings: LauncherSettings,
    stateHolder: LauncherStateHolder,
) {
    Column(
        modifier = Modifier.padding(top = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(R.string.folder_defaults_title),
            style = MaterialTheme.typography.titleSmall,
        )
        Text(
            text = stringResource(R.string.folder_preview_label),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(
                FolderPreviewStyle.Grid2x2 to R.string.folder_preview_2x2,
                FolderPreviewStyle.Grid3x3 to R.string.folder_preview_3x3,
                FolderPreviewStyle.Cover to R.string.folder_preview_cover,
            ).forEach { (st, lbl) ->
                FilterChip(
                    selected = settings.defaultFolderPreview == st,
                    onClick = { stateHolder.setDefaultFolderPreview(st) },
                    label = { Text(stringResource(lbl)) },
                )
            }
        }
        Text(
            text = stringResource(R.string.folder_shape_label),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(
                FolderShape.System to R.string.folder_shape_system,
                FolderShape.MatchIconShape to R.string.folder_shape_match_icon,
                FolderShape.Circle to R.string.folder_shape_circle,
                FolderShape.RoundedSquare to R.string.folder_shape_rounded,
                FolderShape.Transparent to R.string.folder_shape_transparent,
            ).forEach { (sh, lbl) ->
                FilterChip(
                    selected = settings.defaultFolderShape == sh,
                    onClick = { stateHolder.setDefaultFolderShape(sh) },
                    label = { Text(stringResource(lbl)) },
                )
            }
        }
        Text(
            text = stringResource(R.string.folder_open_columns_label),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(3, 4, 5).forEach { c ->
                FilterChip(
                    selected = settings.defaultFolderColumns.toInt() == c,
                    onClick = { stateHolder.setDefaultFolderColumns(c) },
                    label = { Text("$c") },
                )
            }
        }
    }
}
