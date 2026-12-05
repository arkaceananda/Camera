package com.arka.camera.engine.muxer

import com.arka.camera.engine.format.MotionPhotoFormat

/** Parsed view of a Motion Photo container. */
class ParsedMotionPhoto(
    val stillTimestampUs: Long,
    val videoLengthBytes: Int,
    val videoOffset: Int,
    val videoBytes: ByteArray,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ParsedMotionPhoto) return false
        return stillTimestampUs == other.stillTimestampUs &&
            videoLengthBytes == other.videoLengthBytes &&
            videoOffset == other.videoOffset &&
            videoBytes.contentEquals(other.videoBytes)
    }

    override fun hashCode(): Int {
        var result = stillTimestampUs.hashCode()
        result = 31 * result + videoLengthBytes
        result = 31 * result + videoOffset
        result = 31 * result + videoBytes.contentHashCode()
        return result
    }

    override fun toString(): String =
        "ParsedMotionPhoto(timestampUs=$stillTimestampUs, videoLengthBytes=$videoLengthBytes, " +
            "videoOffset=$videoOffset)"
}

/** Reads back a Motion Photo; useful for tests and integrity checks. */
object MotionPhotoReader {

    private val timestampRegex = Regex("""GCamera:MotionPhotoPresentationTimestampUs="(\d+)"""")
    private val videoLengthRegex = Regex("""Item:Mime="video/mp4"[^>]*Item:Length="(\d+)"""")
    private const val xmpEndTag = "</x:xmpmeta>"

    fun read(bytes: ByteArray): ParsedMotionPhoto? {
        val (xmp, xmpEndOffset) = extractXmp(bytes) ?: return null
        val timestampUs = timestampRegex.find(xmp)?.groupValues?.get(1)?.toLongOrNull() ?: return null
        val declaredLength = videoLengthRegex.find(xmp)?.groupValues?.get(1)?.toIntOrNull() ?: return null

        // Still-only mode: no MP4 appended, videoLengthBytes = 0
        if (declaredLength == 0) {
            return ParsedMotionPhoto(
                stillTimestampUs = timestampUs,
                videoLengthBytes = 0,
                videoOffset = bytes.size,
                videoBytes = ByteArray(0),
            )
        }

        val ftyp = indexOfAscii(bytes, "ftyp", startFrom = xmpEndOffset) ?: return null
        val videoOffset = ftyp - 4
        val declaredEnd = videoOffset + declaredLength
        if (declaredEnd != bytes.size) return null

        return ParsedMotionPhoto(
            stillTimestampUs = timestampUs,
            videoLengthBytes = declaredLength,
            videoOffset = videoOffset,
            videoBytes = bytes.copyOfRange(videoOffset, bytes.size),
        )
    }

    private fun extractXmp(bytes: ByteArray): Pair<String, Int>? {
        val marker = MotionPhotoFormat.XMP_HEADER.dropLast(1)
        val position = indexOfAscii(bytes, marker) ?: return null
        val start = position + marker.length
        val end = indexOfAscii(bytes, xmpEndTag, startFrom = start) ?: return null
        val endOffset = end + xmpEndTag.length
        return bytes.copyOfRange(start, endOffset).toString(Charsets.UTF_8) to endOffset
    }

    private fun indexOfAscii(bytes: ByteArray, needle: String, startFrom: Int = 0): Int? {
        val target = needle.toByteArray(Charsets.US_ASCII)
        if (target.isEmpty() || startFrom > bytes.size - target.size) return null
        outer@ for (i in startFrom..bytes.size - target.size) {
            for (j in target.indices) {
                if (bytes[i + j] != target[j]) continue@outer
            }
            return i
        }
        return null
    }
}
