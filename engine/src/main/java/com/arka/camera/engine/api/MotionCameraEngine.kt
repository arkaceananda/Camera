package com.arka.camera.engine.api

import android.content.Context
import androidx.lifecycle.LifecycleOwner
import com.arka.camera.engine.capture.CameraXBackend
import com.arka.camera.engine.capture.CaptureController
import kotlinx.coroutines.flow.StateFlow
import java.io.File

/** Public entry point for producing Motion Photos. */
class MotionCameraEngine(
    context: Context,
    lifecycleOwner: LifecycleOwner,
    private val config: EngineConfig = EngineConfig(),
    private val outputDirectory: File = File(context.cacheDir, "motion-camera"),
) {
    private val backend = CameraXBackend(context, lifecycleOwner, outputDirectory)
    private val controller = CaptureController(backend, backend)

    val state: StateFlow<EngineState> = controller.state

    suspend fun prepare() {
        outputDirectory.mkdirs()
        backend.open()
    }

    suspend fun capture(): CaptureResult =
        controller.capture(config, stillTimestampUs = { backend.lastStillTimestampUs })

    fun release() = backend.close()
}
