package com.hafif.launcher.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.hafif.launcher.R
import com.hafif.launcher.bridge.SettingsRouteId
import com.hafif.launcher.ui.LauncherStateHolder

@Composable
internal fun WorkspaceMenuDialog(
    currentPage: Int,
    pageCount: Int,
    isCurrentEmpty: Boolean,
    isCurrentDefault: Boolean,
    stateHolder: LauncherStateHolder,
) {
    Dialog(onDismissRequest = { stateHolder.setWorkspaceMenuOpen(false) }) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
            contentColor = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(vertical = 14.dp)) {
                Text(
                    text = stringResource(R.string.workspace_menu_title),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                )
                WorkspaceMenuRow(stringResource(R.string.menu_add_widget)) {
                    stateHolder.openWidgetPicker()
                }
                WorkspaceMenuRow(stringResource(R.string.menu_wallpaper)) {
                    stateHolder.setSettingsOpen(true, SettingsRouteId.Wallpaper)
                }
                WorkspaceMenuRow(stringResource(R.string.menu_add_page)) {
                    stateHolder.addEmptyPage()
                }
                if (!isCurrentDefault) {
                    WorkspaceMenuRow(stringResource(R.string.menu_set_default_page)) {
                        stateHolder.setDefaultPage(currentPage)
                    }
                } else {
                    Text(
                        text = stringResource(R.string.menu_default_page_badge),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                    )
                }
                if (pageCount > 1 && isCurrentEmpty) {
                    WorkspaceMenuRow(
                        label = stringResource(R.string.menu_delete_empty_page),
                        isDanger = true,
                    ) {
                        stateHolder.deleteEmptyPage(currentPage)
                    }
                }
                WorkspaceMenuRow(stringResource(R.string.menu_settings)) {
                    stateHolder.setSettingsOpen(true)
                }
            }
        }
    }
}

@Composable
private fun WorkspaceMenuRow(
    label: String,
    isDanger: Boolean = false,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = if (isDanger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        )
    }
}
