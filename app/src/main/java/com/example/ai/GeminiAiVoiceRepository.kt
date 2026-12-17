package com.example.ai

import android.util.Log
import com.example.audio.DspParams
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.SpeechMetadata
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.Voice
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.io.File

class GeminiAiVoiceRepository : AiVoiceRepository {

    companion object {
        private const val TAG = "GeminiAiVoiceRepo"
        private const val PRIMARY_MODEL = "gemini-4-hydrogen"
        private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
        private const val PRIMARY_TTS_MODEL = "gemini-3.8-flash-tts"
        private const val FALLBACK_TTS_MODEL = "gemini-3.8-flash-lite-tts"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L
        private const val MAX_INLINE_AUDIO_BYTES = 15L * 1024L * 1024L

        private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
            "unavailable",
            "overloaded",
            "high demand",
            "resource exhausted",
            "resource_exhausted",
            "quota",
            "rate limit",
            "too many requests",
            "deadline exceeded",
        )
    }

    private val systemPrompt = content {
        text(
            "You are an expert vocal acoustic engineer and social media voice coach for VoxLive, " +
                "an Android low-latency DSP voice studio. Keep DSP recommendations realistic and natural " +
                "so human speech never sounds robotic. Pitch shift is in semitones (-8.0 to +8.0), " +
                "formantShift is -0.4 to +0.4, warmth is 0.0 to 1.0, clarity is 0.0 to 1.0, " +
                "noiseGateDb is -62.0 to -30.0, and echoMix is 0.0 to 0.25."
        )
    }

    private val analysisSchema = Schema.obj(
        properties = mapOf(
            "summary" to Schema.string(description = "Concise acoustic analysis and tuning rationale"),
            "coachingTips" to Schema.array(
                items = Schema.string(),
                description = "Three actionable microphone and vocal delivery tips"
            ),
            "presetName" to Schema.string(description = "Short 2-3 word name for this tuned voice"),
            "pitchSemitones" to Schema.double(description = "Pitch offset in semitones between -8.0 and 8.0"),
            "formantShift" to Schema.double(description = "Vocal tract formant shift between -0.4 and 0.4"),
            "warmth" to Schema.double(description = "Low-mid vocal warmth between 0.0 and 1.0"),
            "clarity" to Schema.double(description = "Presence clarity between 0.0 and 1.0"),
            "noiseGateDb" to Schema.double(description = "Noise gate threshold in dB between -62.0 and -30.0"),
            "echoMix" to Schema.double(description = "Subtle room echo mix between 0.0 and 0.25")
        )
    )

    private val scriptSchema = Schema.obj(
        properties = mapOf(
            "generatedScript" to Schema.string(description = "Natural spoken voiceover script ready to read aloud"),
            "deliveryNote" to Schema.string(description = "Brief pacing and mic delivery coaching note"),
            "presetName" to Schema.string(description = "Short 2-3 word name for the matched voice preset"),
            "pitchSemitones" to Schema.double(description = "Pitch offset in semitones between -8.0 and 8.0"),
            "formantShift" to Schema.double(description = "Vocal tract formant shift between -0.4 and 0.4"),
            "warmth" to Schema.double(description = "Low-mid vocal warmth between 0.0 and 1.0"),
            "clarity" to Schema.double(description = "Presence clarity between 0.0 and 1.0"),
            "noiseGateDb" to Schema.double(description = "Noise gate threshold in dB between -62.0 and -30.0"),
            "echoMix" to Schema.double(description = "Subtle room echo mix between 0.0 and 0.25")
        )
    )

    private val transcribeSchema = Schema.obj(
        properties = mapOf(
            "transcript" to Schema.string(description = "Exact verbatim spoken transcript from the audio clip in its original language"),
            "deliveryStyle" to Schema.string(description = "Short 3-6 word vocal delivery emotion and pacing description")
        )
    )

    private fun buildModel(
        modelName: String,
        level: ThinkingLevel,
        schema: Schema
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        systemInstruction = systemPrompt,
        generationConfig = generationConfig {
            responseMimeType = "application/json"
            responseSchema = schema
            maxOutputTokens = 4096
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        }
    )

    @OptIn(PublicPreviewAPI::class)
    private fun buildTtsModel(
        modelName: String,
        persona: AiVoicePersona
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            responseModalities = listOf(ResponseModality.AUDIO)
            speechConfig = SpeechConfig(voice = Voice(persona.voiceName))
        }
    )

    private val primaryAnalysisModel by lazy {
        buildModel(PRIMARY_MODEL, ThinkingLevel.LOW, analysisSchema)
    }

    private val fallbackAnalysisModel by lazy {
        buildModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, analysisSchema)
    }

    private val primaryScriptModel by lazy {
        buildModel(PRIMARY_MODEL, ThinkingLevel.LOW, scriptSchema)
    }

    private val fallbackScriptModel by lazy {
        buildModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, scriptSchema)
    }

    private val primaryTranscribeModel by lazy {
        buildModel(PRIMARY_MODEL, ThinkingLevel.LOW, transcribeSchema)
    }

    private val fallbackTranscribeModel by lazy {
        buildModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, transcribeSchema)
    }

    override suspend fun analyzeAndRecommendTuning(
        style: AiVoiceStyle,
        recordingTitle: String?,
        recordingPath: String?,
        userGoal: String
    ): AiVoiceAnalysisResult {
        val wavBytes = readWavUnderLimit(recordingPath)

        val prompt = content {
            if (wavBytes != null) {
                inlineData(wavBytes, "audio/wav")
            }
            text(
                buildString {
                    append("Target voice style: ${style.label} (${style.description}).\n")
                    if (wavBytes != null) {
                        append("Listen carefully to the attached voice clip (${recordingTitle ?: "latest recording"}) ")
                        append("and evaluate its tone, background noise, sibilance, and warmth.\n")
                    } else {
                        append("No audio clip is attached yet; design an ideal natural starting profile for a mobile phone microphone.\n")
                    }
                    if (userGoal.isNotBlank()) {
                        append("User's specific goal: \"$userGoal\".\n")
                    }
                    append("Return JSON with practical acoustic feedback, 3 coachingTips, and exact DSP parameters.")
                }
            )
        }

        val jsonText = streamJsonWithFallback(
            primary = primaryAnalysisModel,
            fallback = fallbackAnalysisModel,
            prompt = prompt
        )

        val json = JSONObject(jsonText)
        val tipsArr = json.getJSONArray("coachingTips")
        val tips = (0 until tipsArr.length()).map { tipsArr.getString(it) }

        return AiVoiceAnalysisResult(
            analyzedAudioClip = wavBytes != null,
            summary = json.getString("summary"),
            coachingTips = tips,
            recommendedDsp = parseDspFromJson(json, fallbackId = "ai_${style.id}")
        )
    }

    override suspend fun generateVoiceScript(
        topic: String,
        style: AiVoiceStyle
    ): AiScriptGenerationResult {
        val cleanTopic = topic.trim().ifBlank { "a quick engaging intro for social media" }
        val prompt = content {
            text(
                "Write a short, natural-sounding spoken voiceover script (2-4 sentences) about \"$cleanTopic\" " +
                    "tailored for the \"${style.label}\" style (${style.description}). " +
                    "Include a concise delivery coaching note and matched natural DSP parameters in JSON."
            )
        }

        val jsonText = streamJsonWithFallback(
            primary = primaryScriptModel,
            fallback = fallbackScriptModel,
            prompt = prompt
        )

        val json = JSONObject(jsonText)
        return AiScriptGenerationResult(
            generatedScript = json.getString("generatedScript"),
            deliveryNote = json.getString("deliveryNote"),
            recommendedDsp = parseDspFromJson(json, fallbackId = "ai_script_${style.id}")
        )
    }

    @OptIn(PublicPreviewAPI::class)
    override suspend fun synthesizeNaturalVoice(
        transcriptInput: String,
        sourceClipPath: String?,
        persona: AiVoicePersona,
        style: AiVoiceStyle
    ): AiSynthesizedVoiceResult {
        var verbatimText = transcriptInput.trim()
        var deliveryStyle = styleHint(style)

        if (verbatimText.isEmpty()) {
            val wavBytes = readWavUnderLimit(sourceClipPath)
                ?: throw IllegalArgumentException("Enter text or record/select a voice clip to convert with AI.")

            val transcribePrompt = content {
                inlineData(wavBytes, "audio/wav")
                text(
                    "Transcribe the exact spoken words from this audio clip in the speaker's original language " +
                        "(do not translate) and describe the speaker's delivery emotion/pacing in 3-6 words."
                )
            }
            val jsonText = streamJsonWithFallback(
                primary = primaryTranscribeModel,
                fallback = fallbackTranscribeModel,
                prompt = transcribePrompt
            )
            val json = JSONObject(jsonText)
            verbatimText = json.optString("transcript", "").trim()
            val detectedStyle = json.optString("deliveryStyle", "").trim()
            if (detectedStyle.isNotEmpty()) {
                deliveryStyle = "$detectedStyle, ${styleHint(style)}"
            }
            if (verbatimText.isEmpty()) {
                throw IllegalStateException("No speech was detected in the selected audio clip.")
            }
        }

        val ttsPrompt = content {
            text(
                text = verbatimText,
                speechMetadata = SpeechMetadata(style = deliveryStyle)
            )
        }

        val primaryTts = buildTtsModel(PRIMARY_TTS_MODEL, persona)
        val fallbackTts = buildTtsModel(FALLBACK_TTS_MODEL, persona)

        val wavBytes = runWithFallback(primaryTts, fallbackTts) { ttsModel ->
            val response = ttsModel.generateContent(ttsPrompt)
            val parts = response.candidates.firstOrNull()?.content?.parts.orEmpty()
            val audioPart = parts.filterIsInstance<InlineDataPart>().firstOrNull()
                ?: throw IllegalStateException("Gemini TTS did not return audio data.")
            audioPart.inlineData
        }

        if (wavBytes.isEmpty()) {
            throw IllegalStateException("Gemini TTS returned an empty audio buffer.")
        }

        return AiSynthesizedVoiceResult(
            transcriptUsed = verbatimText,
            deliveryStyleUsed = deliveryStyle,
            persona = persona,
            wavBytes = wavBytes
        )
    }

    private fun styleHint(style: AiVoiceStyle): String = when (style) {
        AiVoiceStyle.NATURAL_CREATOR -> "natural, warm, engaging creator"
        AiVoiceStyle.DEEP_PODCAST -> "calm, rich, confident podcast host"
        AiVoiceStyle.CRISP_GAMER -> "clear, energetic, upbeat"
        AiVoiceStyle.SOFT_STORYTELLER -> "soft, intimate, gentle storytelling"
    }

    private suspend fun readWavUnderLimit(recordingPath: String?): ByteArray? = withContext(Dispatchers.IO) {
        val file = recordingPath?.let(::File)
        if (file != null && file.exists() && file.length() in 45L..MAX_INLINE_AUDIO_BYTES) {
            runCatching { file.readBytes() }.getOrNull()
        } else {
            null
        }
    }

    private fun parseDspFromJson(json: JSONObject, fallbackId: String): DspParams {
        return DspParams(
            presetId = fallbackId,
            presetName = json.optString("presetName", "AI Tuned").ifBlank { "AI Tuned" },
            pitchSemitones = json.optDouble("pitchSemitones", 0.0).toFloat().coerceIn(-10f, 10f),
            formantShift = json.optDouble("formantShift", 0.0).toFloat().coerceIn(-0.45f, 0.45f),
            warmth = json.optDouble("warmth", 0.4).toFloat().coerceIn(0f, 1f),
            clarity = json.optDouble("clarity", 0.55).toFloat().coerceIn(0f, 1f),
            noiseGateDb = json.optDouble("noiseGateDb", -50.0).toFloat().coerceIn(-65f, -25f),
            echoMix = json.optDouble("echoMix", 0.0).toFloat().coerceIn(0f, 0.45f),
            inputGain = 1.3f,
            monitorVolume = 1.0f
        )
    }

    private suspend fun streamJsonWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        prompt: Content
    ): String {
        val raw = runWithFallback(primary, fallback) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }
        if (raw.isBlank()) {
            throw IllegalStateException("Gemini returned an empty response.")
        }
        return raw
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }
}
