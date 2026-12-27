package com.aircontrol.app.ui

import android.app.Application
import android.content.ComponentName
import android.graphics.Bitmap
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.aircontrol.app.data.TrackMetadataLoader
import com.aircontrol.app.device.AudioOutputMonitor
import com.aircontrol.app.model.BuiltInPresets
import com.aircontrol.app.model.DspSettings
import com.aircontrol.app.model.EqPreset
import com.aircontrol.app.model.PlayerUiState
import com.aircontrol.app.model.RepeatModeOption
import com.aircontrol.app.model.SleepTimerOption
import com.aircontrol.app.model.TrackInfo
import com.aircontrol.app.playback.AirControlPlaybackService
import com.aircontrol.app.playback.AudioEngineHolder
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class AirControlViewModel(application: Application) : AndroidViewModel(application) {
    private val engineHolder = AudioEngineHolder.get(application)
    private val store = engineHolder.store
    private val metadataLoader = TrackMetadataLoader(application)

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var sleepJob: Job? = null
    private var stopAtEndOfTrack = false
    private var isSeeking = false

    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    private val _artwork = MutableStateFlow<Bitmap?>(null)
    val artwork: StateFlow<Bitmap?> = _artwork.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private val outputMonitor = AudioOutputMonitor(
        context = application,
        onDevicesChanged = { devices ->
            _uiState.update { it.copy(outputDevices = devices) }
        },
        onVolumeChanged = { vol, max, muted ->
            _uiState.update { it.copy(mediaVolume = vol, maxMediaVolume = max, isMuted = muted) }
        },
        onBondedBluetoothChanged = { granted, list ->
            _uiState.update { it.copy(bluetoothPermissionGranted = granted, bondedBluetoothDevices = list) }
        }
    )

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _uiState.update {
                it.copy(
                    isPlaying = isPlaying,
                    statusMessage = when {
                        isPlaying -> "Playing through active Android output"
                        it.hasTrack -> "Paused"
                        else -> "Choose audio files to start listening"
                    },
                    errorMessage = if (isPlaying) null else it.errorMessage
                )
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val buffering = playbackState == Player.STATE_BUFFERING
            _uiState.update { it.copy(isBuffering = buffering) }
            if (playbackState == Player.STATE_ENDED && stopAtEndOfTrack) {
                cancelSleepTimer()
                controller?.pause()
                emitEvent("Sleep timer paused playback at end of track")
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (stopAtEndOfTrack && reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                controller?.pause()
                cancelSleepTimer()
                emitEvent("Sleep timer stopped playback at end of track")
            }
            val c = controller ?: return
            val idx = c.currentMediaItemIndex
            val queue = _uiState.value.queue
            if (idx in queue.indices) {
                _uiState.update {
                    it.copy(
                        currentIndex = idx,
                        positionMs = c.currentPosition.coerceAtLeast(0L),
                        durationMs = c.duration.takeIf { d -> d > 0L } ?: queue[idx].durationMs
                    )
                }
                store.saveQueue(queue, idx)
                loadCurrentArtwork(queue[idx].uri)
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            val msg = "Unable to play this track (${error.errorCodeName.replace('_', ' ').lowercase()})"
            _uiState.update {
                it.copy(
                    isPlaying = false,
                    statusMessage = "Playback error",
                    errorMessage = msg
                )
            }
            emitEvent(msg)
        }
    }

    init {
        val (savedQueue, savedIdx) = store.loadQueue()
        val (savedShuffle, savedRepeat) = store.loadPlaybackModes()
        val savedPresets = store.loadCustomPresets()
        val savedDsp = engineHolder.dspSettings.value

        _uiState.update {
            it.copy(
                queue = savedQueue,
                currentIndex = savedIdx,
                shuffleEnabled = savedShuffle,
                repeatMode = savedRepeat,
                customPresets = savedPresets,
                dsp = savedDsp,
                statusMessage = if (savedQueue.isNotEmpty()) "Queue restored • Tap Play" else "Choose audio files to start listening"
            )
        }

        if (savedIdx in savedQueue.indices) {
            loadCurrentArtwork(savedQueue[savedIdx].uri)
        }

        outputMonitor.start()
        observeEngineFlows()
        connectMediaController()
        startPollingLoops()
    }

    private fun observeEngineFlows() {
        viewModelScope.launch {
            engineHolder.dspSettings.collect { dsp ->
                _uiState.update { it.copy(dsp = dsp) }
            }
        }
        viewModelScope.launch {
            engineHolder.hardwareCapabilities.collect { caps ->
                _uiState.update { it.copy(hardwareCaps = caps) }
            }
        }
        viewModelScope.launch {
            engineHolder.audioSessionId.collect { id ->
                _uiState.update { it.copy(audioSessionId = id) }
            }
        }
    }

    private fun connectMediaController() {
        val app = getApplication<Application>()
        val token = SessionToken(app, ComponentName(app, AirControlPlaybackService::class.java))
        val future = MediaController.Builder(app, token).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                try {
                    val mc = future.get()
                    controller = mc
                    mc.addListener(playerListener)
                    syncControllerWithState(mc)
                } catch (_: Exception) {
                    emitEvent("Could not connect to background audio service")
                }
            },
            ContextCompat.getMainExecutor(app)
        )
    }

    private fun syncControllerWithState(mc: MediaController) {
        val state = _uiState.value
        mc.shuffleModeEnabled = state.shuffleEnabled
        mc.repeatMode = state.repeatMode.toPlayerRepeatMode()
        mc.playbackParameters = PlaybackParameters(
            state.dsp.playbackSpeed.coerceIn(0.5f, 2.0f),
            state.dsp.playbackPitch.coerceIn(0.5f, 2.0f)
        )

        if (mc.mediaItemCount > 0) {
            val idx = mc.currentMediaItemIndex.coerceIn(0, (state.queue.size - 1).coerceAtLeast(0))
            _uiState.update {
                it.copy(
                    currentIndex = if (state.queue.isEmpty()) -1 else idx,
                    isPlaying = mc.isPlaying,
                    positionMs = mc.currentPosition.coerceAtLeast(0L),
                    durationMs = mc.duration.takeIf { d -> d > 0L } ?: state.currentTrack?.durationMs ?: 0L
                )
            }
        } else if (state.queue.isNotEmpty()) {
            val items = state.queue.map { it.toMediaItem() }
            val startIdx = state.currentIndex.coerceIn(0, items.lastIndex)
            mc.setMediaItems(items, startIdx, 0L)
            mc.prepare()
        }
    }

    private fun startPollingLoops() {
        // Progress + volume sync loop (250ms)
        viewModelScope.launch {
            while (isActive) {
                val mc = controller
                if (mc != null && !isSeeking) {
                    val pos = mc.currentPosition.coerceAtLeast(0L)
                    val dur = mc.duration.takeIf { d -> d > 0L } ?: _uiState.value.currentTrack?.durationMs ?: 0L
                    _uiState.update {
                        if (it.positionMs != pos || it.durationMs != dur || it.isPlaying != mc.isPlaying) {
                            it.copy(positionMs = pos, durationMs = dur, isPlaying = mc.isPlaying)
                        } else it
                    }
                }
                delay(250L)
            }
        }

        // Real-time FFT spectrum analyzer loop (~45ms -> ~22 fps smooth, battery-friendly)
        viewModelScope.launch {
            while (isActive) {
                val playing = _uiState.value.isPlaying
                val snap = engineHolder.dspEngine.getAnalyzerSnapshot(playing)
                _uiState.update { it.copy(analyzer = snap) }
                delay(if (playing) 45L else 180L)
            }
        }
    }

    fun addAudioUris(uris: List<Uri>, autoPlayFirstNew: Boolean = true) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val loaded = mutableListOf<TrackInfo>()
            uris.forEach { uri ->
                metadataLoader.takePersistableReadPermission(uri)
                loaded.add(metadataLoader.loadTrackInfo(uri))
            }
            val current = _uiState.value.queue
            val existingUris = current.map { it.uri }.toSet()
            val newUnique = loaded.filter { it.uri !in existingUris }
            val toAdd = if (newUnique.isNotEmpty()) newUnique else loaded

            val updatedQueue = current + toAdd
            val firstNewIndex = current.size.coerceAtMost(updatedQueue.lastIndex)
            val targetIdx = if (autoPlayFirstNew || _uiState.value.currentIndex < 0) firstNewIndex else _uiState.value.currentIndex

            _uiState.update {
                it.copy(
                    queue = updatedQueue,
                    currentIndex = targetIdx,
                    errorMessage = null,
                    statusMessage = "Loaded ${toAdd.size} track${if (toAdd.size == 1) "" else "s"}"
                )
            }
            store.saveQueue(updatedQueue, targetIdx)

            val mc = controller
            if (mc != null) {
                val shouldStart = autoPlayFirstNew || mc.mediaItemCount == 0
                if (mc.mediaItemCount != current.size) {
                    mc.setMediaItems(updatedQueue.map { it.toMediaItem() }, targetIdx, 0L)
                } else {
                    mc.addMediaItems(toAdd.map { it.toMediaItem() })
                }
                if (shouldStart) {
                    mc.seekTo(targetIdx, 0L)
                    mc.prepare()
                    mc.play()
                }
            }
            if (targetIdx in updatedQueue.indices) {
                loadCurrentArtwork(updatedQueue[targetIdx].uri)
            }
            emitEvent(if (toAdd.size == 1) "Added ${toAdd.first().title}" else "Added ${toAdd.size} tracks to queue")
        }
    }

    fun playQueueItem(index: Int) {
        val queue = _uiState.value.queue
        if (index !in queue.indices) return
        _uiState.update { it.copy(currentIndex = index, errorMessage = null) }
        store.saveQueue(queue, index)
        loadCurrentArtwork(queue[index].uri)
        controller?.let { mc ->
            if (mc.mediaItemCount != queue.size) {
                mc.setMediaItems(queue.map { it.toMediaItem() }, index, 0L)
            } else {
                mc.seekTo(index, 0L)
            }
            mc.prepare()
            mc.play()
        }
    }

    fun removeQueueItem(index: Int) {
        val current = _uiState.value.queue
        if (index !in current.indices) return
        val updated = current.toMutableList().apply { removeAt(index) }
        val prevIdx = _uiState.value.currentIndex
        val nextIdx = when {
            updated.isEmpty() -> -1
            index < prevIdx -> prevIdx - 1
            index == prevIdx -> prevIdx.coerceAtMost(updated.lastIndex)
            else -> prevIdx
        }
        _uiState.update {
            it.copy(
                queue = updated,
                currentIndex = nextIdx,
                positionMs = if (index == prevIdx) 0L else it.positionMs,
                durationMs = if (updated.isEmpty()) 0L else it.durationMs
            )
        }
        store.saveQueue(updated, nextIdx)
        controller?.let { mc ->
            if (index < mc.mediaItemCount) mc.removeMediaItem(index)
            if (updated.isEmpty()) {
                mc.stop()
                _artwork.value = null
            }
        }
        if (nextIdx in updated.indices && index == prevIdx) {
            loadCurrentArtwork(updated[nextIdx].uri)
        }
    }

    fun clearQueue() {
        _uiState.update {
            it.copy(
                queue = emptyList(),
                currentIndex = -1,
                isPlaying = false,
                positionMs = 0L,
                durationMs = 0L,
                errorMessage = null,
                statusMessage = "Queue cleared"
            )
        }
        _artwork.value = null
        store.saveQueue(emptyList(), -1)
        controller?.let {
            it.stop()
            it.clearMediaItems()
        }
    }

    fun togglePlayPause() {
        val mc = controller ?: return
        if (_uiState.value.queue.isEmpty()) return
        if (mc.isPlaying) {
            mc.pause()
        } else {
            if (mc.mediaItemCount == 0) {
                val q = _uiState.value.queue
                val idx = _uiState.value.currentIndex.coerceIn(0, q.lastIndex)
                mc.setMediaItems(q.map { it.toMediaItem() }, idx, 0L)
            }
            if (mc.playbackState == Player.STATE_ENDED) {
                mc.seekTo(0L)
            } else if (mc.playbackState == Player.STATE_IDLE) {
                mc.prepare()
            }
            mc.play()
        }
    }

    fun stopPlayback() {
        controller?.let {
            it.pause()
            it.seekTo(0L)
        }
        _uiState.update { it.copy(isPlaying = false, positionMs = 0L, statusMessage = "Stopped") }
    }

    fun skipNext() {
        val mc = controller ?: return
        if (mc.hasNextMediaItem()) mc.seekToNextMediaItem()
        else if (_uiState.value.queue.isNotEmpty()) mc.seekTo(0, 0L)
        mc.play()
    }

    fun skipPrevious() {
        val mc = controller ?: return
        if (mc.currentPosition > 3000L) {
            mc.seekTo(0L)
        } else if (mc.hasPreviousMediaItem()) {
            mc.seekToPreviousMediaItem()
        } else {
            mc.seekTo(0L)
        }
        mc.play()
    }

    fun onSeekStart() {
        isSeeking = true
    }

    fun onSeekPreview(positionMs: Long) {
        _uiState.update { it.copy(positionMs = positionMs.coerceAtLeast(0L)) }
    }

    fun onSeekFinish(positionMs: Long) {
        isSeeking = false
        val clamped = positionMs.coerceIn(0L, _uiState.value.durationMs.coerceAtLeast(0L))
        controller?.seekTo(clamped)
        _uiState.update { it.copy(positionMs = clamped) }
    }

    fun seekRelative(deltaMs: Long) {
        val mc = controller ?: return
        val maxDur = _uiState.value.durationMs.coerceAtLeast(0L)
        val target = (mc.currentPosition + deltaMs).coerceIn(0L, maxDur)
        mc.seekTo(target)
        _uiState.update { it.copy(positionMs = target) }
    }

    fun toggleShuffle() {
        val next = !_uiState.value.shuffleEnabled
        _uiState.update { it.copy(shuffleEnabled = next) }
        controller?.shuffleModeEnabled = next
        store.savePlaybackModes(next, _uiState.value.repeatMode)
    }

    fun cycleRepeatMode() {
        val next = when (_uiState.value.repeatMode) {
            RepeatModeOption.OFF -> RepeatModeOption.ALL
            RepeatModeOption.ALL -> RepeatModeOption.ONE
            RepeatModeOption.ONE -> RepeatModeOption.OFF
        }
        _uiState.update { it.copy(repeatMode = next) }
        controller?.repeatMode = next.toPlayerRepeatMode()
        store.savePlaybackModes(_uiState.value.shuffleEnabled, next)
    }

    // --- Sleep Timer ---
    fun setSleepTimer(option: SleepTimerOption) {
        cancelSleepTimer(silent = true)
        if (option == SleepTimerOption.OFF) {
            emitEvent("Sleep timer turned off")
            return
        }
        if (option.endOfTrack) {
            stopAtEndOfTrack = true
            _uiState.update { it.copy(sleepTimerOption = option, sleepRemainingMs = 0L) }
            emitEvent("Playback will stop after current track")
            return
        }
        val endTime = System.currentTimeMillis() + option.durationMs
        _uiState.update { it.copy(sleepTimerOption = option, sleepRemainingMs = option.durationMs) }
        sleepJob = viewModelScope.launch {
            while (isActive) {
                val rem = (endTime - System.currentTimeMillis()).coerceAtLeast(0L)
                _uiState.update { it.copy(sleepRemainingMs = rem) }
                if (rem <= 0L) {
                    controller?.pause()
                    _uiState.update { it.copy(sleepTimerOption = SleepTimerOption.OFF, sleepRemainingMs = 0L) }
                    emitEvent("Sleep timer paused playback")
                    break
                }
                delay(1000L)
            }
        }
        emitEvent("Sleep timer set for ${option.label}")
    }

    private fun cancelSleepTimer(silent: Boolean = false) {
        sleepJob?.cancel()
        sleepJob = null
        stopAtEndOfTrack = false
        _uiState.update { it.copy(sleepTimerOption = SleepTimerOption.OFF, sleepRemainingMs = 0L) }
        if (!silent) emitEvent("Sleep timer canceled")
    }

    // --- DSP Controls ---
    fun updateDsp(transform: (DspSettings) -> DspSettings) {
        val next = transform(engineHolder.dspSettings.value)
        engineHolder.updateDsp(next, persist = true)
    }

    fun setEqBand(index: Int, db: Float) {
        updateDsp { cur ->
            val bands = cur.eqBandsDb.toMutableList()
            if (index in bands.indices) bands[index] = db.coerceIn(-12f, 12f)
            cur.copy(eqBandsDb = bands, activePresetName = "Custom")
        }
    }

    fun applyPreset(preset: EqPreset) {
        updateDsp { cur ->
            cur.copy(
                eqBandsDb = preset.bandsDb.toList(),
                bassBoost = preset.bassBoost,
                trebleBoost = preset.trebleBoost,
                stereoWidth = preset.stereoWidth,
                activePresetName = preset.name
            )
        }
    }

    fun resetDspToFlat() {
        applyPreset(BuiltInPresets.all.first())
        updateDsp { cur ->
            cur.copy(
                preampDb = 0f,
                balance = 0f,
                autoPanEnabled = false,
                playbackSpeed = 1.0f,
                playbackPitch = 1.0f
            )
        }
        controller?.playbackParameters = PlaybackParameters(1.0f, 1.0f)
        emitEvent("DSP reset to Flat")
    }

    fun saveCustomPreset(rawName: String) {
        val name = rawName.trim()
        if (name.isEmpty()) return
        val dsp = engineHolder.dspSettings.value
        val existing = _uiState.value.customPresets.filterNot { it.name.equals(name, ignoreCase = true) }
        val created = EqPreset(
            name = name,
            bandsDb = dsp.eqBandsDb.toList(),
            bassBoost = dsp.bassBoost,
            trebleBoost = dsp.trebleBoost,
            stereoWidth = dsp.stereoWidth,
            isCustom = true
        )
        val updated = existing + created
        store.saveCustomPresets(updated)
        _uiState.update { it.copy(customPresets = updated) }
        updateDsp { it.copy(activePresetName = name) }
        emitEvent("Saved preset \"$name\"")
    }

    fun deleteCustomPreset(preset: EqPreset) {
        val updated = _uiState.value.customPresets.filterNot { it.name == preset.name }
        store.saveCustomPresets(updated)
        _uiState.update { it.copy(customPresets = updated) }
        if (_uiState.value.dsp.activePresetName == preset.name) {
            updateDsp { it.copy(activePresetName = "Custom") }
        }
        emitEvent("Deleted preset \"${preset.name}\"")
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.0f)
        updateDsp { it.copy(playbackSpeed = clamped) }
        controller?.playbackParameters = PlaybackParameters(clamped, engineHolder.dspSettings.value.playbackPitch)
    }

    fun setPlaybackPitch(pitch: Float) {
        val clamped = pitch.coerceIn(0.5f, 2.0f)
        updateDsp { it.copy(playbackPitch = clamped) }
        controller?.playbackParameters = PlaybackParameters(engineHolder.dspSettings.value.playbackSpeed, clamped)
    }

    fun setHardwareEqBand(index: Int, db: Float) {
        val caps = _uiState.value.hardwareCaps
        val count = caps.eqBandCount.coerceAtLeast(index + 1)
        updateDsp { cur ->
            val list = MutableList(count) { i -> cur.hwEqBandsDb.getOrElse(i) { 0f } }
            list[index] = db.coerceIn(caps.eqMinDb, caps.eqMaxDb)
            cur.copy(hwEqBandsDb = list, hwPresetIndex = -1)
        }
    }

    // --- Device & Volume ---
    fun setMediaVolume(volume: Int) = outputMonitor.setVolume(volume)
    fun toggleMute() = outputMonitor.toggleMute()
    fun refreshDeviceInfo() {
        outputMonitor.refreshAll()
        engineHolder.refreshHardwareCapabilities()
    }

    fun openBluetoothSettings() {
        if (!outputMonitor.openBluetoothSettings()) emitEvent("Unable to open Bluetooth settings")
    }

    fun openSoundSettings() {
        if (!outputMonitor.openSoundSettings()) emitEvent("Unable to open Sound settings")
    }

    fun openSystemEqualizer() {
        if (!outputMonitor.openSystemEqualizer(_uiState.value.audioSessionId)) {
            emitEvent("No system Equalizer panel found on this device")
        }
    }

    private fun loadCurrentArtwork(uriString: String) {
        viewModelScope.launch {
            _artwork.value = metadataLoader.loadArtwork(uriString)
        }
    }

    private fun emitEvent(msg: String) {
        _events.tryEmit(msg)
    }

    private fun RepeatModeOption.toPlayerRepeatMode(): Int = when (this) {
        RepeatModeOption.OFF -> Player.REPEAT_MODE_OFF
        RepeatModeOption.ALL -> Player.REPEAT_MODE_ALL
        RepeatModeOption.ONE -> Player.REPEAT_MODE_ONE
    }

    private fun TrackInfo.toMediaItem(): MediaItem {
        val meta = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(album)
            .build()
        return MediaItem.Builder()
            .setMediaId(uri)
            .setUri(Uri.parse(uri))
            .setMediaMetadata(meta)
            .build()
    }

    override fun onCleared() {
        sleepJob?.cancel()
        outputMonitor.stop()
        controller?.removeListener(playerListener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controller = null
        super.onCleared()
    }
}
