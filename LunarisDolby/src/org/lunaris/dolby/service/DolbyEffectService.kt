/*
 * SPDX-FileCopyrightText: 2026 kenway214
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lunaris.dolby.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.os.Handler
import android.content.SharedPreferences
import android.os.IBinder
import android.util.Log
import org.lunaris.dolby.DolbyConstants
import org.lunaris.dolby.data.DeviceStateManager
import org.lunaris.dolby.data.DolbyRepository
import org.lunaris.dolby.domain.models.AudioMode
import org.lunaris.dolby.domain.models.MiSoundScenario

class DolbyEffectService : Service() {

    private val audioManager by lazy { getSystemService(AudioManager::class.java) }
    private val dolbyPrefs: SharedPreferences by lazy {
        getSharedPreferences("dolby_prefs", Context.MODE_PRIVATE)
    }
    private val isDeviceStateMemoryEnabled: Boolean
        get() = dolbyPrefs.getBoolean(DolbyConstants.PREF_DEVICE_STATE_MEMORY, false)
    private val handler = Handler()
    private lateinit var repository: DolbyRepository
    private lateinit var deviceStateManager: DeviceStateManager
    private var previousActiveDevice: AudioDeviceInfo? = null

    private val audioDeviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<AudioDeviceInfo>) {
            Log.d(TAG, "Devices added: ${addedDevices.map { it.debugString() }}")
            handleDeviceChange()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<AudioDeviceInfo>) {
            Log.d(TAG, "Devices removed: ${removedDevices.map { it.debugString() }}")
            if (isDeviceStateMemoryEnabled) {
                removedDevices.forEach { device ->
                    val key = deviceStateManager.deviceKey(device)
                    Log.d(TAG, "Snapshotting state for removed device: $key")
                    deviceStateManager.saveSnapshot(key, repository)
                }
            }
            handleDeviceChange()
        }
    }

    private val playbackCallback = object : AudioManager.AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>?) {
            val isActive = configs?.any { it.isActive } == true
            if (isActive) {
                repository.applySavedState()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        repository = DolbyRepository(this, enableMiSound = true)
        deviceStateManager = DeviceStateManager(this)
        repository.applyAudioMode()
        val currentDevice = getCurrentOutputDevice()
        if (currentDevice != null) {
            previousActiveDevice = currentDevice
            if (isDeviceStateMemoryEnabled) {
                val key = deviceStateManager.deviceKey(currentDevice)
                val restored = deviceStateManager.restoreSnapshot(key, repository)
                if (!restored) repository.applySavedState()
            } else {
                repository.applySavedState()
            }
        } else {
            repository.applySavedState()
        }

        audioManager.registerAudioDeviceCallback(audioDeviceCallback, handler)
        audioManager.registerAudioPlaybackCallback(playbackCallback, handler)
        Log.d(TAG, "Dolby effect service created")
    }

    private fun handleDeviceChange() {
        val newDevice = getCurrentOutputDevice()
        val oldDevice = previousActiveDevice

        if (oldDevice != null) {
            if (isDeviceStateMemoryEnabled) {
                val oldKey = deviceStateManager.deviceKey(oldDevice)
                Log.d(TAG, "Saving snapshot for previous device: $oldKey")
                deviceStateManager.saveSnapshot(oldKey, repository)
            }
        }

        if (newDevice != null) {
            val newKey = deviceStateManager.deviceKey(newDevice)
            if (isDeviceStateMemoryEnabled) {
                Log.d(TAG, "Restoring snapshot for new device: $newKey")
                val restored = deviceStateManager.restoreSnapshot(newKey, repository)
                if (!restored) {
                    Log.d(TAG, "First time device, applying saved state as base")
                    repository.applySavedState()
                }
            } else {
                Log.d(TAG, "Device state memory disabled, applying saved state")
                repository.applySavedState()
            }
            previousActiveDevice = newDevice
        } else {
            repository.updateSpeakerState()
            repository.applySavedState()
            previousActiveDevice = null
        }
    }

    private fun getCurrentOutputDevice(): AudioDeviceInfo? {
        val routedDevice = try {
            audioManager
                .getDevicesForAttributes(ATTRIBUTES_MEDIA)
                .firstOrNull()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to get active media route", e)
            null
        } ?: return null

        val outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val routedAddress = routedDevice.address.orEmpty()

        return outputs.firstOrNull { device ->
            device.isSink &&
                device.type == routedDevice.type &&
                (routedAddress.isEmpty() || device.address == routedAddress)
        } ?: outputs.firstOrNull { device ->
            device.isSink && device.type == routedDevice.type
        }.also { device ->
            if (device == null) {
                Log.w(
                    TAG,
                    "Unable to map active media route: " +
                        "type=${routedDevice.type}, address=${routedDevice.address}"
                )
            }
        }
    }

    private fun AudioDeviceInfo.debugString(): String =
        "name=$productName,type=$type,id=$id,address=$address,isSink=$isSink"

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_SET_AUDIO_MODE) {
            val mode = intent.getStringExtra(EXTRA_AUDIO_MODE)
                ?.let { runCatching { AudioMode.valueOf(it) }.getOrNull() }
                ?: AudioMode.DOLBY
            repository.saveAudioMode(mode)
            // Tapping an engine tile selects it and turns it on.
            repository.saveMasterEnabled(true)
        } else if (intent?.action == ACTION_SET_MASTER_ENABLE) {
            repository.saveMasterEnabled(
                intent.getBooleanExtra(EXTRA_MASTER_ENABLE, true)
            )
        } else if (intent?.action == ACTION_SET_MISOUND_SCENARIO) {
            val scenario = MiSoundScenario.fromValue(
                intent.getIntExtra(EXTRA_MISOUND_SCENARIO, MiSoundScenario.MUSIC.value)
            )
            repository.saveMiSoundScenario(scenario)
        } else if (intent?.action == ACTION_SET_MISOUND_OPTIONS) {
            if (intent.hasExtra(EXTRA_MISOUND_3D_SURROUND)) {
                repository.saveMiSound3dSurround(
                    intent.getBooleanExtra(EXTRA_MISOUND_3D_SURROUND, false)
                )
            }
            if (intent.hasExtra(EXTRA_MISOUND_SURROUND_LEVEL)) {
                repository.saveMiSoundSurroundLevel(
                    intent.getIntExtra(EXTRA_MISOUND_SURROUND_LEVEL, 0)
                )
            }
            if (intent.hasExtra(EXTRA_MISOUND_VOCAL_LEVEL)) {
                repository.saveMiSoundVocalLevel(
                    intent.getIntExtra(EXTRA_MISOUND_VOCAL_LEVEL, 0)
                )
            }
            intent.getStringExtra(EXTRA_MISOUND_EQ_GAINS)?.let { stored ->
                val gains = stored.split(",")
                    .mapNotNull { it.toIntOrNull() }
                    .toIntArray()
                if (gains.isNotEmpty()) {
                    repository.saveMiSoundEqGains(gains)
                }
            }
            if (intent.hasExtra(EXTRA_MISOUND_HIFI)) {
                repository.saveMiSoundHifi(
                    intent.getBooleanExtra(EXTRA_MISOUND_HIFI, false)
                )
            }
            if (intent.hasExtra(EXTRA_MISOUND_HEADSET_TYPE)) {
                repository.saveMiSoundHeadsetType(
                    intent.getIntExtra(EXTRA_MISOUND_HEADSET_TYPE, 5)
                )
            }
            if (intent.hasExtra(EXTRA_MISOUND_EARS_ENABLED)) {
                repository.saveMiSoundEarsEnabled(
                    intent.getBooleanExtra(EXTRA_MISOUND_EARS_ENABLED, false)
                )
            }
            if (intent.hasExtra(EXTRA_MISOUND_EARS_EXAMPLE)) {
                repository.saveMiSoundEarsExample(
                    intent.getIntExtra(EXTRA_MISOUND_EARS_EXAMPLE, 0)
                )
            }
            intent.getStringExtra(EXTRA_MISOUND_EARS_LEFT_GAINS)?.let { stored ->
                val gains = stored.split(",")
                    .mapNotNull { it.toIntOrNull() }
                    .toIntArray()
                if (gains.isNotEmpty()) {
                    repository.saveMiSoundEarsLeftGains(gains)
                }
            }
            intent.getStringExtra(EXTRA_MISOUND_EARS_RIGHT_GAINS)?.let { stored ->
                val gains = stored.split(",")
                    .mapNotNull { it.toIntOrNull() }
                    .toIntArray()
                if (gains.isNotEmpty()) {
                    repository.saveMiSoundEarsRightGains(gains)
                }
            }
        }
        try {
            repository.applySavedState()
        } catch (e: Exception) {
            // A vendor effect may reject a parameter while audio routing is
            // changing. Keep the service alive and let the next route/start
            // event retry instead of crashing the application process.
            Log.e(TAG, "Unable to apply audio state", e)
        }
        return START_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        if (isDeviceStateMemoryEnabled) {
            previousActiveDevice?.let { device ->
                val key = deviceStateManager.deviceKey(device)
                deviceStateManager.saveSnapshot(key, repository)
            }
        }
        audioManager.unregisterAudioDeviceCallback(audioDeviceCallback)
        audioManager.unregisterAudioPlaybackCallback(playbackCallback)
        handler.removeCallbacksAndMessages(null)
        Log.d(TAG, "Dolby effect service destroyed")
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val TAG = "DolbyEffectService"

        private val ATTRIBUTES_MEDIA = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()

        fun start(context: Context) {
            val intent = Intent(context, DolbyEffectService::class.java)
            context.startService(intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, DolbyEffectService::class.java)
            context.stopService(intent)
        }

        fun setAudioMode(context: Context, mode: AudioMode) {
            val intent = Intent(context, DolbyEffectService::class.java)
                .setAction(ACTION_SET_AUDIO_MODE)
                .putExtra(EXTRA_AUDIO_MODE, mode.name)
            context.startService(intent)
        }

        fun setMiSoundScenario(context: Context, scenario: MiSoundScenario) {
            val intent = Intent(context, DolbyEffectService::class.java)
                .setAction(ACTION_SET_MISOUND_SCENARIO)
                .putExtra(EXTRA_MISOUND_SCENARIO, scenario.value)
            context.startService(intent)
        }

        fun setMasterEnabled(context: Context, enabled: Boolean) {
            val intent = Intent(context, DolbyEffectService::class.java)
                .setAction(ACTION_SET_MASTER_ENABLE)
                .putExtra(EXTRA_MASTER_ENABLE, enabled)
            context.startService(intent)
        }

        fun setMiSound3dSurround(context: Context, enabled: Boolean) {
            val intent = Intent(context, DolbyEffectService::class.java)
                .setAction(ACTION_SET_MISOUND_OPTIONS)
                .putExtra(EXTRA_MISOUND_3D_SURROUND, enabled)
            context.startService(intent)
        }

        fun setMiSoundSurroundLevel(context: Context, level: Int) {
            val intent = Intent(context, DolbyEffectService::class.java)
                .setAction(ACTION_SET_MISOUND_OPTIONS)
                .putExtra(EXTRA_MISOUND_SURROUND_LEVEL, level)
            context.startService(intent)
        }

        fun setMiSoundEqGains(context: Context, gains: IntArray) {
            val intent = Intent(context, DolbyEffectService::class.java)
                .setAction(ACTION_SET_MISOUND_OPTIONS)
                .putExtra(EXTRA_MISOUND_EQ_GAINS, gains.joinToString(","))
            context.startService(intent)
        }

        fun setMiSoundHifi(context: Context, enabled: Boolean) {
            val intent = Intent(context, DolbyEffectService::class.java)
                .setAction(ACTION_SET_MISOUND_OPTIONS)
                .putExtra(EXTRA_MISOUND_HIFI, enabled)
            context.startService(intent)
        }

        fun setMiSoundHeadsetType(context: Context, type: Int) {
            val intent = Intent(context, DolbyEffectService::class.java)
                .setAction(ACTION_SET_MISOUND_OPTIONS)
                .putExtra(EXTRA_MISOUND_HEADSET_TYPE, type)
            context.startService(intent)
        }

        fun setMiSoundEarsEnabled(context: Context, enabled: Boolean) {
            val intent = Intent(context, DolbyEffectService::class.java)
                .setAction(ACTION_SET_MISOUND_OPTIONS)
                .putExtra(EXTRA_MISOUND_EARS_ENABLED, enabled)
            context.startService(intent)
        }

        fun setMiSoundEarsExample(context: Context, example: Int) {
            val intent = Intent(context, DolbyEffectService::class.java)
                .setAction(ACTION_SET_MISOUND_OPTIONS)
                .putExtra(EXTRA_MISOUND_EARS_EXAMPLE, example)
            context.startService(intent)
        }

        fun setMiSoundEarsGains(context: Context, left: Boolean, gains: IntArray) {
            val intent = Intent(context, DolbyEffectService::class.java)
                .setAction(ACTION_SET_MISOUND_OPTIONS)
                .putExtra(
                    if (left) EXTRA_MISOUND_EARS_LEFT_GAINS else EXTRA_MISOUND_EARS_RIGHT_GAINS,
                    gains.joinToString(",")
                )
            context.startService(intent)
        }

        fun setMiSoundVocalLevel(context: Context, level: Int) {
            val intent = Intent(context, DolbyEffectService::class.java)
                .setAction(ACTION_SET_MISOUND_OPTIONS)
                .putExtra(EXTRA_MISOUND_VOCAL_LEVEL, level)
            context.startService(intent)
        }

        private const val ACTION_SET_AUDIO_MODE =
            "org.lunaris.dolby.action.SET_AUDIO_MODE"
        private const val EXTRA_AUDIO_MODE = "audio_mode"
        private const val ACTION_SET_MISOUND_SCENARIO =
            "org.lunaris.dolby.action.SET_MISOUND_SCENARIO"
        private const val EXTRA_MISOUND_SCENARIO = "misound_scenario"
        private const val ACTION_SET_MASTER_ENABLE =
            "org.lunaris.dolby.action.SET_MASTER_ENABLE"
        private const val EXTRA_MASTER_ENABLE = "master_enable"
        private const val ACTION_SET_MISOUND_OPTIONS =
            "org.lunaris.dolby.action.SET_MISOUND_OPTIONS"
        private const val EXTRA_MISOUND_3D_SURROUND = "misound_3d_surround"
        private const val EXTRA_MISOUND_SURROUND_LEVEL = "misound_surround_level"
        private const val EXTRA_MISOUND_VOCAL_LEVEL = "misound_vocal_level"
        private const val EXTRA_MISOUND_EQ_GAINS = "misound_eq_gains"
        private const val EXTRA_MISOUND_HIFI = "misound_hifi"
        private const val EXTRA_MISOUND_HEADSET_TYPE = "misound_headset_type"
        private const val EXTRA_MISOUND_EARS_ENABLED = "misound_ears_enabled"
        private const val EXTRA_MISOUND_EARS_EXAMPLE = "misound_ears_example"
        private const val EXTRA_MISOUND_EARS_LEFT_GAINS = "misound_ears_left_gains"
        private const val EXTRA_MISOUND_EARS_RIGHT_GAINS = "misound_ears_right_gains"
    }
}
