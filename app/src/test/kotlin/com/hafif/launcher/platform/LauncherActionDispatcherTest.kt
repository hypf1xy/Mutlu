package com.hafif.launcher.platform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LauncherActionDispatcherTest {

    @Test
    fun wireNamesRoundTripForEveryAction() {
        val names = LauncherAction.entries.map { action ->
            val wire = LauncherActionDispatcher.toWireName(action)
            assertEquals(action, LauncherActionDispatcher.fromWireName(wire))
            wire
        }
        assertEquals(LauncherAction.entries.size, names.toSet().size)
    }

    @Test
    fun unknownWireNamesAndWrongActionsAreRejected() {
        assertNull(LauncherActionDispatcher.fromWireName("Unknown"))
        assertNull(LauncherActionDispatcher.fromWireName(null))
        assertNull(LauncherActionDispatcher.resolve(LauncherActionDispatcher.ACTION_DISPATCH, "Unknown"))
        assertNull(LauncherActionDispatcher.resolve("android.intent.action.MAIN", "Search"))
        assertEquals(
            LauncherAction.Search,
            LauncherActionDispatcher.resolve(LauncherActionDispatcher.ACTION_DISPATCH, "Search"),
        )
    }

    @Test
    fun issuedTokensAreSingleUseAndRejectForgedActions() {
        val searchToken = LauncherActionDispatcher.issueToken(LauncherAction.Search)
        assertNull(
            LauncherActionDispatcher.consume(
                LauncherActionDispatcher.ACTION_DISPATCH,
                "LockScreen",
                searchToken,
            ),
        )
        // Mismatched use consumes the token so replay cannot retry the original action.
        assertNull(
            LauncherActionDispatcher.consume(
                LauncherActionDispatcher.ACTION_DISPATCH,
                "Search",
                searchToken,
            ),
        )

        val validToken = LauncherActionDispatcher.issueToken(LauncherAction.Search)
        assertEquals(
            LauncherAction.Search,
            LauncherActionDispatcher.consume(
                LauncherActionDispatcher.ACTION_DISPATCH,
                "Search",
                validToken,
            ),
        )
        assertNull(
            LauncherActionDispatcher.consume(
                LauncherActionDispatcher.ACTION_DISPATCH,
                "Search",
                validToken,
            ),
        )
        assertNull(LauncherActionDispatcher.consume(LauncherActionDispatcher.ACTION_DISPATCH, "Search", "forged"))
        assertNull(LauncherActionDispatcher.consume(LauncherActionDispatcher.ACTION_DISPATCH, "Search", null))
    }

    @Test
    fun launcherActionsMapToExistingGestureHandlers() {
        assertEquals(GestureAction.Search, LauncherActionDispatcher.toGestureAction(LauncherAction.Search))
        assertEquals(GestureAction.ControlPanel, LauncherActionDispatcher.toGestureAction(LauncherAction.ControlPanel))
        assertEquals(
            GestureAction.Notifications,
            LauncherActionDispatcher.toGestureAction(LauncherAction.Notifications),
        )
        assertEquals(GestureAction.LockScreen, LauncherActionDispatcher.toGestureAction(LauncherAction.LockScreen))
        assertEquals(GestureAction.Flashlight, LauncherActionDispatcher.toGestureAction(LauncherAction.Flashlight))
        assertNull(LauncherActionDispatcher.toGestureAction(LauncherAction.Restart))
    }

    @Test
    fun everyNonRestartActionHasAGestureHandler() {
        val unmapped = LauncherAction.entries.filter { action ->
            action != LauncherAction.Restart && LauncherActionDispatcher.toGestureAction(action) == null
        }
        assertTrue(unmapped.isEmpty())
    }
}
