package com.arka.camera.ui.component

import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.arka.camera.engine.capture.CameraXBackend

/**
 * Displays the live CameraX preview.
 *
 * The [backend] must already be [CameraXBackend.open]ed before this is composed;
 * the surface provider is wired up as soon as the [PreviewView] is ready.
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

    AndroidView(
        modifier = modifier.fillMaxSize(),
        factory = { previewView },
    )
}
