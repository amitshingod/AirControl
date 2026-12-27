package com.aircontrol.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speaker
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aircontrol.app.model.DeviceCategory
import com.aircontrol.app.model.PlayerUiState
import com.aircontrol.app.ui.components.MiniBadge
import com.aircontrol.app.ui.components.StudioPanel
import com.aircontrol.app.ui.theme.AirColors
import kotlin.math.roundToInt

@Composable
fun DeviceScreen(
    state: PlayerUiState,
    onRefresh: () -> Unit,
    onSetVolume: (Int) -> Unit,
    onToggleMute: () -> Unit,
    onRequestBluetoothPermission: () -> Unit,
    onOpenBluetoothSettings: () -> Unit,
    onOpenSoundSettings: () -> Unit,
    onOpenSystemEqualizer: () -> Unit
) {
    val activeDevice = state.outputDevices.firstOrNull { it.isActive }
    val caps = state.hardwareCaps

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Active Output Hero Card
        item {
            StudioPanel(
                borderColor = AirColors.Accent.copy(alpha = 0.38f)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("ACTIVE AUDIO OUTPUT", style = MaterialTheme.typography.labelSmall, color = AirColors.Cyan)
                    IconButton(onClick = onRefresh, modifier = Modifier.size(32.dp)) {
                        Icon(
                            Icons.Default.Refresh,
                            contentDescription = "Refresh audio devices",
                            tint = AirColors.TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(AirColors.Accent.copy(alpha = 0.16f))
                            .border(1.dp, AirColors.Accent.copy(alpha = 0.35f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        val icon = when (activeDevice?.category) {
                            DeviceCategory.BLUETOOTH -> Icons.Default.Bluetooth
                            DeviceCategory.WIRED -> Icons.Default.Headphones
                            DeviceCategory.USB -> Icons.Default.Usb
                            else -> Icons.Default.Speaker
                        }
                        Icon(icon, contentDescription = null, tint = AirColors.Cyan, modifier = Modifier.size(28.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = activeDevice?.name ?: "Phone Speaker",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = activeDevice?.typeLabel ?: "Built-in Output",
                            style = MaterialTheme.typography.bodySmall
                        )
                        if (activeDevice != null && activeDevice.sampleRates.isNotEmpty()) {
                            Spacer(Modifier.height(4.dp))
                            val rateText = activeDevice.sampleRates.takeLast(3).joinToString(" / ") { "${it / 1000} kHz" }
                            MiniBadge(text = rateText, color = AirColors.Mint)
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onOpenBluetoothSettings,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Bluetooth, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Bluetooth", fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = onOpenSoundSettings,
                        modifier = Modifier.weight(1f),
                        border = BorderStroke(1.dp, AirColors.Border)
                    ) {
                        Icon(Icons.Default.Settings, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Sound", fontSize = 12.sp)
                    }
                }
            }
        }

        // System Media Volume Card
        item {
            StudioPanel {
                val volPct = ((state.mediaVolume.toFloat() / state.maxMediaVolume.coerceAtLeast(1)) * 100).roundToInt()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Media Volume", style = MaterialTheme.typography.titleMedium)
                    MiniBadge(
                        text = if (state.isMuted) "MUTED" else "$volPct%",
                        color = if (state.isMuted) AirColors.Amber else AirColors.Accent
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onToggleMute) {
                        Icon(
                            imageVector = if (state.isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = "Mute or unmute",
                            tint = if (state.isMuted) AirColors.Amber else AirColors.Cyan
                        )
                    }
                    Slider(
                        value = state.mediaVolume.toFloat(),
                        onValueChange = { onSetVolume(it.roundToInt()) },
                        valueRange = 0f..state.maxMediaVolume.coerceAtLeast(1).toFloat(),
                        colors = SliderDefaults.colors(
                            thumbColor = AirColors.Cyan,
                            activeTrackColor = AirColors.Accent,
                            inactiveTrackColor = AirColors.Border
                        ),
                        modifier = Modifier.weight(1f)
                    )
                }
                Text(
                    text = "Synced directly with Android STREAM_MUSIC volume (${state.mediaVolume}/${state.maxMediaVolume}).",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        // Available Audio Routes
        if (state.outputDevices.size > 1) {
            item {
                StudioPanel {
                    Text("Detected Audio Routes", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    state.outputDevices.forEachIndexed { idx, dev ->
                        if (idx > 0) HorizontalDivider(color = AirColors.BorderSoft)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(dev.name, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = AirColors.TextPrimary)
                                Text(dev.typeLabel, style = MaterialTheme.typography.bodySmall)
                            }
                            if (dev.isActive) {
                                MiniBadge(text = "ACTIVE", color = AirColors.Mint)
                            }
                        }
                    }
                }
            }
        }

        // Paired Bluetooth Audio Devices
        item {
            StudioPanel {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Paired Bluetooth Audio", style = MaterialTheme.typography.titleMedium)
                    if (state.bluetoothPermissionGranted) {
                        MiniBadge(text = "${state.bondedBluetoothDevices.size} PAIRED", color = AirColors.Accent)
                    }
                }
                Spacer(Modifier.height(8.dp))

                if (!state.bluetoothPermissionGranted) {
                    Text(
                        text = "Android 12+ requires Nearby Devices permission to display your paired Bluetooth earbuds and speakers.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = onRequestBluetoothPermission,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Bluetooth, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Allow Bluetooth Device List")
                    }
                } else if (state.bondedBluetoothDevices.isEmpty()) {
                    Text(
                        text = "No paired Bluetooth audio devices found. Pair earbuds in Android Bluetooth settings.",
                        style = MaterialTheme.typography.bodySmall
                    )
                } else {
                    state.bondedBluetoothDevices.forEachIndexed { idx, bt ->
                        if (idx > 0) HorizontalDivider(color = AirColors.BorderSoft)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.Bluetooth,
                                contentDescription = null,
                                tint = AirColors.Cyan,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(bt.name, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = AirColors.TextPrimary)
                                Text(
                                    text = listOf(bt.deviceClassLabel, bt.addressMasked).filter { it.isNotEmpty() }.joinToString(" • "),
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }
            }
        }

        // Engine Diagnostics Card
        item {
            StudioPanel {
                Text("Audio Engine Diagnostics", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                DiagRow("Software DSP", "10-Band Biquad + Limiter", true)
                DiagRow(
                    "Output Sample Rate",
                    if (caps.hardwareSampleRateHz > 0) "${caps.hardwareSampleRateHz} Hz" else "System Default",
                    true
                )
                DiagRow(
                    "Optimal Buffer Size",
                    if (caps.optimalBufferFrames > 0) "${caps.optimalBufferFrames} frames" else "System Default",
                    true
                )
                DiagRow(
                    "Audio Session ID",
                    if (state.audioSessionId > 0) "#${state.audioSessionId}" else "Idle (play a track)",
                    state.audioSessionId > 0
                )
                HorizontalDivider(color = AirColors.BorderSoft, modifier = Modifier.padding(vertical = 6.dp))
                DiagRow(
                    "System Equalizer",
                    if (caps.eqSupported) "${caps.eqBandCount} bands (${caps.eqMinDb.toInt()}..+${caps.eqMaxDb.toInt()} dB)" else "Unavailable / Idle",
                    caps.eqSupported
                )
                DiagRow(
                    "HW BassBoost",
                    if (caps.bassStrengthSupported) "0–1000 Supported" else if (caps.bassBoostSupported) "On/Off Only" else "Unavailable",
                    caps.bassBoostSupported
                )
                DiagRow(
                    "HW Virtualizer",
                    if (caps.virtualizerStrengthSupported) "0–1000 Supported" else if (caps.virtualizerSupported) "On/Off Only" else "Unavailable",
                    caps.virtualizerSupported
                )
                DiagRow(
                    "Loudness Enhancer",
                    if (caps.loudnessEnhancerSupported) "Supported" else "Unavailable",
                    caps.loudnessEnhancerSupported
                )

                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onOpenSystemEqualizer,
                    modifier = Modifier.fillMaxWidth(),
                    border = BorderStroke(1.dp, AirColors.Border),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Tune, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Open Device Sound / EQ Panel", fontSize = 12.sp)
                }
            }
        }

        // Honest Platform Notes
        item {
            StudioPanel {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Info, null, tint = AirColors.Accent, modifier = Modifier.size(18.dp))
                    Text("Honest Platform Limitations", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "• AirControl's 10-band EQ, bass/treble shelves, limiter, stereo width, balance, and 8D auto-pan run directly on decoded audio inside AirControl using real PCM DSP — no fake sliders.\n\n" +
                        "• Android restricts third-party apps from universally intercepting audio played by other apps (e.g., streaming apps).\n\n" +
                        "• True Active Noise Cancellation (ANC), proprietary battery readings, and earbud firmware controls require supported hardware microphones and official manufacturer APIs.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        item { Spacer(Modifier.height(4.dp)) }
    }
}

@Composable
private fun DiagRow(label: String, value: String, ok: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = AirColors.TextSecondary, fontSize = 12.sp)
        Text(
            text = value,
            color = if (ok) AirColors.Mint else AirColors.TextMuted,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}
