package com.aircontrol.app.playback

import android.content.Context
import com.aircontrol.app.data.AirControlStore
import com.aircontrol.app.dsp.DspEngine
import com.aircontrol.app.dsp.HardwareEffectsController
import com.aircontrol.app.model.DspSettings
import com.aircontrol.app.model.HardwareEffectCapabilities
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Process-scoped holder bridging [AirControlPlaybackService] and the Compose UI / ViewModel
 * without leaking Activity references.
 */
class AudioEngineHolder private constructor(context: Context) {
    private val appContext = context.applicationContext
    val store = AirControlStore(appContext)
    val dspEngine = DspEngine()
    val hardwareEffects = HardwareEffectsController(appContext)

    private val _dspSettings = MutableStateFlow(store.loadDspSettings())
    val dspSettings: StateFlow<DspSettings> = _dspSettings.asStateFlow()

    private val _hardwareCapabilities = MutableStateFlow(hardwareEffects.capabilities)
    val hardwareCapabilities: StateFlow<HardwareEffectCapabilities> = _hardwareCapabilities.asStateFlow()

    private val _audioSessionId = MutableStateFlow(0)
    val audioSessionId: StateFlow<Int> = _audioSessionId.asStateFlow()

    init {
        dspEngine.updateSettings(_dspSettings.value)
    }

    fun updateDsp(newSettings: DspSettings, persist: Boolean = true) {
        _dspSettings.value = newSettings
        dspEngine.updateSettings(newSettings)
        hardwareEffects.applySettings(newSettings)
        if (persist) {
            store.saveDspSettings(newSettings)
        }
    }

    fun onAudioSessionIdChanged(sessionId: Int) {
        _audioSessionId.value = sessionId
        val caps = hardwareEffects.attach(sessionId, _dspSettings.value)
        _hardwareCapabilities.value = caps
    }

    fun refreshHardwareCapabilities() {
        val id = _audioSessionId.value
        val caps = if (id != 0) hardwareEffects.attach(id, _dspSettings.value) else hardwareEffects.capabilities
        _hardwareCapabilities.value = caps
    }

    fun releaseHardwareEffects() {
        hardwareEffects.release()
    }

    companion object {
        @Volatile
        private var INSTANCE: AudioEngineHolder? = null

        fun get(context: Context): AudioEngineHolder {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: AudioEngineHolder(context).also { INSTANCE = it }
            }
        }
    }
}
