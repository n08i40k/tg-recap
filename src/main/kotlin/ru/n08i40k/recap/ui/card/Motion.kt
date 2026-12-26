package ru.n08i40k.recap.ui.card

import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin

internal class Span(
    private val start: Float,
    private val duration: Float
) {
    fun at(time: Float): Float =
        ((time - start) / duration).coerceIn(0f, 1f)
}

internal object Easing {
    fun smooth(x: Float): Float =
        x * x * (3 - 2 * x)

    fun outCubic(x: Float): Float =
        1 - (1 - x).pow(3)

    fun inOut(x: Float): Float =
        if (x < 0.5f)
            4 * x * x * x
        else
            1 - (2 - 2 * x).pow(3) / 2
}

internal fun lerp(from: Float, to: Float, progress: Float): Float =
    from + (to - from) * progress

internal fun mix(from: Int, to: Int, progress: Float): Int {
    fun channel(shift: Int): Int {
        val start = from shr shift and 0xFF
        val end = to shr shift and 0xFF

        return lerp(start.toFloat(), end.toFloat(), progress).toInt() shl shift
    }

    return 0xFF shl 24 or channel(16) or channel(8) or channel(0)
}

// одно и то же число для одного и того же номера в каждом кадре
internal fun scatter(index: Int): Float {
    val value = sin(index * 127.1f + 11.7f) * 43758.547f

    return value - floor(value)
}

internal fun withAlpha(color: Int, alpha: Float): Int =
    color and 0xFFFFFF or ((alpha.coerceIn(0f, 1f) * 255).toInt() shl 24)