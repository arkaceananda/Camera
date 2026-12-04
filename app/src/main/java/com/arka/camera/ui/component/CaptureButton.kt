package com.arka.camera.ui.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.LinearEasing
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.arka.camera.ui.theme.LocalCameraColors
import com.arka.camera.ui.theme.LocalCameraShapes

/**
 * iOS-style circular shutter button.
 *
 * - Idle: large white circle with a thin inner ring.
 * - Recording: red pulse animation around the button plus a red dot in the centre.
 *
 * [onCapture] fires on tap. [recording] toggles the recording visual state.
 */
@Composable
fun CaptureButton(
    onCapture: () -> Unit,
    recording: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCameraColors.current
    val shapes = LocalCameraShapes.current
    val pulse by animateFloatAsState(
        targetValue = if (recording) 1f else 0f,
        animationSpec = tween(
            durationMillis = 1200,
            easing = LinearEasing,
        ),
    )

    val isPressed = mutableStateOf(false)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .height(96.dp),
        contentAlignment = Alignment.BottomCenter,
    ) {
        // Outer recording pulse ring.
        if (recording && pulse > 0) {
            Canvas(
                modifier = Modifier
                    .width(76.dp + 24.dp * pulse)
                    .height(76.dp + 24.dp * pulse)
                    .align(Alignment.Center),
                onDraw = {
                    val center = size.center
                    val radius = size.minDimension / 2
                    val alpha = (0.6f * (1 - pulse)).coerceIn(0f, 1f)
                    drawCircle(
                        color = colors.recordRed.copy(alpha = alpha),
                        center = center,
                        radius = radius,
                        style = Stroke(width = 6.dp.toPx()),
                    )
                },
            )
        }

        // Shutter button.
        Box(
            modifier = Modifier
                .width(74.dp)
                .height(74.dp)
                .background(
                    if (isPressed.value) colors.surfaceBright else colors.accent,
                    shape = shapes.full,
                )
                .border(
                    if (recording) 4.dp else 2.dp,
                    if (recording) colors.recordRed else colors.border,
                    shape = shapes.full,
                )
                .clickable(
                    onClick = {
                        isPressed.value = true
                        onCapture()
                        isPressed.value = false
                    },
                    onClickLabel = "Capture motion photo",
                    enabled = !recording,
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (recording) {
                Canvas(
                    modifier = Modifier
                        .width(22.dp)
                        .height(22.dp)
                        .align(Alignment.Center),
                    onDraw = {
                        drawCircle(
                            color = colors.recordRed,
                            center = size.center,
                            radius = 11.dp.toPx(),
                            style = Fill,
                        )
                    },
                )
            } else {
                Canvas(
                    modifier = Modifier
                        .width(56.dp)
                        .height(56.dp)
                        .align(Alignment.Center),
                    onDraw = {
                        val center = size.center
                        val radius = (size.minDimension / 2) - 2.dp.toPx()
                        drawCircle(
                            color = colors.border,
                            center = center,
                            radius = radius,
                            style = Stroke(width = 2.dp.toPx()),
                        )
                    },
                )
            }
        }
    }
}
