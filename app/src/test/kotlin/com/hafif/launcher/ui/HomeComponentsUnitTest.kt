package com.hafif.launcher.ui

import com.hafif.launcher.bridge.AppCatalogEntry
import com.hafif.launcher.bridge.AppKey
import com.hafif.launcher.bridge.FolderSortMode
import com.hafif.launcher.bridge.WidgetSlot
import com.hafif.launcher.platform.NotificationBadgeMode
import com.hafif.launcher.platform.NotificationDotService
import com.hafif.launcher.ui.home.moveWidgetSlot
import com.hafif.launcher.ui.home.removeWidgetSlot
import com.hafif.launcher.ui.home.sortFolderEntries
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeComponentsUnitTest {

    private fun app(pkg: String, label: String): AppCatalogEntry = AppCatalogEntry(
        key = AppKey(pkg, ".Main", 0UL),
        label = label,
        customLabel = null,
        isArchived = false,
        isHidden = false,
        lastUpdateTimeMs = 0UL,
    )

    @Test
    fun folderSortingRespectsCustomAlphaTrAndMostUsed() {
        val a1 = app("a.sh", "Şemsiye")
        val a2 = app("a.i", "İletişim")
        val a3 = app("a.c", "Çanta")
        val custom = listOf(a1, a2, a3)
        assertEquals(custom, sortFolderEntries(custom, FolderSortMode.Custom, emptyMap()))

        val alpha = sortFolderEntries(custom, FolderSortMode.AlphaTr, emptyMap())
        assertEquals(listOf("Çanta", "İletişim", "Şemsiye"), alpha.map { it.displayLabel })

        val usage = mapOf(
            a1.key.stableId to 1.0,
            a2.key.stableId to 12.5,
            a3.key.stableId to 4.0,
        )
        val mostUsed = sortFolderEntries(custom, FolderSortMode.MostUsed, usage)
        assertEquals(listOf("İletişim", "Çanta", "Şemsiye"), mostUsed.map { it.displayLabel })
    }

    @Test
    fun widgetStackMoveAndRemoveTrackActiveIndexCorrectly() {
        val s1 = WidgetSlot(1, "com.a/.W1")
        val s2 = WidgetSlot(2, "com.b/.W2")
        val s3 = WidgetSlot(3, "com.c/.W3")
        val initial = listOf(s1, s2, s3)

        val (moved, active1) = moveWidgetSlot(initial, activeIndex = 0, fromIndex = 0, toIndex = 1)
        assertEquals(listOf(s2, s1, s3), moved)
        assertEquals(1, active1)

        val (removed, active2) = removeWidgetSlot(moved, activeIndex = 2, widgetId = 3)
        assertEquals(listOf(s2, s1), removed)
        assertEquals(1, active2)

        val (empty, active3) = removeWidgetSlot(listOf(s1), activeIndex = 0, widgetId = 1)
        assertTrue(empty.isEmpty())
        assertEquals(0, active3)
    }

    @Test
    fun notificationBadgeDiffAndModeToggleWorkCleanly() {
        val m1 = mapOf("com.msg" to 2, "com.mail" to 1)
        val m2 = mapOf("com.msg" to 2, "com.mail" to 1)
        val m3 = mapOf("com.msg" to 3, "com.mail" to 1)

        assertFalse(NotificationDotService.diffNotificationCounts(m1, m2))
        assertTrue(NotificationDotService.diffNotificationCounts(m1, m3))

        NotificationDotService.setCountingEnabled(false)
        assertTrue(NotificationDotService.activePackageCounts.value.isEmpty())
        assertTrue(NotificationDotService.activePackages.value.isEmpty())
        assertEquals(NotificationBadgeMode.Off.name, "Off")
    }
}
