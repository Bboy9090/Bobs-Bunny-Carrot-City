package com.bluephoenixstudios.bobsbunnycarrotcity.ui.screens

internal data class StageControlMetrics(val buttonDp: Float, val gapDp: Float, val stack: Boolean)

/** Width excludes system insets and outer padding. The left cluster is a single
 * joystick (~2.2× button width, clamped 96–140 dp) and the right cluster has
 * 3 action buttons. Stack when they cannot sit side by side. */
internal fun stageControlLayout(availableDp: Float): StageControlMetrics {
    val width = if (availableDp.isFinite()) availableDp.coerceAtLeast(0f) else 0f
    val gap = if (width >= 396f) 10f else 4f
    // joystick ≈ 2.2 × button, 3 action buttons, 2 action gaps, 1 cluster gap
    val fit = (width - 2f * gap - 8f) / 5.2f
    return if (fit >= 48f && width >= 320f) StageControlMetrics(fit.coerceAtMost(58f), gap, false)
    else StageControlMetrics(((width - 2f * gap) / 3f).coerceIn(48f, 58f), gap, true)
}
