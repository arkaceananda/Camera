package com.arka.camera.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text
import androidx.compose.ui.geometry.center
import com.arka.camera.engine.api.CaptureResult
import com.arka.camera.engine.api.EngineConfig
import com.arka.camera.engine.api.EngineState
import com.arka.camera.engine.api.MotionCameraEngine
import com.arka.camera.ui.component.CameraPreview
import com.arka.camera.ui.component.CaptureButton
import com.arka.camera.ui.theme.CameraTheme
import com.arka.camera.ui.theme.LocalCameraColors
import com.arka.camera.ui.theme.LocalCameraShapes
import java.io.File
import kotlinx.coroutines.launch

/**
 * Main camera screen: live preview, shutter button, capture flow, last-captured thumbnail.
 */
@Composable
fun CameraScreen() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val colors = LocalCameraColors.current
    val shapes = LocalCameraShapes.current

    val scope = rememberCoroutineScope()
    val engine = remember {
        MotionCameraEngine(
            context = context,
            lifecycleOwner = lifecycleOwner,
            config = EngineConfig(motionDurationMs = 3_000L, includeAudio = true),
            outputDirectory = File(context.cacheDir, "motion-camera"),
        )
    }

    LaunchedEffect(engine) {
        try {
            engine.prepare()
        } catch (_: Exception) {
            // Surfaced safely without crashing app
        }
    }
    DisposableEffect(engine) {
        onDispose { engine.release() }
    }

    var lastResult by remember { mutableStateOf<CaptureResult?>(null) }
    var isCapturing by remember { mutableStateOf(false) }
    val state by engine.state.collectAsState()

    val isRecording = state is EngineState.Recording
    val isMuxing = state is EngineState.Muxing
    val isReady = state is EngineState.Ready
    val isFailed = state is EngineState.Failed

    if (isReady) {
        val result = (state as EngineState.Ready).result
        if (lastResult == null || result.motionPhoto != lastResult!!.motionPhoto) {
            lastResult = result
            isCapturing = false
        }
    }
    if (isFailed) {
        isCapturing = false
    }

    fun onCapture() {
        if (isCapturing || isRecording || isMuxing) return
        isCapturing = true
        scope.launch {
            try {
                val result = engine.capture()
                GallerySaver.saveToGallery(context, result.motionPhoto.bytes)
            } catch (e: Exception) {
                // UI reflects failure via EngineState.Failed.
            }
        }
    }

    CameraTheme {
        Box(modifier = Modifier.fillMaxSize().background(colors.background)) {
            CameraPreview(backend = engine.backend, modifier = Modifier.fillMaxSize())

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = 40.dp),
                verticalArrangement = Arrangement.Bottom,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val stateText = when {
                    isRecording -> "Merekam..."
                    isMuxing -> "Menyusun motion photo..."
                    isReady -> "Siap"
                    isFailed -> "Gagal: ${(state as EngineState.Failed).cause.message ?: "unknown"}"
                    else -> "Siap"
                }
                val stateColor = when {
                    isRecording -> colors.recordRed
                    isMuxing -> colors.textSecondary
                    isReady -> colors.textPrimary
                    isFailed -> colors.recordRed
                    else -> colors.textPrimary
                }

                Row(
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .padding(top = 12.dp)
                        .width(220.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Canvas(
                        modifier = Modifier.size(8.dp),
                        onDraw = {
                            drawCircle(
                                color = stateColor,
                                center = size.center,
                                radius = 4.dp.toPx(),
                                style = Fill,
                            )
                        },
                    )
                    Text(
                        text = stateText,
                        style = TextStyle(
                            color = stateColor,
                            fontWeight = FontWeight.Medium,
                            fontSize = 14.sp,
                        ),
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }

                CaptureButton(
                    onCapture = ::onCapture,
                    recording = isRecording,
                    modifier = Modifier.padding(bottom = 24.dp),
                )
            }

            lastResult?.let { result ->
                val bytes = result.motionPhoto.bytes
                val thumb = decodeJpegThumbnail(bytes)
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 16.dp, bottom = 40.dp)
                        .clickable { },
                ) {
                    thumb?.let { bitmap ->
                        Image(
                            bitmap = bitmap,
                            contentDescription = "Last captured thumbnail",
                            modifier = Modifier
                                .size(64.dp)
                                .clipToBounds()
                                .border(
                                    2.dp,
                                    colors.border,
                                    shape = shapes.medium,
                                ),
                        )
                    } ?: Text(
                        text = "${bytes.size / 1024} KB",
                        style = TextStyle(
                            color = colors.textSecondary,
                            fontSize = 12.sp,
                        ),
                        modifier = Modifier
                            .padding(8.dp)
                            .background(colors.surface, shape = shapes.small),
                    )
                }
            }
        }
    }
}

private fun decodeJpegThumbnail(container: ByteArray): ImageBitmap? {
    return try {
        val androidBitmap = BitmapFactory.decodeByteArray(container, 0, container.size)
        if (androidBitmap != null) androidBitmap.asImageBitmap() else null
    } catch (e: Exception) {
        null
    }
}
