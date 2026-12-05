package com.arka.camera.engine.api

import android.content.Context
import androidx.camera.core.Preview.SurfaceProvider
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.lifecycle.LifecycleOwner
import com.arka.camera.engine.capture.CameraXBackend
import com.arka.camera.engine.capture.CaptureController
import kotlinx.coroutines.flow.StateFlow
import com.arka.camera.engine.format.StillFormat
import java.io.File

/** Public entry point for producing Motion Photos. */
class MotionCameraEngine(
    context: Context,
    lifecycleOwner: LifecycleOwner,
    private val config: EngineConfig = EngineConfig(),
    private val outputDirectory: File = File(context.cacheDir, "motion-camera"),
) {
    val backend = CameraXBackend(context, lifecycleOwner, outputDirectory)
    private val controller = CaptureController(backend, backend)

    val state: StateFlow<EngineState> = controller.state

    suspend fun prepare() {
        outputDirectory.mkdirs()
        backend.open()
    }

    /**
     * Capture one Motion Photo.
     *
     * @param stillFormat override the still format for this capture (defaults to EngineConfig.stillFormat).
     *   The chosen format is written into XMP `Item:Mime` for the Primary item.
     * @param enableScreenFlash when true and the active camera is front-facing, brighten the
     *   screen overlay during still capture (acts as a "ring light" for front camera flash).
     * @param includeMotion when false, captures a still-only photo (no motion video, no 3s delay).
     */
    suspend fun capture(
        stillFormat: StillFormat = config.stillFormat,
        enableScreenFlash: Boolean = false,
        includeMotion: Boolean = config.includeMotion,
    ): CaptureResult =
        controller.capture(
            config,
            stillTimestampUs = { backend.lastStillTimestampUs },
            stillFormat = stillFormat,
            enableScreenFlash = enableScreenFlash,
            includeMotion = includeMotion,
        )

    /** Wires the live preview surface provider (call when the PreviewView is ready). */
    fun setPreviewSurfaceProvider(provider: SurfaceProvider?) {
        backend.setPreviewSurfaceProvider(provider)
    }

    suspend fun toggleCamera() = backend.toggleCamera()

    /** Changes aspect ratio (9:16, 3:4, 1:1, etc.) and rebuilds camera use cases. */
    suspend fun setAspectRatio(strategy: AspectRatioStrategy) = backend.setAspectRatio(strategy)

    var flashMode: Int
        get() = backend.flashMode
        set(value) {
            backend.flashMode = value
        }

    fun release() = backend.close()
}
