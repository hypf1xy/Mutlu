package com.hafif.launcher.platform

import android.content.Context
import android.content.Intent
import android.os.Process
import java.util.concurrent.atomic.AtomicBoolean

private val restartInProgress = AtomicBoolean(false)

/**
 * Safely decides whether a launcher restart request should proceed.
 * Prevents duplicate or looping restarts within the same process invocation.
 */
internal fun shouldExecuteRestart(
    hasFlag: Boolean,
    onSet: () -> Boolean,
): Boolean = !hasFlag && onSet()

/**
 * Flushes shared preferences synchronously and cleanly relaunches the launcher task
 * without requiring any extra permissions or background receivers.
 */
fun restartLauncher(
    context: Context,
    killProcessAfterLaunch: Boolean = false,
) {
    if (!shouldExecuteRestart(restartInProgress.get()) { restartInProgress.compareAndSet(false, true) }) {
        return
    }
    try {
        context.getSharedPreferences("launcher_ui_prefs", Context.MODE_PRIVATE)
            .edit()
            .commit()

        val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?.apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TASK or
                        Intent.FLAG_ACTIVITY_NO_ANIMATION,
                )
            } ?: Intent().apply {
                action = Intent.ACTION_MAIN
                addCategory(Intent.CATEGORY_HOME)
                setPackage(context.packageName)
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TASK or
                        Intent.FLAG_ACTIVITY_NO_ANIMATION,
                )
            }

        context.startActivity(launchIntent)
        if (killProcessAfterLaunch) {
            Process.killProcess(Process.myPid())
        }
    } catch (_: RuntimeException) {
        restartInProgress.set(false)
    }
}

/** Test-only helper to clear the in-process guard. */
internal fun resetRestartGuardForTest() {
    restartInProgress.set(false)
}
