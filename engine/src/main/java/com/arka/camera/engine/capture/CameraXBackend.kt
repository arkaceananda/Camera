package com.arka.camera.engine.capture

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.SystemClock
import androidx.annotation.RequiresPermission
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.PendingRecording
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.core.content.ContextCompat
import androidx.core.util.Consumer
import androidx.lifecycle.LifecycleOwner
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.coroutines.resume

/** CameraX-backed implementation of both capture contracts. */
class CameraXBackend(
    private val context: Context,
    private val lifecycleOwner: LifecycleOwner,
    private val outputDirectory: File,
    initialCameraSelector: CameraSelector = CameraSelector.DEFAULT_BACK_CAMERA,
    private val executor: ExecutorService = Executors.newSingleThreadExecutor(),
) : StillImageSource, MotionVideoRecorder {

    private var provider: ProcessCameraProvider? = null
    private var imageCapture: ImageCapture? = null
    private var preview: Preview? = null
    private var surfaceProvider: Preview.SurfaceProvider? = null
    private var recorder: Recorder? = null
    private var recording: Recording? = null
    private var finalizeDeferred: CompletableDeferred<Result<Unit>>? = null
    private var recordingStartUs: Long = 0L

    var lastStillTimestampUs: Long = 0L
        private set
    var lastVideoFile: File? = null
        private set

    var flashMode: Int = ImageCapture.FLASH_MODE_AUTO
        set(value) {
            field = value
            imageCapture?.flashMode = value
        }

    /** True when the active camera is front-facing (selfie). */
    var isFrontCamera: Boolean = false
        private set

    /** Current aspect ratio strategy for preview + capture + video. */
    var aspectRatioStrategy: AspectRatioStrategy = AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY
        private set

    /** Screen flash / "ring light" for front camera. True = overlay should be bright. */
    var screenFlashEnabled: Boolean = false
        private set

    /** Sets screen flash state; UI layer reads this to show/hide the bright overlay. */
    fun setScreenFlash(enabled: Boolean) {
        screenFlashEnabled = enabled
    }

    private var currentCameraSelector: CameraSelector = initialCameraSelector

    suspend fun open() {
        if (imageCapture != null) return
        requirePermission(Manifest.permission.CAMERA)

        val cameraProvider = ProcessCameraProvider.getInstance(context).awaitFuture()
        val qualitySelector = QualitySelector.from(
            Quality.HIGHEST,
            FallbackStrategy.lowerQualityOrHigherThan(Quality.SD),
        )
        val videoRecorder = Recorder.Builder()
            .setQualitySelector(qualitySelector)
            .setAudioMimeType(AAC_AUDIO_MIME_TYPE)
            .build()

        val resolutionSelector = ResolutionSelector.Builder()
            .setAspectRatioStrategy(aspectRatioStrategy)
            .setResolutionStrategy(ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY)
            .build()

        val stillCapture = ImageCapture.Builder()
            .setResolutionSelector(resolutionSelector)
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
            .setFlashMode(flashMode)
            // CameraX 1.7.0 exposes OUTPUT_FORMAT_JPEG / OUTPUT_FORMAT_JPEG_ULTRA_HDR /
            // OUTPUT_FORMAT_RAW / OUTPUT_FORMAT_RAW_JPEG via
            // ImageCapture.Builder.setOutputFormat(), but there is no HEIF constant yet.
            // HEIC still format is recorded in XMP metadata (stillFormat) and the muxer
            // accepts ftyp-based stills; actual HEIC encoding from ImageCapture depends on
            // device/CameraX support and may require conversion in a future release.
            .setOutputFormat(ImageCapture.OUTPUT_FORMAT_JPEG)
            .build()
        val videoCapture = VideoCapture.withOutput(videoRecorder)
        val previewUseCase = Preview.Builder()
            .setResolutionSelector(resolutionSelector)
            .build()
        surfaceProvider?.let { previewUseCase.surfaceProvider = it }

        cameraProvider.unbindAll()
        cameraProvider.bindToLifecycle(
            lifecycleOwner,
            currentCameraSelector,
            previewUseCase,
            stillCapture,
            videoCapture,
        )

        provider = cameraProvider
        preview = previewUseCase
        recorder = videoRecorder
        imageCapture = stillCapture
        isFrontCamera = currentCameraSelector == CameraSelector.DEFAULT_FRONT_CAMERA
    }

    suspend fun toggleCamera() {
        currentCameraSelector = if (currentCameraSelector == CameraSelector.DEFAULT_BACK_CAMERA) {
            CameraSelector.DEFAULT_FRONT_CAMERA
        } else {
            CameraSelector.DEFAULT_BACK_CAMERA
        }
        isFrontCamera = currentCameraSelector == CameraSelector.DEFAULT_FRONT_CAMERA
        provider?.unbindAll()
        provider = null
        imageCapture = null
        preview = null
        recorder = null
        open()
    }

    /** Sets the surface provider for the live preview (call when the PreviewView is ready). */
    fun setPreviewSurfaceProvider(provider: Preview.SurfaceProvider?) {
        this.surfaceProvider = provider
        preview?.surfaceProvider = provider
    }

    /**
     * Changes the aspect ratio (9:16 ↔ 3:4) with minimal visual disruption.
     *
     * Instead of tearing down the entire camera (unbindAll → null → open), this keeps
     * the ProcessCameraProvider and Recorder alive, rebuilds only Preview + ImageCapture
     * + VideoCapture with the new ResolutionSelector, and rebinds immediately.
     * The gap between unbind and rebind is a single frame or less on most devices.
     */
    suspend fun setAspectRatio(strategy: AspectRatioStrategy) {
        if (strategy == aspectRatioStrategy) return
        aspectRatioStrategy = strategy

        val cameraProvider = provider ?: return // not open yet; strategy applied on next open()
        val videoRecorder = recorder ?: return
        val savedSurfaceProvider = surfaceProvider

        // Build new use cases with the new aspect ratio
        val resolutionSelector = ResolutionSelector.Builder()
            .setAspectRatioStrategy(aspectRatioStrategy)
            .setResolutionStrategy(ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY)
            .build()

        val newImageCapture = ImageCapture.Builder()
            .setResolutionSelector(resolutionSelector)
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
            .setFlashMode(flashMode)
            .setOutputFormat(ImageCapture.OUTPUT_FORMAT_JPEG)
            .build()

        val newPreview = Preview.Builder()
            .setResolutionSelector(resolutionSelector)
            .build()
        savedSurfaceProvider?.let { newPreview.surfaceProvider = it }

        val newVideoCapture = VideoCapture.withOutput(videoRecorder)

        // Swap use cases: unbind old, immediately bind new.
        // Provider and Recorder are NOT torn down, so the camera stream restarts fast.
        cameraProvider.unbindAll()
        cameraProvider.bindToLifecycle(
            lifecycleOwner,
            currentCameraSelector,
            newPreview,
            newImageCapture,
            newVideoCapture,
        )

        preview = newPreview
        imageCapture = newImageCapture
    }

    override suspend fun captureJpeg(): ByteArray {
        val still = requireNotNull(imageCapture) { "open() must be called before capture" }
        val file = File(outputDirectory, "still_${System.nanoTime()}.jpg")

        return suspendCancellableCoroutine { continuation ->
            still.takePicture(
                ImageCapture.OutputFileOptions.Builder(file).build(),
                executor,
                object : ImageCapture.OnImageSavedCallback {
                    override fun onImageSaved(results: ImageCapture.OutputFileResults) {
                        val capturedUs = SystemClock.elapsedRealtimeNanos() / 1_000L
                        lastStillTimestampUs = (capturedUs - recordingStartUs).coerceAtLeast(0L)
                        if (continuation.isActive) continuation.resume(file.readBytes())
                    }

                    override fun onError(exception: ImageCaptureException) {
                        if (continuation.isActive) continuation.resumeWith(Result.failure(exception))
                    }
                },
            )
        }
    }

    @RequiresPermission(Manifest.permission.RECORD_AUDIO)
    override suspend fun start(includeAudio: Boolean) {
        if (includeAudio) requirePermission(Manifest.permission.RECORD_AUDIO)
        val videoRecorder = requireNotNull(recorder) { "open() must be called before recording" }

        val file = File(outputDirectory, "motion_${System.nanoTime()}.mp4")
        lastVideoFile = file

        val pending: PendingRecording = videoRecorder.prepareRecording(
            context,
            FileOutputOptions.Builder(file).build(),
        )
        val configured = if (includeAudio) pending.withAudioEnabled(false) else pending

        val startSignal = CompletableDeferred<Unit>()
        val finalizeSignal = CompletableDeferred<Result<Unit>>()
        finalizeDeferred = finalizeSignal
        recordingStartUs = SystemClock.elapsedRealtimeNanos() / 1_000L

        recording = configured.start(executor, Consumer { event ->
            when (event) {
                is VideoRecordEvent.Start -> startSignal.complete(Unit)
                is VideoRecordEvent.Finalize -> {
                    val failure = if (event.hasError()) IllegalStateException("video recording failed: ${event.error}") else null
                    if (failure != null) startSignal.completeExceptionally(failure)
                    finalizeSignal.complete(if (failure == null) Result.success(Unit) else Result.failure(failure))
                }
                else -> Unit
            }
        })

        startSignal.await()
    }

    override suspend fun stop(): ByteArray {
        val active = requireNotNull(recording) { "no active recording" }
        val signal = requireNotNull(finalizeDeferred) { "no active recording" }

        active.stop()
        val outcome = signal.await()
        runCatching { active.close() }
        recording = null
        finalizeDeferred = null

        outcome.getOrThrow()
        return requireNotNull(lastVideoFile) { "recording output missing" }.readBytes()
    }

    override suspend fun cancel() {
        recording?.let { runCatching { it.stop() } }
        finalizeDeferred?.complete(Result.failure(IllegalStateException("recording cancelled")))
        recording = null
        finalizeDeferred = null
    }

    fun close() {
        provider?.unbindAll()
        provider = null
        preview = null
        surfaceProvider = null
        imageCapture = null
        recorder = null
        executor.shutdown()
    }

    private suspend fun <T> ListenableFuture<T>.awaitFuture(): T = suspendCancellableCoroutine { continuation ->
        addListener(
            {
                try {
                    if (continuation.isActive) continuation.resume(get())
                } catch (e: Exception) {
                    if (continuation.isActive) continuation.resumeWith(Result.failure(e))
                }
            },
            executor,
        )
        continuation.invokeOnCancellation { cancel(false) }
    }

    private fun requirePermission(permission: String) {
        check(ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED) {
            "Missing permission: $permission"
        }
    }

    private companion object {
        const val AAC_AUDIO_MIME_TYPE = "audio/mp4a-latm"
    }
}
