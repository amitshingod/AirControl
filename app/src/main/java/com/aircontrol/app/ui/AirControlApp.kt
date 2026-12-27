package com.aircontrol.app.ui

import android.Manifest
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aircontrol.app.BuildConfig
import com.aircontrol.app.model.SleepTimerOption
import com.aircontrol.app.ui.components.MiniBadge
import com.aircontrol.app.ui.screens.DeviceScreen
import com.aircontrol.app.ui.screens.PlayerScreen
import com.aircontrol.app.ui.screens.StudioScreen
import com.aircontrol.app.ui.theme.AirColors
import com.aircontrol.app.ui.theme.AirControlTheme
import com.aircontrol.app.util.Formatters

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AirControlApp(viewModel: AirControlViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val artwork by viewModel.artwork.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var selectedTab by remember { mutableIntStateOf(0) }
    var showSleepDialog by remember { mutableStateOf(false) }

    val audioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            viewModel.addAudioUris(uris, autoPlayFirstNew = true)
        }
    }

    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> /* Notification permission is optional; playback works either way. */ }

    val btPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        viewModel.refreshDeviceInfo()
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    // Request POST_NOTIFICATIONS politely only once user starts playing audio on Android 13+
    LaunchedEffect(state.isPlaying) {
        if (state.isPlaying && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    if (showSleepDialog) {
        AlertDialog(
            onDismissRequest = { showSleepDialog = false },
            containerColor = AirColors.CardElevated,
            icon = { Icon(Icons.Default.Bedtime, null, tint = AirColors.Cyan) },
            title = { Text("Sleep Timer") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SleepTimerOption.entries.forEach { option ->
                        val active = state.sleepTimerOption == option
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) AirColors.Accent.copy(alpha = 0.16f) else AirColors.SurfaceDark)
                                .clickable {
                                    viewModel.setSleepTimer(option)
                                    showSleepDialog = false
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = option.label,
                                color = if (active) AirColors.Cyan else AirColors.TextPrimary,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                            )
                            if (active) {
                                Icon(Icons.Default.Check, null, tint = AirColors.Cyan, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSleepDialog = false }) { Text("Close") }
            }
        )
    }

    AirControlTheme {
        Scaffold(
            containerColor = AirColors.Bg,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column {
                                Text(
                                    text = "AIRCONTROL",
                                    fontWeight = FontWeight.Black,
                                    letterSpacing = 2.sp,
                                    fontSize = 18.sp,
                                    color = AirColors.TextPrimary
                                )
                                Text(
                                    text = "DSP AUDIO STUDIO • v${BuildConfig.VERSION_NAME}",
                                    color = AirColors.TextMuted,
                                    fontSize = 9.sp,
                                    letterSpacing = 1.sp
                                )
                            }
                        }
                    },
                    actions = {
                        if (state.sleepTimerOption != SleepTimerOption.OFF) {
                            MiniBadge(
                                text = if (state.sleepTimerOption.endOfTrack) "END" else Formatters.formatTime(state.sleepRemainingMs),
                                color = AirColors.Cyan,
                                modifier = Modifier
                                    .padding(end = 12.dp)
                                    .clickable { showSleepDialog = true }
                            )
                        } else {
                            MiniBadge(
                                text = if (state.dsp.dspEnabled) "DSP" else "OFF",
                                color = if (state.dsp.dspEnabled) AirColors.Mint else AirColors.TextMuted,
                                modifier = Modifier
                                    .padding(end = 12.dp)
                                    .clickable {
                                        viewModel.updateDsp { it.copy(dspEnabled = !it.dspEnabled) }
                                    }
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = AirColors.Bg)
                )
            },
            bottomBar = {
                NavigationBar(
                    containerColor = AirColors.SurfaceDark,
                    tonalElevation = 0.dp
                ) {
                    val itemColors = NavigationBarItemDefaults.colors(
                        selectedIconColor = AirColors.Cyan,
                        selectedTextColor = AirColors.Cyan,
                        unselectedIconColor = AirColors.TextMuted,
                        unselectedTextColor = AirColors.TextMuted,
                        indicatorColor = AirColors.Accent.copy(alpha = 0.16f)
                    )
                    NavigationBarItem(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        icon = { Icon(Icons.Default.Headphones, contentDescription = "Player") },
                        label = { Text("Player") },
                        colors = itemColors
                    )
                    NavigationBarItem(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        icon = { Icon(Icons.Default.Tune, contentDescription = "Studio") },
                        label = { Text("Studio") },
                        colors = itemColors
                    )
                    NavigationBarItem(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        icon = { Icon(Icons.Default.Bluetooth, contentDescription = "Device") },
                        label = { Text("Device") },
                        colors = itemColors
                    )
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                when (selectedTab) {
                    0 -> PlayerScreen(
                        state = state,
                        artwork = artwork,
                        onPickAudio = { audioPicker.launch(arrayOf("audio/*")) },
                        onTogglePlayPause = viewModel::togglePlayPause,
                        onStop = viewModel::stopPlayback,
                        onNext = viewModel::skipNext,
                        onPrevious = viewModel::skipPrevious,
                        onSeekStart = viewModel::onSeekStart,
                        onSeekPreview = viewModel::onSeekPreview,
                        onSeekFinish = viewModel::onSeekFinish,
                        onSeekRelative = viewModel::seekRelative,
                        onToggleShuffle = viewModel::toggleShuffle,
                        onCycleRepeat = viewModel::cycleRepeatMode,
                        onOpenSleepTimer = { showSleepDialog = true },
                        onToggleDsp = { enabled -> viewModel.updateDsp { it.copy(dspEnabled = enabled) } },
                        onBassChange = { v -> viewModel.updateDsp { it.copy(bassBoost = v) } },
                        onWidthChange = { v -> viewModel.updateDsp { it.copy(stereoWidth = v) } },
                        onToggleAutoPan = { on -> viewModel.updateDsp { it.copy(autoPanEnabled = on) } },
                        onApplyPreset = viewModel::applyPreset,
                        onPlayQueueItem = viewModel::playQueueItem,
                        onRemoveQueueItem = viewModel::removeQueueItem,
                        onClearQueue = viewModel::clearQueue
                    )

                    1 -> StudioScreen(
                        state = state,
                        onUpdateDsp = viewModel::updateDsp,
                        onSetEqBand = viewModel::setEqBand,
                        onApplyPreset = viewModel::applyPreset,
                        onResetFlat = viewModel::resetDspToFlat,
                        onSaveCustomPreset = viewModel::saveCustomPreset,
                        onDeleteCustomPreset = viewModel::deleteCustomPreset,
                        onSetSpeed = viewModel::setPlaybackSpeed,
                        onSetPitch = viewModel::setPlaybackPitch,
                        onSetHwEqBand = viewModel::setHardwareEqBand,
                        onOpenSystemEqualizer = viewModel::openSystemEqualizer
                    )

                    else -> DeviceScreen(
                        state = state,
                        onRefresh = viewModel::refreshDeviceInfo,
                        onSetVolume = viewModel::setMediaVolume,
                        onToggleMute = viewModel::toggleMute,
                        onRequestBluetoothPermission = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                btPermLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                            } else {
                                viewModel.refreshDeviceInfo()
                            }
                        },
                        onOpenBluetoothSettings = viewModel::openBluetoothSettings,
                        onOpenSoundSettings = viewModel::openSoundSettings,
                        onOpenSystemEqualizer = viewModel::openSystemEqualizer
                    )
                }
            }
        }
    }
}
