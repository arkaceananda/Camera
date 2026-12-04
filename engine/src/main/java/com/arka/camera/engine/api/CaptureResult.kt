package com.arka.camera.engine.api

import com.arka.camera.engine.muxer.MotionPhotoFile

/** A finished Motion Photo produced by one capture cycle. */
data class CaptureResult(val motionPhoto: MotionPhotoFile)
