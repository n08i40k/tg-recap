package ru.n08i40k.recap.ui.card

import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

internal class HapticBeat(
    val time: Float,
    val strength: Float,
    val isBurst: Boolean = false,
)

internal class Charge(
    private val start: Float,
    private val duration: Float
) {
    private companion object {
        const val FIRST_INTERVAL = 0.27f
        const val LAST_INTERVAL = 0.075f

        const val KICK_DECAY = 13f
        const val WEAK_KICK = 0.05f
        const val STRONG_KICK = 0.13f
    }

    val end = start + duration

    val beats: List<HapticBeat> = buildList {
        var time = start

        while (time < end - LAST_INTERVAL / 2) {
            val progress = (time - start) / duration

            add(HapticBeat(time, progress))
            time += lerp(FIRST_INTERVAL, LAST_INTERVAL, Easing.smooth(progress))
        }

        add(HapticBeat(end, 1f, isBurst = true))
    }

    fun progressAt(time: Float): Float =
        ((time - start) / duration).coerceIn(0f, 1f)

    fun kickAt(time: Float): Float {
        val beat = beats.lastOrNull { !it.isBurst && it.time <= time }
            ?: return 0f

        return lerp(WEAK_KICK, STRONG_KICK, beat.strength) * exp(-KICK_DECAY * (time - beat.time))
    }
}

internal fun springAt(seconds: Float, damping: Float = 7f, frequency: Float = 15f): Float =
    if (seconds <= 0f)
        0f
    else
        1 - exp(-damping * seconds) * cos(frequency * seconds)

internal fun noise(x: Float): Float =
    (sin(x) + 0.6f * sin(x * 1.73f + 1.1f) + 0.3f * sin(x * 2.91f + 2.3f)) / 1.9f