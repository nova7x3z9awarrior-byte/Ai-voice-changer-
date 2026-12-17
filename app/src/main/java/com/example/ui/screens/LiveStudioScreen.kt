package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BubbleChart
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.audio.DspParams
import com.example.audio.EngineState
import com.example.audio.PresetCategory
import com.example.audio.VoicePreset
import com.example.audio.VoicePresets
import com.example.ui.components.DspFaderRow
import com.example.ui.components.LiveWaveformConsole
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.AmberWarningContainer
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElectricCyanContainer
import com.example.ui.theme.LiveMint
import com.example.ui.theme.LiveMintContainer
import com.example.ui.theme.OnElectricCyan
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.StudioSurfaceHighest
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarmCoral
import com.example.ui.theme.WarmCoralContainer
import kotlin.math.roundToInt

@Composable
fun LiveStudioScreen(
    engineState: EngineState,
    hasMicPermission: Boolean,
    onRequestMicPermission: () -> Unit,
    onToggleMonitoring: () -> Unit,
    onToggleRecording: () -> Unit,
    onToggleBubble: () -> Unit,
    onSelectPreset: (String) -> Unit,
    onUpdateDsp: (DspParams) -> Unit,
    onToggleEcoMode: (Boolean) -> Unit,
    onToggleSpeakerOverride: (Boolean) -> Unit,
    onOpenBubbleRoutingTab: () -> Unit
) {
    var selectedCategory by remember { mutableStateOf<PresetCategory?>(null) }
    val filteredPresets = remember(selectedCategory) {
        if (selectedCategory == null) VoicePresets.all
        else VoicePresets.all.filter { it.category == selectedCategory }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Studio Hero Header
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(142.dp)
                    .clip(RoundedCornerShape(22.dp))
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_studio_banner),
                    contentDescription = "VoxLive Acoustic Studio Console",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    StudioObsidian.copy(alpha = 0.25f),
                                    StudioObsidian.copy(alpha = 0.92f)
                                )
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = StudioObsidian.copy(alpha = 0.78f),
                            border = BorderStroke(1.dp, StudioOutline)
                        ) {
                            Text(
                                text = "VOXLIVE DSP • ${engineState.sampleRateHz / 1000} kHz",
                                style = MaterialTheme.typography.labelSmall,
                                color = ElectricCyan,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (engineState.isBubbleActive) ElectricCyanContainer else StudioObsidian.copy(alpha = 0.78f),
                            border = BorderStroke(
                                1.dp,
                                if (engineState.isBubbleActive) ElectricCyan else StudioOutline
                            ),
                            modifier = Modifier
                                .clickable(onClick = onToggleBubble)
                                .testTag("quick_bubble_toggle")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.BubbleChart,
                                    contentDescription = "Floating Bubble",
                                    tint = if (engineState.isBubbleActive) ElectricCyan else TextPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (engineState.isBubbleActive) "Bubble ON" else "Bubble",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (engineState.isBubbleActive) ElectricCyan else TextPrimary
                                )
                            }
                        }
                    }

                    Column {
                        Text(
                            text = engineState.activeParams.presetName,
                            style = MaterialTheme.typography.headlineMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = "Real-time low-latency vocal shaper & recorder",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }
        }

        // Microphone permission banner if needed
        if (!hasMicPermission) {
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = WarmCoralContainer,
                    border = BorderStroke(1.dp, WarmCoral.copy(alpha = 0.6f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Mic,
                            contentDescription = null,
                            tint = WarmCoral
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.permission_mic_required),
                                style = MaterialTheme.typography.bodySmall,
                                color = TextPrimary
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = onRequestMicPermission,
                            colors = ButtonDefaults.buttonColors(containerColor = WarmCoral),
                            modifier = Modifier.testTag("grant_mic_button")
                        ) {
                            Text(stringResource(R.string.permission_mic_grant))
                        }
                    }
                }
            }
        }

        // Live Waveform Console
        item {
            LiveWaveformConsole(engineState = engineState)
        }

        // Safety Headset Notice if no headphones connected
        if (!engineState.hasSafeMonitorDevice) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = AmberWarningContainer,
                    border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = "Feedback guard",
                            tint = AmberWarning,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Plug in headphones or USB-OTG loopback for live monitor",
                                style = MaterialTheme.typography.titleSmall,
                                color = AmberWarning
                            )
                            Text(
                                text = "Or enable Speaker Override for quick testing.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                        Switch(
                            checked = engineState.allowSpeakerMonitor,
                            onCheckedChange = onToggleSpeakerOverride,
                            modifier = Modifier.testTag("speaker_override_switch")
                        )
                    }
                }
            }
        }

        // Dual Primary Action Controls: Live Monitor + Record
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = onToggleMonitoring,
                    modifier = Modifier
                        .weight(1f)
                        .height(56.dp)
                        .testTag("live_monitor_button"),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (engineState.isMonitoring) LiveMint else ElectricCyan,
                        contentColor = OnElectricCyan
                    )
                ) {
                    Icon(
                        imageVector = if (engineState.isMonitoring) Icons.Rounded.Stop else Icons.Rounded.Headphones,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (engineState.isMonitoring) "Stop Monitor" else "Live Monitor",
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                Button(
                    onClick = onToggleRecording,
                    modifier = Modifier
                        .weight(1f)
                        .height(56.dp)
                        .testTag("record_button"),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (engineState.isRecording) WarmCoral else StudioSurfaceHighest,
                        contentColor = if (engineState.isRecording) StudioObsidian else TextPrimary
                    )
                ) {
                    Icon(
                        imageVector = if (engineState.isRecording) Icons.Rounded.Stop else Icons.Rounded.FiberManualRecord,
                        contentDescription = null,
                        tint = if (engineState.isRecording) StudioObsidian else WarmCoral,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (engineState.isRecording) {
                            val sec = engineState.recordingDurationMs / 1000
                            "Stop (${sec}s)"
                        } else {
                            "Record Clip"
                        },
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }

        // Low-End Device Eco Strip + Routing shortcut
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = StudioSurface,
                border = BorderStroke(1.dp, StudioOutline)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Low-End Eco Buffer",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = if (engineState.ecoBufferMode) "Smooth safe buffer (~34ms)" else "Ultra-low latency (~18ms)",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    TextButton(onClick = onOpenBubbleRoutingTab) {
                        Text("I/O Routes")
                    }
                    Switch(
                        checked = engineState.ecoBufferMode,
                        onCheckedChange = onToggleEcoMode,
                        modifier = Modifier.testTag("eco_mode_switch")
                    )
                }
            }
        }

        // Voice Presets Section
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Natural & Studio Presets",
                        style = MaterialTheme.typography.titleLarge
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedCategory == null,
                        onClick = { selectedCategory = null },
                        label = { Text("All") }
                    )
                    PresetCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat.label) }
                        )
                    }
                }

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredPresets, key = { it.id }) { preset ->
                        PresetCard(
                            preset = preset,
                            selected = engineState.activeParams.presetId == preset.id,
                            onClick = { onSelectPreset(preset.id) }
                        )
                    }
                }
            }
        }

        // Precision DSP Rack
        item {
            val p = engineState.activeParams
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = StudioSurfaceElevated,
                border = BorderStroke(1.dp, StudioOutline)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = null,
                                tint = ElectricCyan,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "DSP Fine-Tuning",
                                style = MaterialTheme.typography.titleLarge
                            )
                        }
                        OutlinedButton(
                            onClick = { onSelectPreset("natural_studio") },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.RestartAlt,
                                contentDescription = "Reset DSP",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Reset", style = MaterialTheme.typography.labelSmall)
                        }
                    }

                    DspFaderRow(
                        label = "Pitch Shift",
                        valueText = formatSignedFloat(p.pitchSemitones, "st"),
                        value = p.pitchSemitones,
                        valueRange = -10f..10f,
                        onValueChange = { onUpdateDsp(p.copy(pitchSemitones = it)) },
                        accentColor = ElectricCyan,
                        testTag = "slider_pitch"
                    )

                    DspFaderRow(
                        label = "Natural Formant",
                        valueText = "${(p.formantShift * 100).roundToInt()}%",
                        value = p.formantShift,
                        valueRange = -0.45f..0.45f,
                        onValueChange = { onUpdateDsp(p.copy(formantShift = it)) },
                        accentColor = LiveMint,
                        testTag = "slider_formant"
                    )

                    DspFaderRow(
                        label = "Vocal Warmth",
                        valueText = "${(p.warmth * 100).roundToInt()}%",
                        value = p.warmth,
                        valueRange = 0f..1f,
                        onValueChange = { onUpdateDsp(p.copy(warmth = it)) },
                        accentColor = WarmCoral,
                        testTag = "slider_warmth"
                    )

                    DspFaderRow(
                        label = "Presence & Clarity",
                        valueText = "${(p.clarity * 100).roundToInt()}%",
                        value = p.clarity,
                        valueRange = 0f..1f,
                        onValueChange = { onUpdateDsp(p.copy(clarity = it)) },
                        accentColor = ElectricCyan,
                        testTag = "slider_clarity"
                    )

                    DspFaderRow(
                        label = "Noise Gate (Fan Cut)",
                        valueText = "${p.noiseGateDb.roundToInt()} dB",
                        value = p.noiseGateDb,
                        valueRange = -65f..-25f,
                        onValueChange = { onUpdateDsp(p.copy(noiseGateDb = it)) },
                        accentColor = AmberWarning,
                        testTag = "slider_gate"
                    )

                    DspFaderRow(
                        label = "Studio Room Echo",
                        valueText = "${(p.echoMix * 100).roundToInt()}%",
                        value = p.echoMix,
                        valueRange = 0f..0.45f,
                        onValueChange = { onUpdateDsp(p.copy(echoMix = it)) },
                        accentColor = LiveMint,
                        testTag = "slider_echo"
                    )

                    DspFaderRow(
                        label = "Mic Input Gain",
                        valueText = "${(p.inputGain * 100).roundToInt()}%",
                        value = p.inputGain,
                        valueRange = 0.5f..2.5f,
                        onValueChange = { onUpdateDsp(p.copy(inputGain = it)) },
                        accentColor = WarmCoral,
                        testTag = "slider_mic_gain"
                    )

                    DspFaderRow(
                        label = "Monitor Output Gain",
                        valueText = "${(p.monitorVolume * 100).roundToInt()}%",
                        value = p.monitorVolume,
                        valueRange = 0.2f..1.5f,
                        onValueChange = { onUpdateDsp(p.copy(monitorVolume = it)) },
                        accentColor = ElectricCyan,
                        testTag = "slider_volume"
                    )
                }
            }
        }
    }
}

@Composable
private fun PresetCard(
    preset: VoicePreset,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = Modifier
            .width(166.dp)
            .testTag("preset_${preset.id}"),
        shape = RoundedCornerShape(18.dp),
        color = if (selected) ElectricCyanContainer else StudioSurfaceElevated,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) ElectricCyan else StudioOutline
        )
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = preset.category.label.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) ElectricCyan else TextSecondary
                )
                if (selected) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = LiveMintContainer
                    ) {
                        Text(
                            text = "ACTIVE",
                            style = MaterialTheme.typography.labelSmall,
                            color = LiveMint,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            Text(
                text = preset.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = TextPrimary,
                maxLines = 1
            )
            Text(
                text = preset.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                maxLines = 2
            )
        }
    }
}

private fun formatSignedFloat(value: Float, unit: String): String {
    val rounded = (value * 10f).roundToInt() / 10f
    return if (rounded > 0f) "+$rounded $unit" else "$rounded $unit"
}
