package com.arka.camera.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.CompositionLocalProvider

/**
 * Liquid Glass / iOS-style color palette for the camera UI.
 *
 * Surfaces are translucent ("glass") so the live camera preview shines through.
 * Accents are crisp white (iOS shutter style) with dark on-accent text.
 */
data class CameraColors(
    val background: Color = Color(0xFF000000),
    val surface: Color = Color(0x33FFFFFF),
    val surfaceBright: Color = Color(0x55FFFFFF),
    val border: Color = Color(0x40FFFFFF),
    val accent: Color = Color.White,
    val appleYellow: Color = Color(0xFFFFCC00),
    val glassDark: Color = Color(0x66000000),
    val onAccent: Color = Color(0xFF000000),
    val textPrimary: Color = Color.White,
    val textSecondary: Color = Color(0x99FFFFFF),
    val iconTertiary: Color = Color(0x66FFFFFF),
    val recordRed: Color = Color(0xFFFF3B30),
)

/** Component shapes — everything rounded, nothing sharp. */
data class CameraShapes(
    val full: Shape = CircleShape,
    val large: Shape = RoundedCornerShape(32.dp),
    val medium: Shape = RoundedCornerShape(24.dp),
    val small: Shape = RoundedCornerShape(12.dp),
)

val LocalCameraColors = staticCompositionLocalOf { CameraColors() }

val LocalCameraShapes = staticCompositionLocalOf { CameraShapes() }

/** Applies the Liquid Glass design system. Replaces MaterialTheme. */
@Composable
fun CameraTheme(
    colors: CameraColors = CameraColors(),
    shapes: CameraShapes = CameraShapes(),
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(
        LocalCameraColors provides colors,
        LocalCameraShapes provides shapes,
    ) {
        content()
    }
}

val CameraColors.current: CameraColors
    @Composable
    get() = LocalCameraColors.current

val CameraShapes.current: CameraShapes
    @Composable
    get() = LocalCameraShapes.current
