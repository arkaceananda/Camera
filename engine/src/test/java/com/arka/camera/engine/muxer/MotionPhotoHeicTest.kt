package com.arka.camera.engine.muxer

import com.arka.camera.engine.format.GyroSample
import com.arka.camera.engine.format.MotionPhotoMetadata
import com.arka.camera.engine.format.StillFormat
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.JUnit4

@RunWith(JUnit4::class)
class MotionPhotoHeicTest {

    @Test
    fun `xmp uses image_heic mime for heic still format`() {
        val metadata = MotionPhotoMetadata(
            stillTimestampUs = 1_396_532L,
            gyroSamples = emptyList(),
            stillFormat = StillFormat.HEIC,
        )
        val mp4 = minimalMp4()
        val xmp = MotionPhotoXmpWriter.write(metadata, mp4.size)
        val xmpString = String(xmp, Charsets.UTF_8)

        assertTrue(xmpString.contains("image/heic"))
        assertFalse(xmpString.contains("image/jpeg"))
        assertTrue(xmpString.contains("video/mp4"))
    }

    @Test
    fun `xmp uses image_jpeg mime for jpeg still format`() {
        val metadata = MotionPhotoMetadata(
            stillTimestampUs = 1_396_532L,
            gyroSamples = emptyList(),
            stillFormat = StillFormat.JPEG,
        )
        val mp4 = minimalMp4()
        val xmp = MotionPhotoXmpWriter.write(metadata, mp4.size)
        val xmpString = String(xmp, Charsets.UTF_8)

        assertTrue(xmpString.contains("image/jpeg"))
        assertFalse(xmpString.contains("image/heic"))
    }

    @Test
    fun `mux round-trip preserves heic format`() {
        val heic = syntheticHeic()
        val mp4 = minimalMp4()
        val metadata = MotionPhotoMetadata(
            stillTimestampUs = 1_396_532L,
            gyroSamples = listOf(GyroSample(0, 0.1f, -0.2f, 9.81f)),
            stillFormat = StillFormat.HEIC,
        )
        val motionPhoto = MotionPhotoMuxer.mux(heic, mp4, metadata)

        val parsed = MotionPhotoReader.read(motionPhoto.bytes)
        assertNotNull(parsed)
        assertEquals(1_396_532L, parsed!!.stillTimestampUs)
        assertArrayEquals(mp4, parsed.videoBytes)
        val all = String(motionPhoto.bytes, Charsets.UTF_8)
        assertTrue(all.contains("image/heic"))
        assertFalse(all.contains("image/jpeg"))
    }

    /* ---------- fixtures ---------- */

    /** ftyp + empty moov + mdat, consistent box sizes. */
    private fun minimalMp4(): ByteArray {
        val ftyp = buildFullBox("ftyp", 0, 0,
            "isom".toByteArray() +
                int32Bytes(0) +
                "mp42".toByteArray() +
                "isom".toByteArray())
        val moov = buildFullBox("moov", 0, 0, ByteArray(0))
        val mdat = buildFullBox("mdat", 0, 0, ByteArray(8))
        return ftyp + moov + mdat
    }

    /** Minimal synthetic HEIC: ftyp box with major brand 'heic'. */
    private fun syntheticHeic(): ByteArray {
        val ftypContent = "heic".toByteArray() + int32Bytes(0) + "heic".toByteArray()
        return buildFullBox("ftyp", 0, 0, ftypContent)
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
