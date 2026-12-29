package com.hafif.launcher.platform

import android.content.Context
import android.content.Intent
import com.hafif.launcher.MainActivity
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap

/** Generic launcher-scoped actions that can be requested by explicit intents without flavor coupling. */
enum class LauncherAction {
    Search,
    ControlPanel,
    Notifications,
    LockScreen,
    Flashlight,
    Restart,
}

object LauncherActionDispatcher {
    const val ACTION_DISPATCH = "com.hafif.launcher.action.LAUNCHER_ACTION"
    const val EXTRA_ACTION = "launcher_action"
    private const val EXTRA_TOKEN = "launcher_action_token"
    private const val MAX_PENDING_TOKENS = 32

    private val random = SecureRandom()
    private val issuedTokens = ConcurrentHashMap<String, LauncherAction>()

    fun toWireName(action: LauncherAction): String = action.name

    fun fromWireName(raw: String?): LauncherAction? =
        LauncherAction.entries.firstOrNull { it.name == raw }

    fun toGestureAction(action: LauncherAction): GestureAction? = when (action) {
        LauncherAction.Search -> GestureAction.Search
        LauncherAction.ControlPanel -> GestureAction.ControlPanel
        LauncherAction.Notifications -> GestureAction.Notifications
        LauncherAction.LockScreen -> GestureAction.LockScreen
        LauncherAction.Flashlight -> GestureAction.Flashlight
        LauncherAction.Restart -> null
    }

    /**
     * Issues a single-use in-process token so the exported launcher activity only accepts
     * action intents created by this app's own overlay service.
     */
    internal fun issueToken(action: LauncherAction): String {
        if (issuedTokens.size >= MAX_PENDING_TOKENS) issuedTokens.clear()
        val bytes = ByteArray(24)
        random.nextBytes(bytes)
        val token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
        issuedTokens[token] = action
        return token
    }

    fun createIntent(context: Context, action: LauncherAction): Intent =
        Intent(context, MainActivity::class.java).apply {
            this.action = ACTION_DISPATCH
            putExtra(EXTRA_ACTION, toWireName(action))
            putExtra(EXTRA_TOKEN, issueToken(action))
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }

    fun resolve(action: String?, rawExtra: String?): LauncherAction? =
        if (action == ACTION_DISPATCH) fromWireName(rawExtra) else null

    internal fun consume(action: String?, rawExtra: String?, token: String?): LauncherAction? {
        val resolved = resolve(action, rawExtra) ?: return null
        if (token.isNullOrBlank()) return null
        val expected = issuedTokens.remove(token) ?: return null
        return resolved.takeIf { it == expected }
    }

    fun parse(intent: Intent?): LauncherAction? =
        consume(
            intent?.action,
            intent?.getStringExtra(EXTRA_ACTION),
            intent?.getStringExtra(EXTRA_TOKEN),
        )

    fun markConsumed(intent: Intent?) {
        intent?.removeExtra(EXTRA_ACTION)
        intent?.removeExtra(EXTRA_TOKEN)
        intent?.action = null
    }
}
