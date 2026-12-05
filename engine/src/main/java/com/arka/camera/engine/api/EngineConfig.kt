package com.arka.camera.engine.api

import com.arka.camera.engine.format.StillFormat

/** Fixed capture settings. Nothing here is derived from runtime conditions. */
data class EngineConfig(
    val motionDurationMs: Long = DEFAULT_MOTION_DURATION_MS,
    val includeAudio: Boolean = true,
    val stillFormat: StillFormat = StillFormat.JPEG,
    val includeMotion: Boolean = true,
) {
    init {
        require(motionDurationMs > 0) { "motionDurationMs must be positive: $motionDurationMs" }
    }

    companion object {
        const val DEFAULT_MOTION_DURATION_MS: Long = 3_000L
    }
}
