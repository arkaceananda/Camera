package com.arka.camera.engine.api

/** Exhaustive state of a capture cycle. */
sealed interface EngineState {
    data object Idle : EngineState
    data object Recording : EngineState
    data object Muxing : EngineState
    data class Ready(val result: CaptureResult) : EngineState
    data class Failed(val cause: Throwable) : EngineState
}
