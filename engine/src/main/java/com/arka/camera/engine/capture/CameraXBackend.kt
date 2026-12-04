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
    private val cameraSelector: CameraSelector = CameraSelector.DEFAULT_BACK_CAMERA,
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

    suspend fun open() {
        if (imageCapture != null) return
        requirePermission(Manifest.permission.CAMERA)

        val cameraProvider = ProcessCameraProvider.getInstance(context).awaitFuture()
        val qualitySelector = QualitySelector.from(
            Quality.HD,
            FallbackStrategy.lowerQualityOrHigherThan(Quality.SD),
        )
        val videoRecorder = Recorder.Builder()
            .setQualitySelector(qualitySelector)
            .setAudioMimeType(AAC_AUDIO_MIME_TYPE)
            .build()

        val stillCapture = ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .build()
        val videoCapture = VideoCapture.withOutput(videoRecorder)
        val previewUseCase = Preview.Builder().build()
        surfaceProvider?.let { previewUseCase.surfaceProvider = it }

        cameraProvider.unbindAll()
        cameraProvider.bindToLifecycle(
            lifecycleOwner,
            cameraSelector,
            previewUseCase,
            stillCapture,
            videoCapture,
        )

        provider = cameraProvider
        preview = previewUseCase
        recorder = videoRecorder
        imageCapture = stillCapture
    }

    /** Sets the surface provider for the live preview (call when the PreviewView is ready). */
    fun setPreviewSurfaceProvider(provider: Preview.SurfaceProvider?) {
        this.surfaceProvider = provider
        preview?.surfaceProvider = provider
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
