package com.example.audio

data class DspParams(
    val presetId: String = "natural_studio",
    val presetName: String = "Natural Studio",
    val pitchSemitones: Float = 0f,
    val formantShift: Float = 0f,
    val warmth: Float = 0.35f,
    val clarity: Float = 0.45f,
    val noiseGateDb: Float = -52f,
    val echoMix: Float = 0f,
    val inputGain: Float = 1.25f,
    val monitorVolume: Float = 1.0f
)

data class VoicePreset(
    val id: String,
    val name: String,
    val subtitle: String,
    val category: PresetCategory,
    val params: DspParams
)

enum class PresetCategory(val label: String) {
    NATURAL("Natural"),
    BROADCAST("Broadcast"),
    CREATIVE("Creative")
}

object VoicePresets {
    val all: List<VoicePreset> = listOf(
        VoicePreset(
            id = "natural_studio",
            name = "Natural Studio",
            subtitle = "Warm mic clarity, fan noise removed",
            category = PresetCategory.NATURAL,
            params = DspParams(
                presetId = "natural_studio",
                presetName = "Natural Studio",
                pitchSemitones = 0f,
                formantShift = 0.04f,
                warmth = 0.35f,
                clarity = 0.48f,
                noiseGateDb = -52f,
                echoMix = 0f,
                inputGain = 1.25f,
                monitorVolume = 1.0f
            )
        ),
        VoicePreset(
            id = "deep_natural",
            name = "Deep Natural",
            subtitle = "Richer, lower realistic timbre",
            category = PresetCategory.NATURAL,
            params = DspParams(
                presetId = "deep_natural",
                presetName = "Deep Natural",
                pitchSemitones = -3.2f,
                formantShift = -0.18f,
                warmth = 0.68f,
                clarity = 0.35f,
                noiseGateDb = -50f,
                echoMix = 0f,
                inputGain = 1.3f,
                monitorVolume = 1.05f
            )
        ),
        VoicePreset(
            id = "bright_natural",
            name = "Bright Natural",
            subtitle = "Lighter, airy conversational lift",
            category = PresetCategory.NATURAL,
            params = DspParams(
                presetId = "bright_natural",
                presetName = "Bright Natural",
                pitchSemitones = 2.8f,
                formantShift = 0.22f,
                warmth = 0.22f,
                clarity = 0.62f,
                noiseGateDb = -52f,
                echoMix = 0f,
                inputGain = 1.25f,
                monitorVolume = 1.0f
            )
        ),
        VoicePreset(
            id = "radio_host",
            name = "Radio Host",
            subtitle = "Punchy FM broadcast presence",
            category = PresetCategory.BROADCAST,
            params = DspParams(
                presetId = "radio_host",
                presetName = "Radio Host",
                pitchSemitones = -1.8f,
                formantShift = -0.10f,
                warmth = 0.82f,
                clarity = 0.72f,
                noiseGateDb = -46f,
                echoMix = 0.06f,
                inputGain = 1.35f,
                monitorVolume = 1.05f
            )
        ),
        VoicePreset(
            id = "podcast_crisp",
            name = "Podcast Crisp",
            subtitle = "Balanced voice-note & stream tone",
            category = PresetCategory.BROADCAST,
            params = DspParams(
                presetId = "podcast_crisp",
                presetName = "Podcast Crisp",
                pitchSemitones = -0.5f,
                formantShift = 0.08f,
                warmth = 0.48f,
                clarity = 0.68f,
                noiseGateDb = -48f,
                echoMix = 0f,
                inputGain = 1.3f,
                monitorVolume = 1.0f
            )
        ),
        VoicePreset(
            id = "soft_whisper",
            name = "Soft ASMR",
            subtitle = "Intimate close-mic breathiness",
            category = PresetCategory.NATURAL,
            params = DspParams(
                presetId = "soft_whisper",
                presetName = "Soft ASMR",
                pitchSemitones = 1.2f,
                formantShift = 0.26f,
                warmth = 0.25f,
                clarity = 0.78f,
                noiseGateDb = -56f,
                echoMix = 0.12f,
                inputGain = 1.45f,
                monitorVolume = 1.0f
            )
        ),
        VoicePreset(
            id = "cinematic_bass",
            name = "Cinema Bass",
            subtitle = "Dramatic deep trailer voice",
            category = PresetCategory.CREATIVE,
            params = DspParams(
                presetId = "cinematic_bass",
                presetName = "Cinema Bass",
                pitchSemitones = -5.8f,
                formantShift = -0.32f,
                warmth = 0.85f,
                clarity = 0.32f,
                noiseGateDb = -49f,
                echoMix = 0.16f,
                inputGain = 1.35f,
                monitorVolume = 1.1f
            )
        ),
        VoicePreset(
            id = "helium_pop",
            name = "High Spark",
            subtitle = "Playful high-pitched creator tone",
            category = PresetCategory.CREATIVE,
            params = DspParams(
                presetId = "helium_pop",
                presetName = "High Spark",
                pitchSemitones = 6.5f,
                formantShift = 0.35f,
                warmth = 0.12f,
                clarity = 0.65f,
                noiseGateDb = -50f,
                echoMix = 0.08f,
                inputGain = 1.2f,
                monitorVolume = 1.0f
            )
        )
    )

    fun byId(id: String): VoicePreset =
        all.firstOrNull { it.id == id } ?: all.first()
}
