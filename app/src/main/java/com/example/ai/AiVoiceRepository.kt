package com.example.ai

import com.example.audio.DspParams

enum class AiVoiceStyle(
    val id: String,
    val label: String,
    val description: String
) {
    NATURAL_CREATOR(
        id = "natural_creator",
        label = "Natural Creator",
        description = "Warm, authentic human voice tuned for TikTok & Reels narration"
    ),
    DEEP_PODCAST(
        id = "deep_podcast",
        label = "Deep Podcast Host",
        description = "Rich studio baritone with balanced vocal-tract formant shaping"
    ),
    CRISP_GAMER(
        id = "crisp_gamer",
        label = "Crisp Discord Comms",
        description = "Noise-gated, clear mid-high presence for group voice chats"
    ),
    SOFT_STORYTELLER(
        id = "soft_storyteller",
        label = "Soft Storyteller",
        description = "Intimate close-mic warmth for WhatsApp voice notes & ASMR"
    )
}

enum class AiVoicePersona(
    val voiceName: String,
    val displayName: String,
    val characterTag: String
) {
    KORE("Kore", "Kore", "Firm & Natural"),
    AOEDE("Aoede", "Aoede", "Warm & Expressive"),
    CHARON("Charon", "Charon", "Deep Studio Baritone"),
    PUCK("Puck", "Puck", "Upbeat Social Creator"),
    ALGIEBA("Algieba", "Algieba", "Smooth Broadcast"),
    ACHERNAR("Achernar", "Achernar", "Soft & Calm"),
    FENRIR("Fenrir", "Fenrir", "Energetic Hype")
}

data class AiVoiceAnalysisResult(
    val analyzedAudioClip: Boolean,
    val summary: String,
    val coachingTips: List<String>,
    val recommendedDsp: DspParams
)

data class AiScriptGenerationResult(
    val generatedScript: String,
    val deliveryNote: String,
    val recommendedDsp: DspParams
)

data class AiSynthesizedVoiceResult(
    val transcriptUsed: String,
    val deliveryStyleUsed: String,
    val persona: AiVoicePersona,
    val wavBytes: ByteArray
)

interface AiVoiceRepository {
    suspend fun analyzeAndRecommendTuning(
        style: AiVoiceStyle,
        recordingTitle: String?,
        recordingPath: String?,
        userGoal: String
    ): AiVoiceAnalysisResult

    suspend fun generateVoiceScript(
        topic: String,
        style: AiVoiceStyle
    ): AiScriptGenerationResult

    suspend fun synthesizeNaturalVoice(
        transcriptInput: String,
        sourceClipPath: String?,
        persona: AiVoicePersona,
        style: AiVoiceStyle
    ): AiSynthesizedVoiceResult
}
