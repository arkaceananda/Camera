package com.arka.camera.engine.muxer

import com.arka.camera.engine.format.GyroSample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.JUnit4

@RunWith(JUnit4::class)
class MotionPhotoMp4MetadataTest {

    @Test
    fun `empty gyro leaves mp4 untouched`() {
        val mp4 = minimalMp4()
        val result = MotionPhotoMp4MetadataWriter.inject(mp4, emptyList())
        assertEquals(mp4.contentToString(), result.contentToString())
        assertTrue(MotionPhotoMp4MetadataReader.read(result).isEmpty())
    }

    @Test
    fun `gyro round-trips through mp4`() {
        val samples = listOf(
            GyroSample(0, 0.1f, -0.2f, 9.81f),
            GyroSample(16_667, 0.05f, 0.0f, -1.5f),
            GyroSample(33_333, -0.1f, 0.2f, 0.0f),
        )
        val mp4 = minimalMp4()
        val injected = MotionPhotoMp4MetadataWriter.inject(mp4, samples)

        // Injecting metadata must grow the MP4.
        assertTrue(injected.size > mp4.size)

        val readBack = MotionPhotoMp4MetadataReader.read(injected)
        assertEquals(samples.size, readBack.size)
        assertEquals(samples, readBack)
    }

    @Test
    fun `reader returns empty list for plain mp4 without metadata`() {
        assertTrue(MotionPhotoMp4MetadataReader.read(minimalMp4()).isEmpty())
    }

    /* ---------- fixtures ---------- */

    /** ftyp + empty moov + mdat, enough for the writer to insert `meta` after ftyp. */
    private fun minimalMp4(): ByteArray {
        val ftyp = buildFullBox("ftyp", 0, 0,
            "isom".toByteArray() +
                int32Bytes(0) +
                "isom".toByteArray() +
                "iso2".toByteArray())
        val moov = buildFullBox("moov", 0, 0, ByteArray(0))
        val mdat = buildFullBox("mdat", 0, 0, ByteArray(8))
        return ftyp + moov + mdat
    }

    private fun buildFullBox(type: String, version: Int, flags: Int, content: ByteArray): ByteArray {
        val size = 8 + 4 + content.size
        val typeBytes = type.toByteArray()
        val out = ByteArray(size)
        var p = 0
        writeInt32(out, p, size); p += 4
        System.arraycopy(typeBytes, 0, out, p, 4); p += 4
        out[p] = version.toByte()
        out[p + 1] = (flags shr 16).toByte()
        out[p + 2] = (flags shr 8).toByte()
        out[p + 3] = flags.toByte()
        p += 4
        System.arraycopy(content, 0, out, p, content.size)
        return out
    }

    private fun writeInt32(buf: ByteArray, off: Int, value: Int) {
        buf[off] = (value shr 24).toByte()
        buf[off + 1] = (value shr 16).toByte()
        buf[off + 2] = (value shr 8).toByte()
        buf[off + 3] = value.toByte()
    }

    private fun int32Bytes(value: Int): ByteArray {
        val b = ByteArray(4)
        writeInt32(b, 0, value)
        return b
    }
}
