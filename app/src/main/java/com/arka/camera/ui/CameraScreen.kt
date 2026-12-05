package com.arka.camera.ui

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.camera.core.ImageCapture
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.arka.camera.engine.api.CaptureResult
import com.arka.camera.engine.api.EngineConfig
import com.arka.camera.engine.api.EngineState
import com.arka.camera.engine.api.MotionCameraEngine
import com.arka.camera.engine.format.StillFormat
import com.arka.camera.ui.component.CameraPreview
import com.arka.camera.ui.component.CaptureButton
import com.arka.camera.ui.theme.CameraTheme
import com.arka.camera.ui.theme.LocalCameraColors
import java.io.File
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

/**
 * Apple iOS-style Camera Screen:
 * - 16:9 Portrait Fullscreen Preview
 * - Top Apple Live Photo Pill & 16:9 Aspect Ratio Badge
 * - Focused on PHOTO mode development
 * - Functional Flash control, Camera Switch, and Direct Gallery View on Thumbnail click.
 */
@Composable
fun CameraScreen() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val colors = LocalCameraColors.current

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
    var lastResultUri by remember { mutableStateOf<Uri?>(null) }
    var isCapturing by remember { mutableStateOf(false) }
    var flashState by remember { mutableStateOf("AUTO") }
    var stillFormat by remember { mutableStateOf(StillFormat.JPEG) }
    var screenFlashOn by remember { mutableStateOf(false) }
    var motionPhotoOn by remember { mutableStateOf(true) }
    var aspectRatioIndex by remember { mutableIntStateOf(0) }
    var showAspectRatioFade by remember { mutableStateOf(false) }

    // CameraX supports only RATIO_16_9 and RATIO_4_3 (in portrait: 9:16 and 3:4)
    val aspectRatios = listOf(
        "9:16" to AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY,
        "3:4" to AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY,
    )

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
                // Screen flash (ring light) for front camera: brighten while capturing.
                val enableFlash = flashState == "ON" && engine.backend.isFrontCamera
                screenFlashOn = enableFlash
                val result = engine.capture(
                    stillFormat = stillFormat,
                    enableScreenFlash = enableFlash,
                    includeMotion = motionPhotoOn,
                )
                val uri = GallerySaver.saveToGallery(context, result.motionPhoto.bytes)
                if (uri != null) {
                    lastResultUri = uri
                }
            } catch (_: Exception) {
                // UI reflects failure via EngineState.Failed.
            } finally {
                screenFlashOn = false
            }
        }
    }

    CameraTheme {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            // Fullscreen 16:9 Portrait Camera Preview
            CameraPreview(backend = engine.backend, modifier = Modifier.fillMaxSize())

            // Screen flash / "ring light" overlay for front camera
            if (screenFlashOn) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0x66FFFFFF)),
                )
            }

            // Aspect ratio switch fade — hides camera stream restart flicker
            if (showAspectRatioFade) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black),
                )
            }

            // Top Apple Camera Status Bar
            // When 3:4: wrap in a black container so badges sit on solid bar
            // When 9:16: badges float over fullscreen preview (no container)
            val is43 = engine.backend.aspectRatioStrategy.preferredAspectRatio ==
                androidx.camera.core.AspectRatio.RATIO_4_3

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (is43) Modifier.background(colors.glassDark)
                        else Modifier
                    )
                    .padding(top = 44.dp, start = 20.dp, end = 20.dp, bottom = if (is43) 12.dp else 0.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                // Flash Button (Interactive & functional)
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(colors.glassDark)
                        .clickable {
                            flashState = when (flashState) {
                                "AUTO" -> {
                                    engine.flashMode = ImageCapture.FLASH_MODE_ON
                                    "ON"
                                }
                                "ON" -> {
                                    engine.flashMode = ImageCapture.FLASH_MODE_OFF
                                    "OFF"
                                }
                                else -> {
                                    engine.flashMode = ImageCapture.FLASH_MODE_AUTO
                                    "AUTO"
                                }
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = flashState,
                        style = TextStyle(
                            color = if (flashState == "ON") colors.appleYellow else Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                        ),
                    )
                }

                // Apple Live Motion Badge (toggle on/off)
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(colors.glassDark)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Canvas(modifier = Modifier.size(16.dp)) {
                        drawCircle(
                            color = if (motionPhotoOn) colors.appleYellow else Color(0x66FFFFFF),
                            center = size.center,
                            radius = 7.dp.toPx(),
                            style = Stroke(width = 1.5.dp.toPx()),
                        )
                        drawCircle(
                            color = if (motionPhotoOn) colors.appleYellow else Color(0x66FFFFFF),
                            center = size.center,
                            radius = 3.5.dp.toPx(),
                            style = Stroke(width = 1.5.dp.toPx()),
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (motionPhotoOn) "LIVE" else "PHOTO",
                        style = TextStyle(
                            color = if (motionPhotoOn) colors.appleYellow else Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            letterSpacing = 0.5.sp,
                        ),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(if (motionPhotoOn) colors.appleYellow else Color.White)
                            .clickable {
                                motionPhotoOn = !motionPhotoOn
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        // toggle knob drawn by background color
                    }
                }

                // Aspect Ratio Badge (clickable: cycles 9:16 ↔ 3:4)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.glassDark)
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                        .clickable {
                            val next = (aspectRatioIndex + 1) % aspectRatios.size
                            if (next != aspectRatioIndex) {
                                aspectRatioIndex = next
                                // Show fade to hide camera stream restart flicker
                                showAspectRatioFade = true
                                scope.launch {
                                    engine.setAspectRatio(aspectRatios[next].second)
                                    kotlinx.coroutines.delay(150.milliseconds)
                                    showAspectRatioFade = false
                                }
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = aspectRatios[aspectRatioIndex].first,
                        style = TextStyle(
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.sp,
                        ),
                    )
                }

                // Still Format Toggle (JPEG / HEIC)
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(colors.glassDark)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (stillFormat == StillFormat.JPEG) "JPEG" else "HEIC",
                        style = TextStyle(
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                        ),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(if (stillFormat == StillFormat.HEIC) colors.appleYellow else Color.White)
                            .clickable {
                                stillFormat = when (stillFormat) {
                                    StillFormat.JPEG -> StillFormat.HEIC
                                    StillFormat.HEIC -> StillFormat.JPEG
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        // toggle knob drawn by background color
                    }
                } // end JPEG/HEIC toggle Row
            } // end main badges Row
            } // end black container Box (only visible when 3:4)

            // Bottom Apple Controls Section
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(colors.glassDark)
                    .padding(bottom = 36.dp, top = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // PHOTO Mode Indicator (Focused on camera photo mode)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(bottom = 16.dp),
                ) {
                    Text(
                        text = "PHOTO",
                        style = TextStyle(
                            color = colors.appleYellow,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            letterSpacing = 1.sp,
                        ),
                    )
                    Box(
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(4.dp)
                            .clip(CircleShape)
                            .background(colors.appleYellow),
                    )
                }

                // Main iOS Shutter Control Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 32.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Left: Gallery Thumbnail Preview (Direct open gallery intent on click)
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF1C1C1E))
                            .border(1.5.dp, Color(0x40FFFFFF), CircleShape)
                            .clickable {
                                lastResultUri?.let { uri ->
                                    val intent = Intent(Intent.ACTION_VIEW).apply {
                                        setDataAndType(uri, "image/*")
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    try {
                                        context.startActivity(intent)
                                    } catch (_: Exception) {}
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        val bytes = lastResult?.motionPhoto?.bytes
                        val thumb = bytes?.let { decodeJpegThumbnail(it) }
                        if (thumb != null) {
                            Image(
                                bitmap = thumb,
                                contentDescription = "Gallery Thumbnail",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape),
                            )
                        } else {
                            Text(
                                text = "MEDIA",
                                style = TextStyle(
                                    color = Color.White,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                            )
                        }
                    }

                    // Center: iOS Shutter Button
                    CaptureButton(
                        onCapture = ::onCapture,
                        recording = isRecording,
                    )

                    // Right: Camera Flip Switch Button
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF2C2C2E))
                            .border(1.dp, Color(0x33FFFFFF), CircleShape)
                            .clickable {
                                scope.launch {
                                    try {
                                        engine.toggleCamera()
                                    } catch (_: Exception) {
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "FLIP",
                            style = TextStyle(
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                    }
                }
            }
        }
    }
}

private fun decodeJpegThumbnail(container: ByteArray): ImageBitmap? {
    return try {
        val androidBitmap = BitmapFactory.decodeByteArray(container, 0, container.size)
        if (androidBitmap != null) androidBitmap.asImageBitmap() else null
    } catch (_: Exception) {
        null
    }
}
