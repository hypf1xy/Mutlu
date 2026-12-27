package com.hafif.launcher.ui

import com.hafif.launcher.bridge.AppCatalogEntry
import com.hafif.launcher.platform.DrawerTag
import com.hafif.launcher.platform.UiPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

internal class TagController(
    private val uiPrefs: UiPreferences,
    private val uiState: MutableStateFlow<LauncherUiState>,
    private val closeContextMenu: () -> Unit,
) {
    fun selectDrawerTag(tagId: String?) {
        uiState.update { it.copy(selectedDrawerTagId = tagId) }
    }

    fun createDrawerTag(name: String, colorArgb: Int) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        val existing = uiState.value.drawerTags
        if (existing.any { it.name.equals(clean, ignoreCase = true) }) return
        val tag = DrawerTag(id = "t_${System.currentTimeMillis()}", name = clean, colorArgb = colorArgb)
        val updated = existing + tag
        uiPrefs.saveDrawerTags(updated)
        uiState.update { it.copy(drawerTags = updated, selectedDrawerTagId = tag.id) }
    }

    fun deleteDrawerTag(tagId: String) {
        val updatedTags = uiState.value.drawerTags.filterNot { it.id == tagId }
        val updatedMap = uiState.value.appTagAssignments
            .mapValues { (_, ids) -> ids - tagId }
            .filterValues { it.isNotEmpty() }
        uiPrefs.saveDrawerTags(updatedTags)
        uiPrefs.saveAppTagAssignments(updatedMap)
        uiState.update {
            it.copy(
                drawerTags = updatedTags,
                appTagAssignments = updatedMap,
                selectedDrawerTagId = if (it.selectedDrawerTagId == tagId) null else it.selectedDrawerTagId,
            )
        }
    }

    fun openAppTagDialog(entry: AppCatalogEntry) {
        closeContextMenu()
        uiState.update { it.copy(tagDialogApp = entry) }
    }

    fun dismissAppTagDialog() {
        uiState.update { it.copy(tagDialogApp = null) }
    }

    fun toggleAppTag(entry: AppCatalogEntry, tagId: String) {
        val cur = uiState.value.appTagAssignments.toMutableMap()
        val set = (cur[entry.key.stableId] ?: emptySet()).toMutableSet()
        if (!set.add(tagId)) set.remove(tagId)
        if (set.isEmpty()) cur.remove(entry.key.stableId) else cur[entry.key.stableId] = set
        uiPrefs.saveAppTagAssignments(cur)
        uiState.update { it.copy(appTagAssignments = cur) }
    }

    fun acceptCategorySuggestion(categoryName: String, colorArgb: Int) {
        val state = uiState.value
        val cats = state.packageCategories
        val matchingIds = state.drawerApps
            .filter { cats[it.key.packageName] == categoryName }
            .map { it.key.stableId }
        if (matchingIds.isEmpty()) return
        val existingTag = state.drawerTags.firstOrNull { it.name.equals(categoryName, ignoreCase = true) }
        val tag = existingTag ?: DrawerTag(
            id = "cat_${System.currentTimeMillis()}",
            name = categoryName,
            colorArgb = colorArgb,
        )
        val updatedTags = if (existingTag == null) state.drawerTags + tag else state.drawerTags
        val updatedMap = state.appTagAssignments.toMutableMap()
        matchingIds.forEach { stableId ->
            updatedMap[stableId] = (updatedMap[stableId] ?: emptySet()) + tag.id
        }
        uiPrefs.saveDrawerTags(updatedTags)
        uiPrefs.saveAppTagAssignments(updatedMap)
        uiState.update {
            it.copy(
                drawerTags = updatedTags,
                appTagAssignments = updatedMap,
                selectedDrawerTagId = tag.id,
            )
        }
    }
}
