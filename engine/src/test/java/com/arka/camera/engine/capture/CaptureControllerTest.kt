package com.arka.camera.engine.capture

import com.arka.camera.engine.api.EngineConfig
import com.arka.camera.engine.api.EngineState
import com.arka.camera.engine.format.GyroSample
import com.arka.camera.engine.muxer.MotionPhotoMp4MetadataReader
import com.arka.camera.engine.muxer.MotionPhotoReader
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.JUnit4

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(JUnit4::class)
class CaptureControllerTest {

    @Test
    fun `default motion duration is three seconds`() {
        assertEquals(3_000L, EngineConfig.DEFAULT_MOTION_DURATION_MS)
    }

    @Test
    fun `capture records stills and muxes after the configured duration`() = runTest {
        val events = mutableListOf<String>()
        val recorder = FakeRecorder(events)
        val controller = CaptureController(FakeStillSource(events), recorder)

        val result = controller.capture(
            config = EngineConfig(motionDurationMs = 3_000L, includeAudio = true),
            stillTimestampUs = { 1_396_532L },
        )

        assertEquals(3_000L, currentTime)
        assertEquals(listOf("start", "still", "stop"), events)
        assertEquals(true, recorder.audioEnabled)
        assertFalse(recorder.cancelled)
        assertTrue(controller.state.value is EngineState.Ready)

        val parsed = MotionPhotoReader.read(result.motionPhoto.bytes)
        assertNotNull(parsed)
        assertEquals(1_396_532L, parsed!!.stillTimestampUs)
        assertArrayEquals(recorder.mp4, parsed.videoBytes)
    }

    @Test
    fun `audio flag is forwarded to the recorder`() = runTest {
        val recorder = FakeRecorder(mutableListOf())
        val controller = CaptureController(FakeStillSource(mutableListOf()), recorder)

        controller.capture(EngineConfig(includeAudio = false), stillTimestampUs = { 0L })

        assertEquals(false, recorder.audioEnabled)
    }

    @Test
    fun `failure cancels the active recording and emits Failed`() = runTest {
        val recorder = FakeRecorder(mutableListOf())
        val controller = CaptureController(FailingStillSource(), recorder)

        val error = runCatching { controller.capture(EngineConfig(), stillTimestampUs = { 0L }) }.exceptionOrNull()

        assertNotNull(error)
        assertTrue(recorder.cancelled)
        assertTrue(controller.state.value is EngineState.Failed)
    }

    @Test
    fun `capture injects gyro metadata track into the muxed mp4`() = runTest {
        val gyro = listOf(
            GyroSample(0, 0.1f, -0.2f, 9.81f),
            GyroSample(16_667, 0.05f, 0.0f, -1.5f),
        )
        val recorder = FakeRecorder(mutableListOf())
        val controller = CaptureController(FakeStillSource(mutableListOf()), recorder)

        val result = controller.capture(
            config = EngineConfig(motionDurationMs = 3_000L, includeAudio = true),
            stillTimestampUs = { 1_396_532L },
            gyroSamples = gyro,
        )

        val parsed = MotionPhotoReader.read(result.motionPhoto.bytes)
        assertNotNull(parsed)
        val mp4 = parsed!!.videoBytes
        // The muxed MP4 now carries the gyro metadata track.
        val readBack = MotionPhotoMp4MetadataReader.read(mp4)
        assertEquals(gyro.size, readBack.size)
        assertEquals(gyro, readBack)
    }

    @Test
    fun `capture without motion produces still-only output (no video)`() = runTest {
        val events = mutableListOf<String>()
        val recorder = FakeRecorder(events)
        val controller = CaptureController(FakeStillSource(events), recorder)

        val result = controller.capture(
            config = EngineConfig(motionDurationMs = 3_000L, includeAudio = true, includeMotion = false),
            stillTimestampUs = { 1_396_532L },
        )

        // No recording started, no delay, no stop
        assertEquals(listOf("still"), events)
        assertFalse(recorder.cancelled)
        assertTrue(controller.state.value is EngineState.Ready)

        val resultBytes = result.motionPhoto.bytes
        // Still-only: JPEG + XMP, no MP4 appended
        assertEquals(0, result.motionPhoto.videoLengthBytes)
        assertTrue(resultBytes.size > 0)
        assertTrue(resultBytes[0] == 0xFF.toByte() && resultBytes[1] == 0xD8.toByte()) // starts with JPEG SOI

        // Reader should still parse it (stillTimestamp present, no video)
        val parsed = MotionPhotoReader.read(resultBytes)
        assertNotNull(parsed)
        assertEquals(1_396_532L, parsed!!.stillTimestampUs)
        assertEquals(0, parsed.videoLengthBytes)
        assertTrue(parsed.videoBytes.isEmpty())
    }

    private class FakeStillSource(private val events: MutableList<String>) : StillImageSource {
        override suspend fun captureJpeg(): ByteArray {
            events += "still"
            return byteArrayOf(0xFF.toByte(), 0xD8.toByte()) +
                "exif".toByteArray() +
                byteArrayOf(0xFF.toByte(), 0xD9.toByte())
        }
    }

    private class FailingStillSource : StillImageSource {
        override suspend fun captureJpeg(): ByteArray = throw IllegalStateException("capture failed")
    }

    private class FakeRecorder(private val events: MutableList<String>) : MotionVideoRecorder {
        var audioEnabled: Boolean? = null
        var cancelled: Boolean = false
        // Well-formed minimal MP4: ftyp(24) + moov(8) + mdat(16), consistent box sizes.
        val mp4: ByteArray = minimalMp4()

        override suspend fun start(includeAudio: Boolean) {
            events += "start"
            audioEnabled = includeAudio
        }

        override suspend fun stop(): ByteArray {
            events += "stop"
            return mp4
        }

        override suspend fun cancel() {
            cancelled = true
        }
    }
}

/* ---------- shared test fixtures (top-level, file scope) ---------- */

/** ftyp + empty moov + mdat, consistent box sizes for metadata injection round-trip. */
private fun minimalMp4(): ByteArray {
    val ftyp = buildFullBox("ftyp", 0, 0,
        "isom".toByteArray() + int32Bytes(0) + "mp42".toByteArray() + "isom".toByteArray())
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
