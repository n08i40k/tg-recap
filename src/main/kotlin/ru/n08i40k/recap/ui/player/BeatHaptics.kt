package ru.n08i40k.recap.ui.player

import android.content.Context
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import ru.n08i40k.recap.ui.card.HapticBeat

internal class BeatHaptics(context: Context) {
    private companion object {
        const val TICK_MS = 10L
        const val WEAKEST_TICK = 40
        const val STRONGEST_TICK = 230

        val BURST_TIMINGS = longArrayOf(0, 45, 25, 35, 25, 30, 30, 25, 35, 20)
        val BURST_AMPLITUDES = intArrayOf(0, 255, 0, 190, 0, 130, 0, 80, 0, 40)
    }

    @Suppress("DEPRECATION")
    private val vibrator = (context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator)
        ?.takeIf { it.hasVibrator() }
        ?.takeIf {
            Settings.System.getInt(
                context.contentResolver,
                Settings.System.HAPTIC_FEEDBACK_ENABLED,
                1
            ) != 0
        }

    fun play(beat: HapticBeat) {
        val vibrator = vibrator
            ?: return

        val effect = when {
            !vibrator.hasAmplitudeControl() ->
                VibrationEffect.createOneShot(TICK_MS, VibrationEffect.DEFAULT_AMPLITUDE)

            beat.isBurst -> VibrationEffect.createWaveform(BURST_TIMINGS, BURST_AMPLITUDES, -1)

            else -> VibrationEffect.createOneShot(
                TICK_MS,
                (WEAKEST_TICK + (STRONGEST_TICK - WEAKEST_TICK) * beat.strength).toInt()
            )
        }

        vibrator.vibrate(effect)
    }

    fun cancel() {
        vibrator?.cancel()
    }
}
