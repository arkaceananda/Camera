package com.arka.camera.engine.muxer

import com.arka.camera.engine.format.GyroSample
import java.nio.charset.Charset

/**
 * Reads the gyroscope metadata track previously written by
 * [MotionPhotoMp4MetadataWriter] from an MP4 byte stream.
 *
 * Returns an empty list when no metadata track is present, so callers can treat every
 * MP4 as potentially carrying gyro data without special-casing.
 */
object MotionPhotoMp4MetadataReader {

    private const val META = "meta"
    private const val HDLR = "hdlr"
    private const val GDAT = "gdat"
    private const val HANDLER_META = "mdta"

    /** Gyro samples found in the MP4, empty if none were embedded. */
    fun read(mp4: ByteArray): List<GyroSample> {
        val metaBox = findBox(mp4, META) ?: return emptyList()
        val metaContent = boxContent(mp4, metaBox)

        val hdlrOk = findBox(metaContent, HDLR) != null &&
            handlerTypeMatches(metaContent)
        if (!hdlrOk) return emptyList()

        val gdatBox = findBox(metaContent, GDAT) ?: return emptyList()
        return decodeGdat(metaContent, gdatBox)
    }

    /* ---------- box navigation ---------- */

    private data class Box(val offset: Int, val size: Int, val type: String)

    /**
     * Walks boxes starting at [offset] within [buf] (respecting [end]) and returns the
     * first box whose 4-char type equals [wanted]. [wanted] differs between call sites
     * (`meta`, `hdlr`, `gdat`), so it is not constant.
     */
    private fun findBox(buf: ByteArray, wanted: String): Box? {
        var off = 0
        while (off + 8 <= buf.size) {
            val size = readInt32(buf, off)
            if (size <= 0) return null
            val type = readType(buf, off + 4)
            if (type == wanted) return Box(off, size, type)
            off += size
            if (off > buf.size) return null
        }
        return null
    }

    /**
     * Returns the payload of a full box: strips size(4)+type(4)+version+flags(4) =
     * 12-byte header. All boxes written by [MotionPhotoMp4MetadataWriter] are full boxes.
     */
    private fun boxContent(mp4: ByteArray, box: Box): ByteArray {
        val contentStart = box.offset + 12
        val contentEnd = box.offset + box.size
        return mp4.copyOfRange(contentStart, contentEnd.coerceAtMost(mp4.size))
    }

    private fun readType(buf: ByteArray, off: Int): String =
        String(buf, off, 4, Charset.defaultCharset())

    private fun handlerTypeMatches(metaContent: ByteArray): Boolean {
        val hdlr = findBox(metaContent, HDLR) ?: return false
        val hdlrPayload = boxContent(metaContent, hdlr)
        // hdlr payload: pre_defined(4) + handler_type(4) + name
        if (hdlrPayload.size < 8) return false
        val handlerType = readType(hdlrPayload, 4)
        return handlerType == HANDLER_META
    }

    /* ---------- gdat decode ---------- */

    private fun decodeGdat(metaContent: ByteArray, gdat: Box): List<GyroSample> {
        // gdat payload: int32 count + samples (version+flags already stripped by boxContent)
        val payload = boxContent(metaContent, gdat)
        if (payload.size < 4) return emptyList()
        val count = readInt32(payload, 0)
        val bytesPerSample = 8L + 3 * 4L // timestampUs(i64) + x, y, z (f32 each)
        if (count < 0 || payload.size.toLong() < 4L + count.toLong() * bytesPerSample) return emptyList()

        val samples = ArrayList<GyroSample>(count)
        var p = 4
        repeat(count) {
            val timestampUs = readInt64(payload, p); p += 8
            val x = readFloat32(payload, p); p += 4
            val y = readFloat32(payload, p); p += 4
            val z = readFloat32(payload, p); p += 4
            samples.add(GyroSample(timestampUs, x, y, z))
        }
        return samples
    }

    /* ---------- primitive big-endian codecs ---------- */

    private fun readInt32(buf: ByteArray, off: Int): Int =
        ((buf[off].toInt() and 0xFF) shl 24) or
            ((buf[off + 1].toInt() and 0xFF) shl 16) or
            ((buf[off + 2].toInt() and 0xFF) shl 8) or
            (buf[off + 3].toInt() and 0xFF)

    private fun readInt64(buf: ByteArray, off: Int): Long {
        var value = 0L
        for (i in 0..7) {
            value = value shl 8 or (buf[off + i].toInt() and 0xFF).toLong()
        }
        return value
    }

    private fun readFloat32(buf: ByteArray, off: Int): Float =
        java.lang.Float.intBitsToFloat(readInt32(buf, off))
}
