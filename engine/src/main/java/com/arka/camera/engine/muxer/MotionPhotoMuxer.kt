package com.arka.camera.engine.muxer

import com.arka.camera.engine.format.MotionPhotoFormat
import com.arka.camera.engine.format.MotionPhotoMetadata

/** Result of combining a still JPEG/HEIC with its motion video. */
class MotionPhotoFile(
    val bytes: ByteArray,
    val videoOffset: Int,
    val videoLengthBytes: Int,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is MotionPhotoFile) return false
        return videoOffset == other.videoOffset &&
            videoLengthBytes == other.videoLengthBytes &&
            bytes.contentEquals(other.bytes)
    }

    override fun hashCode(): Int {
        var result = videoOffset
        result = 31 * result + videoLengthBytes
        result = 31 * result + bytes.contentHashCode()
        return result
    }

    override fun toString(): String =
        "MotionPhotoFile(bytes=${bytes.size}, videoOffset=$videoOffset, videoLengthBytes=$videoLengthBytes)"
}

/** Appends the MP4 verbatim after the still image and indexes it with XMP. */
object MotionPhotoMuxer {

    fun mux(still: ByteArray, mp4: ByteArray, metadata: MotionPhotoMetadata): MotionPhotoFile {
        require(still.isNotEmpty()) { "still must not be empty" }
        require(mp4.isNotEmpty()) { "mp4 must not be empty" }

        val xmp = MotionPhotoXmpWriter.write(metadata, mp4.size)

        val bytes = if (isJpeg(still)) {
            // JPEG: SOI(2 bytes) + APP1(XMP) + rest of JPEG + MP4
            still.copyOfRange(0, 2) + xmp + still.copyOfRange(2, still.size) + mp4
        } else {
            // HEIC/other: still + APP1(XMP) + MP4
            still + xmp + mp4
        }

        return MotionPhotoFile(
            bytes = bytes,
            videoOffset = still.size + xmp.size,
            videoLengthBytes = mp4.size,
        )
    }

    private fun isJpeg(still: ByteArray): Boolean =
        still.size >= 2 && still[0] == 0xFF.toByte() && still[1] == 0xD8.toByte()
}
