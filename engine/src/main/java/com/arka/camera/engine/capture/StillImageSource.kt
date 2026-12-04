package com.arka.camera.engine.capture

/** Supplies the still JPEG bytes for a capture cycle. */
fun interface StillImageSource {
    suspend fun captureJpeg(): ByteArray
}
