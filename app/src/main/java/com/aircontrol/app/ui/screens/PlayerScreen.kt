package com.aircontrol.app.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SurroundSound
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aircontrol.app.model.EqPreset
import com.aircontrol.app.model.PlayerUiState
import com.aircontrol.app.model.RepeatModeOption
import com.aircontrol.app.model.SleepTimerOption
import com.aircontrol.app.ui.components.AirControlSlider
import com.aircontrol.app.ui.components.MiniBadge
import com.aircontrol.app.ui.components.SpectrumVisualizer
import com.aircontrol.app.ui.components.StatusDot
import com.aircontrol.app.ui.components.StereoLevelMeter
import com.aircontrol.app.ui.components.StudioPanel
import com.aircontrol.app.ui.theme.AirColors
import com.aircontrol.app.util.Formatters

@Composable
fun PlayerScreen(
    state: PlayerUiState,
    artwork: Bitmap?,
    onPickAudio: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onStop: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeekStart: () -> Unit,
    onSeekPreview: (Long) -> Unit,
    onSeekFinish: (Long) -> Unit,
    onSeekRelative: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onToggleDsp: (Boolean) -> Unit,
    onBassChange: (Float) -> Unit,
    onWidthChange: (Float) -> Unit,
    onToggleAutoPan: (Boolean) -> Unit,
    onApplyPreset: (EqPreset) -> Unit,
    onPlayQueueItem: (Int) -> Unit,
    onRemoveQueueItem: (Int) -> Unit,
    onClearQueue: () -> Unit
) {
    val track = state.currentTrack
    val activeRoute = state.outputDevices.firstOrNull { it.isActive }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Hero Now Playing Card
        item {
            StudioPanel(
                containerColor = AirColors.Card,
                borderColor = if (state.isPlaying) AirColors.Accent.copy(alpha = 0.42f) else AirColors.Border
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatusDot(
                            color = when {
                                state.errorMessage != null -> AirColors.Rose
                                state.isPlaying -> AirColors.Mint
                                else -> AirColors.TextMuted
                            }
                        )
                        Text(
                            text = when {
                                state.errorMessage != null -> "ERROR"
                                state.isPlaying -> "NOW PLAYING"
                                state.hasTrack -> "PAUSED"
                                else -> "READY"
                            },
                            color = if (state.isPlaying) AirColors.Cyan else AirColors.TextMuted,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp
                        )
                    }
                    if (activeRoute != null) {
                        MiniBadge(
                            text = activeRoute.name.take(18),
                            color = if (activeRoute.isBluetooth) AirColors.Cyan else AirColors.Accent
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))

                // Artwork + Live FFT Spectrum Box
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(196.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    Color(0xFF1F325C),
                                    Color(0xFF0E1626),
                                    Color(0xFF080C15)
                                )
                            )
                        )
                        .border(1.dp, AirColors.BorderSoft, RoundedCornerShape(18.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    if (artwork != null) {
                        Image(
                            bitmap = artwork.asImageBitmap(),
                            contentDescription = "Album artwork",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        0f to Color.Black.copy(alpha = 0.08f),
                                        0.6f to Color.Black.copy(alpha = 0.35f),
                                        1f to Color(0xCC070A11)
                                    )
                                )
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(92.dp)
                                .padding(bottom = 26.dp)
                                .clip(CircleShape)
                                .background(AirColors.Accent.copy(alpha = 0.14f))
                                .border(1.5.dp, AirColors.Accent.copy(alpha = 0.35f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (state.isPlaying) Icons.Default.GraphicEq else Icons.Default.Headphones,
                                contentDescription = null,
                                tint = if (state.isPlaying) AirColors.Cyan else AirColors.Accent,
                                modifier = Modifier.size(40.dp)
                            )
                        }
                    }

                    SpectrumVisualizer(
                        spectrum = state.analyzer.spectrum,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(62.dp)
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }

                Spacer(Modifier.height(10.dp))
                StereoLevelMeter(analyzer = state.analyzer)

                Spacer(Modifier.height(14.dp))

                // Title / Artist / Format
                Text(
                    text = track?.title ?: "No track selected",
                    style = MaterialTheme.typography.headlineSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = when {
                        track != null && track.album.isNotBlank() -> "${track.artist} • ${track.album}"
                        track != null -> track.artist
                        else -> "Tap Add Audio to pick MP3, FLAC, WAV, AAC, or OGG files"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = AirColors.TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (track != null) {
                        MiniBadge(text = track.formatBadge, color = AirColors.Accent)
                    }
                    MiniBadge(
                        text = if (state.dsp.dspEnabled) "DSP ${state.dsp.activePresetName.uppercase()}" else "DSP BYPASS",
                        color = if (state.dsp.dspEnabled) AirColors.Mint else AirColors.TextMuted
                    )
                    if (state.dsp.autoPanEnabled && state.dsp.dspEnabled) {
                        MiniBadge(text = "8D PAN", color = AirColors.Cyan)
                    }
                }

                if (state.errorMessage != null) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = state.errorMessage,
                        color = AirColors.Rose,
                        fontSize = 12.sp
                    )
                }

                Spacer(Modifier.height(14.dp))

                // Seekbar
                val dur = state.durationMs.coerceAtLeast(1L)
                val progress = (state.positionMs.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
                Slider(
                    value = progress,
                    enabled = state.hasTrack && state.durationMs > 0L,
                    onValueChange = { frac ->
                        onSeekStart()
                        onSeekPreview((frac * dur).toLong())
                    },
                    onValueChangeFinished = {
                        onSeekFinish(state.positionMs)
                    },
                    colors = SliderDefaults.colors(
                        thumbColor = AirColors.Cyan,
                        activeTrackColor = AirColors.Accent,
                        inactiveTrackColor = AirColors.Border
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = Formatters.formatTime(state.positionMs),
                        color = AirColors.TextSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = if (state.durationMs > 0L) Formatters.formatTime(state.durationMs) else "--:--",
                        color = AirColors.TextMuted,
                        fontSize = 11.sp
                    )
                }

                Spacer(Modifier.height(10.dp))

                // Primary Transport Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(onClick = onToggleShuffle) {
                        Icon(
                            imageVector = Icons.Default.Shuffle,
                            contentDescription = "Shuffle",
                            tint = if (state.shuffleEnabled) AirColors.Cyan else AirColors.TextMuted
                        )
                    }
                    IconButton(onClick = onPrevious, enabled = state.hasTrack) {
                        Icon(
                            imageVector = Icons.Default.SkipPrevious,
                            contentDescription = "Previous track",
                            tint = if (state.hasTrack) AirColors.TextPrimary else AirColors.TextMuted,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    IconButton(onClick = { onSeekRelative(-10_000L) }, enabled = state.hasTrack) {
                        Icon(
                            imageVector = Icons.Default.FastRewind,
                            contentDescription = "Rewind 10 seconds",
                            tint = if (state.hasTrack) AirColors.TextSecondary else AirColors.TextMuted
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(60.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    colors = if (state.hasTrack) listOf(AirColors.Accent, AirColors.Cyan)
                                    else listOf(AirColors.Border, AirColors.CardElevated)
                                )
                            )
                            .clickable(enabled = state.hasTrack) { onTogglePlayPause() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (state.isPlaying) "Pause" else "Play",
                            tint = if (state.hasTrack) Color(0xFF061022) else AirColors.TextMuted,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                    IconButton(onClick = { onSeekRelative(10_000L) }, enabled = state.hasTrack) {
                        Icon(
                            imageVector = Icons.Default.FastForward,
                            contentDescription = "Forward 10 seconds",
                            tint = if (state.hasTrack) AirColors.TextSecondary else AirColors.TextMuted
                        )
                    }
                    IconButton(onClick = onNext, enabled = state.hasTrack) {
                        Icon(
                            imageVector = Icons.Default.SkipNext,
                            contentDescription = "Next track",
                            tint = if (state.hasTrack) AirColors.TextPrimary else AirColors.TextMuted,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    IconButton(onClick = onCycleRepeat) {
                        Icon(
                            imageVector = if (state.repeatMode == RepeatModeOption.ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                            contentDescription = "Repeat mode",
                            tint = if (state.repeatMode != RepeatModeOption.OFF) AirColors.Cyan else AirColors.TextMuted
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                // Quick Action Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onPickAudio,
                        modifier = Modifier.weight(1.35f),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AirColors.CardElevated,
                            contentColor = AirColors.TextPrimary
                        ),
                        border = BorderStroke(1.dp, AirColors.Border)
                    ) {
                        Icon(Icons.Default.FolderOpen, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Add Audio", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                    OutlinedButton(
                        onClick = onOpenSleepTimer,
                        modifier = Modifier.weight(1f),
                        border = BorderStroke(
                            1.dp,
                            if (state.sleepTimerOption != SleepTimerOption.OFF) AirColors.Cyan else AirColors.Border
                        ),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = if (state.sleepTimerOption != SleepTimerOption.OFF) AirColors.Cyan else AirColors.TextSecondary
                        )
                    ) {
                        Icon(Icons.Default.Bedtime, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        val timerText = when {
                            state.sleepTimerOption == SleepTimerOption.END_OF_TRACK -> "Track"
                            state.sleepTimerOption != SleepTimerOption.OFF -> Formatters.formatTime(state.sleepRemainingMs)
                            else -> "Timer"
                        }
                        Text(timerText, fontSize = 12.sp, maxLines = 1)
                    }
                    IconButton(
                        onClick = onStop,
                        enabled = state.hasTrack,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(AirColors.SurfaceDark)
                            .border(1.dp, AirColors.Border, CircleShape)
                    ) {
                        Icon(
                            Icons.Default.Stop,
                            contentDescription = "Stop",
                            tint = if (state.hasTrack) AirColors.TextSecondary else AirColors.TextMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // Quick Sound Card
        item {
            StudioPanel {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Quick Sound", style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = state.dsp.autoPanEnabled,
                            onClick = { onToggleAutoPan(!state.dsp.autoPanEnabled) },
                            label = { Text("8D Pan", fontSize = 11.sp) },
                            leadingIcon = { Icon(Icons.Default.SurroundSound, null, modifier = Modifier.size(14.dp)) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AirColors.Cyan.copy(alpha = 0.2f),
                                selectedLabelColor = AirColors.Cyan,
                                selectedLeadingIconColor = AirColors.Cyan
                            )
                        )
                        FilterChip(
                            selected = state.dsp.dspEnabled,
                            onClick = { onToggleDsp(!state.dsp.dspEnabled) },
                            label = { Text(if (state.dsp.dspEnabled) "DSP On" else "Bypass", fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AirColors.Mint.copy(alpha = 0.18f),
                                selectedLabelColor = AirColors.Mint
                            )
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                AirControlSlider(
                    title = "Bass Boost (Low Shelf)",
                    value = state.dsp.bassBoost,
                    valueText = Formatters.formatPercent(state.dsp.bassBoost),
                    onValueChange = onBassChange,
                    minLabel = "Off",
                    maxLabel = "+10 dB",
                    enabled = state.dsp.dspEnabled,
                    onReset = { onBassChange(0f) }
                )
                Spacer(Modifier.height(6.dp))
                AirControlSlider(
                    title = "Stereo Width",
                    value = state.dsp.stereoWidth,
                    valueText = when {
                        state.dsp.stereoWidth < 0.08f -> "Mono"
                        state.dsp.stereoWidth in 0.45f..0.55f -> "Natural"
                        else -> Formatters.formatPercent(state.dsp.stereoWidth)
                    },
                    onValueChange = onWidthChange,
                    minLabel = "Mono",
                    maxLabel = "Wide",
                    enabled = state.dsp.dspEnabled,
                    onReset = { onWidthChange(0.5f) }
                )
                Spacer(Modifier.height(8.dp))
                Text("QUICK PRESETS", style = MaterialTheme.typography.labelSmall)
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    state.allPresets.forEach { preset ->
                        val selected = state.dsp.activePresetName == preset.name
                        FilterChip(
                            selected = selected,
                            onClick = { onApplyPreset(preset) },
                            label = { Text(preset.name, fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AirColors.Accent.copy(alpha = 0.22f),
                                selectedLabelColor = AirColors.TextPrimary
                            )
                        )
                    }
                }
            }
        }

        // Queue Header
        item {
            StudioPanel {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "Playback Queue (${state.queue.size})",
                            style = MaterialTheme.typography.titleMedium
                        )
                        if (state.totalQueueDurationMs > 0L) {
                            Text(
                                text = "Total ${Formatters.formatTime(state.totalQueueDurationMs)}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = onPickAudio) {
                            Icon(Icons.Default.Add, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add", fontSize = 12.sp)
                        }
                        if (state.queue.isNotEmpty()) {
                            IconButton(onClick = onClearQueue) {
                                Icon(
                                    Icons.Default.DeleteOutline,
                                    contentDescription = "Clear queue",
                                    tint = AirColors.TextMuted,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }

                if (state.queue.isEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "Your queue is empty. Select one or multiple audio files from your phone to build a playlist.",
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp)
                    )
                } else {
                    Spacer(Modifier.height(8.dp))
                    state.queue.forEachIndexed { idx, item ->
                        val active = idx == state.currentIndex
                        if (idx > 0) {
                            HorizontalDivider(color = AirColors.BorderSoft)
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (active) AirColors.Accent.copy(alpha = 0.12f) else Color.Transparent)
                                .clickable { onPlayQueueItem(idx) }
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier.width(28.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                if (active && state.isPlaying) {
                                    Icon(
                                        Icons.Default.GraphicEq,
                                        contentDescription = "Playing",
                                        tint = AirColors.Cyan,
                                        modifier = Modifier.size(18.dp)
                                    )
                                } else {
                                    Text(
                                        text = "${idx + 1}",
                                        color = if (active) AirColors.Accent else AirColors.TextMuted,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    color = if (active) AirColors.TextPrimary else AirColors.TextSecondary,
                                    fontSize = 13.sp,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = item.artist,
                                    color = AirColors.TextMuted,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (item.durationMs > 0L) {
                                Text(
                                    text = Formatters.formatTime(item.durationMs),
                                    color = AirColors.TextMuted,
                                    fontSize = 11.sp
                                )
                            }
                            IconButton(
                                onClick = { onRemoveQueueItem(idx) },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = "Remove from queue",
                                    tint = AirColors.TextMuted,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Bottom spacing marker
        item {
            Spacer(Modifier.height(4.dp))
        }
    }
}
