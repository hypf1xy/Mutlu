package com.hafif.launcher.extended

import android.view.WindowManager
import com.hafif.launcher.extended.core.ExtendedPreferences
import com.hafif.launcher.extended.core.TokenVault
import com.hafif.launcher.extended.overlay.DynamicIslandStateMapper
import com.hafif.launcher.extended.overlay.NotificationBubblePolicy
import com.hafif.launcher.extended.overlay.OverlayAppTarget
import com.hafif.launcher.extended.overlay.OverlayController
import com.hafif.launcher.extended.overlay.OverlayEdge
import com.hafif.launcher.extended.overlay.OverlayGeometry
import com.hafif.launcher.extended.overlay.OverlayPlatform
import com.hafif.launcher.extended.overlay.OverlayPolicy
import com.hafif.launcher.extended.overlay.OverlayPosition
import com.hafif.launcher.extended.overlay.OverlayRuntimeState
import com.hafif.launcher.extended.overlay.OverlayServiceCommand
import com.hafif.launcher.extended.overlay.OverlayServicePolicy
import com.hafif.launcher.extended.overlay.OverlaySurface
import com.hafif.launcher.extended.overlay.OverlayToggles
import com.hafif.launcher.extended.overlay.OverlayWindowSpecs
import com.hafif.launcher.extended.overlay.SystemOverlayAction
import com.hafif.launcher.platform.GestureAction
import com.hafif.launcher.platform.LauncherAction
import com.hafif.launcher.platform.LauncherActionDispatcher
import com.hafif.launcher.platform.NotificationDotService
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExtendedOverlayTest {

    private class FakeOverlayPlatform(
        var permission: Boolean = false,
        var listener: Boolean = false,
        var running: Boolean = false,
        var failStart: Boolean = false,
    ) : OverlayPlatform {
        var startCalls = 0
        var stopCalls = 0
        private var prefsListener: (() -> Unit)? = null

        override fun hasOverlayPermission(): Boolean = permission
        override fun hasNotificationListenerAccess(): Boolean = listener
        override fun isServiceRunning(): Boolean = running

        override fun startService(): Boolean {
            startCalls++
            if (failStart) return false
            running = true
            return true
        }

        override fun stopService() {
            stopCalls++
            running = false
        }

        override fun registerPreferenceListener(onChanged: () -> Unit): (() -> Unit)? {
            prefsListener = onChanged
            return { if (prefsListener === onChanged) prefsListener = null }
        }

        fun notifyPreferencesChanged() {
            prefsListener?.invoke()
        }
    }

    private fun newPrefs(store: InMemoryKeyValueStore): ExtendedPreferences =
        ExtendedPreferences(store, TokenVault(store, FakeTokenCipher))

    @After
    fun tearDown() {
        OverlayRuntimeState.resetForTest()
        NotificationDotService.resetCountingStateForTest()
    }

    @Test
    fun overlayPreferencesDefaultOffAndPersistWithClamping() {
        val store = InMemoryKeyValueStore()
        val prefs = newPrefs(store)
        assertFalse(prefs.overlayConsentGiven)
        assertFalse(prefs.overlayDynamicIslandEnabled)
        assertFalse(prefs.overlayAssistiveTouchEnabled)
        assertFalse(prefs.overlayNotificationBubbleEnabled)
        assertEquals(OverlayToggles(), prefs.overlayToggles)
        assertEquals(OverlayEdge.Right, prefs.overlayAssistiveEdge)
        assertEquals(OverlayGeometry.DEFAULT_Y_PERCENT, prefs.overlayAssistiveYPercent)
        assertEquals(OverlayEdge.Right, prefs.overlayBubbleEdge)
        assertEquals(OverlayGeometry.DEFAULT_BUBBLE_Y_PERCENT, prefs.overlayBubbleYPercent)

        prefs.overlayConsentGiven = true
        prefs.overlayDynamicIslandEnabled = true
        prefs.overlayAssistiveTouchEnabled = true
        prefs.setOverlayAssistivePosition(OverlayPosition(OverlayEdge.Left, 99))
        prefs.setOverlayBubblePosition(OverlayPosition(OverlayEdge.Left, -7))

        val reloaded = newPrefs(store)
        assertTrue(reloaded.overlayConsentGiven)
        assertTrue(reloaded.overlayDynamicIslandEnabled)
        assertTrue(reloaded.overlayAssistiveTouchEnabled)
        assertFalse(reloaded.overlayNotificationBubbleEnabled)
        assertEquals(OverlayEdge.Left, reloaded.overlayAssistiveEdge)
        assertEquals(OverlayGeometry.MAX_Y_PERCENT, reloaded.overlayAssistiveYPercent)
        assertEquals(OverlayEdge.Left, reloaded.overlayBubbleEdge)
        assertEquals(OverlayGeometry.MIN_Y_PERCENT, reloaded.overlayBubbleYPercent)

        reloaded.overlayAssistiveYPercent = 200
        assertEquals(OverlayGeometry.MAX_Y_PERCENT, reloaded.overlayAssistiveYPercent)
        reloaded.overlayBubbleYPercent = -20
        assertEquals(OverlayGeometry.MIN_Y_PERCENT, reloaded.overlayBubbleYPercent)
        reloaded.overlayToggles = OverlayToggles(dynamicIsland = false, assistiveTouch = false, notificationBubble = true)
        assertEquals(OverlayToggles(notificationBubble = true), newPrefs(store).overlayToggles)
    }

    @Test
    fun policyRequiresConsentAndPermission() {
        val toggles = OverlayToggles(dynamicIsland = true, notificationBubble = true)
        assertTrue(OverlayPolicy.activeSurfaces(toggles, consentGiven = false, hasOverlayPermission = true).isEmpty())
        assertTrue(OverlayPolicy.activeSurfaces(toggles, consentGiven = true, hasOverlayPermission = false).isEmpty())
        assertFalse(OverlayPolicy.canStartService(toggles, consentGiven = false, hasOverlayPermission = true))
        assertFalse(OverlayPolicy.canStartService(toggles, consentGiven = true, hasOverlayPermission = false))

        assertTrue(OverlayPolicy.shouldShowPermissionRequired(toggles, consentGiven = true, hasOverlayPermission = false))
        assertFalse(OverlayPolicy.shouldShowPermissionRequired(toggles, consentGiven = false, hasOverlayPermission = false))
        assertFalse(
            OverlayPolicy.shouldShowPermissionRequired(OverlayToggles(), consentGiven = true, hasOverlayPermission = false),
        )

        val active = OverlayPolicy.activeSurfaces(toggles, consentGiven = true, hasOverlayPermission = true)
        assertEquals(setOf(OverlaySurface.DynamicIsland, OverlaySurface.NotificationBubble), active)
        assertTrue(OverlayPolicy.canStartService(toggles, consentGiven = true, hasOverlayPermission = true))
        assertTrue(OverlayPolicy.bootRestoreEligible(toggles, consentGiven = true, hasOverlayPermission = true))
        assertFalse(OverlayPolicy.bootRestoreEligible(toggles, consentGiven = true, hasOverlayPermission = false))
        assertFalse(OverlayPolicy.bootRestoreEligible(OverlayToggles(), consentGiven = true, hasOverlayPermission = true))

        assertEquals(OverlayToggles(), OverlayPolicy.stopResetsToggles())
        assertEquals(toggles, OverlayPolicy.onPermissionRevoked(toggles))
    }

    @Test
    fun geometryClampsSnapsAndPlacesPanels() {
        assertEquals(12, OverlayGeometry.clampYPercent(0))
        assertEquals(85, OverlayGeometry.clampYPercent(120))
        assertEquals(50, OverlayGeometry.clampYPercent(50))

        assertEquals(OverlayEdge.Right, OverlayGeometry.snapEdge(500f, 1000f))
        assertEquals(OverlayEdge.Left, OverlayGeometry.snapEdge(499f, 1000f))

        val snappedRight = OverlayGeometry.snapPosition(900f, 800f, 1000f, 1000f)
        assertEquals(OverlayEdge.Right, snappedRight.edge)
        assertEquals(80, snappedRight.yFractionPercent)
        val snappedLeftTop = OverlayGeometry.snapPosition(50f, 10f, 1000f, 1000f)
        assertEquals(OverlayEdge.Left, snappedLeftTop.edge)
        assertEquals(OverlayGeometry.MIN_Y_PERCENT, snappedLeftTop.yFractionPercent)
        val snappedBottom = OverlayGeometry.snapPosition(500f, 990f, 1000f, 1000f)
        assertEquals(OverlayGeometry.MAX_Y_PERCENT, snappedBottom.yFractionPercent)

        assertEquals(20, OverlayGeometry.xForEdge(OverlayEdge.Left, 1000, 100, 20))
        assertEquals(880, OverlayGeometry.xForEdge(OverlayEdge.Right, 1000, 100, 20))
        assertEquals(450, OverlayGeometry.yForPercent(50, 1000, 100, 0))
        assertEquals(70, OverlayGeometry.yForPercent(12, 1000, 100, 0))
        assertEquals(800, OverlayGeometry.yForPercent(85, 1000, 100, 0))
        assertEquals(450, OverlayGeometry.yForPercent(50, 1000, 100, 10))
        assertEquals(0, OverlayGeometry.clampWindowX(-50, 1000, 100))
        assertEquals(900, OverlayGeometry.clampWindowX(2000, 1000, 100))
        assertEquals(0, OverlayGeometry.clampWindowY(-10, 1000, 100))
        assertEquals(900, OverlayGeometry.clampWindowY(2000, 1000, 100))

        val panelRight = OverlayGeometry.panelPosition(
            buttonX = 900,
            buttonY = 500,
            buttonSize = 100,
            panelWidth = 300,
            panelHeight = 200,
            containerWidth = 1000,
            containerHeight = 1000,
            edge = OverlayEdge.Right,
            gap = 10,
            margin = 10,
        )
        assertEquals(590, panelRight.first)
        assertEquals(450, panelRight.second)
        val panelLeft = OverlayGeometry.panelPosition(
            buttonX = 10,
            buttonY = 5,
            buttonSize = 100,
            panelWidth = 300,
            panelHeight = 200,
            containerWidth = 1000,
            containerHeight = 1000,
            edge = OverlayEdge.Left,
            gap = 10,
            margin = 10,
        )
        assertEquals(120, panelLeft.first)
        assertEquals(10, panelLeft.second)

        assertEquals("left", OverlayEdge.Left.storageValue())
        assertEquals("right", OverlayEdge.Right.storageValue())
        assertEquals(OverlayEdge.Left, OverlayEdge.fromStorage("left"))
        assertEquals(OverlayEdge.Right, OverlayEdge.fromStorage("anything"))
    }

    @Test
    fun servicePolicyParsesCommandsAndSummarizesSurfaces() {
        assertEquals(OverlayServiceCommand.Stop, OverlayServicePolicy.parseCommand(OverlayServicePolicy.ACTION_STOP))
        assertEquals(OverlayServiceCommand.Start, OverlayServicePolicy.parseCommand(OverlayServicePolicy.ACTION_START))
        assertEquals(OverlayServiceCommand.Start, OverlayServicePolicy.parseCommand(null))

        val active = setOf(OverlaySurface.NotificationBubble, OverlaySurface.DynamicIsland)
        assertTrue(OverlayServicePolicy.shouldRun(active, hasPermission = true))
        assertFalse(OverlayServicePolicy.shouldRun(active, hasPermission = false))
        assertFalse(OverlayServicePolicy.shouldRun(emptySet(), hasPermission = true))

        val ordered = OverlayServicePolicy.orderedSurfaces(
            setOf(OverlaySurface.NotificationBubble, OverlaySurface.AssistiveTouch, OverlaySurface.DynamicIsland),
        )
        assertEquals(
            listOf(OverlaySurface.DynamicIsland, OverlaySurface.AssistiveTouch, OverlaySurface.NotificationBubble),
            ordered,
        )
        val summary = OverlayServicePolicy.notificationSummary(active) { surface ->
            when (surface) {
                OverlaySurface.DynamicIsland -> "Island"
                OverlaySurface.AssistiveTouch -> "Touch"
                OverlaySurface.NotificationBubble -> "Bubble"
            }
        }
        assertEquals("Island, Bubble", summary)
        assertEquals("", OverlayServicePolicy.notificationSummary(emptySet()) { "x" })
        assertEquals(OverlayToggles(), OverlayServicePolicy.stopResetsToggles())

        OverlayRuntimeState.resetForTest()
        assertFalse(OverlayRuntimeState.isRunning)
        assertTrue(OverlayRuntimeState.activeSurfaces.isEmpty())
        OverlayRuntimeState.updateRunning(true)
        OverlayRuntimeState.updateActive(active)
        assertTrue(OverlayRuntimeState.isRunning)
        assertEquals(active, OverlayRuntimeState.activeSurfaces)
    }

    @Test
    fun controllerEnforcesConsentPermissionAndRevocationPresses() {
        val store = InMemoryKeyValueStore()
        val prefs = newPrefs(store)
        val platform = FakeOverlayPlatform(permission = false, running = false)
        val controller = OverlayController(prefs, platform)

        assertEquals(OverlayToggles(), controller.state.value.toggles)
        assertFalse(controller.state.value.consentGiven)

        // First enable without consent is refused and persists nothing.
        assertFalse(controller.setSurfaceEnabled(OverlaySurface.DynamicIsland, true))
        assertFalse(prefs.overlayDynamicIslandEnabled)
        assertFalse(prefs.overlayConsentGiven)
        assertEquals(0, platform.startCalls)

        // Consent confirmed, but permission missing: toggle is desired, service not started.
        assertTrue(controller.setSurfaceEnabled(OverlaySurface.DynamicIsland, true, consentConfirmed = true))
        assertTrue(prefs.overlayConsentGiven)
        assertTrue(prefs.overlayDynamicIslandEnabled)
        assertTrue(controller.state.value.permissionRequired)
        assertTrue(controller.state.value.activeSurfaces.isEmpty())
        assertFalse(controller.state.value.serviceRunning)
        assertEquals(0, platform.startCalls)

        // Returning from system settings with grant starts overlays.
        platform.permission = true
        val granted = controller.onResume()
        assertTrue(granted.hasOverlayPermission)
        assertFalse(granted.permissionRequired)
        assertTrue(granted.serviceRunning)
        assertEquals(setOf(OverlaySurface.DynamicIsland), granted.activeSurfaces)
        assertEquals(1, platform.startCalls)

        // Enabling a second surface refreshes the service with both active.
        assertTrue(controller.setSurfaceEnabled(OverlaySurface.AssistiveTouch, true))
        assertTrue(controller.state.value.serviceRunning)
        assertEquals(
            setOf(OverlaySurface.DynamicIsland, OverlaySurface.AssistiveTouch),
            controller.state.value.activeSurfaces,
        )
        assertEquals(2, platform.startCalls)

        // Permission revocation stops the service but preserves desired toggles.
        platform.permission = false
        val revoked = controller.onResume()
        assertFalse(revoked.serviceRunning)
        assertTrue(revoked.permissionRequired)
        assertTrue(revoked.toggles.dynamicIsland)
        assertTrue(revoked.toggles.assistiveTouch)
        assertTrue(revoked.activeSurfaces.isEmpty())
        assertEquals(1, platform.stopCalls)

        // Returning after re-grant restores the previous toggles.
        platform.permission = true
        val restored = controller.onResume()
        assertTrue(restored.serviceRunning)
        assertEquals(
            setOf(OverlaySurface.DynamicIsland, OverlaySurface.AssistiveTouch),
            restored.activeSurfaces,
        )

        // Stop resets toggles and stops the service.
        controller.stopAll()
        assertFalse(controller.state.value.toggles.anyEnabled)
        assertTrue(controller.state.value.consentGiven)
        assertFalse(controller.state.value.serviceRunning)
        assertEquals(2, platform.stopCalls)
        assertFalse(controller.state.value.activeSurfaces.isNotEmpty())
    }

    @Test
    fun controllerReportsStartFailureAndHonorsExternalStop() {
        val store = InMemoryKeyValueStore()
        val prefs = newPrefs(store)
        val platform = FakeOverlayPlatform(permission = true, running = false, failStart = true)
        val controller = OverlayController(prefs, platform)

        assertTrue(controller.setSurfaceEnabled(OverlaySurface.DynamicIsland, true, consentConfirmed = true))
        assertNotNull(controller.state.value.errorMessage)
        assertFalse(controller.state.value.serviceRunning)

        // Simulate notification Stop clearing toggles and stopping the service externally.
        prefs.overlayToggles = OverlayToggles()
        platform.running = false
        platform.failStart = false
        val startsBefore = platform.startCalls
        platform.notifyPreferencesChanged()
        assertFalse(controller.state.value.toggles.anyEnabled)
        assertFalse(controller.state.value.serviceRunning)
        assertEquals(startsBefore, platform.startCalls)

        // Positions flow through controller helpers.
        controller.setPosition(OverlaySurface.AssistiveTouch, OverlayPosition(OverlayEdge.Left, 40))
        assertEquals(OverlayEdge.Left, prefs.overlayAssistiveEdge)
        assertEquals(40, prefs.overlayAssistiveYPercent)
        assertEquals(40, controller.positionFor(OverlaySurface.AssistiveTouch).yFractionPercent)
    }

    @Test
    fun notificationBubbleSummarizesCountsWithoutContent() {
        val apps = listOf(
            OverlayAppTarget("com.a", ".MainA", "Alpha", 0uL, false),
            OverlayAppTarget("com.b", ".MainB", "Beta", 2uL, true),
            OverlayAppTarget("com.c", ".MainC", "Gamma", 0uL, false),
        )
        assertNull(NotificationBubblePolicy.summarize(emptyMap(), apps))
        assertNull(NotificationBubblePolicy.summarize(mapOf("com.a" to 0), apps))
        assertNull(NotificationBubblePolicy.summarize(mapOf("com.unknown" to 5), apps))

        val target = NotificationBubblePolicy.summarize(
            mapOf("com.a" to 2, "com.b" to 4, "com.unknown" to 7, "com.c" to 0),
            apps,
        )
        assertNotNull(target)
        target!!
        assertEquals("com.b", target.packageName)
        assertEquals(".MainB", target.activityName)
        assertEquals("Beta", target.label)
        assertEquals(2uL, target.userSerial)
        assertTrue(target.isArchived)
        assertEquals(4, target.count)
        assertEquals(6, target.totalCount)

        // Ties resolve alphabetically by package for deterministic UI.
        val tie = NotificationBubblePolicy.summarize(
            mapOf("com.b" to 3, "com.a" to 3),
            apps,
        )
        assertEquals("com.a", tie?.packageName)
        assertEquals(6, tie?.totalCount)
    }

    @Test
    fun dynamicIslandStateMappingRespectsListenerAndMediaGates() {
        assertEquals(0, DynamicIslandStateMapper.unreadCount(mapOf("com.a" to 2), listenerGranted = false))
        assertEquals(3, DynamicIslandStateMapper.unreadCount(mapOf("com.a" to 2, "com.b" to 1), listenerGranted = true))
        assertNull(DynamicIslandStateMapper.badgeText(0))
        assertEquals("7", DynamicIslandStateMapper.badgeText(7))
        assertEquals("99", DynamicIslandStateMapper.badgeText(99))
        assertEquals("99+", DynamicIslandStateMapper.badgeText(100))

        assertFalse(DynamicIslandStateMapper.mediaVisible(mediaEnabled = false, listenerGranted = true, hasActiveSession = true))
        assertFalse(DynamicIslandStateMapper.mediaVisible(mediaEnabled = true, listenerGranted = false, hasActiveSession = true))
        assertFalse(DynamicIslandStateMapper.mediaVisible(mediaEnabled = true, listenerGranted = true, hasActiveSession = false))
        assertTrue(DynamicIslandStateMapper.mediaVisible(mediaEnabled = true, listenerGranted = true, hasActiveSession = true))

        assertEquals(0, DynamicIslandStateMapper.batteryPercent(-1, 100))
        assertEquals(0, DynamicIslandStateMapper.batteryPercent(50, 0))
        assertEquals(50, DynamicIslandStateMapper.batteryPercent(50, 100))
        assertEquals(100, DynamicIslandStateMapper.batteryPercent(150, 100))
    }

    @Test
    fun overlayWindowSpecsAreNonFocusableWrapContentOverlays() {
        val island = OverlayWindowSpecs.island(topMarginPx = 24)
        assertEquals(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, island.type)
        assertEquals(WindowManager.LayoutParams.WRAP_CONTENT, island.width)
        assertEquals(WindowManager.LayoutParams.WRAP_CONTENT, island.height)
        assertEquals(24, island.y)
        assertTrue((island.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE) != 0)
        assertTrue((island.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL) != 0)
        assertTrue((island.flags and WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN) != 0)
        assertEquals(0, island.flags and WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        assertEquals(0, island.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)

        val draggable = OverlayWindowSpecs.draggable(x = 12, y = 34)
        assertEquals(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, draggable.type)
        assertEquals(WindowManager.LayoutParams.WRAP_CONTENT, draggable.width)
        assertEquals(WindowManager.LayoutParams.WRAP_CONTENT, draggable.height)
        assertEquals(12, draggable.x)
        assertEquals(34, draggable.y)
        assertTrue((draggable.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE) != 0)
        assertTrue((draggable.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL) != 0)
        assertEquals(0, draggable.flags and WindowManager.LayoutParams.FLAG_DIM_BEHIND)
    }

    @Test
    fun overlayCountingStaysActiveWhenLauncherBadgeModeIsOff() {
        NotificationDotService.resetCountingStateForTest()
        assertTrue(NotificationDotService.isCountingActiveForTest())

        NotificationDotService.setCountingEnabled(false)
        assertFalse(NotificationDotService.isCountingActiveForTest())

        NotificationDotService.setOverlayCountingEnabled(true)
        assertTrue(NotificationDotService.isCountingActiveForTest())

        // Turning launcher badges off again keeps overlay counting alive.
        NotificationDotService.setCountingEnabled(false)
        assertTrue(NotificationDotService.isCountingActiveForTest())

        NotificationDotService.setOverlayCountingEnabled(false)
        assertFalse(NotificationDotService.isCountingActiveForTest())
        assertTrue(NotificationDotService.activePackageCounts.value.isEmpty())
    }

    @Test
    fun assistiveActionsMapToLauncherActions() {
        assertEquals(LauncherAction.Search, SystemOverlayAction.Search.toLauncherAction())
        assertEquals(LauncherAction.ControlPanel, SystemOverlayAction.ControlPanel.toLauncherAction())
        assertEquals(LauncherAction.Notifications, SystemOverlayAction.Notifications.toLauncherAction())
        assertEquals(LauncherAction.Flashlight, SystemOverlayAction.Torch.toLauncherAction())
        assertEquals(LauncherAction.LockScreen, SystemOverlayAction.Lock.toLauncherAction())
        assertEquals(LauncherAction.Restart, SystemOverlayAction.Restart.toLauncherAction())
        assertEquals(
            GestureAction.Search,
            SystemOverlayAction.Search.toLauncherAction()?.let(LauncherActionDispatcher::toGestureAction),
        )
        assertNull(LauncherActionDispatcher.toGestureAction(LauncherAction.Restart))
    }
}
