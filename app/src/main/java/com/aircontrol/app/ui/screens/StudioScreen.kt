package com.aircontrol.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aircontrol.app.dsp.DspEngine
import com.aircontrol.app.model.DspSettings
import com.aircontrol.app.model.EQ_BAND_LABELS
import com.aircontrol.app.model.EqPreset
import com.aircontrol.app.model.PREAMP_MAX_DB
import com.aircontrol.app.model.PREAMP_MIN_DB
import com.aircontrol.app.model.PlayerUiState
import com.aircontrol.app.ui.components.AirControlSlider
import com.aircontrol.app.ui.components.AutoPanOrbitIndicator
import com.aircontrol.app.ui.components.EqResponseCurve
import com.aircontrol.app.ui.components.MiniBadge
import com.aircontrol.app.ui.components.StereoLevelMeter
import com.aircontrol.app.ui.components.StudioPanel
import com.aircontrol.app.ui.components.VerticalEqFader
import com.aircontrol.app.ui.theme.AirColors
import com.aircontrol.app.util.Formatters
import kotlin.math.abs
import kotlin.math.pow

@Composable
fun StudioScreen(
    state: PlayerUiState,
    onUpdateDsp: ((DspSettings) -> DspSettings) -> Unit,
    onSetEqBand: (Int, Float) -> Unit,
    onApplyPreset: (EqPreset) -> Unit,
    onResetFlat: () -> Unit,
    onSaveCustomPreset: (String) -> Unit,
    onDeleteCustomPreset: (EqPreset) -> Unit,
    onSetSpeed: (Float) -> Unit,
    onSetPitch: (Float) -> Unit,
    onSetHwEqBand: (Int, Float) -> Unit,
    onOpenSystemEqualizer: () -> Unit
) {
    val dsp = state.dsp
    var showSaveDialog by remember { mutableStateOf(false) }
    var presetNameInput by remember { mutableStateOf("") }
    var showHardwarePanel by remember { mutableStateOf(false) }

    val curveEngine = remember { DspEngine() }
    val sampleFreqs = remember {
        val count = 72
        FloatArray(count) { i ->
            24f * (20000f / 24f).toDouble().pow(i.toDouble() / (count - 1)).toFloat()
        }
    }
    val curveDb = remember(dsp.eqBandsDb, dsp.bassBoost, dsp.trebleBoost, dsp.preampDb, dsp.dspEnabled) {
        curveEngine.computeCurveDb(sampleFreqs, dsp)
    }

    if (showSaveDialog) {
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            containerColor = AirColors.CardElevated,
            title = { Text("Save EQ Preset") },
            text = {
                OutlinedTextField(
                    value = presetNameInput,
                    onValueChange = { presetNameInput = it.take(24) },
                    label = { Text("Preset name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (presetNameInput.isNotBlank()) {
                            onSaveCustomPreset(presetNameInput)
                            presetNameInput = ""
                            showSaveDialog = false
                        }
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) { Text("Cancel") }
            }
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Master DSP Control & Live Meter
        item {
            StudioPanel(
                borderColor = if (dsp.dspEnabled) AirColors.Accent.copy(alpha = 0.42f) else AirColors.Border
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("10-Band DSP Engine", style = MaterialTheme.typography.titleMedium)
                            MiniBadge(
                                text = if (dsp.dspEnabled) "ACTIVE" else "BYPASS",
                                color = if (dsp.dspEnabled) AirColors.Mint else AirColors.TextMuted
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "Real-time PCM biquad filters • works on every Android device.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Switch(
                        checked = dsp.dspEnabled,
                        onCheckedChange = { enabled -> onUpdateDsp { it.copy(dspEnabled = enabled) } },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = AirColors.Bg,
                            checkedTrackColor = AirColors.Mint
                        )
                    )
                }
                Spacer(Modifier.height(10.dp))
                StereoLevelMeter(analyzer = state.analyzer)
            }
        }

        // EQ Curve + Presets + 10-Band Faders
        item {
            StudioPanel {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Graphic Equalizer", style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = { showSaveDialog = true }) {
                            Icon(Icons.Default.Add, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(3.dp))
                            Text("Save", fontSize = 12.sp)
                        }
                        IconButton(onClick = onResetFlat, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Default.RestartAlt, contentDescription = "Reset Flat", tint = AirColors.TextSecondary)
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))
                EqResponseCurve(
                    curveDb = curveDb,
                    spectrum = state.analyzer.spectrum,
                    dspEnabled = dsp.dspEnabled,
                    modifier = Modifier.height(112.dp)
                )
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("31 Hz", color = AirColors.TextMuted, fontSize = 9.sp)
                    Text("Double-tap any fader to zero • ${dsp.activePresetName}", color = AirColors.TextMuted, fontSize = 9.sp)
                    Text("16 kHz", color = AirColors.TextMuted, fontSize = 9.sp)
                }

                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    state.allPresets.forEach { preset ->
                        val selected = dsp.activePresetName == preset.name
                        FilterChip(
                            selected = selected,
                            onClick = { onApplyPreset(preset) },
                            label = { Text(preset.name, fontSize = 12.sp) },
                            trailingIcon = if (preset.isCustom) {
                                {
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = "Delete preset",
                                        modifier = Modifier
                                            .size(14.dp)
                                            .clickable { onDeleteCustomPreset(preset) }
                                    )
                                }
                            } else null,
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AirColors.Accent.copy(alpha = 0.25f),
                                selectedLabelColor = AirColors.TextPrimary
                            )
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    EQ_BAND_LABELS.forEachIndexed { idx, label ->
                        VerticalEqFader(
                            label = label,
                            dbValue = dsp.eqBandsDb.getOrElse(idx) { 0f },
                            enabled = dsp.dspEnabled,
                            onDbChange = { db -> onSetEqBand(idx, db) },
                            modifier = Modifier.width(32.dp)
                        )
                    }
                }
            }
        }

        // Preamp, Limiter & Tone Shelves
        item {
            StudioPanel {
                Text("Preamp & Tone Shelves", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(10.dp))
                AirControlSlider(
                    title = "Preamp Gain",
                    value = dsp.preampDb,
                    valueRange = PREAMP_MIN_DB..PREAMP_MAX_DB,
                    valueText = Formatters.formatDb(dsp.preampDb),
                    onValueChange = { v -> onUpdateDsp { it.copy(preampDb = v) } },
                    minLabel = "-12 dB",
                    maxLabel = "+12 dB",
                    enabled = dsp.dspEnabled,
                    onReset = { onUpdateDsp { it.copy(preampDb = 0f) } }
                )
                Spacer(Modifier.height(6.dp))
                AirControlSlider(
                    title = "Bass Low-Shelf (85 Hz)",
                    value = dsp.bassBoost,
                    valueText = Formatters.formatPercent(dsp.bassBoost),
                    onValueChange = { v -> onUpdateDsp { it.copy(bassBoost = v) } },
                    minLabel = "Off",
                    maxLabel = "+10 dB",
                    enabled = dsp.dspEnabled,
                    onReset = { onUpdateDsp { it.copy(bassBoost = 0f) } }
                )
                Spacer(Modifier.height(6.dp))
                AirControlSlider(
                    title = "Treble High-Shelf (10 kHz)",
                    value = dsp.trebleBoost,
                    valueText = Formatters.formatPercent(dsp.trebleBoost),
                    onValueChange = { v -> onUpdateDsp { it.copy(trebleBoost = v) } },
                    minLabel = "Off",
                    maxLabel = "+8 dB",
                    enabled = dsp.dspEnabled,
                    onReset = { onUpdateDsp { it.copy(trebleBoost = 0f) } }
                )
                Spacer(Modifier.height(6.dp))
                HorizontalDivider(color = AirColors.BorderSoft)
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Soft Peak Limiter", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = AirColors.TextPrimary)
                        Text("Prevents harsh digital clipping during heavy bass/EQ boosts.", style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(
                        checked = dsp.softLimiterEnabled,
                        enabled = dsp.dspEnabled,
                        onCheckedChange = { on -> onUpdateDsp { it.copy(softLimiterEnabled = on) } }
                    )
                }
            }
        }

        // Spatial Width, Balance & 8D Auto-Pan
        item {
            StudioPanel {
                Text("Spatial Field & 8D Auto-Pan", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Software Mid/Side stereo widening and smooth L ↔ R rotation. Not hardware head-tracking.",
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(Modifier.height(10.dp))
                AirControlSlider(
                    title = "Stereo Width",
                    value = dsp.stereoWidth,
                    valueText = when {
                        dsp.stereoWidth < 0.08f -> "Mono"
                        dsp.stereoWidth in 0.45f..0.55f -> "Natural"
                        else -> Formatters.formatPercent(dsp.stereoWidth)
                    },
                    onValueChange = { v -> onUpdateDsp { it.copy(stereoWidth = v) } },
                    minLabel = "Mono",
                    maxLabel = "Wide (2x)",
                    enabled = dsp.dspEnabled,
                    onReset = { onUpdateDsp { it.copy(stereoWidth = 0.5f) } }
                )
                Spacer(Modifier.height(6.dp))
                AirControlSlider(
                    title = "Stereo Balance (L / R)",
                    value = dsp.balance,
                    valueRange = -1f..1f,
                    valueText = when {
                        abs(dsp.balance) < 0.05f -> "Center"
                        dsp.balance < 0f -> "L ${(abs(dsp.balance) * 100).toInt()}%"
                        else -> "R ${(dsp.balance * 100).toInt()}%"
                    },
                    onValueChange = { v ->
                        val snapped = if (abs(v) < 0.05f) 0f else v
                        onUpdateDsp { it.copy(balance = snapped) }
                    },
                    minLabel = "Left",
                    maxLabel = "Right",
                    enabled = dsp.dspEnabled,
                    onReset = { onUpdateDsp { it.copy(balance = 0f) } }
                )
                Spacer(Modifier.height(8.dp))
                HorizontalDivider(color = AirColors.BorderSoft)
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("8D Stereo Auto-Pan", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = AirColors.TextPrimary)
                        Text("Best experienced on headphones or earbuds.", style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(
                        checked = dsp.autoPanEnabled,
                        enabled = dsp.dspEnabled,
                        onCheckedChange = { on -> onUpdateDsp { it.copy(autoPanEnabled = on) } }
                    )
                }
                Spacer(Modifier.height(8.dp))
                AutoPanOrbitIndicator(
                    panPosition = state.analyzer.autoPanPosition,
                    active = dsp.dspEnabled && dsp.autoPanEnabled && state.isPlaying
                )
                AnimatedVisibility(visible = dsp.autoPanEnabled) {
                    Column(modifier = Modifier.padding(top = 10.dp)) {
                        AirControlSlider(
                            title = "Pan Speed",
                            value = dsp.autoPanSpeedHz,
                            valueRange = 0.05f..0.60f,
                            valueText = String.format(java.util.Locale.US, "%.2f Hz", dsp.autoPanSpeedHz),
                            onValueChange = { v -> onUpdateDsp { it.copy(autoPanSpeedHz = v) } },
                            minLabel = "Slow",
                            maxLabel = "Fast",
                            enabled = dsp.dspEnabled
                        )
                        AirControlSlider(
                            title = "Pan Depth",
                            value = dsp.autoPanDepth,
                            valueText = Formatters.formatPercent(dsp.autoPanDepth),
                            onValueChange = { v -> onUpdateDsp { it.copy(autoPanDepth = v) } },
                            minLabel = "Subtle",
                            maxLabel = "Deep",
                            enabled = dsp.dspEnabled
                        )
                    }
                }
            }
        }

        // Speed & Pitch
        item {
            StudioPanel {
                Text("Speed & Pitch", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { speed ->
                        val selected = abs(dsp.playbackSpeed - speed) < 0.02f
                        FilterChip(
                            selected = selected,
                            onClick = { onSetSpeed(speed) },
                            label = { Text(Formatters.formatSpeed(speed), fontSize = 12.sp) }
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                AirControlSlider(
                    title = "Playback Speed",
                    value = dsp.playbackSpeed,
                    valueRange = 0.5f..2.0f,
                    valueText = Formatters.formatSpeed(dsp.playbackSpeed),
                    onValueChange = onSetSpeed,
                    minLabel = "0.5x",
                    maxLabel = "2.0x",
                    onReset = { onSetSpeed(1.0f) }
                )
                AirControlSlider(
                    title = "Pitch",
                    value = dsp.playbackPitch,
                    valueRange = 0.5f..2.0f,
                    valueText = Formatters.formatSpeed(dsp.playbackPitch),
                    onValueChange = onSetPitch,
                    minLabel = "Lower",
                    maxLabel = "Higher",
                    onReset = { onSetPitch(1.0f) }
                )
            }
        }

        // Optional System AudioEffect Driver Panel
        item {
            StudioPanel {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showHardwarePanel = !showHardwarePanel },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("System AudioEffect Driver", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = if (dsp.hardwareEffectsEnabled) "Active alongside in-app DSP" else "Optional • Off by default to avoid double EQ",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Icon(
                        imageVector = if (showHardwarePanel) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = "Expand",
                        tint = AirColors.TextSecondary
                    )
                }

                AnimatedVisibility(visible = showHardwarePanel) {
                    val caps = state.hardwareCaps
                    Column(modifier = Modifier.padding(top = 12.dp)) {
                        Text(caps.statusNote, style = MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Enable System Effects", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Switch(
                                checked = dsp.hardwareEffectsEnabled,
                                onCheckedChange = { on -> onUpdateDsp { it.copy(hardwareEffectsEnabled = on) } }
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        AirControlSlider(
                            title = "HW BassBoost (${if (caps.bassStrengthSupported) "0–1000" else "Unsupported"})",
                            value = dsp.hwBassBoost,
                            valueText = "${(dsp.hwBassBoost * 1000).toInt()}",
                            onValueChange = { v -> onUpdateDsp { it.copy(hwBassBoost = v) } },
                            enabled = dsp.hardwareEffectsEnabled && caps.bassStrengthSupported
                        )
                        AirControlSlider(
                            title = "HW Virtualizer (${if (caps.virtualizerStrengthSupported) "0–1000" else "Unsupported"})",
                            value = dsp.hwVirtualizer,
                            valueText = "${(dsp.hwVirtualizer * 1000).toInt()}",
                            onValueChange = { v -> onUpdateDsp { it.copy(hwVirtualizer = v) } },
                            enabled = dsp.hardwareEffectsEnabled && caps.virtualizerStrengthSupported
                        )
                        AirControlSlider(
                            title = "Loudness Enhancer (${if (caps.loudnessEnhancerSupported) "0–1000 mB" else "Unsupported"})",
                            value = dsp.hwLoudnessMb.toFloat(),
                            valueRange = 0f..1000f,
                            valueText = "+${dsp.hwLoudnessMb} mB",
                            onValueChange = { v -> onUpdateDsp { it.copy(hwLoudnessMb = v.toInt()) } },
                            enabled = dsp.hardwareEffectsEnabled && caps.loudnessEnhancerSupported
                        )

                        if (caps.eqSupported && caps.eqBandCount > 0) {
                            Spacer(Modifier.height(8.dp))
                            Text("DEVICE NATIVE EQ (${caps.eqBandCount} BANDS)", style = MaterialTheme.typography.labelSmall)
                            Spacer(Modifier.height(6.dp))
                            if (caps.eqPresets.isNotEmpty()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    caps.eqPresets.forEachIndexed { idx, pName ->
                                        FilterChip(
                                            selected = dsp.hwPresetIndex == idx,
                                            enabled = dsp.hardwareEffectsEnabled,
                                            onClick = { onUpdateDsp { it.copy(hwPresetIndex = idx) } },
                                            label = { Text(pName, fontSize = 11.sp) }
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                for (b in 0 until caps.eqBandCount) {
                                    val hz = caps.eqCenterFreqHz.getOrElse(b) { 0 }.toFloat()
                                    val label = if (hz > 0f) Formatters.formatHz(hz).replace(" ", "") else "B${b + 1}"
                                    VerticalEqFader(
                                        label = label,
                                        dbValue = dsp.hwEqBandsDb.getOrElse(b) { 0f },
                                        enabled = dsp.hardwareEffectsEnabled,
                                        onDbChange = { db -> onSetHwEqBand(b, db) },
                                        modifier = Modifier.width(46.dp)
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = onOpenSystemEqualizer,
                            modifier = Modifier.fillMaxWidth(),
                            border = BorderStroke(1.dp, AirColors.Border),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Tune, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Open System Equalizer Panel", fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(4.dp)) }
    }
}
