package com.arka.camera.engine.format

/** One gyroscope sample taken during the motion capture window. */
data class GyroSample(
    /** Timestamp in microseconds relative to capture start. */
    val timestampUs: Long,
    val x: Float,
    val y: Float,
    val z: Float,
)
