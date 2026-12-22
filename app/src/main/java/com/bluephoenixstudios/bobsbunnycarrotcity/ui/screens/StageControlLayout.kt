package com.bluephoenixstudios.bobsbunnycarrotcity.ui.screens

internal data class StageControlMetrics(val buttonDp: Float, val gapDp: Float, val stack: Boolean)

/** Width excludes system insets and outer padding. Maintain 48 dp actions and
 * an actual 8 dp gap between opposing clusters, or use two separate rows. */
internal fun stageControlLayout(availableDp: Float): StageControlMetrics {
    val width = if (availableDp.isFinite()) availableDp.coerceAtLeast(0f) else 0f
    val gap = if (width >= 396f) 10f else 4f
    val fit = (width - 4f * gap - 8f) / 6f
    return if (fit >= 48f) StageControlMetrics(fit.coerceAtMost(58f), gap, false)
    else StageControlMetrics(((width - 2f * gap) / 3f).coerceIn(48f, 58f), gap, true)
}
