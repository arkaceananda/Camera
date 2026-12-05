package com.arka.camera.ui.component

import androidx.camera.core.AspectRatio
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.arka.camera.engine.capture.CameraXBackend

/**
 * Displays the live CameraX preview with the correct aspect ratio.
 *
 * - 9:16: preview fills the screen (FILL_CENTER crops edges as needed).
 * - 3:4: preview is letterboxed — constrained to 3:4 and centered,
 *   with black bars on the sides so the visible area matches capture ratio.
 */
@Composable
fun CameraPreview(
    backend: CameraXBackend,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    LaunchedEffect(previewView, backend) {
        backend.setPreviewSurfaceProvider(previewView.surfaceProvider)
    }

    val is43 = backend.aspectRatioStrategy.preferredAspectRatio == AspectRatio.RATIO_4_3

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        AndroidView(
            modifier = if (is43) {
                // 3:4 letterboxed: fill width, height = width × 4/3 (fits on tall screens)
                Modifier
                    .fillMaxSize()
                    .let { m ->
                        // Use aspectRatio to constrain: 3 wide × 4 tall
                        Modifier.aspectRatio(3f / 4f, matchHeightConstraintsFirst = false)
                    }
            } else {
                // 9:16: fill the screen
                Modifier.fillMaxSize()
            },
            factory = { previewView },
        )
    }
}
