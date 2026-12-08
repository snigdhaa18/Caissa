package com.chessvision.ai.utils

import android.media.AudioManager
import android.media.ToneGenerator

class SoundFeedbackManager {
    private var toneGenerator: ToneGenerator? = null

    fun playMoveTone(enabled: Boolean) {
        if (!enabled) return
        runCatching {
            val gen = toneGenerator ?: ToneGenerator(AudioManager.STREAM_NOTIFICATION, 55).also {
                toneGenerator = it
            }
            gen.startTone(ToneGenerator.TONE_PROP_BEEP, 70)
        }
    }

    fun playAnalysisDoneTone(enabled: Boolean) {
        if (!enabled) return
        runCatching {
            val gen = toneGenerator ?: ToneGenerator(AudioManager.STREAM_NOTIFICATION, 60).also {
                toneGenerator = it
            }
            gen.startTone(ToneGenerator.TONE_PROP_ACK, 110)
        }
    }

    fun release() {
        runCatching { toneGenerator?.release() }
        toneGenerator = null
    }
}
