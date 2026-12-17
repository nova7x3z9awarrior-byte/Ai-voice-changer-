package com.example.audio

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AudioRouteOption(
    val id: Int,
    val name: String,
    val kind: RouteKind,
    val isSafeForLiveMonitor: Boolean,
    val isUsbLoopbackCapable: Boolean,
    val deviceInfo: AudioDeviceInfo?
)

enum class RouteKind(val label: String) {
    WIRED_HEADSET("Wired Headset"),
    USB_AUDIO("USB / OTG Loopback"),
    BLUETOOTH("Bluetooth"),
    SPEAKER("Phone Speaker")
}

class AudioDeviceMonitor(
    context: Context,
    private val onRoutesChanged: (() -> Unit)? = null
) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _outputRoutes = MutableStateFlow<List<AudioRouteOption>>(emptyList())
    val outputRoutes: StateFlow<List<AudioRouteOption>> = _outputRoutes.asStateFlow()

    private val _inputRoutes = MutableStateFlow<List<AudioRouteOption>>(emptyList())
    val inputRoutes: StateFlow<List<AudioRouteOption>> = _inputRoutes.asStateFlow()

    private val _hasSafeMonitorDevice = MutableStateFlow(false)
    val hasSafeMonitorDevice: StateFlow<Boolean> = _hasSafeMonitorDevice.asStateFlow()

    private val callback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            refreshDevices()
            onRoutesChanged?.invoke()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            refreshDevices()
            onRoutesChanged?.invoke()
        }
    }

    init {
        refreshDevices()
        audioManager.registerAudioDeviceCallback(callback, mainHandler)
    }

    fun release() {
        runCatching { audioManager.unregisterAudioDeviceCallback(callback) }
    }

    fun refreshDevices() {
        val outs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            .mapNotNull { info -> mapOutputDevice(info) }
            .distinctBy { it.id }

        val ins = audioManager.getDevices(AudioManager.GET_DEVICES_INPUTS)
            .mapNotNull { info -> mapInputDevice(info) }
            .distinctBy { it.id }

        _outputRoutes.value = outs
        _inputRoutes.value = ins
        _hasSafeMonitorDevice.value = outs.any { it.isSafeForLiveMonitor }
    }

    fun getOptimalSampleRate(): Int {
        val raw = audioManager.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)?.toIntOrNull()
        return when (raw) {
            44_100, 48_000 -> raw
            else -> 48_000
        }
    }

    fun getFramesPerBuffer(): Int {
        val raw = audioManager.getProperty(AudioManager.PROPERTY_OUTPUT_FRAMES_PER_BUFFER)?.toIntOrNull()
        return raw?.coerceIn(64, 1024) ?: 256
    }

    private fun mapOutputDevice(info: AudioDeviceInfo): AudioRouteOption? {
        val product = info.productName?.toString()?.takeIf { it.isNotBlank() }
        return when (info.type) {
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> AudioRouteOption(
                id = info.id,
                name = product ?: "Wired Headphones",
                kind = RouteKind.WIRED_HEADSET,
                isSafeForLiveMonitor = true,
                isUsbLoopbackCapable = info.type == AudioDeviceInfo.TYPE_WIRED_HEADSET,
                deviceInfo = info
            )

            AudioDeviceInfo.TYPE_USB_DEVICE,
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_USB_ACCESSORY -> AudioRouteOption(
                id = info.id,
                name = product ?: "USB Audio Interface",
                kind = RouteKind.USB_AUDIO,
                isSafeForLiveMonitor = true,
                isUsbLoopbackCapable = true,
                deviceInfo = info
            )

            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
            AudioDeviceInfo.TYPE_BLE_HEADSET -> AudioRouteOption(
                id = info.id,
                name = product ?: "Bluetooth Audio",
                kind = RouteKind.BLUETOOTH,
                isSafeForLiveMonitor = true,
                isUsbLoopbackCapable = false,
                deviceInfo = info
            )

            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> AudioRouteOption(
                id = info.id,
                name = "Built-in Speaker",
                kind = RouteKind.SPEAKER,
                isSafeForLiveMonitor = false,
                isUsbLoopbackCapable = false,
                deviceInfo = info
            )

            else -> null
        }
    }

    private fun mapInputDevice(info: AudioDeviceInfo): AudioRouteOption? {
        val product = info.productName?.toString()?.takeIf { it.isNotBlank() }
        return when (info.type) {
            AudioDeviceInfo.TYPE_WIRED_HEADSET -> AudioRouteOption(
                id = info.id,
                name = product ?: "Headset Mic",
                kind = RouteKind.WIRED_HEADSET,
                isSafeForLiveMonitor = true,
                isUsbLoopbackCapable = true,
                deviceInfo = info
            )

            AudioDeviceInfo.TYPE_USB_DEVICE,
            AudioDeviceInfo.TYPE_USB_HEADSET -> AudioRouteOption(
                id = info.id,
                name = product ?: "USB Mic / Interface",
                kind = RouteKind.USB_AUDIO,
                isSafeForLiveMonitor = true,
                isUsbLoopbackCapable = true,
                deviceInfo = info
            )

            AudioDeviceInfo.TYPE_BUILTIN_MIC -> AudioRouteOption(
                id = info.id,
                name = "Phone Microphone",
                kind = RouteKind.SPEAKER,
                isSafeForLiveMonitor = false,
                isUsbLoopbackCapable = false,
                deviceInfo = info
            )

            else -> null
        }
    }
}
