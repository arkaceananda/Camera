package com.arka.camera.engine.format

/** Still image format used in a Motion Photo container. */
enum class StillFormat {
    JPEG,
    HEIC,
}

/** Metadata that describes where the motion video starts in the container. */
data class MotionPhotoMetadata(
    val stillTimestampUs: Long,
    val gyroSamples: List<GyroSample> = emptyList(),
    val stillFormat: StillFormat = StillFormat.JPEG,
) {
    init {
        require(stillTimestampUs >= 0) { "stillTimestampUs must be non-negative: $stillTimestampUs" }
    }
}

/** Constants observed in the reference LMC 8.4 Motion Photo file. */
object MotionPhotoFormat {
    const val XMP_HEADER: String = "http://ns.adobe.com/xap/1.0/\u0000"
    const val GCAMERA_NS: String = "http://ns.google.com/photos/1.0/camera/"
    const val CONTAINER_NS: String = "http://ns.google.com/photos/1.0/container/"
    const val ITEM_NS: String = "http://ns.google.com/photos/1.0/container/item/"

    const val MIME_JPEG: String = "image/jpeg"
    const val MIME_HEIC: String = "image/heic"
    const val MIME_MP4: String = "video/mp4"
    const val SEMANTIC_PRIMARY: String = "Primary"
    const val SEMANTIC_MOTION_PHOTO: String = "MotionPhoto"
    const val VERSION: String = "1"

    const val MAX_APP1_PAYLOAD: Int = 65_533

    /** MIME string for a given still format. */
    fun mimeForStill(format: StillFormat): String = when (format) {
        StillFormat.JPEG -> MIME_JPEG
        StillFormat.HEIC -> MIME_HEIC
    }
}
