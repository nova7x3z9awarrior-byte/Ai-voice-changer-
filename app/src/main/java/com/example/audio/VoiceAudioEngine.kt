package com.example.audio

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.NoiseSuppressor
import android.os.Build
import android.os.Process
import android.util.Log
import com.example.data.RecordingItem
import com.example.data.RecordingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.io.File
import java.io.RandomAccessFile
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.max

data class EngineState(
    val isEngineRunning: Boolean = false,
    val isMonitoring: Boolean = false,
    val isRecording: Boolean = false,
    val isLoopbackMode: Boolean = false,
    val isBubbleActive: Boolean = false,
    val ecoBufferMode: Boolean = false,
    val hardwareNsEnabled: Boolean = true,
    val allowSpeakerMonitor: Boolean = false,
    val hasSafeMonitorDevice: Boolean = false,
    val estimatedLatencyMs: Int = 18,
    val sampleRateHz: Int = 48_000,
    val inputLevelDb: Float = -60f,
    val outputLevelDb: Float = -60f,
    val waveformBars: List<Float> = List(28) { 0.04f },
    val activeParams: DspParams = VoicePresets.all.first().params,
    val recordingDurationMs: Long = 0L,
    val outputRoutes: List<AudioRouteOption> = emptyList(),
    val inputRoutes: List<AudioRouteOption> = emptyList(),
    val selectedOutputDeviceId: Int? = null,
    val selectedInputDeviceId: Int? = null,
    val lastSavedRecording: RecordingItem? = null,
    val errorMessage: String? = null
)

class VoiceAudioEngine private constructor(context: Context) {

    companion object {
        private const val TAG = "VoiceAudioEngine"
        private const val WAVEFORM_BINS = 28

        @Volatile
        private var instance: VoiceAudioEngine? = null

        fun getInstance(context: Context): VoiceAudioEngine {
            return instance ?: synchronized(this) {
                instance ?: VoiceAudioEngine(context.applicationContext).also { instance = it }
            }
        }
    }

    private val appContext = context.applicationContext
    val recordingsRepository = RecordingsRepository(appContext)
    val deviceMonitor: AudioDeviceMonitor = AudioDeviceMonitor(appContext) {
        syncDeviceRoutes()
    }
    private val dsp = RealTimeDspProcessor()

    private val _state = MutableStateFlow(
        EngineState(
            sampleRateHz = deviceMonitor.getOptimalSampleRate(),
            hasSafeMonitorDevice = deviceMonitor.hasSafeMonitorDevice.value,
            outputRoutes = deviceMonitor.outputRoutes.value,
            inputRoutes = deviceMonitor.inputRoutes.value
        )
    )
    val state: StateFlow<EngineState> = _state.asStateFlow()

    private val engineLock = Any()
    private var workerThread: Thread? = null

    @Volatile
    private var keepRunning = false

    @Volatile
    private var monitoringRequested = false

    @Volatile
    private var recordingRequested = false

    @Volatile
    private var wavWriter: WavWriter? = null

    @Volatile
    private var activeRecordingId: String? = null

    @Volatile
    private var activeRecordingStartMs: Long = 0L

    @Volatile
    private var activeAudioTrack: AudioTrack? = null

    @Volatile
    private var activeAudioRecord: AudioRecord? = null

    init {
        syncDeviceRoutes()
    }

    fun syncDeviceRoutes() {
        deviceMonitor.refreshDevices()
        val outs = deviceMonitor.outputRoutes.value
        val ins = deviceMonitor.inputRoutes.value
        val safe = deviceMonitor.hasSafeMonitorDevice.value

        var unpluggedDuringMonitor = false
        _state.update { cur ->
            val validSelectedOut = cur.selectedOutputDeviceId?.takeIf { id -> outs.any { it.id == id } }
            val validSelectedIn = cur.selectedInputDeviceId?.takeIf { id -> ins.any { it.id == id } }
            if (cur.isMonitoring && !safe && !cur.allowSpeakerMonitor) {
                unpluggedDuringMonitor = true
            }
            cur.copy(
                outputRoutes = outs,
                inputRoutes = ins,
                hasSafeMonitorDevice = safe,
                selectedOutputDeviceId = validSelectedOut,
                selectedInputDeviceId = validSelectedIn
            )
        }

        if (unpluggedDuringMonitor) {
            stopMonitoring()
            _state.update {
                it.copy(errorMessage = "Headphones unplugged — live monitor paused to prevent feedback.")
            }
        }
    }

    fun selectPreset(presetId: String) {
        val preset = VoicePresets.byId(presetId)
        updateParams(preset.params)
    }

    fun cyclePreset() {
        val list = VoicePresets.all
        val currentId = _state.value.activeParams.presetId
        val idx = list.indexOfFirst { it.id == currentId }
        val next = list[(idx + 1) % list.size]
        updateParams(next.params)
    }

    fun updateParams(newParams: DspParams) {
        dsp.updateParams(newParams)
        _state.update { it.copy(activeParams = newParams) }
    }

    fun setEcoBufferMode(enabled: Boolean) {
        if (_state.value.ecoBufferMode == enabled) return
        _state.update { it.copy(ecoBufferMode = enabled) }
        restartEngineIfActive()
    }

    fun setHardwareNoiseSuppression(enabled: Boolean) {
        if (_state.value.hardwareNsEnabled == enabled) return
        _state.update { it.copy(hardwareNsEnabled = enabled) }
        restartEngineIfActive()
    }

    fun setAllowSpeakerMonitor(allow: Boolean) {
        _state.update { it.copy(allowSpeakerMonitor = allow, errorMessage = null) }
    }

    fun setLoopbackMode(enabled: Boolean) {
        _state.update { it.copy(isLoopbackMode = enabled, errorMessage = null) }
        restartEngineIfActive()
    }

    fun selectOutputDevice(deviceId: Int?) {
        _state.update { it.copy(selectedOutputDeviceId = deviceId) }
        val track = activeAudioTrack
        if (track != null) {
            val targetInfo = deviceId?.let { id ->
                deviceMonitor.outputRoutes.value.firstOrNull { it.id == id }?.deviceInfo
            }
            track.setPreferredDevice(targetInfo)
        }
    }

    fun selectInputDevice(deviceId: Int?) {
        _state.update { it.copy(selectedInputDeviceId = deviceId) }
        val rec = activeAudioRecord
        if (rec != null) {
            val targetInfo = deviceId?.let { id ->
                deviceMonitor.inputRoutes.value.firstOrNull { it.id == id }?.deviceInfo
            }
            rec.setPreferredDevice(targetInfo)
        }
    }

    fun setBubbleActive(active: Boolean) {
        _state.update { it.copy(isBubbleActive = active) }
    }

    fun clearError() {
        _state.update { it.copy(errorMessage = null) }
    }

    fun toggleMonitoring(): Boolean {
        return if (_state.value.isMonitoring) {
            stopMonitoring()
            false
        } else {
            startMonitoring()
        }
    }

    fun startMonitoring(): Boolean {
        syncDeviceRoutes()
        val snap = _state.value
        if (!snap.hasSafeMonitorDevice && !snap.allowSpeakerMonitor) {
            _state.update {
                it.copy(
                    errorMessage = "Plug in headphones/USB loopback or enable Speaker Override to avoid audio feedback."
                )
            }
            return false
        }
        synchronized(engineLock) {
            monitoringRequested = true
            _state.update { it.copy(isMonitoring = true, errorMessage = null) }
            ensureEngineRunningLocked()
        }
        return true
    }

    fun stopMonitoring() {
        synchronized(engineLock) {
            monitoringRequested = false
            _state.update { it.copy(isMonitoring = false) }
            if (!recordingRequested) {
                stopEngineLocked()
            }
        }
    }

    fun toggleRecording(): RecordingItem? {
        return if (_state.value.isRecording) {
            stopRecording()
        } else {
            startRecording()
            null
        }
    }

    fun startRecording(): Boolean {
        synchronized(engineLock) {
            if (recordingRequested) return true
            val id = UUID.randomUUID().toString().take(8)
            val file = recordingsRepository.newRecordingFile(id)
            val rate = deviceMonitor.getOptimalSampleRate()
            return try {
                wavWriter = WavWriter(file, rate)
                activeRecordingId = id
                activeRecordingStartMs = System.currentTimeMillis()
                recordingRequested = true
                _state.update {
                    it.copy(
                        isRecording = true,
                        recordingDurationMs = 0L,
                        errorMessage = null
                    )
                }
                ensureEngineRunningLocked()
                true
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start recording", e)
                wavWriter = null
                _state.update { it.copy(errorMessage = "Could not start recording: ${e.message}") }
                false
            }
        }
    }

    fun stopRecording(): RecordingItem? {
        synchronized(engineLock) {
            if (!recordingRequested) return null
            recordingRequested = false
            val writer = wavWriter
            wavWriter = null
            val durationMs = runCatching { writer?.close() ?: 0L }.getOrDefault(0L)
            val id = activeRecordingId
            activeRecordingId = null

            val savedItem = if (writer != null && id != null && durationMs >= 150L) {
                val stamp = SimpleDateFormat("MMM d, HH:mm:ss", Locale.getDefault()).format(Date())
                val presetName = _state.value.activeParams.presetName
                val item = RecordingItem(
                    id = id,
                    title = "$presetName • $stamp",
                    filePath = writer.outputFile.absolutePath,
                    presetId = _state.value.activeParams.presetId,
                    presetName = presetName,
                    durationMs = durationMs,
                    createdAtMs = System.currentTimeMillis()
                )
                recordingsRepository.addRecording(item)
                item
            } else {
                runCatching { writer?.outputFile?.delete() }
                null
            }

            _state.update {
                it.copy(
                    isRecording = false,
                    recordingDurationMs = 0L,
                    lastSavedRecording = savedItem ?: it.lastSavedRecording
                )
            }

            if (!monitoringRequested) {
                stopEngineLocked()
            }
            return savedItem
        }
    }

    /**
     * Saves externally synthesized WAV audio bytes (such as Gemini AI voice clips) into the local library.
     */
    suspend fun saveExternalWavClip(
        wavBytes: ByteArray,
        title: String,
        presetId: String,
        presetName: String,
        aiLabel: String?
    ): RecordingItem = withContext(Dispatchers.IO) {
        val id = UUID.randomUUID().toString().take(8)
        val outFile = recordingsRepository.newRecordingFile(id)
        outFile.parentFile?.mkdirs()
        outFile.writeBytes(wavBytes)

        val durationMs = parseWavDurationMs(outFile)
        val item = RecordingItem(
            id = id,
            title = title,
            filePath = outFile.absolutePath,
            presetId = presetId,
            presetName = presetName,
            durationMs = durationMs,
            createdAtMs = System.currentTimeMillis(),
            aiLabel = aiLabel
        )
        recordingsRepository.addRecording(item)
        _state.update { it.copy(lastSavedRecording = item) }
        item
    }

    /**
     * Offline-renders an existing 16-bit PCM WAV clip using the currently active DSP parameters.
     */
    suspend fun reprocessClipWithCurrentDsp(source: RecordingItem): RecordingItem? =
        withContext(Dispatchers.IO) {
            val srcFile = File(source.filePath)
            if (!srcFile.exists() || srcFile.length() <= 44L) return@withContext null

            val params = _state.value.activeParams
            val rawBytes = srcFile.readBytes()
            val sampleRate = readWavSampleRate(rawBytes).coerceIn(16_000, 96_000)
            val dataOffset = findWavDataOffset(rawBytes)
            val totalSamples = (rawBytes.size - dataOffset) / 2
            if (totalSamples <= 0) return@withContext null

            val offlineDsp = RealTimeDspProcessor(sampleRate)
            offlineDsp.configure(sampleRate, ecoMode = false)
            offlineDsp.updateParams(params)

            val newId = UUID.randomUUID().toString().take(8)
            val outFile = recordingsRepository.newRecordingFile(newId)
            val writer = WavWriter(outFile, sampleRate, maxSamplesPerWrite = 2048)

            val inBlock = ShortArray(1024)
            val outBlock = ShortArray(1024)
            var sampleCursor = 0
            while (sampleCursor < totalSamples) {
                val count = minOf(1024, totalSamples - sampleCursor)
                for (i in 0 until count) {
                    val byteIdx = dataOffset + (sampleCursor + i) * 2
                    val lo = rawBytes[byteIdx].toInt() and 0xFF
                    val hi = rawBytes[byteIdx + 1].toInt() shl 8
                    inBlock[i] = (hi or lo).toShort()
                }
                offlineDsp.processBlock(inBlock, outBlock, count)
                writer.writeSamples(outBlock, count)
                sampleCursor += count
            }

            val durationMs = writer.close()
            val item = RecordingItem(
                id = newId,
                title = "${source.title.substringBefore(" •")} (${params.presetName})",
                filePath = outFile.absolutePath,
                presetId = params.presetId,
                presetName = params.presetName,
                durationMs = durationMs,
                createdAtMs = System.currentTimeMillis(),
                aiLabel = source.aiLabel
            )
            recordingsRepository.addRecording(item)
            _state.update { it.copy(lastSavedRecording = item) }
            item
        }

    fun stopAll() {
        synchronized(engineLock) {
            if (recordingRequested) {
                stopRecording()
            }
            monitoringRequested = false
            stopEngineLocked()
            _state.update {
                it.copy(
                    isMonitoring = false,
                    isRecording = false,
                    isEngineRunning = false,
                    inputLevelDb = -60f,
                    outputLevelDb = -60f,
                    waveformBars = List(WAVEFORM_BINS) { 0.04f }
                )
            }
        }
    }

    private fun restartEngineIfActive() {
        synchronized(engineLock) {
            if (keepRunning) {
                stopEngineLocked()
                if (monitoringRequested || recordingRequested) {
                    ensureEngineRunningLocked()
                }
            }
        }
    }

    private fun ensureEngineRunningLocked() {
        if (keepRunning && workerThread?.isAlive == true) return
        keepRunning = true
        val t = Thread({ runAudioLoop() }, "VoxLive-AudioDSP")
        t.priority = Thread.MAX_PRIORITY
        workerThread = t
        t.start()
    }

    private fun stopEngineLocked() {
        keepRunning = false
        val thread = workerThread
        workerThread = null
        runCatching { activeAudioRecord?.stop() }
        runCatching { activeAudioTrack?.stop() }
        if (thread != null && thread != Thread.currentThread()) {
            runCatching { thread.join(600) }
        }
        _state.update {
            it.copy(
                isEngineRunning = false,
                inputLevelDb = -60f,
                outputLevelDb = -60f,
                waveformBars = List(WAVEFORM_BINS) { 0.04f }
            )
        }
    }

    @SuppressLint("MissingPermission")
    private fun runAudioLoop() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)

        val sampleRate = deviceMonitor.getOptimalSampleRate()
        val nativeFrames = deviceMonitor.getFramesPerBuffer()
        val eco = _state.value.ecoBufferMode
        val loopback = _state.value.isLoopbackMode

        dsp.configure(sampleRate, eco)
        dsp.reset()
        dsp.updateParams(_state.value.activeParams)

        val blockFrames = if (eco) {
            max(nativeFrames * 4, 1024)
        } else {
            max(nativeFrames * 2, 256)
        }

        val minRecBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(blockFrames * 2)

        val minPlayBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(blockFrames * 2)

        val recBufferBytes = if (eco) minRecBuf * 2 else max(minRecBuf, blockFrames * 4)
        val playBufferBytes = if (eco) minPlayBuf * 2 else max(minPlayBuf, blockFrames * 4)

        val estimatedMs = ((blockFrames.toFloat() / sampleRate) * 2f * 1000f + if (eco) 12f else 6f)
            .toInt()
            .coerceIn(10, 80)

        var recorder: AudioRecord? = null
        var track: AudioTrack? = null
        var noiseSuppressor: NoiseSuppressor? = null

        try {
            // Use full-bandwidth MIC source instead of VOICE_COMMUNICATION so audio isn't telephone-filtered
            val audioSource = MediaRecorder.AudioSource.MIC

            recorder = AudioRecord(
                audioSource,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                recBufferBytes
            )

            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                throw IllegalStateException("Microphone failed to initialize at $sampleRate Hz")
            }

            _state.value.selectedInputDeviceId?.let { inId ->
                deviceMonitor.inputRoutes.value.firstOrNull { it.id == inId }?.deviceInfo?.let {
                    recorder.setPreferredDevice(it)
                }
            }

            if (_state.value.hardwareNsEnabled && NoiseSuppressor.isAvailable()) {
                runCatching {
                    noiseSuppressor = NoiseSuppressor.create(recorder.audioSessionId)?.apply {
                        enabled = true
                    }
                }
            }

            // Use USAGE_MEDIA for studio-grade 48kHz monitoring & USB loopback routing
            val trackBuilder = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(
                            if (loopback) AudioAttributes.CONTENT_TYPE_MUSIC
                            else AudioAttributes.CONTENT_TYPE_SPEECH
                        )
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(playBufferBytes)
                .setTransferMode(AudioTrack.MODE_STREAM)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                trackBuilder.setPerformanceMode(
                    if (eco) AudioTrack.PERFORMANCE_MODE_POWER_SAVING
                    else AudioTrack.PERFORMANCE_MODE_LOW_LATENCY
                )
            }

            track = trackBuilder.build()
            if (track.state != AudioTrack.STATE_INITIALIZED) {
                throw IllegalStateException("Audio output track failed to initialize")
            }

            _state.value.selectedOutputDeviceId?.let { outId ->
                deviceMonitor.outputRoutes.value.firstOrNull { it.id == outId }?.deviceInfo?.let {
                    track.setPreferredDevice(it)
                }
            }

            activeAudioRecord = recorder
            activeAudioTrack = track

            val inputShorts = ShortArray(blockFrames)
            val outputShorts = ShortArray(blockFrames)
            val waveformFloats = FloatArray(WAVEFORM_BINS)

            recorder.startRecording()
            track.play()

            _state.update {
                it.copy(
                    isEngineRunning = true,
                    sampleRateHz = sampleRate,
                    estimatedLatencyMs = estimatedMs,
                    errorMessage = null
                )
            }

            var lastUiEmitMs = 0L

            while (keepRunning) {
                val readCount = recorder.read(inputShorts, 0, blockFrames)
                if (readCount <= 0) {
                    if (readCount < 0) {
                        Log.w(TAG, "AudioRecord read error: $readCount")
                    }
                    continue
                }

                val meters = dsp.processBlock(
                    input = inputShorts,
                    output = outputShorts,
                    length = readCount,
                    waveformOut = waveformFloats
                )

                if (monitoringRequested) {
                    track.write(outputShorts, 0, readCount)
                }

                val writer = wavWriter
                if (recordingRequested && writer != null) {
                    runCatching { writer.writeSamples(outputShorts, readCount) }
                }

                val now = System.currentTimeMillis()
                if (now - lastUiEmitMs >= 40L) {
                    lastUiEmitMs = now
                    val bars = ArrayList<Float>(WAVEFORM_BINS)
                    for (b in 0 until WAVEFORM_BINS) {
                        bars.add((waveformFloats[b] * 2.2f).coerceIn(0.04f, 1.0f))
                    }
                    val recDur = if (recordingRequested) {
                        max(0L, now - activeRecordingStartMs)
                    } else 0L

                    _state.update {
                        it.copy(
                            inputLevelDb = meters.inputDb,
                            outputLevelDb = if (monitoringRequested || recordingRequested) meters.outputDb else -60f,
                            waveformBars = bars,
                            recordingDurationMs = recDur
                        )
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Audio loop failure", e)
            _state.update {
                it.copy(
                    isEngineRunning = false,
                    isMonitoring = false,
                    errorMessage = e.localizedMessage ?: "Audio engine error"
                )
            }
            monitoringRequested = false
        } finally {
            activeAudioRecord = null
            activeAudioTrack = null
            runCatching { noiseSuppressor?.release() }
            runCatching { recorder?.stop() }
            runCatching { recorder?.release() }
            runCatching { track?.pause() }
            runCatching { track?.flush() }
            runCatching { track?.release() }
            _state.update { it.copy(isEngineRunning = false) }
        }
    }

    private fun parseWavDurationMs(file: File): Long {
        if (file.length() <= 44L) return 1000L
        return runCatching {
            RandomAccessFile(file, "r").use { raf ->
                val header = ByteArray(44)
                raf.readFully(header)
                val sr = readWavSampleRate(header).coerceAtLeast(16_000)
                val dataBytes = (file.length() - 44L).coerceAtLeast(0L)
                ((dataBytes / 2.0) / sr * 1000.0).toLong().coerceAtLeast(500L)
            }
        }.getOrDefault(1500L)
    }

    private fun readWavSampleRate(bytes: ByteArray): Int {
        if (bytes.size < 28) return 48_000
        return (bytes[24].toInt() and 0xFF) or
            ((bytes[25].toInt() and 0xFF) shl 8) or
            ((bytes[26].toInt() and 0xFF) shl 16) or
            ((bytes[27].toInt() and 0xFF) shl 24)
    }

    private fun findWavDataOffset(bytes: ByteArray): Int {
        var idx = 12
        while (idx + 8 < bytes.size) {
            val id = String(bytes, idx, 4, Charsets.US_ASCII)
            val size = (bytes[idx + 4].toInt() and 0xFF) or
                ((bytes[idx + 5].toInt() and 0xFF) shl 8) or
                ((bytes[idx + 6].toInt() and 0xFF) shl 16) or
                ((bytes[idx + 7].toInt() and 0xFF) shl 24)
            if (id == "data") return idx + 8
            idx += 8 + max(0, size)
        }
        return 44.coerceAtMost(bytes.size)
    }
}
