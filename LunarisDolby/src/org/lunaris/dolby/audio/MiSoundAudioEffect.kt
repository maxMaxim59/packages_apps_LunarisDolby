/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lunaris.dolby.audio

import android.media.audiofx.AudioEffect
import android.util.Log
import org.lunaris.dolby.domain.models.MiSoundScenario
import java.util.Locale
import java.util.UUID

/**
 * Wrapper for the vendor MiSound effect.
 *
 * The blob does not take scenarios through AudioEffect.command(): in
 * libmisoundfx.so the command jump table (MiSound_command) treats command
 * 10 as a no-op. Scenarios are selected with setParameter() instead:
 *
 *  - 25 = native effect enable (paired with the framework enable state)
 *  - 15 = scenario (1 music, 2 movie/video, 3 vocal, 4 smart/auto)
 *  - 3  = mode (0 music, 1 movie)
 *  - 4  = music on/off, 5 = movie on/off (consulted by MiSound_updateState)
 *
 * Parameter ids/values match HyperOS' android.media.audiofx.MiSound.
 */
class MiSoundAudioEffect(priority: Int, audioSession: Int) : AudioEffect(
    EFFECT_TYPE_NULL,
    EFFECT_TYPE_MISOUND,
    priority,
    audioSession
) {
    /**
     * Keep the framework enable state and the blob's own enable flag in
     * sync. On blobs without parameter 25 this is a harmless no-op (the
     * parameter dispatch returns success) and the framework
     * EFFECT_CMD_ENABLE path drives processing, as before.
     */
    override fun setEnabled(enabled: Boolean): Int {
        if (!enabled) {
            var failure: RuntimeException? = null
            try {
                checkStatus(super.setEnabled(false))
            } catch (e: RuntimeException) {
                failure = e
            }
            try {
                checkStatus(setParameter(PARAM_ENABLE, 0))
            } catch (e: RuntimeException) {
                if (failure == null) {
                    failure = e
                } else if (failure !== e) {
                    failure.addSuppressed(e)
                }
            }
            failure?.let { throw it }
            return SUCCESS
        }

        checkStatus(setParameter(PARAM_ENABLE, 1))
        val status = try {
            super.setEnabled(true)
        } catch (e: RuntimeException) {
            try {
                checkStatus(setParameter(PARAM_ENABLE, 0))
            } catch (_: RuntimeException) {
            }
            throw e
        }
        if (status != SUCCESS) {
            try {
                checkStatus(setParameter(PARAM_ENABLE, 0))
            } catch (_: RuntimeException) {
            }
            throw IllegalStateException("Framework MiSound enable failed: $status")
        }
        return SUCCESS
    }

    /** Applies a scenario through the blob's real parameter protocol. */
    fun applyScenario(scenario: MiSoundScenario): Boolean {
        var ok = true
        ok = setIntParam(PARAM_SCENARIO, scenario.nativeScenario) && ok
        ok = setIntParam(PARAM_MODE, scenario.mode) && ok
        ok = setIntParam(PARAM_MUSIC, if (scenario.music) 1 else 0) && ok
        ok = setIntParam(PARAM_MOVIE, if (scenario.movie) 1 else 0) && ok
        Log.i(TAG, "MiSound scenario ${scenario.name} applied=$ok")
        return ok
    }

    /**
     * Applies the movie/surround options the blob exposes as direct
     * parameters: 20 = 3D surround on/off, 16 = surround level,
     * 17 = vocal level (both 0..100 in the Xiaomi client).
     */
    fun applySurroundSettings(
        surround3d: Boolean,
        surroundLevel: Int,
        vocalLevel: Int
    ): Boolean {
        var ok = true
        ok = setIntParam(PARAM_3D_SURROUND, if (surround3d) 1 else 0) && ok
        ok = setIntParam(PARAM_SURROUND_LEVEL, surroundLevel.coerceIn(0, 100)) && ok
        ok = setIntParam(PARAM_VOCAL_LEVEL, vocalLevel.coerceIn(0, 100)) && ok
        Log.i(
            TAG,
            "MiSound surround applied=$ok 3d=$surround3d level=$surroundLevel vocal=$vocalLevel"
        )
        return ok
    }

    /**
     * Applies the 6-band EQ (tenths of dB). This blob's EQ_LEVEL handler
     * takes bands 1..6 with the gain as an ASCII float string, e.g. "-1.5".
     */
    fun applyEqGains(gainsTenths: IntArray): Boolean {
        var ok = true
        for (index in gainsTenths.indices.take(6)) {
            val db = gainsTenths[index] / 10f
            ok = setEqBand(index + 1, db) && ok
        }
        Log.i(TAG, "MiSound EQ applied=$ok gains=${gainsTenths.toList()}")
        return ok
    }

    private fun setEqBand(band: Int, gainDb: Float, paramId: Int = PARAM_EQ_LEVEL): Boolean {
        return try {
            val value = String.format(Locale.US, "%.1f", gainDb) + "\u0000"
            checkStatus(
                setParameter(
                    intArrayOf(paramId, band),
                    value.toByteArray(Charsets.US_ASCII)
                )
            )
            true
        } catch (e: RuntimeException) {
            Log.w(TAG, "setParameter(EQ band $band, $gainDb) failed: ${e.message}")
            false
        }
    }

    /** Ears-compensation EQ for one ear (bands 1..6, tenths of dB). */
    fun applyEarsEqGains(gainsTenths: IntArray, left: Boolean): Boolean {
        val paramId = if (left) PARAM_EARS_EQ_LEFT else PARAM_EARS_EQ_RIGHT
        var ok = true
        for (index in gainsTenths.indices.take(6)) {
            ok = setEqBand(index + 1, gainsTenths[index] / 10f, paramId) && ok
        }
        Log.i(TAG, "MiSound ears EQ applied=$ok left=$left gains=${gainsTenths.toList()}")
        return ok
    }

    fun setHifiEnabled(enabled: Boolean): Boolean =
        setIntParam(PARAM_HIFI_MODE, if (enabled) 1 else 0)

    fun setHeadsetType(type: Int): Boolean =
        setIntParam(PARAM_HEADSET_TYPE, type.coerceIn(0, 255))

    fun setEarsCompensationEnabled(enabled: Boolean): Boolean =
        setIntParam(PARAM_EARS_COMPENSATION_ENABLE, if (enabled) 1 else 0)

    fun setEarsExample(example: Int): Boolean =
        setIntParam(PARAM_EARS_EXAMPLE, example.coerceIn(0, 3))

    private fun setIntParam(paramId: Int, value: Int): Boolean {
        return try {
            checkStatus(setParameter(paramId, value))
            true
        } catch (e: RuntimeException) {
            Log.w(TAG, "setParameter($paramId, $value) failed: ${e.message}")
            false
        }
    }

    companion object {
        private const val TAG = "MiSoundAudioEffect"

        private const val PARAM_ENABLE = 25
        private const val PARAM_MODE = 3
        private const val PARAM_MUSIC = 4
        private const val PARAM_MOVIE = 5
        private const val PARAM_SCENARIO = 15
        private const val PARAM_SURROUND_LEVEL = 16
        private const val PARAM_VOCAL_LEVEL = 17
        private const val PARAM_3D_SURROUND = 20
        private const val PARAM_HEADSET_TYPE = 1
        private const val PARAM_EQ_LEVEL = 2
        private const val PARAM_HIFI_MODE = 8
        private const val PARAM_EARS_COMPENSATION_ENABLE = 9
        private const val PARAM_EARS_EXAMPLE = 14
        private const val PARAM_EARS_EQ_LEFT = 10
        private const val PARAM_EARS_EQ_RIGHT = 11

        private val EFFECT_TYPE_MISOUND =
            UUID.fromString("5b8e36a5-144a-4c38-b1d7-0002a5d5c51b")
    }
}
