package com.hafif.launcher.extended.overlay

import kotlin.math.roundToInt

internal enum class OverlaySurface {
    DynamicIsland,
    AssistiveTouch,
    NotificationBubble,
}

internal enum class OverlayEdge {
    Left,
    Right;

    fun storageValue(): String = if (this == Left) "left" else "right"

    companion object {
        fun fromStorage(raw: String?): OverlayEdge =
            if (raw.equals("left", ignoreCase = true)) Left else Right
    }
}

internal data class OverlayToggles(
    val dynamicIsland: Boolean = false,
    val assistiveTouch: Boolean = false,
    val notificationBubble: Boolean = false,
) {
    val anyEnabled: Boolean get() = dynamicIsland || assistiveTouch || notificationBubble

    fun isEnabled(surface: OverlaySurface): Boolean = when (surface) {
        OverlaySurface.DynamicIsland -> dynamicIsland
        OverlaySurface.AssistiveTouch -> assistiveTouch
        OverlaySurface.NotificationBubble -> notificationBubble
    }

    fun with(surface: OverlaySurface, enabled: Boolean): OverlayToggles = when (surface) {
        OverlaySurface.DynamicIsland -> copy(dynamicIsland = enabled)
        OverlaySurface.AssistiveTouch -> copy(assistiveTouch = enabled)
        OverlaySurface.NotificationBubble -> copy(notificationBubble = enabled)
    }

    fun enabledSurfaces(): Set<OverlaySurface> = buildSet {
        if (dynamicIsland) add(OverlaySurface.DynamicIsland)
        if (assistiveTouch) add(OverlaySurface.AssistiveTouch)
        if (notificationBubble) add(OverlaySurface.NotificationBubble)
    }
}

internal data class OverlayPosition(
    val edge: OverlayEdge = OverlayEdge.Right,
    val yFractionPercent: Int = OverlayGeometry.DEFAULT_Y_PERCENT,
)

internal object OverlayPolicy {
    fun activeSurfaces(
        toggles: OverlayToggles,
        consentGiven: Boolean,
        hasOverlayPermission: Boolean,
    ): Set<OverlaySurface> =
        if (!consentGiven || !hasOverlayPermission) emptySet() else toggles.enabledSurfaces()

    fun canStartService(
        toggles: OverlayToggles,
        consentGiven: Boolean,
        hasOverlayPermission: Boolean,
    ): Boolean = activeSurfaces(toggles, consentGiven, hasOverlayPermission).isNotEmpty()

    fun shouldShowPermissionRequired(
        toggles: OverlayToggles,
        consentGiven: Boolean,
        hasOverlayPermission: Boolean,
    ): Boolean = consentGiven && toggles.anyEnabled && !hasOverlayPermission

    fun bootRestoreEligible(
        toggles: OverlayToggles,
        consentGiven: Boolean,
        hasOverlayPermission: Boolean,
    ): Boolean = canStartService(toggles, consentGiven, hasOverlayPermission)

    fun stopResetsToggles(): OverlayToggles = OverlayToggles()

    /** Permission revocation clears active windows but keeps the user's desired toggles. */
    fun onPermissionRevoked(toggles: OverlayToggles): OverlayToggles = toggles
}

internal enum class OverlayServiceCommand {
    Start,
    Stop,
}

internal object OverlayServicePolicy {
    const val ACTION_START = "com.hafif.launcher.extended.overlay.START"
    const val ACTION_STOP = "com.hafif.launcher.extended.overlay.STOP"

    fun parseCommand(action: String?): OverlayServiceCommand =
        if (action == ACTION_STOP) OverlayServiceCommand.Stop else OverlayServiceCommand.Start

    fun shouldRun(active: Set<OverlaySurface>, hasPermission: Boolean): Boolean =
        active.isNotEmpty() && hasPermission

    fun orderedSurfaces(active: Set<OverlaySurface>): List<OverlaySurface> =
        OverlaySurface.entries.filter { it in active }

    fun notificationSummary(
        active: Set<OverlaySurface>,
        labelFor: (OverlaySurface) -> String,
    ): String = orderedSurfaces(active).joinToString(", ") { labelFor(it) }

    fun stopResetsToggles(): OverlayToggles = OverlayToggles()
}

internal object OverlayGeometry {
    const val MIN_Y_PERCENT = 12
    const val MAX_Y_PERCENT = 85
    const val DEFAULT_Y_PERCENT = 55
    const val DEFAULT_BUBBLE_Y_PERCENT = 30

    fun clampYPercent(percent: Int): Int = percent.coerceIn(MIN_Y_PERCENT, MAX_Y_PERCENT)

    fun sanitize(position: OverlayPosition): OverlayPosition =
        position.copy(yFractionPercent = clampYPercent(position.yFractionPercent))

    fun snapEdge(centerX: Float, containerWidth: Float): OverlayEdge =
        if (centerX >= containerWidth * 0.5f) OverlayEdge.Right else OverlayEdge.Left

    fun snapPosition(
        centerX: Float,
        centerY: Float,
        containerWidth: Float,
        containerHeight: Float,
    ): OverlayPosition {
        val edge = snapEdge(centerX, containerWidth)
        val rawPercent = if (containerHeight <= 0f) {
            DEFAULT_Y_PERCENT
        } else {
            ((centerY / containerHeight) * 100f).roundToInt()
        }
        return OverlayPosition(edge = edge, yFractionPercent = clampYPercent(rawPercent))
    }

    fun xForEdge(
        edge: OverlayEdge,
        containerWidth: Int,
        viewWidth: Int,
        marginPx: Int,
    ): Int {
        val safeMargin = marginPx.coerceAtLeast(0)
        val maxX = (containerWidth - viewWidth - safeMargin).coerceAtLeast(safeMargin)
        return if (edge == OverlayEdge.Right) maxX else safeMargin
    }

    fun yForPercent(
        percent: Int,
        containerHeight: Int,
        viewHeight: Int,
        marginPx: Int = 0,
    ): Int {
        if (containerHeight <= 0) return 0
        val center = containerHeight * clampYPercent(percent) / 100f
        val minY = marginPx.coerceAtLeast(0)
        val maxY = (containerHeight - viewHeight - minY).coerceAtLeast(minY)
        return (center - viewHeight * 0.5f).roundToInt().coerceIn(minY, maxY)
    }

    fun clampWindowX(x: Int, containerWidth: Int, viewWidth: Int): Int =
        x.coerceIn(0, (containerWidth - viewWidth).coerceAtLeast(0))

    fun clampWindowY(y: Int, containerHeight: Int, viewHeight: Int): Int =
        y.coerceIn(0, (containerHeight - viewHeight).coerceAtLeast(0))

    fun panelPosition(
        buttonX: Int,
        buttonY: Int,
        buttonSize: Int,
        panelWidth: Int,
        panelHeight: Int,
        containerWidth: Int,
        containerHeight: Int,
        edge: OverlayEdge,
        gap: Int,
        margin: Int,
    ): Pair<Int, Int> {
        val rawX = if (edge == OverlayEdge.Right) {
            buttonX - panelWidth - gap
        } else {
            buttonX + buttonSize + gap
        }
        val x = clampWindowX(rawX, containerWidth, panelWidth)
        val centeredY = buttonY + buttonSize / 2 - panelHeight / 2
        val maxY = (containerHeight - panelHeight - margin).coerceAtLeast(margin)
        val y = centeredY.coerceIn(margin.coerceAtLeast(0), maxY)
        return x to y
    }
}
