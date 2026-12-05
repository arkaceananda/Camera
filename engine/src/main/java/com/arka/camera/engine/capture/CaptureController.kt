package com.arka.camera.engine.capture

import com.arka.camera.engine.api.CaptureResult
import com.arka.camera.engine.api.EngineConfig
import com.arka.camera.engine.api.EngineState
import com.arka.camera.engine.capture.CameraXBackend
import com.arka.camera.engine.format.GyroSample
import com.arka.camera.engine.format.MotionPhotoMetadata
import com.arka.camera.engine.format.StillFormat
import com.arka.camera.engine.muxer.MotionPhotoFile
import com.arka.camera.engine.muxer.MotionPhotoMp4MetadataWriter
import com.arka.camera.engine.muxer.MotionPhotoMuxer
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.time.Duration.Companion.milliseconds

/** Orchestrates recording, still capture and muxing for one Motion Photo. */
class CaptureController(
    private val stillSource: StillImageSource,
    private val recorder: MotionVideoRecorder,
    private val mux: (ByteArray, ByteArray, MotionPhotoMetadata) -> MotionPhotoFile = MotionPhotoMuxer::mux,
) {
    private val _state = MutableStateFlow<EngineState>(EngineState.Idle)
    val state: StateFlow<EngineState> = _state.asStateFlow()

    suspend fun capture(
        config: EngineConfig,
        stillTimestampUs: () -> Long,
        gyroSamples: List<GyroSample> = emptyList(),
        stillFormat: StillFormat = StillFormat.JPEG,
        enableScreenFlash: Boolean = false,
        includeMotion: Boolean = true,
    ): CaptureResult {
        _state.value = EngineState.Recording
        var recordingActive = false
        try {
            if (config.includeMotion) {
                recorder.start(config.includeAudio)
                recordingActive = true
            }

            // Screen flash / "ring light" for front camera: brighten the overlay while
            // capturing the still, then turn it off immediately after.
            if (enableScreenFlash && stillSource is CameraXBackend && stillSource.isFrontCamera) {
                stillSource.setScreenFlash(true)
            }

            val jpeg = stillSource.captureJpeg()
            // Turn screen flash off immediately after the still is captured.
            (stillSource as? CameraXBackend)?.setScreenFlash(false)
            val timestampUs = stillTimestampUs()
            require(timestampUs >= 0) { "stillTimestampUs must be non-negative: $timestampUs" }

            if (config.includeMotion) {
                delay(config.motionDurationMs.milliseconds)

                _state.value = EngineState.Muxing
                val mp4 = recorder.stop()
                recordingActive = false

                // Inject the gyroscope metadata track into the MP4 before XMP indexes it, so
                // Item:Length in XMP matches the final MP4 byte length.
                val mp4WithMetadata = MotionPhotoMp4MetadataWriter.inject(mp4, gyroSamples)

                val result = CaptureResult(
                    mux(jpeg, mp4WithMetadata, MotionPhotoMetadata(timestampUs, gyroSamples, stillFormat)),
                )
                _state.value = EngineState.Ready(result)
                return result
            } else {
                // Still-only: no motion video. Mux with empty MP4 (videoLengthBytes = 0).
                val result = CaptureResult(
                    mux(jpeg, ByteArray(0), MotionPhotoMetadata(timestampUs, gyroSamples, stillFormat)),
                )
                _state.value = EngineState.Ready(result)
                return result
            }
        } catch (t: Throwable) {
            _state.value = EngineState.Failed(t)
            throw t
        } finally {
            if (recordingActive) recorder.cancel()
            (stillSource as? CameraXBackend)?.setScreenFlash(false)
        }
    }
}
