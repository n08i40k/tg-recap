package ru.n08i40k.recap.ui.card

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

internal object LetterMotions {
    private fun entrance(index: Int, time: Float, start: Float = 0.05f, step: Float = 0.035f): Float =
        Easing.outCubic(Span(start + index * step, 0.4f).at(time))

    fun knockedBy(charge: Charge) = LetterMotion { index, _, time ->
        val progress = entrance(index, time)
        val kick = charge.kickAt(time)

        alpha = progress
        y = (1 - progress) * 26f - kick * 60f * (0.4f + scatter(index))
        rotation = kick * 90f * (scatter(index + 30) - 0.5f)
    }

    val typed = LetterMotion { index, _, time ->
        val seconds = time - 0.1f - index * 0.07f

        alpha = if (seconds > 0f) 1f else 0f
        tint = 1 - seconds * 3
        scaleY = 1 + 0.25f * exp(-12 * seconds.coerceAtLeast(0f))
    }

    val swept = LetterMotion { index, count, time ->
        val angle = 1 - Span(0.05f + index * 0.045f, 0.5f).at(time)

        rotation = -80f * Easing.smooth(angle)
        alpha = 1 - angle

        val hand = time * 0.45f % 1.6f * count

        tint = 1 - abs(hand - index) / 1.6f
    }

    val litUp = LetterMotion { index, count, time ->
        val order = index * 7 % count
        val seconds = time - 0.1f - order * 0.06f

        alpha = if (seconds > 0f) 1f else 0.16f
        tint = 1 - seconds * 1.6f
    }

    val stacked = LetterMotion { index, _, time ->
        val fall = Span(0.05f + index * 0.05f, 0.22f).at(time)
        val landed = time - 0.27f - index * 0.05f
        val squash = if (landed > 0) 0.35f * exp(-9 * landed) * cos(24 * landed) else 0f

        alpha = fall * 3
        y = -90f * (1 - fall * fall)
        scaleY = 1 - squash
        scaleX = 1 + squash * 0.6f
    }

    val hung = LetterMotion { index, _, time ->
        val seconds = time - 0.05f - index * 0.05f

        alpha = seconds * 6

        if (seconds > 0f) {
            val swing = 38f * exp(-1.9f * seconds) * cos(7.5f * seconds)

            rotation = if (index % 2 == 0) swing else -swing
            y = -6f * exp(-3f * seconds)
        }
    }

    val dozing = LetterMotion { index, count, time ->
        val progress = entrance(index, time)
        val sleep = Span(1.2f + index * 0.16f, 1.1f).at(time).let(Easing::smooth)
        val depth = sleep * (index + 1f) / count

        alpha = progress * (1 - 0.45f * depth)
        y = (1 - progress) * 20f + 5f * depth + depth * 1.6f * sin(time * 1.7f - index * 0.35f)
        rotation = 9f * depth * if (index % 3 == 1) -0.7f else 1f
    }

    val rushed = LetterMotion { index, _, time ->
        val seconds = time - 0.02f - index * 0.02f
        val arrival = springAt(seconds, damping = 9f, frequency = 13f)

        alpha = seconds * 8
        x = 260f * (1 - arrival)
        scaleX = 1 + 0.5f * abs(1 - arrival)
    }

    val hopping = LetterMotion { index, _, time ->
        val progress = entrance(index, time)
        val beat = (time * 1.1f - index * 0.09f) % 2.2f
        val jump = if (beat in 0f..0.5f) sin(beat / 0.5f * PI.toFloat()) else 0f

        alpha = progress
        y = (1 - progress) * 30f - jump * 11f
        rotation = jump * if (index % 2 == 0) 7f else -7f
    }

    fun blastedAt(moment: Float) = LetterMotion { index, count, time ->
        val progress = entrance(index, time)
        val seconds = time - moment
        val side = (index + 0.5f) / count - 0.5f

        alpha = progress
        y = (1 - progress) * 26f

        if (seconds > 0f) {
            val push = exp(-3.4f * seconds) * sin(11f * seconds)

            x = side * 46f * push
            y -= (14f + 20f * scatter(index)) * push
            rotation = side * 60f * push
        }
    }

    val squeezed = LetterMotion { index, _, time ->
        val width = springAt(time - 0.1f - index * 0.06f, damping = 7f, frequency = 14f)

        scaleX = width.coerceAtLeast(0f)
        alpha = width * 3
    }

    val sounding = LetterMotion { index, _, time ->
        val progress = entrance(index, time)
        val calm = 1 - Span(3.6f, 1.2f).at(time) * 0.75f

        alpha = progress
        scaleY = progress * (1 + 0.42f * noise(index * 1.7f + time * 8f) * calm)
    }

    val ringing = LetterMotion { index, _, time ->
        val progress = entrance(index, time)
        val cycle = time % 2.4f
        val ring = if (cycle < 0.9f) sin(cycle / 0.9f * PI.toFloat()) else 0f

        alpha = progress
        y = (1 - progress) * 20f + ring * 1.6f * sin(time * 61f + index)
        rotation = ring * 7f * sin(time * 52f + index * 0.9f)
    }

    val poured = LetterMotion { index, _, time ->
        alpha = entrance(index, time, step = 0.01f)
        fill = Easing.smooth(Span(0.35f + index * 0.09f, 1.3f).at(time))
        tint = 0.0f
    }

    val flown = LetterMotion { index, _, time ->
        val flight = Easing.outCubic(Span(0.05f + index * 0.05f, 0.75f).at(time))

        alpha = flight * 2
        x = -150f * (1 - flight)
        y = -70f * sin(flight * PI.toFloat())
        rotation = -50f * (1 - flight)
    }

    val craned = LetterMotion { index, _, time ->
        val lowering = Easing.inOut(Span(0.05f + index * 0.045f, 0.5f).at(time))
        val released = time - 0.6f - index * 0.045f

        alpha = lowering * 3
        y = -70f * (1 - lowering) + if (released > 0) 5f * exp(-7 * released) * sin(26 * released) else 0f
        rotation = 9f * (1 - lowering) * sin(time * 9f + index)
    }

    val risen = LetterMotion { index, _, time ->
        val progress = entrance(index, time, step = 0.045f)

        alpha = progress
        y = (1 - progress) * 46f
        scaleY = lerp(1.7f, 1f, progress)
    }
}
