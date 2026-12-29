package com.hafif.launcher.extended.overlay

import android.content.Context
import android.graphics.PixelFormat
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner

internal data class OverlayWindowSpec(
    val type: Int,
    val flags: Int,
    val format: Int,
    val gravity: Int,
    val width: Int,
    val height: Int,
    val x: Int,
    val y: Int,
)

internal object OverlayWindowSpecs {
    fun overlayFlags(): Int =
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN

    fun island(topMarginPx: Int = 0): OverlayWindowSpec = OverlayWindowSpec(
        type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        flags = overlayFlags(),
        format = PixelFormat.TRANSLUCENT,
        gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL,
        width = WindowManager.LayoutParams.WRAP_CONTENT,
        height = WindowManager.LayoutParams.WRAP_CONTENT,
        x = 0,
        y = topMarginPx,
    )

    fun draggable(x: Int, y: Int): OverlayWindowSpec = OverlayWindowSpec(
        type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        flags = overlayFlags(),
        format = PixelFormat.TRANSLUCENT,
        gravity = Gravity.TOP or Gravity.START,
        width = WindowManager.LayoutParams.WRAP_CONTENT,
        height = WindowManager.LayoutParams.WRAP_CONTENT,
        x = x,
        y = y,
    )
}

/**
 * Minimal LifecycleOwner/SavedStateRegistryOwner for Compose inside an overlay window
 * owned by a Service rather than an Activity. Uses existing lifecycle/savedstate APIs.
 */
internal class OverlayComposeHost(
    private val context: Context,
) : LifecycleOwner, SavedStateRegistryOwner {
    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateRegistryController = SavedStateRegistryController.create(this)
    private var destroyed = false

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val savedStateRegistry: SavedStateRegistry get() = savedStateRegistryController.savedStateRegistry

    fun createView(content: @Composable () -> Unit): ComposeView {
        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.currentState = Lifecycle.State.CREATED
        lifecycleRegistry.currentState = Lifecycle.State.STARTED
        lifecycleRegistry.currentState = Lifecycle.State.RESUMED
        val view = ComposeView(context)
        view.setViewTreeLifecycleOwner(this)
        view.setViewTreeSavedStateRegistryOwner(this)
        view.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
        view.setContent(content)
        return view
    }

    fun destroy() {
        if (destroyed) return
        destroyed = true
        lifecycleRegistry.currentState = Lifecycle.State.DESTROYED
    }
}

internal class OverlayWindowHost(
    context: Context,
) {
    private val appContext = context.applicationContext
    private val windowManager: WindowManager? =
        appContext.getSystemService(Context.WINDOW_SERVICE) as? WindowManager

    private data class AttachedWindow(
        val view: ComposeView,
        val host: OverlayComposeHost,
        val params: WindowManager.LayoutParams,
    )

    private val attached = HashMap<String, AttachedWindow>()

    fun hasPermission(): Boolean =
        runCatching { Settings.canDrawOverlays(appContext) }.getOrDefault(false)

    fun isAttached(key: String): Boolean = attached.containsKey(key)

    /**
     * Adds the window if missing; if it already exists, keeps its composition alive and only
     * applies layout-parameter changes. This prevents recomposition/state resets on each sync.
     */
    fun addOrUpdate(
        key: String,
        spec: OverlayWindowSpec,
        content: @Composable () -> Unit,
    ): Boolean {
        if (!hasPermission()) {
            remove(key)
            return false
        }
        val wm = windowManager ?: return false
        val existing = attached[key]
        if (existing != null) {
            val changed = applySpec(existing.params, spec)
            if (!changed) return true
            return try {
                wm.updateViewLayout(existing.view, existing.params)
                true
            } catch (_: SecurityException) {
                remove(key)
                false
            } catch (_: WindowManager.BadTokenException) {
                remove(key)
                false
            } catch (_: IllegalArgumentException) {
                remove(key)
                false
            } catch (_: RuntimeException) {
                remove(key)
                false
            }
        }
        val host = OverlayComposeHost(appContext)
        val view = try {
            host.createView(content)
        } catch (_: RuntimeException) {
            host.destroy()
            return false
        }
        val params = spec.toLayoutParams()
        return try {
            wm.addView(view, params)
            attached[key] = AttachedWindow(view, host, params)
            true
        } catch (_: SecurityException) {
            host.destroy()
            false
        } catch (_: WindowManager.BadTokenException) {
            host.destroy()
            false
        } catch (_: IllegalArgumentException) {
            host.destroy()
            false
        } catch (_: RuntimeException) {
            runCatching { wm.removeView(view) }
            host.destroy()
            false
        }
    }

    fun updatePosition(key: String, x: Int, y: Int): Boolean {
        if (!hasPermission()) {
            remove(key)
            return false
        }
        val window = attached[key] ?: return false
        val wm = windowManager ?: return false
        if (window.params.x == x && window.params.y == y) return true
        window.params.x = x
        window.params.y = y
        return try {
            wm.updateViewLayout(window.view, window.params)
            true
        } catch (_: SecurityException) {
            remove(key)
            false
        } catch (_: WindowManager.BadTokenException) {
            remove(key)
            false
        } catch (_: IllegalArgumentException) {
            remove(key)
            false
        } catch (_: RuntimeException) {
            remove(key)
            false
        }
    }

    fun sizeOf(key: String): Pair<Int, Int>? {
        val view = attached[key]?.view ?: return null
        return view.width to view.height
    }

    fun afterFirstLayout(key: String, onMeasured: (width: Int, height: Int) -> Unit) {
        val view = attached[key]?.view ?: return
        view.viewTreeObserver.addOnGlobalLayoutListener(
            object : android.view.ViewTreeObserver.OnGlobalLayoutListener {
                override fun onGlobalLayout() {
                    if (!view.viewTreeObserver.isAlive) return
                    view.viewTreeObserver.removeOnGlobalLayoutListener(this)
                    val width = view.width
                    val height = view.height
                    if (width > 0 && height > 0) onMeasured(width, height)
                }
            },
        )
    }

    fun remove(key: String) {
        val window = attached.remove(key) ?: return
        val wm = windowManager
        if (wm != null) {
            runCatching { wm.removeView(window.view) }
        }
        window.host.destroy()
    }

    fun removeAll() {
        attached.keys.toList().forEach(::remove)
    }

    private fun applySpec(params: WindowManager.LayoutParams, spec: OverlayWindowSpec): Boolean {
        var changed = false
        if (params.type != spec.type) { params.type = spec.type; changed = true }
        if (params.flags != spec.flags) { params.flags = spec.flags; changed = true }
        if (params.format != spec.format) { params.format = spec.format; changed = true }
        if (params.gravity != spec.gravity) { params.gravity = spec.gravity; changed = true }
        if (params.width != spec.width) { params.width = spec.width; changed = true }
        if (params.height != spec.height) { params.height = spec.height; changed = true }
        if (params.x != spec.x) { params.x = spec.x; changed = true }
        if (params.y != spec.y) { params.y = spec.y; changed = true }
        return changed
    }

    private fun OverlayWindowSpec.toLayoutParams(): WindowManager.LayoutParams =
        WindowManager.LayoutParams().apply {
            type = this@toLayoutParams.type
            flags = this@toLayoutParams.flags
            format = this@toLayoutParams.format
            gravity = this@toLayoutParams.gravity
            width = this@toLayoutParams.width
            height = this@toLayoutParams.height
            x = this@toLayoutParams.x
            y = this@toLayoutParams.y
        }
}
