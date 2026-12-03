package com.arka.camera.engine.muxer

import com.arka.camera.engine.format.MotionPhotoMetadata

/** Result of combining a still JPEG with its motion video. */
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

/** Appends the MP4 verbatim after the JPEG and indexes it with XMP. */
object MotionPhotoMuxer {

    fun mux(jpeg: ByteArray, mp4: ByteArray, metadata: MotionPhotoMetadata): MotionPhotoFile {
        require(jpeg.size >= 2 && jpeg[0] == 0xFF.toByte() && jpeg[1] == 0xD8.toByte()) {
            "input must start with a JPEG SOI marker"
        }
        require(mp4.isNotEmpty()) { "mp4 must not be empty" }

        val xmp = MotionPhotoXmpWriter.write(metadata, mp4.size)
        val bytes = jpeg.copyOfRange(0, 2) + xmp + jpeg.copyOfRange(2, jpeg.size) + mp4

        return MotionPhotoFile(
            bytes = bytes,
            videoOffset = jpeg.size + xmp.size,
            videoLengthBytes = mp4.size,
        )
    }
}
