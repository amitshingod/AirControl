package com.aircontrol.app.data

import android.content.Context
import com.aircontrol.app.model.DspSettings
import com.aircontrol.app.model.EqPreset
import com.aircontrol.app.model.RepeatModeOption
import com.aircontrol.app.model.TrackInfo
import org.json.JSONArray
import org.json.JSONObject

class AirControlStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun saveDspSettings(settings: DspSettings) {
        val json = JSONObject().apply {
            put("dspEnabled", settings.dspEnabled)
            put("preampDb", settings.preampDb.toDouble())
            put("eqBandsDb", JSONArray().apply { settings.eqBandsDb.forEach { put(it.toDouble()) } })
            put("activePresetName", settings.activePresetName)
            put("bassBoost", settings.bassBoost.toDouble())
            put("trebleBoost", settings.trebleBoost.toDouble())
            put("stereoWidth", settings.stereoWidth.toDouble())
            put("balance", settings.balance.toDouble())
            put("autoPanEnabled", settings.autoPanEnabled)
            put("autoPanSpeedHz", settings.autoPanSpeedHz.toDouble())
            put("autoPanDepth", settings.autoPanDepth.toDouble())
            put("softLimiterEnabled", settings.softLimiterEnabled)
            put("hardwareEffectsEnabled", settings.hardwareEffectsEnabled)
            put("hwBassBoost", settings.hwBassBoost.toDouble())
            put("hwVirtualizer", settings.hwVirtualizer.toDouble())
            put("hwLoudnessMb", settings.hwLoudnessMb)
            put("hwEqBandsDb", JSONArray().apply { settings.hwEqBandsDb.forEach { put(it.toDouble()) } })
            put("hwPresetIndex", settings.hwPresetIndex)
            put("playbackSpeed", settings.playbackSpeed.toDouble())
            put("playbackPitch", settings.playbackPitch.toDouble())
        }
        prefs.edit().putString(KEY_DSP, json.toString()).apply()
    }

    fun loadDspSettings(): DspSettings {
        val raw = prefs.getString(KEY_DSP, null) ?: return DspSettings()
        return try {
            val json = JSONObject(raw)
            val eqArr = json.optJSONArray("eqBandsDb")
            val eqBands = List(10) { i ->
                eqArr?.optDouble(i, 0.0)?.toFloat()?.coerceIn(-12f, 12f) ?: 0f
            }
            val hwEqArr = json.optJSONArray("hwEqBandsDb")
            val hwEqBands = if (hwEqArr != null) {
                List(hwEqArr.length()) { i -> hwEqArr.optDouble(i, 0.0).toFloat() }
            } else emptyList()

            DspSettings(
                dspEnabled = json.optBoolean("dspEnabled", true),
                preampDb = json.optDouble("preampDb", 0.0).toFloat().coerceIn(-12f, 12f),
                eqBandsDb = eqBands,
                activePresetName = json.optString("activePresetName", "Flat"),
                bassBoost = json.optDouble("bassBoost", 0.0).toFloat().coerceIn(0f, 1f),
                trebleBoost = json.optDouble("trebleBoost", 0.0).toFloat().coerceIn(0f, 1f),
                stereoWidth = json.optDouble("stereoWidth", 0.5).toFloat().coerceIn(0f, 1f),
                balance = json.optDouble("balance", 0.0).toFloat().coerceIn(-1f, 1f),
                autoPanEnabled = json.optBoolean("autoPanEnabled", false),
                autoPanSpeedHz = json.optDouble("autoPanSpeedHz", 0.18).toFloat().coerceIn(0.05f, 0.60f),
                autoPanDepth = json.optDouble("autoPanDepth", 0.75).toFloat().coerceIn(0f, 1f),
                softLimiterEnabled = json.optBoolean("softLimiterEnabled", true),
                hardwareEffectsEnabled = json.optBoolean("hardwareEffectsEnabled", false),
                hwBassBoost = json.optDouble("hwBassBoost", 0.0).toFloat().coerceIn(0f, 1f),
                hwVirtualizer = json.optDouble("hwVirtualizer", 0.0).toFloat().coerceIn(0f, 1f),
                hwLoudnessMb = json.optInt("hwLoudnessMb", 0).coerceIn(0, 1000),
                hwEqBandsDb = hwEqBands,
                hwPresetIndex = json.optInt("hwPresetIndex", -1),
                playbackSpeed = json.optDouble("playbackSpeed", 1.0).toFloat().coerceIn(0.5f, 2.0f),
                playbackPitch = json.optDouble("playbackPitch", 1.0).toFloat().coerceIn(0.5f, 2.0f)
            )
        } catch (_: Exception) {
            DspSettings()
        }
    }

    fun saveCustomPresets(presets: List<EqPreset>) {
        val arr = JSONArray()
        presets.forEach { preset ->
            arr.put(
                JSONObject().apply {
                    put("name", preset.name)
                    put("bandsDb", JSONArray().apply { preset.bandsDb.forEach { put(it.toDouble()) } })
                    put("bassBoost", preset.bassBoost.toDouble())
                    put("trebleBoost", preset.trebleBoost.toDouble())
                    put("stereoWidth", preset.stereoWidth.toDouble())
                }
            )
        }
        prefs.edit().putString(KEY_CUSTOM_PRESETS, arr.toString()).apply()
    }

    fun loadCustomPresets(): List<EqPreset> {
        val raw = prefs.getString(KEY_CUSTOM_PRESETS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val name = obj.optString("name").trim()
                    if (name.isEmpty()) continue
                    val bandArr = obj.optJSONArray("bandsDb")
                    val bands = List(10) { b ->
                        bandArr?.optDouble(b, 0.0)?.toFloat()?.coerceIn(-12f, 12f) ?: 0f
                    }
                    add(
                        EqPreset(
                            name = name,
                            bandsDb = bands,
                            bassBoost = obj.optDouble("bassBoost", 0.0).toFloat().coerceIn(0f, 1f),
                            trebleBoost = obj.optDouble("trebleBoost", 0.0).toFloat().coerceIn(0f, 1f),
                            stereoWidth = obj.optDouble("stereoWidth", 0.5).toFloat().coerceIn(0f, 1f),
                            isCustom = true
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveQueue(tracks: List<TrackInfo>, currentIndex: Int) {
        val arr = JSONArray()
        tracks.forEach { t ->
            arr.put(
                JSONObject().apply {
                    put("uri", t.uri)
                    put("title", t.title)
                    put("artist", t.artist)
                    put("album", t.album)
                    put("durationMs", t.durationMs)
                    put("mimeType", t.mimeType)
                    put("bitrateKbps", t.bitrateKbps)
                    put("sampleRateHz", t.sampleRateHz)
                    put("sizeBytes", t.sizeBytes)
                }
            )
        }
        prefs.edit()
            .putString(KEY_QUEUE, arr.toString())
            .putInt(KEY_LAST_INDEX, currentIndex)
            .apply()
    }

    fun loadQueue(): Pair<List<TrackInfo>, Int> {
        val raw = prefs.getString(KEY_QUEUE, null) ?: return emptyList<TrackInfo>() to -1
        val lastIdx = prefs.getInt(KEY_LAST_INDEX, -1)
        return try {
            val arr = JSONArray(raw)
            val list = buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val uri = o.optString("uri")
                    if (uri.isBlank()) continue
                    add(
                        TrackInfo(
                            uri = uri,
                            title = o.optString("title", "Audio Track"),
                            artist = o.optString("artist", "Local Audio"),
                            album = o.optString("album", ""),
                            durationMs = o.optLong("durationMs", 0L),
                            mimeType = o.optString("mimeType", ""),
                            bitrateKbps = o.optInt("bitrateKbps", 0),
                            sampleRateHz = o.optInt("sampleRateHz", 0),
                            sizeBytes = o.optLong("sizeBytes", 0L)
                        )
                    )
                }
            }
            val safeIdx = if (list.isEmpty()) -1 else lastIdx.coerceIn(0, list.lastIndex)
            list to safeIdx
        } catch (_: Exception) {
            emptyList<TrackInfo>() to -1
        }
    }

    fun savePlaybackModes(shuffle: Boolean, repeatMode: RepeatModeOption) {
        prefs.edit()
            .putBoolean(KEY_SHUFFLE, shuffle)
            .putString(KEY_REPEAT, repeatMode.name)
            .apply()
    }

    fun loadPlaybackModes(): Pair<Boolean, RepeatModeOption> {
        val shuffle = prefs.getBoolean(KEY_SHUFFLE, false)
        val repeat = try {
            RepeatModeOption.valueOf(prefs.getString(KEY_REPEAT, RepeatModeOption.OFF.name) ?: RepeatModeOption.OFF.name)
        } catch (_: Exception) {
            RepeatModeOption.OFF
        }
        return shuffle to repeat
    }

    companion object {
        private const val PREFS_NAME = "aircontrol_prefs"
        private const val KEY_DSP = "dsp_settings_v2"
        private const val KEY_CUSTOM_PRESETS = "custom_presets_v2"
        private const val KEY_QUEUE = "saved_queue_v2"
        private const val KEY_LAST_INDEX = "last_index_v2"
        private const val KEY_SHUFFLE = "shuffle_enabled"
        private const val KEY_REPEAT = "repeat_mode"
    }
}
