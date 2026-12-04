package com.arka.camera.engine.muxer

import com.arka.camera.engine.format.GyroSample
import java.nio.charset.Charset

/**
 * Injects a gyroscope metadata track into an MP4 byte stream produced by CameraX.
 *
 * CameraX's [androidx.camera.video.Recorder] emits a plain MP4 (ftyp/moov/mdat) with no
 * sensor metadata. Google/LMC Motion Photo stores gyroscope samples in the MP4 so a
 * player can stabilise/rewind the live photo. This writer post-processes the raw MP4 by
 * inserting a top-level `meta` box (ISO BMFF metadata box, handler `mdta`) carrying a
 * compact binary payload of gyro samples.
 *
 * Layout injected (right after `ftyp`, before `moov`):
 *   meta (full box, ver=0 flags=0)
 *     hdlr (handler_type = 'mdta', name = 'GyroHandle\0')
 *     gdat (custom box)
 *       int32  sampleCount
 *       repeat sampleCount:
 *         int64 timestampUs (big-endian)
 *         int32 x  (float32 bits, big-endian)
 *         int32 y  (float32 bits, big-endian)
 *         int32 z  (float32 bits, big-endian)
 *
 * When `gyroSamples` is empty the MP4 is returned untouched (keeps existing captures
 * byte-identical and keeps golden tests stable).
 */
object MotionPhotoMp4MetadataWriter {

    private const val META = "meta"
    private const val HDLR = "hdlr"
    private const val GDAT = "gdat"
    private const val HANDLER_META = "mdta"

    /**
     * Returns [mp4] unchanged when `gyroSamples` is empty, otherwise a new MP4 with the
     * gyroscope metadata track injected.
     */
    fun inject(mp4: ByteArray, gyroSamples: List<GyroSample>): ByteArray {
        if (gyroSamples.isEmpty()) return mp4

        val metaBox = buildMetaBox(gyroSamples)
        return insertAfterFtyp(mp4, metaBox)
    }

    private fun buildMetaBox(samples: List<GyroSample>): ByteArray {
        val hdlr = buildHdlrBox()
        val gdat = buildGdatBox(samples)
        return buildFullBox(META, hdlr + gdat)
    }

    private fun buildHdlrBox(): ByteArray {
        val name = "GyroHandle\u0000".toByteArray(Charset.defaultCharset())
        // hdlr full-box payload: pre_defined(4) + handler_type(4) + name
        val content = ByteArray(12 + name.size)
        var p = 0
        writeInt32(content, p, 0); p += 4 // pre_defined
        writeInt32(content, p, handlerTypeToInt()); p += 4 // handler_type 'mdta'
        System.arraycopy(name, 0, content, p, name.size)
        return buildFullBox(HDLR, content)
    }

    private fun handlerTypeToInt(): Int {
        val b = HANDLER_META.toByteArray(Charset.defaultCharset())
        return ((b[0].toInt() and 0xFF) shl 24) or
            ((b[1].toInt() and 0xFF) shl 16) or
            ((b[2].toInt() and 0xFF) shl 8) or
            (b[3].toInt() and 0xFF)
    }

    private fun buildGdatBox(samples: List<GyroSample>): ByteArray {
        val perSample = 8 + 4 + 4 + 4
        val content = ByteArray(4 + samples.size * perSample)
        var p = 0
        writeInt32(content, p, samples.size); p += 4
        for (s in samples) {
            writeInt64(content, p, s.timestampUs); p += 8
            writeFloat32(content, p, s.x); p += 4
            writeFloat32(content, p, s.y); p += 4
            writeFloat32(content, p, s.z); p += 4
        }
        return buildFullBox(GDAT, content)
    }

    /** Full box: size(4) + type(4) + version(0)+flags(0) + content. */
    private fun buildFullBox(type: String, content: ByteArray): ByteArray {
        val size = 8 + 4 + content.size
        val typeBytes = type.toByteArray(Charset.defaultCharset())
        val out = ByteArray(size)
        var p = 0
        writeInt32(out, p, size); p += 4
        System.arraycopy(typeBytes, 0, out, p, 4); p += 4
        // version(1) + flags(3) = 4 zero bytes
        p += 4
        System.arraycopy(content, 0, out, p, content.size)
        return out
    }

    private fun insertAfterFtyp(mp4: ByteArray, metaBox: ByteArray): ByteArray {
        require(mp4.size >= 8) { "mp4 too small to contain ftyp" }
        val ftypSize = readInt32(mp4, 0).takeIf { it > 0 } ?: mp4.size
        val insertAt = ftypSize.coerceAtMost(mp4.size)

        val out = ByteArray(mp4.size + metaBox.size)
        System.arraycopy(mp4, 0, out, 0, insertAt)
        System.arraycopy(metaBox, 0, out, insertAt, metaBox.size)
        System.arraycopy(mp4, insertAt, out, insertAt + metaBox.size, mp4.size - insertAt)
        return out
    }

    /* ---------- primitive big-endian codecs ---------- */

    private fun writeInt32(buf: ByteArray, off: Int, value: Int) {
        buf[off] = (value shr 24).toByte()
        buf[off + 1] = (value shr 16).toByte()
        buf[off + 2] = (value shr 8).toByte()
        buf[off + 3] = value.toByte()
    }

    private fun writeInt64(buf: ByteArray, off: Int, value: Long) {
        for (i in 0..7) buf[off + i] = (value shr (56 - i * 8)).toByte()
    }

    private fun writeFloat32(buf: ByteArray, off: Int, value: Float) {
        writeInt32(buf, off, java.lang.Float.floatToRawIntBits(value))
    }

    private fun readInt32(buf: ByteArray, off: Int): Int =
        ((buf[off].toInt() and 0xFF) shl 24) or
            ((buf[off + 1].toInt() and 0xFF) shl 16) or
            ((buf[off + 2].toInt() and 0xFF) shl 8) or
            (buf[off + 3].toInt() and 0xFF)
}
