package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ai.AiVoicePersona
import com.example.ai.AiVoiceStyle
import com.example.audio.DspParams
import com.example.data.PlaybackState
import com.example.data.RecordingItem
import com.example.ui.AiStudioUiState
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElectricCyanContainer
import com.example.ui.theme.LiveMint
import com.example.ui.theme.LiveMintContainer
import com.example.ui.theme.OnElectricCyan
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.StudioSurfaceHighest
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarmCoral
import com.example.ui.theme.WarmCoralContainer

@Composable
fun AiStudioScreen(
    aiState: AiStudioUiState,
    recordings: List<RecordingItem>,
    playbackState: PlaybackState,
    onSelectStyle: (AiVoiceStyle) -> Unit,
    onSelectPersona: (AiVoicePersona) -> Unit,
    onSelectClipForAi: (String?) -> Unit,
    onVoiceConvertTextChanged: (String) -> Unit,
    onRunVoiceConversion: () -> Unit,
    onTogglePlayClip: (RecordingItem) -> Unit,
    onOpenShareSheet: (RecordingItem) -> Unit,
    onGoalChanged: (String) -> Unit,
    onTopicChanged: (String) -> Unit,
    onRunAnalysis: () -> Unit,
    onRunScript: () -> Unit,
    onApplyDsp: (DspParams, Boolean) -> Unit
) {
    val selectedClip = recordings.firstOrNull { it.id == aiState.selectedClipId } ?: recordings.firstOrNull()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // AI Studio Header Card
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = ElectricCyanContainer.copy(alpha = 0.65f),
                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.5f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = "AI Studio",
                        tint = ElectricCyan,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "AI Natural Voice Studio",
                            style = MaterialTheme.typography.titleSmall,
                            color = ElectricCyan
                        )
                        Text(
                            text = "Convert your recorded clips or text into natural human voices, analyze tone, and write scripts.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary
                        )
                    }
                }
            }
        }

        // Clip Picker (if any recordings exist)
        if (recordings.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Source Voice Clip",
                        style = MaterialTheme.typography.labelMedium,
                        color = ElectricCyan
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        recordings.take(8).forEach { clip ->
                            val isSelected = selectedClip?.id == clip.id
                            FilterChip(
                                selected = isSelected,
                                onClick = { onSelectClipForAi(clip.id) },
                                label = { Text(clip.title, maxLines = 1) }
                            )
                        }
                    }
                }
            }
        }

        // Real AI Natural Voice Converter (Clip or Text -> Realistic Human WAV)
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = StudioSurfaceElevated,
                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.4f))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.RecordVoiceOver,
                            contentDescription = null,
                            tint = ElectricCyan,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "AI Natural Voice Converter",
                            style = MaterialTheme.typography.titleLarge
                        )
                    }

                    Text(
                        text = "Converts your selected voice clip (or typed text below in Urdu, English, etc.) into a realistic human voice ready to share on WhatsApp, TikTok, Discord, or Facebook.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )

                    Text(
                        text = "Choose AI Voice Persona",
                        style = MaterialTheme.typography.labelMedium,
                        color = ElectricCyan
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AiVoicePersona.entries.forEach { persona ->
                            val selected = aiState.selectedPersona == persona
                            Surface(
                                onClick = { onSelectPersona(persona) },
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) ElectricCyanContainer else StudioSurfaceHighest,
                                border = BorderStroke(1.dp, if (selected) ElectricCyan else StudioOutline),
                                modifier = Modifier.testTag("persona_${persona.voiceName.lowercase()}")
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                    Text(
                                        text = persona.displayName,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (selected) ElectricCyan else TextPrimary
                                    )
                                    Text(
                                        text = persona.characterTag,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = aiState.voiceConvertText,
                        onValueChange = onVoiceConvertTextChanged,
                        label = {
                            Text(
                                if (selectedClip != null) {
                                    "Optional text (leave blank to re-voice \"${selectedClip.title}\")"
                                } else {
                                    "Type speech to generate in natural AI voice"
                                }
                            )
                        },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ai_voice_text_input")
                    )

                    Button(
                        onClick = onRunVoiceConversion,
                        enabled = !aiState.isSynthesizingVoice,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("ai_convert_voice_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricCyan,
                            contentColor = OnElectricCyan
                        )
                    ) {
                        if (aiState.isSynthesizingVoice) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = OnElectricCyan
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Converting with AI...")
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (aiState.voiceConvertText.isNotBlank()) {
                                    "Generate ${aiState.selectedPersona.displayName} Voice"
                                } else if (selectedClip != null) {
                                    "Re-Voice Clip as ${aiState.selectedPersona.displayName}"
                                } else {
                                    "Generate ${aiState.selectedPersona.displayName} Voice"
                                },
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    aiState.synthesisError?.let { err ->
                        ErrorNoticeBox(err)
                    }

                    aiState.synthesizedClip?.let { clip ->
                        val isPlaying = playbackState.playingId == clip.id && playbackState.isPlaying
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = LiveMintContainer.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, LiveMint.copy(alpha = 0.55f))
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "AI NATURAL VOICE READY",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LiveMint
                                )
                                Text(
                                    text = clip.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary
                                )
                                aiState.synthesizedTranscript?.let { transcript ->
                                    Text(
                                        text = "\"$transcript\"",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = { onTogglePlayClip(clip) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("play_ai_clip_button"),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (isPlaying) WarmCoral else LiveMint,
                                            contentColor = OnElectricCyan
                                        )
                                    ) {
                                        Icon(
                                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                            contentDescription = if (isPlaying) "Pause AI clip" else "Play AI clip",
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(if (isPlaying) "Pause" else "Play")
                                    }
                                    OutlinedButton(
                                        onClick = { onOpenShareSheet(clip) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("share_ai_clip_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Share,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text("Share")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Target Delivery Style
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = StudioSurfaceElevated,
                border = BorderStroke(1.dp, StudioOutline)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Delivery & Acoustic Style",
                        style = MaterialTheme.typography.titleLarge
                    )

                    AiVoiceStyle.entries.forEach { style ->
                        val selected = aiState.selectedStyle == style
                        Surface(
                            onClick = { onSelectStyle(style) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ai_style_${style.id}"),
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) ElectricCyanContainer else StudioSurfaceHighest,
                            border = BorderStroke(
                                1.dp,
                                if (selected) ElectricCyan else StudioOutline
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = style.label,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (selected) ElectricCyan else TextPrimary
                                    )
                                    Text(
                                        text = style.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = "Selected",
                                        tint = ElectricCyan,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // AI Voice Analyzer & DSP Auto-Tuner
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = StudioSurfaceElevated,
                border = BorderStroke(1.dp, StudioOutline)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = null,
                            tint = LiveMint,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "AI Voice Analyzer & Live DSP Tuner",
                            style = MaterialTheme.typography.titleLarge
                        )
                    }

                    OutlinedTextField(
                        value = aiState.userGoal,
                        onValueChange = onGoalChanged,
                        label = { Text("Voice goal (e.g., natural TikTok narration)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ai_goal_input")
                    )

                    OutlinedButton(
                        onClick = onRunAnalysis,
                        enabled = !aiState.isLoadingAnalysis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("ai_analyze_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        if (aiState.isLoadingAnalysis) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text("Analyzing Voice...")
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (selectedClip != null) "Analyze \"${selectedClip.title}\" & Tune DSP"
                                else "Generate Natural DSP Tuning"
                            )
                        }
                    }

                    aiState.analysisError?.let { ErrorNoticeBox(it) }

                    aiState.analysisResult?.let { result ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = StudioSurfaceHighest,
                            border = BorderStroke(1.dp, LiveMint.copy(alpha = 0.5f))
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = if (result.analyzedAudioClip) "AUDIO CLIP ANALYSIS" else "AI VOICE TUNING",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LiveMint
                                )
                                Text(
                                    text = result.summary,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextPrimary
                                )
                                result.coachingTips.forEach { tip ->
                                    Text(
                                        text = "• $tip",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                                Button(
                                    onClick = { onApplyDsp(result.recommendedDsp, true) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("apply_ai_tuning_button"),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = LiveMint,
                                        contentColor = OnElectricCyan
                                    )
                                ) {
                                    Text("Apply \"${result.recommendedDsp.presetName}\" & Open Live DSP", fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }
        }

        // AI Script & Delivery Coach
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = StudioSurfaceElevated,
                border = BorderStroke(1.dp, StudioOutline)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "AI Social Script Coach",
                        style = MaterialTheme.typography.titleLarge
                    )

                    OutlinedTextField(
                        value = aiState.scriptTopic,
                        onValueChange = onTopicChanged,
                        label = { Text("Topic (e.g., WhatsApp greeting or TikTok hook)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ai_topic_input")
                    )

                    OutlinedButton(
                        onClick = onRunScript,
                        enabled = !aiState.isLoadingScript,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("ai_script_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        if (aiState.isLoadingScript) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Text("Generate Delivery Script")
                        }
                    }

                    aiState.scriptError?.let { ErrorNoticeBox(it) }

                    aiState.scriptResult?.let { scriptRes ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = LiveMintContainer.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, LiveMint.copy(alpha = 0.45f))
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "VOICEOVER SCRIPT",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LiveMint
                                )
                                Text(
                                    text = scriptRes.generatedScript,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = TextPrimary
                                )
                                Text(
                                    text = scriptRes.deliveryNote,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { onVoiceConvertTextChanged(scriptRes.generatedScript) },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Use in Voice Converter")
                                    }
                                    OutlinedButton(
                                        onClick = { onApplyDsp(scriptRes.recommendedDsp, true) },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Load DSP Preset")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ErrorNoticeBox(err: String) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = WarmCoralContainer,
        border = BorderStroke(1.dp, WarmCoral.copy(alpha = 0.6f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.ErrorOutline,
                contentDescription = "Error",
                tint = WarmCoral,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = err,
                style = MaterialTheme.typography.bodySmall,
                color = TextPrimary
            )
        }
    }
}
