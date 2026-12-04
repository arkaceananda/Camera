package com.arka.camera.engine.capture

import com.arka.camera.engine.api.EngineConfig
import com.arka.camera.engine.api.EngineState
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

    private class FakeStillSource(private val events: MutableList<String>) : StillImageSource {
        override suspend fun captureJpeg(): ByteArray {
            events += "still"
            return byteArrayOf(0xFF.toByte(), 0xD8.toByte()) + "exif".toByteArray() +
                byteArrayOf(0xFF.toByte(), 0xD9.toByte())
        }
    }

    private class FailingStillSource : StillImageSource {
        override suspend fun captureJpeg(): ByteArray = throw IllegalStateException("capture failed")
    }

    private class FakeRecorder(private val events: MutableList<String>) : MotionVideoRecorder {
        var audioEnabled: Boolean? = null
        var cancelled: Boolean = false
        val mp4: ByteArray = byteArrayOf(0, 0, 0, 24) + "ftypmp42".toByteArray() + ByteArray(16)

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
