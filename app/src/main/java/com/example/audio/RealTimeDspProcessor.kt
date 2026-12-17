package com.example.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Allocation-free real-time voice DSP processor designed for low-latency audio threads
 * and smooth execution on low-end Android devices.
 */
class RealTimeDspProcessor(
    sampleRate: Int = 48_000
) {
    companion object {
        private const val RING_SIZE = 4096
        private const val RING_MASK = RING_SIZE - 1
        private const val ECHO_SIZE = 16384
        private const val ECHO_MASK = ECHO_SIZE - 1
        private const val TWO_PI = (2.0 * PI).toFloat()
    }

    private var currentSampleRate: Int = sampleRate
    private val pitchRing = FloatArray(RING_SIZE)
    private var writeIndex = 0
    private var pitchPhase = 0f

    private val echoRing = FloatArray(ECHO_SIZE)
    private var echoWriteIndex = 0

    // DC blocker state
    private var dcPrevIn = 0f
    private var dcPrevOut = 0f

    // Noise gate envelope state
    private var rmsEnvelope = 0f
    private var gateGain = 1f

    // Biquad 1: Low-shelf warmth filter (~210 Hz)
    private var wB0 = 1f
    private var wB1 = 0f
    private var wB2 = 0f
    private var wA1 = 0f
    private var wA2 = 0f
    private var wX1 = 0f
    private var wX2 = 0f
    private var wY1 = 0f
    private var wY2 = 0f

    // Biquad 2: Formant/Clarity presence peaking filter (~2.2-3.4 kHz)
    private var cB0 = 1f
    private var cB1 = 0f
    private var cB2 = 0f
    private var cA1 = 0f
    private var cA2 = 0f
    private var cX1 = 0f
    private var cX2 = 0f
    private var cY1 = 0f
    private var cY2 = 0f

    @Volatile
    private var params: DspParams = VoicePresets.all.first().params

    @Volatile
    private var ecoBufferMode: Boolean = false

    private var lastWarmth = Float.NaN
    private var lastClarity = Float.NaN
    private var lastFormant = Float.NaN
    private var lastCalcSampleRate = -1

    fun configure(sampleRate: Int, ecoMode: Boolean) {
        currentSampleRate = sampleRate.coerceIn(16_000, 96_000)
        ecoBufferMode = ecoMode
        lastCalcSampleRate = -1
    }

    fun updateParams(newParams: DspParams) {
        params = newParams
    }

    fun reset() {
        pitchRing.fill(0f)
        echoRing.fill(0f)
        writeIndex = 0
        pitchPhase = 0f
        echoWriteIndex = 0
        dcPrevIn = 0f
        dcPrevOut = 0f
        rmsEnvelope = 0f
        gateGain = 1f
        wX1 = 0f; wX2 = 0f; wY1 = 0f; wY2 = 0f
        cX1 = 0f; cX2 = 0f; cY1 = 0f; cY2 = 0f
        lastCalcSampleRate = -1
    }

    data class MeterReading(
        val inputDb: Float,
        val outputDb: Float
    )

    /**
     * Processes PCM16 mono samples in-place from [input] into [output] without allocating objects.
     * Returns RMS dB readings for UI telemetry.
     */
    fun processBlock(
        input: ShortArray,
        output: ShortArray,
        length: Int,
        waveformOut: FloatArray? = null
    ): MeterReading {
        val active = params
        refreshFiltersIfNeeded(active)

        val grainSize = if (ecoBufferMode) 1536f else 1024f
        val pitchRatio = 2.0.pow((active.pitchSemitones / 12.0)).toFloat().coerceIn(0.45f, 2.2f)
        val pitchActive = abs(active.pitchSemitones) > 0.08f
        val phaseStep = (1f - pitchRatio) / grainSize

        val gateThreshold = 10.0.pow((active.noiseGateDb / 20.0)).toFloat()
        val inputGain = active.inputGain.coerceIn(0.2f, 3.0f)
        val outputVol = active.monitorVolume.coerceIn(0f, 1.8f)
        val warmthAmt = active.warmth.coerceIn(0f, 1f)
        val echoMix = active.echoMix.coerceIn(0f, 0.5f)
        val echoDelaySamples = (currentSampleRate * 0.135f).toInt().coerceIn(512, ECHO_SIZE - 4)

        var inEnergy = 0.0
        var outEnergy = 0.0

        val wfBins = waveformOut?.size ?: 0
        val wfStep = if (wfBins > 0) max(1, length / wfBins) else 1
        if (waveformOut != null) {
            for (b in 0 until wfBins) waveformOut[b] = 0f
        }

        for (i in 0 until length) {
            val raw = input[i] * (1f / 32768f)
            inEnergy += (raw * raw).toDouble()

            // 1. Input gain + DC blocker (~75Hz high-pass removes mic wind/rumble)
            val gained = raw * inputGain
            val dcFree = gained - dcPrevIn + 0.992f * dcPrevOut
            dcPrevIn = gained
            dcPrevOut = dcFree

            // 2. Smooth RMS noise gate
            val sq = dcFree * dcFree
            val envAlpha = if (sq > rmsEnvelope) 0.03f else 0.0025f
            rmsEnvelope += envAlpha * (sq - rmsEnvelope)
            val rms = sqrt(rmsEnvelope.coerceAtLeast(1e-12f))
            val targetGate = if (rms >= gateThreshold) {
                1f
            } else {
                (rms / gateThreshold).coerceIn(0.03f, 1f)
            }
            val gateAlpha = if (targetGate > gateGain) 0.08f else 0.006f
            gateGain += gateAlpha * (targetGate - gateGain)
            val gated = dcFree * gateGain

            // 3. Ring buffer write + optional dual-head COLA pitch shifting
            pitchRing[writeIndex] = gated
            val pitched = if (!pitchActive) {
                gated
            } else {
                val ph1 = pitchPhase
                var ph2 = ph1 + 0.5f
                if (ph2 >= 1f) ph2 -= 1f

                val s1 = readInterpolated(writeIndex, ph1 * grainSize)
                val s2 = readInterpolated(writeIndex, ph2 * grainSize)

                val w1 = 0.5f * (1f - cos(TWO_PI * ph1))
                val w2 = 1f - w1

                var nextPhase = ph1 + phaseStep
                while (nextPhase < 0f) nextPhase += 1f
                while (nextPhase >= 1f) nextPhase -= 1f
                pitchPhase = nextPhase

                s1 * w1 + s2 * w2
            }
            writeIndex = (writeIndex + 1) and RING_MASK

            // 4. Warmth low-shelf + gentle vocal harmonic saturation
            val wOut = wB0 * pitched + wB1 * wX1 + wB2 * wX2 - wA1 * wY1 - wA2 * wY2
            wX2 = wX1; wX1 = pitched
            wY2 = wY1; wY1 = wOut

            val satInput = wOut * (1f + warmthAmt * 0.65f)
            val sat = satInput * (27f + satInput * satInput) / (27f + 9f * satInput * satInput)
            val warmed = wOut * (1f - warmthAmt * 0.3f) + sat * (warmthAmt * 0.3f)

            // 5. Clarity & formant presence EQ
            val cOut = cB0 * warmed + cB1 * cX1 + cB2 * cX2 - cA1 * cY1 - cA2 * cY2
            cX2 = cX1; cX1 = warmed
            cY2 = cY1; cY1 = cOut

            // 6. Optional subtle room echo
            val delayedIdx = (echoWriteIndex - echoDelaySamples) and ECHO_MASK
            val delayed = echoRing[delayedIdx]
            echoRing[echoWriteIndex] = cOut + delayed * 0.28f
            echoWriteIndex = (echoWriteIndex + 1) and ECHO_MASK
            val mixed = if (echoMix > 0.005f) {
                cOut * (1f - echoMix * 0.35f) + delayed * echoMix
            } else {
                cOut
            }

            // 7. Output volume + soft peak limiter
            val scaled = mixed * outputVol
            val limited = softLimit(scaled)
            outEnergy += (limited * limited).toDouble()

            val pcm = (limited * 32767f).toInt().coerceIn(-32768, 32767).toShort()
            output[i] = pcm

            if (waveformOut != null && wfBins > 0) {
                val bin = min(wfBins - 1, i / wfStep)
                val absVal = abs(limited)
                if (absVal > waveformOut[bin]) {
                    waveformOut[bin] = absVal
                }
            }
        }

        val inRms = sqrt((inEnergy / max(1, length)).coerceAtLeast(1e-10))
        val outRms = sqrt((outEnergy / max(1, length)).coerceAtLeast(1e-10))
        return MeterReading(
            inputDb = (20.0 * log10(inRms)).toFloat().coerceIn(-60f, 0f),
            outputDb = (20.0 * log10(outRms)).toFloat().coerceIn(-60f, 0f)
        )
    }

    private fun readInterpolated(curWrite: Int, delaySamples: Float): Float {
        val dInt = delaySamples.toInt()
        val frac = delaySamples - dInt
        val idx0 = (curWrite - dInt) and RING_MASK
        val idx1 = (curWrite - dInt - 1) and RING_MASK
        val s0 = pitchRing[idx0]
        val s1 = pitchRing[idx1]
        return s0 + frac * (s1 - s0)
    }

    private fun softLimit(x: Float): Float {
        val ax = abs(x)
        if (ax <= 0.78f) return x
        val excess = ax - 0.78f
        val compressed = 0.78f + excess / (1f + excess * 3.5f)
        return if (x >= 0f) min(0.97f, compressed) else -min(0.97f, compressed)
    }

    private fun refreshFiltersIfNeeded(active: DspParams) {
        if (
            lastCalcSampleRate == currentSampleRate &&
            lastWarmth == active.warmth &&
            lastClarity == active.clarity &&
            lastFormant == active.formantShift
        ) {
            return
        }
        lastCalcSampleRate = currentSampleRate
        lastWarmth = active.warmth
        lastClarity = active.clarity
        lastFormant = active.formantShift

        // Low-shelf at 210 Hz: warmth + negative formant shift adds chest resonance
        val warmthGainDb = (active.warmth * 6.5f) + ((-active.formantShift) * 5.0f)
        computeLowShelf(freqHz = 210f, gainDb = warmthGainDb)

        // Peaking presence filter at 2.6 kHz shifted by formantShift
        val centerFreq = (2600f + active.formantShift * 950f).coerceIn(1400f, 4200f)
        val clarityGainDb = (active.clarity * 6.0f) + (active.formantShift * 4.5f)
        computePeaking(freqHz = centerFreq, q = 1.0f, gainDb = clarityGainDb)
    }

    private fun computeLowShelf(freqHz: Float, gainDb: Float) {
        val a = 10.0.pow(gainDb / 40.0).toFloat()
        val w0 = TWO_PI * freqHz / currentSampleRate
        val cosW = cos(w0)
        val sinW = sin(w0)
        val alpha = sinW / 2f * sqrt(2f)
        val twoSqrtAAlpha = 2f * sqrt(a) * alpha

        val b0 = a * ((a + 1f) - (a - 1f) * cosW + twoSqrtAAlpha)
        val b1 = 2f * a * ((a - 1f) - (a + 1f) * cosW)
        val b2 = a * ((a + 1f) - (a - 1f) * cosW - twoSqrtAAlpha)
        val a0 = (a + 1f) + (a - 1f) * cosW + twoSqrtAAlpha
        val a1 = -2f * ((a - 1f) + (a + 1f) * cosW)
        val a2 = (a + 1f) + (a - 1f) * cosW - twoSqrtAAlpha

        wB0 = b0 / a0
        wB1 = b1 / a0
        wB2 = b2 / a0
        wA1 = a1 / a0
        wA2 = a2 / a0
    }

    private fun computePeaking(freqHz: Float, q: Float, gainDb: Float) {
        val a = 10.0.pow(gainDb / 40.0).toFloat()
        val w0 = TWO_PI * freqHz / currentSampleRate
        val cosW = cos(w0)
        val sinW = sin(w0)
        val alpha = sinW / (2f * q)

        val b0 = 1f + alpha * a
        val b1 = -2f * cosW
        val b2 = 1f - alpha * a
        val a0 = 1f + alpha / a
        val a1 = -2f * cosW
        val a2 = 1f - alpha / a

        cB0 = b0 / a0
        cB1 = b1 / a0
        cB2 = b2 / a0
        cA1 = a1 / a0
        cA2 = a2 / a0
    }
}
