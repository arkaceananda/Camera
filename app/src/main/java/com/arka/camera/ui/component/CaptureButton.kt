package com.arka.camera.ui.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.arka.camera.ui.theme.LocalCameraColors

/**
 * Authentic Apple iOS-style Camera Shutter Button.
 * Fully responsive touch target with press scale animation.
 */
@Composable
fun CaptureButton(
    onCapture: () -> Unit,
    recording: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCameraColors.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.90f else 1f,
        animationSpec = tween(durationMillis = 100),
    )

    Box(
        modifier = modifier
            .size(84.dp)
            .scale(scale)
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onCapture,
            ),
        contentAlignment = Alignment.Center,
    ) {
        // Outer iOS crisp ring
        Box(
            modifier = Modifier
                .size(78.dp)
                .border(
                    width = 4.dp,
                    color = if (recording) colors.recordRed else Color.White,
                    shape = CircleShape,
                ),
        )

        // Inner Shutter element
        if (recording) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.recordRed),
            )
        } else {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(Color.White),
            )
        }
    }
}
