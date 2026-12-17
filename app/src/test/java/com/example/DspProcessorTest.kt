package com.example

import com.example.audio.DspParams
import com.example.audio.RealTimeDspProcessor
import com.example.audio.VoicePresets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class DspProcessorTest {

    @Test
    fun `dsp processor outputs finite bounded pcm samples across all presets`() {
        val processor = RealTimeDspProcessor(sampleRate = 48_000)
        val blockSize = 512
        val input = ShortArray(blockSize) { i ->
            (sin(2.0 * PI * 220.0 * i / 48_000.0) * 16_000.0).toInt().toShort()
        }
        val output = ShortArray(blockSize)
        val waveform = FloatArray(28)

        VoicePresets.all.forEach { preset ->
            processor.reset()
            processor.updateParams(preset.params)
            var reading = RealTimeDspProcessor.MeterReading(-60f, -60f)
            repeat(4) {
                reading = processor.processBlock(input, output, blockSize, waveform)
            }
            assertFalse(reading.inputDb.isNaN())
            assertFalse(reading.outputDb.isNaN())
            assertTrue("Expected audible output for ${preset.name}", output.any { abs(it.toInt()) > 100 })
            assertTrue("Waveform bars should stay normalized", waveform.all { it in 0f..1f })
        }
    }

    @Test
    fun `noise gate attenuates near silent floor`() {
        val processor = RealTimeDspProcessor(sampleRate = 48_000)
        processor.updateParams(
            DspParams(
                pitchSemitones = 0f,
                noiseGateDb = -30f,
                warmth = 0f,
                clarity = 0f,
                echoMix = 0f,
                inputGain = 1f,
                monitorVolume = 1f
            )
        )
        val blockSize = 1024
        val quietInput = ShortArray(blockSize) { i ->
            if (i % 2 == 0) 20 else -20
        }
        val output = ShortArray(blockSize)
        repeat(4) {
            processor.processBlock(quietInput, output, blockSize)
        }
        val maxOut = output.maxOf { abs(it.toInt()) }
        assertTrue("Expected noise gate attenuation, got max=$maxOut", maxOut < 20)
        assertEquals(blockSize, output.size)
    }

    @Test
    fun `wav writer produces valid riff header and safe idempotent close`() {
        val tempFile = java.io.File.createTempFile("vox_test_", ".wav")
        try {
            val writer = com.example.audio.WavWriter(tempFile, sampleRate = 48_000)
            val samples = ShortArray(4800) { 1000 }
            writer.writeSamples(samples, samples.size)
            val durationMs = writer.close()
            // Second close and write after close must remain safe no-ops
            writer.writeSamples(samples, samples.size)
            val durationAgain = writer.close()

            assertEquals(100L, durationMs)
            assertEquals(100L, durationAgain)
            assertEquals(44L + 4800L * 2L, tempFile.length())
            val bytes = tempFile.readBytes()
            assertEquals("RIFF", String(bytes, 0, 4, Charsets.US_ASCII))
            assertEquals("WAVE", String(bytes, 8, 4, Charsets.US_ASCII))
        } finally {
            tempFile.delete()
        }
    }
}
