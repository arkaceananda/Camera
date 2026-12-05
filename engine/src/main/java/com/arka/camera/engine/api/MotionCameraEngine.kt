package com.arka.camera.engine.api

import android.content.Context
import androidx.camera.core.Preview.SurfaceProvider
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
     * @param stillFormat override the still format for this capture (defaults to [config.stillFormat]).
     *   The chosen format is written into XMP `Item:Mime` for the Primary item.
     */
    suspend fun capture(stillFormat: StillFormat = config.stillFormat): CaptureResult =
        controller.capture(
            config,
            stillTimestampUs = { backend.lastStillTimestampUs },
            stillFormat = stillFormat,
        )

    /** Wires the live preview surface provider (call when the PreviewView is ready). */
    fun setPreviewSurfaceProvider(provider: SurfaceProvider?) {
        backend.setPreviewSurfaceProvider(provider)
    }

    suspend fun toggleCamera() = backend.toggleCamera()

    var flashMode: Int
        get() = backend.flashMode
        set(value) {
            backend.flashMode = value
        }

    fun release() = backend.close()
}
