package com.personal.voidlauncher.shef

import android.content.Context
import android.database.ContentObserver
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import kotlin.math.roundToInt

/**
 * Fake Bluetooth qulaqcıq qoşulanda səsi avtomatik seçilmiş maksimum faizə (məs. 45%) kilidləyir.
 * Batareya üçün: ContentObserver yalnız limit aktiv + hədəf qulaqcıq qoşulu olanda qeydiyyatdan keçir.
 */
class ShefVolumeLimiter(private val context: Context) {

    @Volatile var targetDeviceNameSubstring: String = ""
    @Volatile var maxPercent: Int = 45
    @Volatile var enabled: Boolean = false

    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val handler = Handler(Looper.getMainLooper())
    @Volatile var isTargetConnected: Boolean = false
        private set
    private var observerRegistered = false

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) = refresh()
        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) = refresh()
    }

    private val volumeObserver = object : ContentObserver(handler) {
        override fun onChange(selfChange: Boolean) {
            if (enabled && isTargetConnected) enforceCap()
        }
    }

    fun start() {
        audio.registerAudioDeviceCallback(deviceCallback, handler)
        refresh()
    }

    fun stop() {
        runCatching { audio.unregisterAudioDeviceCallback(deviceCallback) }
        unregisterObserver()
    }

    private fun registerObserver() {
        if (observerRegistered) return
        runCatching {
            context.contentResolver.registerContentObserver(
                Settings.System.CONTENT_URI,
                true,
                volumeObserver,
            )
            observerRegistered = true
        }
    }

    private fun unregisterObserver() {
        if (!observerRegistered) return
        runCatching { context.contentResolver.unregisterContentObserver(volumeObserver) }
        observerRegistered = false
    }

    fun updateConfig(enabled: Boolean, deviceNameSubstring: String, maxPercent: Int) {
        this.enabled = enabled
        this.targetDeviceNameSubstring = deviceNameSubstring.trim()
        this.maxPercent = maxPercent.coerceIn(5, 100)
        refresh()
    }

    fun refresh() {
        val filter = targetDeviceNameSubstring
        val devices = audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        isTargetConnected = devices.any { dev ->
            val isBt = dev.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                dev.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                dev.type == AudioDeviceInfo.TYPE_BLE_HEADSET
            if (!isBt) return@any false
            filter.isEmpty() || dev.productName.toString().contains(filter, ignoreCase = true)
        }
        if (enabled && isTargetConnected) {
            registerObserver()
            enforceCap()
        } else {
            unregisterObserver()
        }
    }

    fun enforceCap() {
        val maxSteps = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val capStep = (maxSteps * (maxPercent.coerceIn(5, 100) / 100f)).roundToInt()
        val current = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        if (current > capStep) {
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, capStep, 0)
        }
    }

    companion object {
        fun connectedBluetoothNames(context: Context): List<String> {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            return am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
                .filter {
                    it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                        it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                        it.type == AudioDeviceInfo.TYPE_BLE_HEADSET
                }
                .map { it.productName.toString() }
                .filter { it.isNotBlank() }
                .distinct()
        }

        fun currentMusicPercent(context: Context): Int {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            val cur = am.getStreamVolume(AudioManager.STREAM_MUSIC)
            return ((cur * 100f) / max).roundToInt()
        }
    }
}
