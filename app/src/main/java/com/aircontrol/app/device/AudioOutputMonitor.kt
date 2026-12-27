package com.aircontrol.app.device

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.audiofx.AudioEffect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.aircontrol.app.model.BluetoothBondedDevice
import com.aircontrol.app.model.DeviceCategory
import com.aircontrol.app.model.OutputDeviceInfo

class AudioOutputMonitor(
    private val context: Context,
    private val onDevicesChanged: (List<OutputDeviceInfo>) -> Unit,
    private val onVolumeChanged: (volume: Int, maxVolume: Int, isMuted: Boolean) -> Unit,
    private val onBondedBluetoothChanged: (permissionGranted: Boolean, devices: List<BluetoothBondedDevice>) -> Unit
) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val handler = Handler(Looper.getMainLooper())
    private var registered = false

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) = refreshAll()
        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) = refreshAll()
    }

    private val volumeObserver = object : ContentObserver(handler) {
        override fun onChange(selfChange: Boolean) {
            refreshVolume()
        }
    }

    fun start() {
        if (registered) return
        registered = true
        audioManager.registerAudioDeviceCallback(deviceCallback, handler)
        try {
            context.contentResolver.registerContentObserver(
                Settings.System.CONTENT_URI,
                true,
                volumeObserver
            )
        } catch (_: Exception) {}
        refreshAll()
    }

    fun stop() {
        if (!registered) return
        registered = false
        try { audioManager.unregisterAudioDeviceCallback(deviceCallback) } catch (_: Exception) {}
        try { context.contentResolver.unregisterContentObserver(volumeObserver) } catch (_: Exception) {}
    }

    fun refreshAll() {
        refreshOutputDevices()
        refreshVolume()
        refreshBondedBluetooth()
    }

    fun refreshVolume() {
        val current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val muted = audioManager.isStreamMute(AudioManager.STREAM_MUSIC) || current == 0
        onVolumeChanged(current, max, muted)
    }

    fun setVolume(volume: Int) {
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, volume.coerceIn(0, max), 0)
        refreshVolume()
    }

    fun toggleMute() {
        val isMuted = audioManager.isStreamMute(AudioManager.STREAM_MUSIC) ||
            audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) == 0
        val direction = if (isMuted) AudioManager.ADJUST_UNMUTE else AudioManager.ADJUST_MUTE
        audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, 0)
        if (isMuted && audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) == 0) {
            val fallback = (audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC) / 3).coerceAtLeast(1)
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, fallback, 0)
        }
        refreshVolume()
    }

    fun hasBluetoothConnectPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun refreshOutputDevices() {
        val rawDevices = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val relevant = rawDevices.filter { d ->
            when (d.type) {
                AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
                AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
                AudioDeviceInfo.TYPE_BLE_HEADSET,
                AudioDeviceInfo.TYPE_BLE_SPEAKER,
                AudioDeviceInfo.TYPE_BLE_BROADCAST,
                AudioDeviceInfo.TYPE_WIRED_HEADSET,
                AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
                AudioDeviceInfo.TYPE_USB_HEADSET,
                AudioDeviceInfo.TYPE_USB_DEVICE,
                AudioDeviceInfo.TYPE_USB_ACCESSORY,
                AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
                AudioDeviceInfo.TYPE_HDMI,
                AudioDeviceInfo.TYPE_AUX_LINE -> true
                else -> false
            }
        }

        // Priority heuristic matching Android's media routing order
        fun priority(type: Int): Int = when (type) {
            AudioDeviceInfo.TYPE_BLE_HEADSET,
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> 100
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_USB_DEVICE,
            AudioDeviceInfo.TYPE_USB_ACCESSORY -> 90
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> 85
            AudioDeviceInfo.TYPE_BLE_SPEAKER,
            AudioDeviceInfo.TYPE_HDMI -> 70
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> 50
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> 10
            else -> 20
        }

        val sorted = relevant.sortedByDescending { priority(it.type) }
        val activeId = sorted.firstOrNull()?.id

        val mapped = sorted.map { dev ->
            val (label, category, isBt) = describeType(dev.type)
            val productName = dev.productName?.toString()?.trim().orEmpty()
            val displayName = when {
                productName.isNotEmpty() && !productName.equals(Build.MODEL, ignoreCase = true) -> productName
                else -> label
            }
            OutputDeviceInfo(
                id = dev.id,
                name = displayName,
                typeLabel = label,
                category = category,
                sampleRates = dev.sampleRates.toList().sorted(),
                channelCounts = dev.channelCounts.toList().sorted(),
                isBluetooth = isBt,
                isActive = dev.id == activeId
            )
        }
        onDevicesChanged(mapped)
    }

    @SuppressLint("MissingPermission")
    fun refreshBondedBluetooth() {
        val granted = hasBluetoothConnectPermission()
        if (!granted) {
            onBondedBluetoothChanged(false, emptyList())
            return
        }
        val list = try {
            val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            val adapter = btManager?.adapter
            val bonded = adapter?.bondedDevices.orEmpty()
            bonded.mapNotNull { device ->
                val btClass = device.bluetoothClass
                val major = btClass?.majorDeviceClass
                val devClass = btClass?.deviceClass
                val isAudio = major == BluetoothClass.Device.Major.AUDIO_VIDEO ||
                    devClass == BluetoothClass.Device.AUDIO_VIDEO_WEARABLE_HEADSET ||
                    devClass == BluetoothClass.Device.AUDIO_VIDEO_HEADPHONES ||
                    devClass == BluetoothClass.Device.AUDIO_VIDEO_LOUDSPEAKER ||
                    devClass == BluetoothClass.Device.AUDIO_VIDEO_PORTABLE_AUDIO ||
                    devClass == BluetoothClass.Device.AUDIO_VIDEO_HANDSFREE ||
                    devClass == BluetoothClass.Device.AUDIO_VIDEO_HIFI_AUDIO ||
                    devClass == BluetoothClass.Device.AUDIO_VIDEO_CAR_AUDIO

                if (!isAudio && major != null) return@mapNotNull null

                val classLabel = when (devClass) {
                    BluetoothClass.Device.AUDIO_VIDEO_WEARABLE_HEADSET,
                    BluetoothClass.Device.AUDIO_VIDEO_HANDSFREE -> "Headset / Earbuds"
                    BluetoothClass.Device.AUDIO_VIDEO_HEADPHONES -> "Headphones"
                    BluetoothClass.Device.AUDIO_VIDEO_LOUDSPEAKER,
                    BluetoothClass.Device.AUDIO_VIDEO_PORTABLE_AUDIO -> "Speaker"
                    BluetoothClass.Device.AUDIO_VIDEO_CAR_AUDIO -> "Car Audio"
                    BluetoothClass.Device.AUDIO_VIDEO_HIFI_AUDIO -> "Hi-Fi Audio"
                    else -> "Bluetooth Audio"
                }
                val addr = device.address.orEmpty()
                val masked = if (addr.length >= 5) "••:••:${addr.takeLast(5)}" else ""
                val name = device.name?.trim().takeUnless { it.isNullOrEmpty() } ?: "Paired Audio Device"
                BluetoothBondedDevice(
                    name = name,
                    addressMasked = masked,
                    deviceClassLabel = classLabel
                )
            }.sortedBy { it.name.lowercase() }
        } catch (_: SecurityException) {
            emptyList()
        } catch (_: Exception) {
            emptyList()
        }
        onBondedBluetoothChanged(true, list)
    }

    private fun describeType(type: Int): Triple<String, DeviceCategory, Boolean> = when (type) {
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> Triple("Bluetooth A2DP", DeviceCategory.BLUETOOTH, true)
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> Triple("Bluetooth Hands-Free", DeviceCategory.BLUETOOTH, true)
        AudioDeviceInfo.TYPE_BLE_HEADSET -> Triple("Bluetooth LE Headset", DeviceCategory.BLUETOOTH, true)
        AudioDeviceInfo.TYPE_BLE_SPEAKER -> Triple("Bluetooth LE Speaker", DeviceCategory.BLUETOOTH, true)
        AudioDeviceInfo.TYPE_BLE_BROADCAST -> Triple("Bluetooth LE Broadcast", DeviceCategory.BLUETOOTH, true)
        AudioDeviceInfo.TYPE_WIRED_HEADSET -> Triple("Wired Headset", DeviceCategory.WIRED, false)
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> Triple("Wired Headphones", DeviceCategory.WIRED, false)
        AudioDeviceInfo.TYPE_USB_HEADSET -> Triple("USB Headset / DAC", DeviceCategory.USB, false)
        AudioDeviceInfo.TYPE_USB_DEVICE -> Triple("USB Audio DAC", DeviceCategory.USB, false)
        AudioDeviceInfo.TYPE_USB_ACCESSORY -> Triple("USB Audio Accessory", DeviceCategory.USB, false)
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> Triple("Phone Speaker", DeviceCategory.SPEAKER, false)
        AudioDeviceInfo.TYPE_HDMI -> Triple("HDMI Audio", DeviceCategory.OTHER, false)
        AudioDeviceInfo.TYPE_AUX_LINE -> Triple("AUX Line Out", DeviceCategory.WIRED, false)
        else -> Triple("Audio Output", DeviceCategory.OTHER, false)
    }

    fun openBluetoothSettings(): Boolean = startSafeIntent(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
    fun openSoundSettings(): Boolean = startSafeIntent(Intent(Settings.ACTION_SOUND_SETTINGS))

    fun openSystemEqualizer(audioSessionId: Int): Boolean {
        val intent = Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL).apply {
            putExtra(AudioEffect.EXTRA_PACKAGE_NAME, context.packageName)
            putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
            if (audioSessionId > 0) putExtra(AudioEffect.EXTRA_AUDIO_SESSION, audioSessionId)
        }
        return startSafeIntent(intent)
    }

    private fun startSafeIntent(intent: Intent): Boolean {
        return try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (intent.resolveActivity(context.packageManager) != null) {
                context.startActivity(intent)
                true
            } else {
                false
            }
        } catch (_: Exception) {
            false
        }
    }
}
