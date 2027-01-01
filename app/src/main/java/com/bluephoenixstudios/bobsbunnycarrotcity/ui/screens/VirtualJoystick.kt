package com.bluephoenixstudios.bobsbunnycarrotcity.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.atan2
import kotlin.math.sqrt

data class JoystickOutput(val left: Boolean, val right: Boolean, val burrow: Boolean)

data class FourWayJoystickOutput(val left: Boolean, val right: Boolean, val up: Boolean, val down: Boolean)

private val JOYSTICK_IDLE = JoystickOutput(left = false, right = false, burrow = false)

private val FOUR_WAY_IDLE = FourWayJoystickOutput(left = false, right = false, up = false, down = false)

private const val DEAD_ZONE_FRACTION = 0.18f

internal fun resolveJoystickOutput(dx: Float, dy: Float, radius: Float): JoystickOutput {
    val dist = sqrt(dx * dx + dy * dy)
    if (dist < radius * DEAD_ZONE_FRACTION) return JOYSTICK_IDLE

    val angle = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
    // angle: 0=right, 90=down, -90=up, ±180=left
    val left = angle > 112f || angle < -112f
    val right = angle > -68f && angle < 68f
    val burrow = angle >= 45f && angle <= 135f
    return JoystickOutput(left = left, right = right, burrow = burrow)
}

internal fun resolveFourWayJoystickOutput(dx: Float, dy: Float, radius: Float): FourWayJoystickOutput {
    val dist = sqrt(dx * dx + dy * dy)
    if (dist < radius * DEAD_ZONE_FRACTION) return FOUR_WAY_IDLE

    val angle = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
    val left = angle > 112.5f || angle < -112.5f
    val right = angle > -67.5f && angle < 67.5f
    val down = angle > 22.5f && angle < 157.5f
    val up = angle < -22.5f && angle > -157.5f
    return FourWayJoystickOutput(left = left, right = right, up = up, down = down)
}

@Composable
internal fun VirtualJoystick(
    outerSize: Dp,
    onOutputChanged: (JoystickOutput) -> Unit,
    modifier: Modifier = Modifier
) {
    val currentCallback by rememberUpdatedState(onOutputChanged)
    var rawOffset by remember { mutableStateOf(Offset.Zero) }
    var thumbOffset by remember { mutableStateOf(Offset.Zero) }
    var lastOutput by remember { mutableStateOf(JOYSTICK_IDLE) }
    var dragging by remember { mutableStateOf(false) }

    fun emit(output: JoystickOutput) {
        if (output != lastOutput) {
            lastOutput = output
            currentCallback(output)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            emit(JOYSTICK_IDLE)
        }
    }

    val outerPx = outerSize.value
    val maxThumbRadius = outerPx / 2f * 0.72f
    val knobRadius = outerPx / 2f * 0.38f

    Box(
        modifier = modifier
            .size(outerSize)
            .testTag("gameplay_joystick")
            .clip(CircleShape)
            .background(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0x44263238),
                        Color(0xAA263238)
                    )
                )
            )
            .border(3.dp, Color(0xBBFFFFFF), CircleShape)
            .semantics { contentDescription = "Movement joystick" }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = {
                        dragging = true
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        val newX = rawOffset.x + dragAmount.x
                        val newY = rawOffset.y + dragAmount.y
                        rawOffset = Offset(newX, newY)
                        val dist = sqrt(newX * newX + newY * newY)
                        val maxPx = maxThumbRadius * (size.width / outerPx)
                        thumbOffset = if (dist > maxPx) {
                            val scale = maxPx / dist
                            Offset(newX * scale, newY * scale)
                        } else {
                            Offset(newX, newY)
                        }
                        val radiusPx = size.width / 2f
                        emit(resolveJoystickOutput(rawOffset.x, rawOffset.y, radiusPx))
                    },
                    onDragEnd = {
                        dragging = false
                        rawOffset = Offset.Zero
                        thumbOffset = Offset.Zero
                        emit(JOYSTICK_IDLE)
                    },
                    onDragCancel = {
                        dragging = false
                        rawOffset = Offset.Zero
                        thumbOffset = Offset.Zero
                        emit(JOYSTICK_IDLE)
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(outerSize)) {
            val center = Offset(size.width / 2f, size.height / 2f)

            // Crosshair guide lines
            val guideColor = Color.White.copy(alpha = 0.15f)
            val guideStroke = Stroke(width = 1.5f)
            drawLine(guideColor, Offset(center.x, center.y - size.height * 0.3f), Offset(center.x, center.y + size.height * 0.3f), strokeWidth = guideStroke.width)
            drawLine(guideColor, Offset(center.x - size.width * 0.3f, center.y), Offset(center.x + size.width * 0.3f, center.y), strokeWidth = guideStroke.width)

            // Dead zone ring
            val deadZoneR = size.width / 2f * DEAD_ZONE_FRACTION
            drawCircle(Color.White.copy(alpha = 0.08f), deadZoneR, center, style = Stroke(1f))

            // Draggable knob
            val knobCenter = Offset(center.x + thumbOffset.x, center.y + thumbOffset.y)
            val knobR = knobRadius * (size.width / outerPx)

            // Knob shadow
            drawCircle(Color.Black.copy(alpha = 0.3f), knobR + 2f, knobCenter)

            // Knob fill
            drawCircle(
                brush = Brush.radialGradient(
                    colors = if (dragging) {
                        listOf(Color(0xFFFFD700), Color(0xFFFF8F00))
                    } else {
                        listOf(Color(0xDDFFFFFF), Color(0xAA90A4AE))
                    },
                    center = knobCenter,
                    radius = knobR
                ),
                radius = knobR,
                center = knobCenter
            )

            // Knob border
            drawCircle(
                color = if (dragging) Color(0xFF111111) else Color.White.copy(alpha = 0.6f),
                radius = knobR,
                center = knobCenter,
                style = Stroke(2.5f)
            )

            // Glint
            val glintCenter = Offset(knobCenter.x - knobR * 0.25f, knobCenter.y - knobR * 0.3f)
            drawCircle(Color.White.copy(alpha = if (dragging) 0.5f else 0.3f), knobR * 0.22f, glintCenter)
        }
    }
}

@Composable
internal fun VirtualJoystick4Way(
    outerSize: Dp,
    onOutputChanged: (FourWayJoystickOutput) -> Unit,
    modifier: Modifier = Modifier
) {
    val currentCallback by rememberUpdatedState(onOutputChanged)
    var rawOffset by remember { mutableStateOf(Offset.Zero) }
    var thumbOffset by remember { mutableStateOf(Offset.Zero) }
    var lastOutput by remember { mutableStateOf(FOUR_WAY_IDLE) }
    var dragging by remember { mutableStateOf(false) }

    fun emit(output: FourWayJoystickOutput) {
        if (output != lastOutput) {
            lastOutput = output
            currentCallback(output)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            emit(FOUR_WAY_IDLE)
        }
    }

    val outerPx = outerSize.value
    val maxThumbRadius = outerPx / 2f * 0.72f
    val knobRadius = outerPx / 2f * 0.38f

    Box(
        modifier = modifier
            .size(outerSize)
            .testTag("city_joystick")
            .clip(CircleShape)
            .background(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0x44263238),
                        Color(0xAA263238)
                    )
                )
            )
            .border(3.dp, Color(0xBBFFFFFF), CircleShape)
            .semantics { contentDescription = "Movement joystick" }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = {
                        dragging = true
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        val newX = rawOffset.x + dragAmount.x
                        val newY = rawOffset.y + dragAmount.y
                        rawOffset = Offset(newX, newY)
                        val dist = sqrt(newX * newX + newY * newY)
                        val maxPx = maxThumbRadius * (size.width / outerPx)
                        thumbOffset = if (dist > maxPx) {
                            val scale = maxPx / dist
                            Offset(newX * scale, newY * scale)
                        } else {
                            Offset(newX, newY)
                        }
                        val radiusPx = size.width / 2f
                        emit(resolveFourWayJoystickOutput(rawOffset.x, rawOffset.y, radiusPx))
                    },
                    onDragEnd = {
                        dragging = false
                        rawOffset = Offset.Zero
                        thumbOffset = Offset.Zero
                        emit(FOUR_WAY_IDLE)
                    },
                    onDragCancel = {
                        dragging = false
                        rawOffset = Offset.Zero
                        thumbOffset = Offset.Zero
                        emit(FOUR_WAY_IDLE)
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(outerSize)) {
            val center = Offset(size.width / 2f, size.height / 2f)

            val guideColor = Color.White.copy(alpha = 0.15f)
            val guideStroke = Stroke(width = 1.5f)
            drawLine(guideColor, Offset(center.x, center.y - size.height * 0.3f), Offset(center.x, center.y + size.height * 0.3f), strokeWidth = guideStroke.width)
            drawLine(guideColor, Offset(center.x - size.width * 0.3f, center.y), Offset(center.x + size.width * 0.3f, center.y), strokeWidth = guideStroke.width)

            val deadZoneR = size.width / 2f * DEAD_ZONE_FRACTION
            drawCircle(Color.White.copy(alpha = 0.08f), deadZoneR, center, style = Stroke(1f))

            val knobCenter = Offset(center.x + thumbOffset.x, center.y + thumbOffset.y)
            val knobR = knobRadius * (size.width / outerPx)

            drawCircle(Color.Black.copy(alpha = 0.3f), knobR + 2f, knobCenter)

            drawCircle(
                brush = Brush.radialGradient(
                    colors = if (dragging) {
                        listOf(Color(0xFFFFD700), Color(0xFFFF8F00))
                    } else {
                        listOf(Color(0xDDFFFFFF), Color(0xAA90A4AE))
                    },
                    center = knobCenter,
                    radius = knobR
                ),
                radius = knobR,
                center = knobCenter
            )

            drawCircle(
                color = if (dragging) Color(0xFF111111) else Color.White.copy(alpha = 0.6f),
                radius = knobR,
                center = knobCenter,
                style = Stroke(2.5f)
            )

            val glintCenter = Offset(knobCenter.x - knobR * 0.25f, knobCenter.y - knobR * 0.3f)
            drawCircle(Color.White.copy(alpha = if (dragging) 0.5f else 0.3f), knobR * 0.22f, glintCenter)
        }
    }
}
