package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BubbleChart
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.configureAppCheck
import com.example.ui.VoxLiveViewModel
import com.example.ui.VoxTab
import com.example.ui.components.SocialShareBottomSheet
import com.example.ui.screens.AiStudioScreen
import com.example.ui.screens.BubbleAndRoutingScreen
import com.example.ui.screens.LiveStudioScreen
import com.example.ui.screens.RecordingsScreen
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.VoxLiveTheme

class MainActivity : ComponentActivity() {

    private val viewModel: VoxLiveViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before any UI or Firebase operations
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        setContent {
            VoxLiveTheme {
                VoxLiveRoot(viewModel = viewModel)
            }
        }
    }
}

@Composable
private fun VoxLiveRoot(viewModel: VoxLiveViewModel) {
    val context = LocalContext.current
    val engineState by viewModel.engineState.collectAsStateWithLifecycle()
    val recordings by viewModel.recordings.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val aiState by viewModel.aiState.collectAsStateWithLifecycle()
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val hasMicPermission by viewModel.hasMicPermission.collectAsStateWithLifecycle()
    val hasOverlayPermission by viewModel.hasOverlayPermission.collectAsStateWithLifecycle()
    val shareClip by viewModel.sharePromptClip.collectAsStateWithLifecycle()
    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    val permissionsToRequest = remember {
        buildList {
            add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val micGranted = result[Manifest.permission.RECORD_AUDIO]
            ?: (ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED)
        viewModel.refreshPermissions(micGranted)
    }

    val openOverlaySettings = remember(context) {
        {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        val micGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        viewModel.refreshPermissions(micGranted)
    }

    LaunchedEffect(Unit) {
        val micGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        viewModel.refreshPermissions(micGranted)
        if (!micGranted) {
            permissionLauncher.launch(permissionsToRequest)
        }
    }

    LaunchedEffect(engineState.errorMessage, toastMessage) {
        val msg = engineState.errorMessage ?: toastMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearError()
            viewModel.clearToast()
        }
    }

    BackHandler(enabled = selectedTab != VoxTab.LIVE_DSP) {
        viewModel.selectTab(VoxTab.LIVE_DSP)
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = StudioObsidian,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = StudioSurface,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        VoxTab.entries.forEach { tab ->
                            NavigationBarItem(
                                selected = selectedTab == tab,
                                onClick = { viewModel.selectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = tabIcon(tab),
                                        contentDescription = stringResource(tabLabelRes(tab))
                                    )
                                },
                                label = { Text(stringResource(tabLabelRes(tab))) },
                                modifier = Modifier.testTag("nav_${tab.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(containerColor = StudioSurface) {
                        VoxTab.entries.forEach { tab ->
                            NavigationRailItem(
                                selected = selectedTab == tab,
                                onClick = { viewModel.selectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = tabIcon(tab),
                                        contentDescription = stringResource(tabLabelRes(tab))
                                    )
                                },
                                label = { Text(stringResource(tabLabelRes(tab))) },
                                modifier = Modifier.testTag("rail_${tab.name.lowercase()}")
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 820.dp)
                    ) {
                        when (selectedTab) {
                            VoxTab.LIVE_DSP -> LiveStudioScreen(
                                engineState = engineState,
                                hasMicPermission = hasMicPermission,
                                onRequestMicPermission = {
                                    permissionLauncher.launch(permissionsToRequest)
                                },
                                onToggleMonitoring = viewModel::toggleMonitoring,
                                onToggleRecording = viewModel::toggleRecording,
                                onToggleBubble = {
                                    if (hasOverlayPermission) {
                                        viewModel.toggleFloatingBubble()
                                    } else {
                                        openOverlaySettings()
                                    }
                                },
                                onSelectPreset = viewModel::selectPreset,
                                onUpdateDsp = viewModel::updateDspParams,
                                onToggleEcoMode = viewModel::setEcoBufferMode,
                                onToggleSpeakerOverride = viewModel::setAllowSpeakerMonitor,
                                onOpenBubbleRoutingTab = { viewModel.selectTab(VoxTab.BUBBLE_IO) }
                            )

                            VoxTab.AI_STUDIO -> AiStudioScreen(
                                aiState = aiState,
                                recordings = recordings,
                                playbackState = playbackState,
                                onSelectStyle = viewModel::selectAiStyle,
                                onSelectPersona = viewModel::selectAiPersona,
                                onSelectClipForAi = viewModel::selectClipForAi,
                                onVoiceConvertTextChanged = viewModel::updateVoiceConvertText,
                                onRunVoiceConversion = viewModel::runAiVoiceConversion,
                                onTogglePlayClip = viewModel::togglePlayClip,
                                onOpenShareSheet = viewModel::openShareSheet,
                                onGoalChanged = viewModel::updateAiGoal,
                                onTopicChanged = viewModel::updateScriptTopic,
                                onRunAnalysis = viewModel::runAiVoiceAnalysis,
                                onRunScript = viewModel::runAiScriptGeneration,
                                onApplyDsp = viewModel::applyRecommendedDsp
                            )

                            VoxTab.CLIPS -> RecordingsScreen(
                                recordings = recordings,
                                activePresetName = engineState.activeParams.presetName,
                                playbackState = playbackState,
                                onTogglePlay = viewModel::togglePlayClip,
                                onSeek = viewModel::seekClip,
                                onRename = viewModel::renameClip,
                                onDelete = viewModel::deleteClip,
                                onReprocessWithDsp = viewModel::reprocessClipWithCurrentDsp,
                                onOpenShareSheet = viewModel::openShareSheet,
                                onQuickShare = viewModel::shareClip,
                                onGoToLiveStudio = { viewModel.selectTab(VoxTab.LIVE_DSP) }
                            )

                            VoxTab.BUBBLE_IO -> BubbleAndRoutingScreen(
                                engineState = engineState,
                                hasOverlayPermission = hasOverlayPermission,
                                onRequestOverlayPermission = openOverlaySettings,
                                onToggleBubble = viewModel::toggleFloatingBubble,
                                onRefreshDevices = viewModel::refreshDevices,
                                onSelectOutputDevice = viewModel::selectOutputDevice,
                                onSelectInputDevice = viewModel::selectInputDevice,
                                onToggleLoopback = viewModel::setLoopbackMode,
                                onToggleSpeakerOverride = viewModel::setAllowSpeakerMonitor,
                                onToggleEcoMode = viewModel::setEcoBufferMode,
                                onToggleHwNs = viewModel::setHardwareNs,
                                onStopAll = viewModel::stopAllAudioAndBubble
                            )
                        }
                    }
                }
            }
        }
    }

    shareClip?.let { clip ->
        SocialShareBottomSheet(
            clip = clip,
            onDismiss = viewModel::dismissShareSheet,
            onShareToPlatform = { platform -> viewModel.shareClip(clip, platform) }
        )
    }
}

private fun tabIcon(tab: VoxTab) = when (tab) {
    VoxTab.LIVE_DSP -> Icons.Rounded.GraphicEq
    VoxTab.AI_STUDIO -> Icons.Rounded.AutoAwesome
    VoxTab.CLIPS -> Icons.Rounded.LibraryMusic
    VoxTab.BUBBLE_IO -> Icons.Rounded.BubbleChart
}

private fun tabLabelRes(tab: VoxTab) = when (tab) {
    VoxTab.LIVE_DSP -> R.string.nav_live
    VoxTab.AI_STUDIO -> R.string.nav_ai
    VoxTab.CLIPS -> R.string.nav_clips
    VoxTab.BUBBLE_IO -> R.string.nav_social
}
