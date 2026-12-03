package com.arka.camera.engine.capture

/** Records the short motion clip that accompanies a still image. */
interface MotionVideoRecorder {
    suspend fun start(includeAudio: Boolean)

    /** Stops recording and returns the complete MP4 bytes. */
    suspend fun stop(): ByteArray

    /** Releases a recording that was started but never stopped. */
    suspend fun cancel()
}
