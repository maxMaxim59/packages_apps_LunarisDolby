/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lunaris.dolby.audio

import android.media.audiofx.AudioEffect
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID

/**
 * Minimal wrapper for the vendor MiSound effect.
 *
 * MiSound's parameter protocol is vendor-specific and is intentionally not
 * exposed here yet. This wrapper only creates and enables the effect so the
 * vendor implementation can participate in the global output session.
 */
class MiSoundAudioEffect(priority: Int, audioSession: Int) : AudioEffect(
    EFFECT_TYPE_NULL,
    EFFECT_TYPE_MISOUND,
    priority,
    audioSession
) {
    /**
     * MiSound consumes Android's standard SET_AUDIO_MODE effect command.
     * The vendor blob maps MUSIC/MOVIE/GAME to its scenario state.
     */
    fun setScenario(scenario: Int): Boolean {
        return try {
            val reply = ByteArray(4)
            command(EFFECT_CMD_SET_AUDIO_MODE, intBytes(scenario), reply) >= 0
        } catch (_: Exception) {
            false
        }
    }

    companion object {
        private const val EFFECT_CMD_SET_AUDIO_MODE = 10

        private val EFFECT_TYPE_MISOUND =
            UUID.fromString("5b8e36a5-144a-4c38-b1d7-0002a5d5c51b")

        private fun intBytes(value: Int): ByteArray =
            ByteBuffer.allocate(4)
                .order(ByteOrder.nativeOrder())
                .putInt(value)
                .array()
    }
}
