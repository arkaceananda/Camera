package com.arka.camera.engine.api

/** Fixed capture settings. Nothing here is derived from runtime conditions. */
data class EngineConfig(
    val motionDurationMs: Long = DEFAULT_MOTION_DURATION_MS,
    val includeAudio: Boolean = true,
) {
    init {
        require(motionDurationMs > 0) { "motionDurationMs must be positive: $motionDurationMs" }
    }

    companion object {
        const val DEFAULT_MOTION_DURATION_MS: Long = 3_000L
    }
}
