package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BubbleChart
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SettingsInputComponent
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.audio.EngineState
import com.example.audio.RouteKind
import com.example.ui.theme.AmberWarning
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

@Composable
fun BubbleAndRoutingScreen(
    engineState: EngineState,
    hasOverlayPermission: Boolean,
    onRequestOverlayPermission: () -> Unit,
    onToggleBubble: () -> Unit,
    onRefreshDevices: () -> Unit,
    onSelectOutputDevice: (Int?) -> Unit,
    onSelectInputDevice: (Int?) -> Unit,
    onToggleLoopback: (Boolean) -> Unit,
    onToggleSpeakerOverride: (Boolean) -> Unit,
    onToggleEcoMode: (Boolean) -> Unit,
    onToggleHwNs: (Boolean) -> Unit,
    onStopAll: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Floating Overlay Bubble Control Card
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = StudioSurfaceElevated,
                border = BorderStroke(
                    1.dp,
                    if (engineState.isBubbleActive) ElectricCyan else StudioOutline
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.BubbleChart,
                            contentDescription = null,
                            tint = ElectricCyan,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Floating Overlay Bubble",
                            style = MaterialTheme.typography.titleLarge
                        )
                    }

                    Text(
                        text = "Keeps a draggable VOX quick-deck floating over WhatsApp, TikTok, Discord, and Facebook so you can toggle live monitoring, switch presets, record, and share without leaving your app.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (hasOverlayPermission) "Overlay Permission: Granted" else "Overlay Permission: Required",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (hasOverlayPermission) LiveMint else AmberWarning
                        )
                        if (!hasOverlayPermission) {
                            OutlinedButton(
                                onClick = onRequestOverlayPermission,
                                modifier = Modifier.testTag("grant_overlay_button")
                            ) {
                                Text("Grant Overlay")
                            }
                        }
                    }

                    Button(
                        onClick = {
                            if (hasOverlayPermission) onToggleBubble() else onRequestOverlayPermission()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("launch_bubble_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (engineState.isBubbleActive) LiveMint else ElectricCyan,
                            contentColor = OnElectricCyan
                        )
                    ) {
                        Text(
                            text = when {
                                !hasOverlayPermission -> "Allow Display Over Other Apps"
                                engineState.isBubbleActive -> "Hide Floating Bubble"
                                else -> "Launch Floating Bubble"
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Hardware Loopback & Live Monitoring Audio Routing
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Usb,
                                contentDescription = null,
                                tint = LiveMint,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Monitoring & Hardware Loopback",
                                style = MaterialTheme.typography.titleLarge
                            )
                        }
                        IconButton(
                            onClick = onRefreshDevices,
                            modifier = Modifier.testTag("refresh_devices_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Refresh audio devices",
                                tint = ElectricCyan,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Hardware Loopback Mode", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Routes clean media output + raw mic for USB-C/OTG audio interfaces & TRRS loopback cables.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                        Switch(
                            checked = engineState.isLoopbackMode,
                            onCheckedChange = onToggleLoopback,
                            modifier = Modifier.testTag("loopback_mode_switch")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Speaker Monitor Override", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Allows live output through the phone speaker when no headset is connected.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                        Switch(
                            checked = engineState.allowSpeakerMonitor,
                            onCheckedChange = onToggleSpeakerOverride
                        )
                    }

                    Text(
                        text = "Output Route",
                        style = MaterialTheme.typography.labelMedium,
                        color = ElectricCyan
                    )

                    RouteSelectorRow(
                        title = "Auto (System Default)",
                        subtitle = "Follows active headphones or USB audio",
                        selected = engineState.selectedOutputDeviceId == null,
                        onClick = { onSelectOutputDevice(null) }
                    )

                    engineState.outputRoutes.forEach { route ->
                        RouteSelectorRow(
                            title = route.name,
                            subtitle = route.kind.label + if (route.isUsbLoopbackCapable) " • Loopback Ready" else "",
                            selected = engineState.selectedOutputDeviceId == route.id,
                            onClick = { onSelectOutputDevice(route.id) }
                        )
                    }

                    if (engineState.inputRoutes.isNotEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Microphone Input",
                            style = MaterialTheme.typography.labelMedium,
                            color = ElectricCyan
                        )
                        RouteSelectorRow(
                            title = "Auto Mic",
                            subtitle = "Default mic or plugged-in headset/USB mic",
                            selected = engineState.selectedInputDeviceId == null,
                            onClick = { onSelectInputDevice(null) }
                        )
                        engineState.inputRoutes.forEach { route ->
                            RouteSelectorRow(
                                title = route.name,
                                subtitle = route.kind.label,
                                selected = engineState.selectedInputDeviceId == route.id,
                                onClick = { onSelectInputDevice(route.id) }
                            )
                        }
                    }
                }
            }
        }

        // Performance & Low-End Device Tuning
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
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.SettingsInputComponent,
                            contentDescription = null,
                            tint = ElectricCyan,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Low-End Device Performance",
                            style = MaterialTheme.typography.titleLarge
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Eco Safe Buffer (~34 ms)", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Prevents audio crackles on older or budget processors.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                        Switch(
                            checked = engineState.ecoBufferMode,
                            onCheckedChange = onToggleEcoMode
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Hardware Noise Suppressor", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Uses device DSP noise suppression before VoxLive processing.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                        Switch(
                            checked = engineState.hardwareNsEnabled,
                            onCheckedChange = onToggleHwNs
                        )
                    }

                    OutlinedButton(
                        onClick = onStopAll,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("stop_all_engine_button")
                    ) {
                        Text("Stop All Audio & Hide Bubble")
                    }
                }
            }
        }

        // Honest Android Social Media Compatibility Guide
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = StudioSurfaceHighest,
                border = BorderStroke(1.dp, StudioOutline)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = ElectricCyan,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Using VoxLive with Social Apps",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    Text(
                        text = "• WhatsApp, Discord, TikTok & Facebook: Android blocks apps from replacing live call mics in software. Use the Floating Bubble to record your changed voice on the fly and share it in 1 tap.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Text(
                        text = "• Hardware Loopback: Connect a USB-OTG sound card or TRRS loopback adapter, turn on Hardware Loopback Mode + Live Monitor, and feed your live transformed voice into another device or external mic jack.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun RouteSelectorRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) ElectricCyanContainer else StudioSurfaceHighest,
        border = BorderStroke(1.dp, if (selected) ElectricCyan else StudioOutline)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RadioButton(selected = selected, onClick = onClick)
            Spacer(Modifier.width(6.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Selected route",
                    tint = ElectricCyan,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
