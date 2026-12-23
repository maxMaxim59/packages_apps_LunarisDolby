/*
 * Copyright (C) 2024-2025 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lunaris.dolby.domain.models

enum class BandMode(val value: String, val displayName: String, val bandCount: Int) {
    TEN_BAND("10", "10 Bands", 10),
    FIFTEEN_BAND("15", "15 Bands", 15),
    TWENTY_BAND("20", "20 Bands", 20);
    
    companion object {
        fun fromValue(value: String): BandMode {
            return values().find { it.value == value } ?: TEN_BAND
        }
    }
}

enum class AudioMode {
    DOLBY,
    MISOUND
}

/**
 * Xiaomi Sound scenarios understood by libmisoundfx.
 *
 * [value] is the persisted preference index; [nativeScenario] is the value
 * sent to the vendor blob via MISOUND_PARAM_SCENARIO (15):
 * 1 = music, 2 = movie/video, 4 = smart/auto. There is no native "game"
 * scenario in this blob, so the third tile maps to Smart instead.
 * [mode]/[music]/[movie] mirror the legacy MODE (3), MUSIC (4) and
 * MOVIE (5) parameters the blob still consults in MiSound_updateState.
 */
enum class MiSoundScenario(
    val value: Int,
    val nativeScenario: Int,
    val mode: Int,
    val music: Boolean,
    val movie: Boolean
) {
    MUSIC(0, nativeScenario = 1, mode = 0, music = true, movie = false),
    MOVIE(1, nativeScenario = 2, mode = 1, music = false, movie = true),
    SMART(2, nativeScenario = 4, mode = 0, music = true, movie = false);

    companion object {
        fun fromValue(value: Int): MiSoundScenario =
            values().firstOrNull { it.value == value } ?: MUSIC
    }
}

data class DolbyProfile(
    val id: Int,
    val nameResId: Int
)

data class DolbySettings(
    val enabled: Boolean = true,
    val masterEnabled: Boolean = true,
    val audioMode: AudioMode = AudioMode.DOLBY,
    val miSoundScenario: MiSoundScenario = MiSoundScenario.MUSIC,
    val miSound3dSurround: Boolean = false,
    val miSoundSurroundLevel: Int = 0,
    val miSoundVocalLevel: Int = 0,
    val miSoundEqGains: List<Int> = List(6) { 0 },
    val miSoundHifi: Boolean = false,
    val miSoundHeadsetType: Int = 5,
    val miSoundEarsEnabled: Boolean = false,
    val miSoundEarsExample: Int = 0,
    val miSoundEarsLeftGains: List<Int> = List(6) { 0 },
    val miSoundEarsRightGains: List<Int> = List(6) { 0 },
    val currentProfile: Int = 0,
    val bassEnhancerEnabled: Boolean = false,
    val volumeLevelerEnabled: Boolean = false,
    val bandMode: BandMode = BandMode.TEN_BAND
)

data class ProfileSettings(
    val profile: Int,
    val ieqPreset: Int = 0,
    val headphoneVirtualizerEnabled: Boolean = false,
    val speakerVirtualizerEnabled: Boolean = false,
    val stereoWideningAmount: Int = 32,
    val dialogueEnhancerEnabled: Boolean = false,
    val dialogueEnhancerAmount: Int = 6,
    val bassLevel: Int = 0,
    val midLevel: Int = 0,
    val trebleLevel: Int = 0,
    val bassCurve: Int = 0
)

data class EqualizerPreset(
    val name: String,
    val bandGains: List<BandGain>,
    val isUserDefined: Boolean = false,
    val isCustom: Boolean = false,
    val bandMode: BandMode = BandMode.TEN_BAND
)

data class BandGain(
    val frequency: Int,
    val gain: Int = 0
)

sealed class DolbyUiState {
    object Loading : DolbyUiState()
    data class Success(
        val settings: DolbySettings,
        val profileSettings: ProfileSettings,
        val currentPresetName: String,
        val isOnSpeaker: Boolean
    ) : DolbyUiState()
    data class Error(val message: String) : DolbyUiState()
}

sealed class EqualizerUiState {
    object Loading : EqualizerUiState()
    data class Success(
        val presets: List<EqualizerPreset>,
        val currentPreset: EqualizerPreset,
        val bandGains: List<BandGain>,
        val bandMode: BandMode
    ) : EqualizerUiState()
    data class Error(val message: String) : EqualizerUiState()
}
