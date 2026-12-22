/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lunaris.dolby.audio

import android.media.audiofx.AudioEffect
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
    companion object {
        private val EFFECT_TYPE_MISOUND =
            UUID.fromString("5b8e36a5-144a-4c38-b1d7-0002a5d5c51b")
    }
}
