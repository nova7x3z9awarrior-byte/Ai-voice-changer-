package com.example.ui

import android.app.Application
import android.content.Context
import android.provider.Settings
import android.util.Log
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiScriptGenerationResult
import com.example.ai.AiVoiceAnalysisResult
import com.example.ai.AiVoicePersona
import com.example.ai.AiVoiceRepository
import com.example.ai.AiVoiceStyle
import com.example.ai.GeminiAiVoiceRepository
import com.example.audio.DspParams
import com.example.audio.EngineState
import com.example.audio.VoiceAudioEngine
import com.example.data.AudioPlayerManager
import com.example.data.PlaybackState
import com.example.data.RecordingItem
import com.example.data.SocialPlatform
import com.example.data.SocialShareHelper
import com.example.service.VoiceEngineService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject

private val Context.voxPrefsDataStore by preferencesDataStore(name = "voxlive_settings")
private const val TAG = "VoxLiveViewModel"

enum class VoxTab {
    LIVE_DSP,
    AI_STUDIO,
    CLIPS,
    BUBBLE_IO
}

data class AiStudioUiState(
    val selectedStyle: AiVoiceStyle = AiVoiceStyle.NATURAL_CREATOR,
    val selectedPersona: AiVoicePersona = AiVoicePersona.KORE,
    val selectedClipId: String? = null,
    val voiceConvertText: String = "",
    val isSynthesizingVoice: Boolean = false,
    val synthesizedClip: RecordingItem? = null,
    val synthesizedTranscript: String? = null,
    val synthesisError: String? = null,
    val userGoal: String = "",
    val scriptTopic: String = "",
    val isLoadingAnalysis: Boolean = false,
    val isLoadingScript: Boolean = false,
    val analysisResult: AiVoiceAnalysisResult? = null,
    val scriptResult: AiScriptGenerationResult? = null,
    val analysisError: String? = null,
    val scriptError: String? = null
)

class VoxLiveViewModel(application: Application) : AndroidViewModel(application) {

    private object PrefKeys {
        val LAST_PRESET_ID = stringPreferencesKey("last_preset_id")
        val CUSTOM_DSP_JSON = stringPreferencesKey("custom_dsp_json")
        val ECO_MODE = booleanPreferencesKey("eco_mode")
        val HW_NS = booleanPreferencesKey("hw_ns")
        val LOOPBACK_MODE = booleanPreferencesKey("loopback_mode")
    }

    private val appContext = application.applicationContext
    private val engine = VoiceAudioEngine.getInstance(appContext)
    private val player = AudioPlayerManager()
    private val aiRepository: AiVoiceRepository = GeminiAiVoiceRepository()

    val engineState: StateFlow<EngineState> = engine.state
    val recordings: StateFlow<List<RecordingItem>> = engine.recordingsRepository.recordings
    val playbackState: StateFlow<PlaybackState> = player.state

    private val _selectedTab = MutableStateFlow(VoxTab.LIVE_DSP)
    val selectedTab: StateFlow<VoxTab> = _selectedTab.asStateFlow()

    private val _hasMicPermission = MutableStateFlow(false)
    val hasMicPermission: StateFlow<Boolean> = _hasMicPermission.asStateFlow()

    private val _hasOverlayPermission = MutableStateFlow(Settings.canDrawOverlays(appContext))
    val hasOverlayPermission: StateFlow<Boolean> = _hasOverlayPermission.asStateFlow()

    private val _aiState = MutableStateFlow(AiStudioUiState())
    val aiState: StateFlow<AiStudioUiState> = _aiState.asStateFlow()

    private val _sharePromptClip = MutableStateFlow<RecordingItem?>(null)
    val sharePromptClip: StateFlow<RecordingItem?> = _sharePromptClip.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    init {
        viewModelScope.launch {
            val prefs = appContext.voxPrefsDataStore.data.first()
            val lastId = prefs[PrefKeys.LAST_PRESET_ID]
            val customJson = prefs[PrefKeys.CUSTOM_DSP_JSON]
            if (lastId == "custom" && !customJson.isNullOrBlank()) {
                decodeDspParams(customJson)?.let { engine.updateParams(it) }
            } else if (lastId != null) {
                engine.selectPreset(lastId)
            }
            prefs[PrefKeys.ECO_MODE]?.let { engine.setEcoBufferMode(it) }
            prefs[PrefKeys.HW_NS]?.let { engine.setHardwareNoiseSuppression(it) }
            prefs[PrefKeys.LOOPBACK_MODE]?.let { engine.setLoopbackMode(it) }
        }
    }

    fun selectTab(tab: VoxTab) {
        _selectedTab.value = tab
    }

    fun refreshPermissions(micGranted: Boolean) {
        _hasMicPermission.value = micGranted
        _hasOverlayPermission.value = Settings.canDrawOverlays(appContext)
        engine.syncDeviceRoutes()
    }

    fun clearError() {
        engine.clearError()
    }

    fun clearToast() {
        _toastMessage.value = null
    }

    fun openShareSheet(clip: RecordingItem) {
        _sharePromptClip.value = clip
    }

    fun dismissShareSheet() {
        _sharePromptClip.value = null
    }

    fun selectPreset(presetId: String) {
        engine.selectPreset(presetId)
        viewModelScope.launch {
            appContext.voxPrefsDataStore.edit { it[PrefKeys.LAST_PRESET_ID] = presetId }
        }
    }

    fun updateDspParams(updated: DspParams) {
        val custom = updated.copy(presetId = "custom", presetName = "Custom")
        engine.updateParams(custom)
        viewModelScope.launch {
            appContext.voxPrefsDataStore.edit { prefs ->
                prefs[PrefKeys.LAST_PRESET_ID] = "custom"
                prefs[PrefKeys.CUSTOM_DSP_JSON] = encodeDspParams(custom)
            }
        }
    }

    fun toggleMonitoring() {
        if (!_hasMicPermission.value) {
            _toastMessage.value = "Grant Microphone permission first."
            return
        }
        val started = engine.toggleMonitoring()
        if (started || engine.state.value.isRecording || engine.state.value.isBubbleActive) {
            VoiceEngineService.startForegroundEngine(
                appContext,
                showBubble = engine.state.value.isBubbleActive
            )
        } else if (!engine.state.value.isBubbleActive && !engine.state.value.isRecording) {
            VoiceEngineService.stopAll(appContext)
        }
    }

    fun toggleRecording() {
        if (!_hasMicPermission.value) {
            _toastMessage.value = "Grant Microphone permission first."
            return
        }
        if (engine.state.value.isRecording) {
            val saved = engine.stopRecording()
            if (saved != null) {
                _toastMessage.value = "Saved \"${saved.title}\""
            }
            if (!engine.state.value.isMonitoring && !engine.state.value.isBubbleActive) {
                VoiceEngineService.stopAll(appContext)
            }
        } else {
            if (playbackState.value.isPlaying) {
                player.pause()
            }
            val started = engine.startRecording()
            if (started) {
                VoiceEngineService.startForegroundEngine(
                    appContext,
                    showBubble = engine.state.value.isBubbleActive
                )
            }
        }
    }

    fun toggleFloatingBubble() {
        val canDraw = Settings.canDrawOverlays(appContext)
        _hasOverlayPermission.value = canDraw
        if (!canDraw) {
            _toastMessage.value = "Allow 'Display over other apps' permission to launch the floating bubble."
            return
        }
        if (engine.state.value.isBubbleActive) {
            VoiceEngineService.hideBubble(appContext)
            _toastMessage.value = "Floating bubble hidden"
        } else {
            VoiceEngineService.startForegroundEngine(appContext, showBubble = true)
            _toastMessage.value = "Floating bubble active over all apps"
        }
    }

    fun stopAllAudioAndBubble() {
        VoiceEngineService.stopAll(appContext)
        player.stop()
    }

    fun setEcoBufferMode(enabled: Boolean) {
        engine.setEcoBufferMode(enabled)
        viewModelScope.launch {
            appContext.voxPrefsDataStore.edit { it[PrefKeys.ECO_MODE] = enabled }
        }
    }

    fun setHardwareNs(enabled: Boolean) {
        engine.setHardwareNoiseSuppression(enabled)
        viewModelScope.launch {
            appContext.voxPrefsDataStore.edit { it[PrefKeys.HW_NS] = enabled }
        }
    }

    fun setLoopbackMode(enabled: Boolean) {
        engine.setLoopbackMode(enabled)
        viewModelScope.launch {
            appContext.voxPrefsDataStore.edit { it[PrefKeys.LOOPBACK_MODE] = enabled }
        }
    }

    fun setAllowSpeakerMonitor(allow: Boolean) {
        engine.setAllowSpeakerMonitor(allow)
    }

    fun selectOutputDevice(deviceId: Int?) {
        engine.selectOutputDevice(deviceId)
    }

    fun selectInputDevice(deviceId: Int?) {
        engine.selectInputDevice(deviceId)
    }

    fun refreshDevices() {
        engine.syncDeviceRoutes()
    }

    fun togglePlayClip(item: RecordingItem) {
        if (engine.state.value.isMonitoring) {
            engine.stopMonitoring()
            _toastMessage.value = "Paused live monitor for clean playback"
        }
        player.togglePlay(item)
    }

    fun seekClip(posMs: Int) {
        player.seekTo(posMs)
    }

    fun renameClip(id: String, newTitle: String) {
        viewModelScope.launch {
            engine.recordingsRepository.renameRecording(id, newTitle)
        }
    }

    fun deleteClip(id: String) {
        if (playbackState.value.playingId == id) {
            player.stop()
        }
        viewModelScope.launch {
            engine.recordingsRepository.deleteRecording(id)
        }
    }

    fun reprocessClipWithCurrentDsp(item: RecordingItem) {
        viewModelScope.launch {
            val created = engine.reprocessClipWithCurrentDsp(item)
            _toastMessage.value = if (created != null) {
                "Created \"${created.title}\""
            } else {
                "Could not re-process this clip."
            }
        }
    }

    fun shareClip(item: RecordingItem, platform: SocialPlatform) {
        val ok = SocialShareHelper.shareRecording(appContext, item, platform)
        if (!ok) {
            _toastMessage.value = "Could not open share target for this clip."
        }
        _sharePromptClip.value = null
    }

    // Gemini AI Natural Voice Studio
    fun selectAiStyle(style: AiVoiceStyle) {
        _aiState.update { it.copy(selectedStyle = style) }
    }

    fun selectAiPersona(persona: AiVoicePersona) {
        _aiState.update { it.copy(selectedPersona = persona) }
    }

    fun selectClipForAi(clipId: String?) {
        _aiState.update { it.copy(selectedClipId = clipId) }
    }

    fun updateVoiceConvertText(text: String) {
        _aiState.update { it.copy(voiceConvertText = text) }
    }

    fun updateAiGoal(goal: String) {
        _aiState.update { it.copy(userGoal = goal) }
    }

    fun updateScriptTopic(topic: String) {
        _aiState.update { it.copy(scriptTopic = topic) }
    }

    private fun resolveTargetClip(): RecordingItem? {
        val list = recordings.value
        val id = _aiState.value.selectedClipId
        return list.firstOrNull { it.id == id } ?: list.firstOrNull()
    }

    fun runAiVoiceConversion() {
        val cur = _aiState.value
        val targetClip = resolveTargetClip()
        viewModelScope.launch {
            _aiState.update {
                it.copy(
                    isSynthesizingVoice = true,
                    synthesisError = null
                )
            }
            try {
                val res = aiRepository.synthesizeNaturalVoice(
                    transcriptInput = cur.voiceConvertText,
                    sourceClipPath = targetClip?.filePath,
                    persona = cur.selectedPersona,
                    style = cur.selectedStyle
                )
                val saved = engine.saveExternalWavClip(
                    wavBytes = res.wavBytes,
                    title = "AI ${res.persona.displayName} • ${cur.selectedStyle.label}",
                    presetId = "ai_tts_${res.persona.voiceName.lowercase()}",
                    presetName = "AI ${res.persona.displayName}",
                    aiLabel = "Gemini Natural Voice"
                )
                _aiState.update {
                    it.copy(
                        isSynthesizingVoice = false,
                        synthesizedClip = saved,
                        synthesizedTranscript = res.transcriptUsed,
                        synthesisError = null
                    )
                }
                _toastMessage.value = "Generated AI voice clip \"${saved.title}\""
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Gemini AI voice synthesis timed out", e)
                _aiState.update {
                    it.copy(
                        isSynthesizingVoice = false,
                        synthesisError = "AI voice conversion timed out. Please try again."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gemini AI voice synthesis failed", e)
                _aiState.update {
                    it.copy(
                        isSynthesizingVoice = false,
                        synthesisError = e.localizedMessage ?: "AI voice synthesis failed."
                    )
                }
            }
        }
    }

    fun runAiVoiceAnalysis() {
        val cur = _aiState.value
        val targetClip = resolveTargetClip()
        viewModelScope.launch {
            _aiState.update { it.copy(isLoadingAnalysis = true, analysisError = null) }
            try {
                val result = aiRepository.analyzeAndRecommendTuning(
                    style = cur.selectedStyle,
                    recordingTitle = targetClip?.title,
                    recordingPath = targetClip?.filePath,
                    userGoal = cur.userGoal
                )
                _aiState.update {
                    it.copy(
                        isLoadingAnalysis = false,
                        analysisResult = result,
                        analysisError = null
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Gemini voice analysis timed out", e)
                _aiState.update {
                    it.copy(
                        isLoadingAnalysis = false,
                        analysisError = "Voice analysis timed out. Please try again."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gemini voice analysis failed", e)
                _aiState.update {
                    it.copy(
                        isLoadingAnalysis = false,
                        analysisError = e.localizedMessage ?: "Failed to analyze voice with Gemini."
                    )
                }
            }
        }
    }

    fun runAiScriptGeneration() {
        val cur = _aiState.value
        viewModelScope.launch {
            _aiState.update { it.copy(isLoadingScript = true, scriptError = null) }
            try {
                val result = aiRepository.generateVoiceScript(
                    topic = cur.scriptTopic,
                    style = cur.selectedStyle
                )
                _aiState.update {
                    it.copy(
                        isLoadingScript = false,
                        scriptResult = result,
                        scriptError = null
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Gemini script generation timed out", e)
                _aiState.update {
                    it.copy(
                        isLoadingScript = false,
                        scriptError = "Script generation timed out. Please try again."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gemini script generation failed", e)
                _aiState.update {
                    it.copy(
                        isLoadingScript = false,
                        scriptError = e.localizedMessage ?: "Failed to generate script with Gemini."
                    )
                }
            }
        }
    }

    fun applyRecommendedDsp(params: DspParams, switchToLive: Boolean = false) {
        engine.updateParams(params)
        _toastMessage.value = "Applied \"${params.presetName}\" tuning to Live DSP"
        if (switchToLive) {
            _selectedTab.value = VoxTab.LIVE_DSP
        }
    }

    private fun encodeDspParams(p: DspParams): String = JSONObject().apply {
        put("pitch", p.pitchSemitones.toDouble())
        put("formant", p.formantShift.toDouble())
        put("warmth", p.warmth.toDouble())
        put("clarity", p.clarity.toDouble())
        put("gate", p.noiseGateDb.toDouble())
        put("echo", p.echoMix.toDouble())
        put("inGain", p.inputGain.toDouble())
        put("monVol", p.monitorVolume.toDouble())
    }.toString()

    private fun decodeDspParams(raw: String): DspParams? = runCatching {
        val j = JSONObject(raw)
        DspParams(
            presetId = "custom",
            presetName = "Custom",
            pitchSemitones = j.optDouble("pitch", 0.0).toFloat(),
            formantShift = j.optDouble("formant", 0.0).toFloat(),
            warmth = j.optDouble("warmth", 0.35).toFloat(),
            clarity = j.optDouble("clarity", 0.45).toFloat(),
            noiseGateDb = j.optDouble("gate", -52.0).toFloat(),
            echoMix = j.optDouble("echo", 0.0).toFloat(),
            inputGain = j.optDouble("inGain", 1.25).toFloat(),
            monitorVolume = j.optDouble("monVol", 1.0).toFloat()
        )
    }.getOrNull()

    override fun onCleared() {
        player.stop()
        super.onCleared()
    }
}
