package com.arka.camera.engine.muxer

import com.arka.camera.engine.format.MotionPhotoMetadata
import com.arka.camera.engine.format.StillFormat
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.JUnit4

@RunWith(JUnit4::class)
class MotionPhotoMuxerTest {

    private val timestampUs = 1_396_532L

    @Test
    fun `mux inserts XMP after SOI and appends MP4 at declared offset`() {
        val jpeg = syntheticJpeg()
        val mp4 = syntheticMp4()
        val metadata = MotionPhotoMetadata(timestampUs)

        val result = MotionPhotoMuxer.mux(jpeg, mp4, metadata)
        val xmpSize = MotionPhotoXmpWriter.write(metadata, mp4.size).size

        assertArrayEquals(
            byteArrayOf(0xFF.toByte(), 0xD8.toByte()),
            result.bytes.copyOfRange(0, 2),
        )
        assertEquals(jpeg.size + xmpSize, result.videoOffset)
        assertEquals(mp4.size, result.videoLengthBytes)
        assertArrayEquals(mp4, result.bytes.copyOfRange(result.videoOffset, result.bytes.size))

        val xmp = result.bytes.copyOfRange(2, 2 + xmpSize).toString(Charsets.UTF_8)
        assert(xmp.contains("GCamera:MotionPhoto=\"1\""))
        assert(xmp.contains("GCamera:MotionPhotoPresentationTimestampUs=\"$timestampUs\""))
        assert(xmp.contains("Item:Length=\"${mp4.size}\""))
    }

    @Test
    fun `reader recovers metadata and video bytes`() {
        val mp4 = syntheticMp4()
        val result = MotionPhotoMuxer.mux(syntheticJpeg(), mp4, MotionPhotoMetadata(timestampUs))

        val parsed = MotionPhotoReader.read(result.bytes)

        assertNotNull(parsed)
        assertEquals(timestampUs, parsed!!.stillTimestampUs)
        assertEquals(mp4.size, parsed.videoLengthBytes)
        assertEquals(result.videoOffset, parsed.videoOffset)
        assertArrayEquals(mp4, parsed.videoBytes)
    }

    @Test
    fun `reader rejects a plain JPEG`() {
        assertNull(MotionPhotoReader.read(syntheticJpeg()))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `mux rejects empty still input`() {
        MotionPhotoMuxer.mux(byteArrayOf(), syntheticMp4(), MotionPhotoMetadata(timestampUs))
    }

    @Test
    fun `mux accepts empty mp4 for still-only mode`() {
        val jpeg = syntheticJpeg()
        val metadata = MotionPhotoMetadata(timestampUs, stillFormat = StillFormat.JPEG)

        val result = MotionPhotoMuxer.mux(jpeg, byteArrayOf(), metadata)

        // Empty MP4: no video appended
        assertEquals(0, result.videoLengthBytes)
        // Bytes should be JPEG + XMP (larger than original JPEG)
        assertTrue(result.bytes.size > jpeg.size)
        // Still starts with JPEG SOI marker
        assertTrue(result.bytes[0] == 0xFF.toByte() && result.bytes[1] == 0xD8.toByte())
    }

    @Test
    fun `metadata rejects negative timestamp`() {
        assertFalse(runCatching { MotionPhotoMetadata(-1) }.isSuccess)
    }

    @Test
    fun `container equality compares byte content`() {
        val metadata = MotionPhotoMetadata(timestampUs)
        val first = MotionPhotoMuxer.mux(syntheticJpeg(), syntheticMp4(), metadata)
        val second = MotionPhotoMuxer.mux(syntheticJpeg(), syntheticMp4(), metadata)

        assertEquals(first, second)
        assertEquals(first.hashCode(), second.hashCode())
    }

    private fun syntheticJpeg(): ByteArray =
        byteArrayOf(0xFF.toByte(), 0xD8.toByte()) +
            "exif-payload".toByteArray(Charsets.US_ASCII) +
            byteArrayOf(0xFF.toByte(), 0xD9.toByte())

    private fun syntheticMp4(): ByteArray =
        byteArrayOf(0, 0, 0, 24) + "ftypmp42".toByteArray(Charsets.US_ASCII) + ByteArray(16) +
            byteArrayOf(0, 0, 0, 16) + "mdat".toByteArray(Charsets.US_ASCII) + ByteArray(8)
}
