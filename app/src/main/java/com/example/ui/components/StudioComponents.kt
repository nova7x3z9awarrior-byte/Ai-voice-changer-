package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.audio.EngineState
import com.example.data.RecordingItem
import com.example.data.SocialPlatform
import com.example.data.SocialShareHelper
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.AmberWarningContainer
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElectricCyanContainer
import com.example.ui.theme.LiveMint
import com.example.ui.theme.LiveMintContainer
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.StudioSurfaceHighest
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarmCoral
import com.example.ui.theme.WarmCoralContainer
import kotlin.math.roundToInt

@Composable
fun LiveWaveformConsole(
    engineState: EngineState,
    modifier: Modifier = Modifier
) {
    val active = engineState.isMonitoring || engineState.isRecording
    val borderColor by animateColorAsState(
        targetValue = when {
            engineState.isRecording -> WarmCoral.copy(alpha = 0.65f)
            engineState.isMonitoring -> LiveMint.copy(alpha = 0.65f)
            else -> StudioOutline
        },
        label = "waveformBorder"
    )

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = StudioSurfaceElevated,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = "Live audio spectrum",
                        tint = if (engineState.isRecording) WarmCoral else ElectricCyan,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = when {
                            engineState.isRecording && engineState.isMonitoring -> "LIVE + RECORDING"
                            engineState.isRecording -> "RECORDING PROCESSED"
                            engineState.isMonitoring -> "LIVE MONITORING"
                            else -> "STANDBY MONITOR"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = when {
                            engineState.isRecording -> WarmCoral
                            engineState.isMonitoring -> LiveMint
                            else -> TextSecondary
                        }
                    )
                }

                Text(
                    text = "IN ${engineState.inputLevelDb.roundToInt()} dB  •  OUT ${engineState.outputLevelDb.roundToInt()} dB",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }

            Spacer(Modifier.height(14.dp))

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(74.dp)
            ) {
                val bars = engineState.waveformBars
                val count = bars.size.coerceAtLeast(1)
                val gap = size.width * 0.014f
                val totalGap = gap * (count - 1)
                val barW = ((size.width - totalGap) / count).coerceAtLeast(4f)
                val centerY = size.height / 2f

                val brush = Brush.verticalGradient(
                    colors = if (engineState.isRecording) {
                        listOf(WarmCoral, ElectricCyan)
                    } else if (active) {
                        listOf(ElectricCyan, LiveMint)
                    } else {
                        listOf(StudioOutline, StudioOutline.copy(alpha = 0.45f))
                    }
                )

                for (i in 0 until count) {
                    val norm = if (active) bars[i].coerceIn(0.06f, 1f) else 0.08f
                    val barH = (size.height * norm).coerceAtLeast(6f)
                    val x = i * (barW + gap)
                    val top = centerY - barH / 2f
                    drawRoundRect(
                        brush = brush,
                        topLeft = Offset(x, top),
                        size = Size(barW, barH),
                        cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TelemetryChip(
                    icon = Icons.Rounded.Speed,
                    label = "~${engineState.estimatedLatencyMs} ms",
                    containerColor = if (engineState.ecoBufferMode) AmberWarningContainer else ElectricCyanContainer,
                    contentColor = if (engineState.ecoBufferMode) AmberWarning else ElectricCyan,
                    modifier = Modifier.weight(1f)
                )
                TelemetryChip(
                    icon = if (engineState.isLoopbackMode) Icons.Rounded.Usb else if (engineState.hasSafeMonitorDevice) Icons.Rounded.Headphones else Icons.Rounded.VolumeUp,
                    label = when {
                        engineState.isLoopbackMode -> "USB/OTG Loopback"
                        engineState.hasSafeMonitorDevice -> "Headphones Safe"
                        engineState.allowSpeakerMonitor -> "Speaker Override"
                        else -> "No Headset"
                    },
                    containerColor = if (engineState.hasSafeMonitorDevice) LiveMintContainer else StudioSurfaceHighest,
                    contentColor = if (engineState.hasSafeMonitorDevice) LiveMint else TextSecondary,
                    modifier = Modifier.weight(1.3f)
                )
            }
        }
    }
}

@Composable
private fun TelemetryChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = containerColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(15.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor,
                maxLines = 1
            )
        }
    }
}

@Composable
fun DspFaderRow(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    accentColor: Color = ElectricCyan,
    testTag: String
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = StudioSurfaceHighest
            ) {
                Text(
                    text = valueText,
                    style = MaterialTheme.typography.labelMedium,
                    color = accentColor,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(testTag),
            colors = SliderDefaults.colors(
                thumbColor = accentColor,
                activeTrackColor = accentColor,
                inactiveTrackColor = StudioSurfaceHighest
            )
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SocialShareBottomSheet(
    clip: RecordingItem,
    onDismiss: () -> Unit,
    onShareToPlatform: (SocialPlatform) -> Unit
) {
    val context = LocalContext.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = StudioSurfaceElevated
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = CircleShape,
                    color = ElectricCyanContainer,
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = null,
                            tint = ElectricCyan,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        text = "Share Voice Clip",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${clip.title} • ${clip.presetName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            Text(
                text = "Send directly to your social app or open Android's share sheet:",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )

            Spacer(Modifier.height(14.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SocialPlatform.entries.forEach { platform ->
                    val installed = SocialShareHelper.isPlatformInstalled(context, platform)
                    FilterChip(
                        selected = installed && platform != SocialPlatform.SYSTEM,
                        onClick = { onShareToPlatform(platform) },
                        label = {
                            Text(
                                text = if (platform == SocialPlatform.SYSTEM) {
                                    "All Apps"
                                } else if (installed) {
                                    platform.displayName
                                } else {
                                    "${platform.displayName} (Chooser)"
                                }
                            )
                        },
                        modifier = Modifier.testTag("share_${platform.name.lowercase()}")
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            Text(
                text = "Tip: If an app isn't installed, tapping it opens the system share chooser automatically.",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted
            )
        }
    }
}
