package ru.n08i40k.recap.ui.card

import kotlin.random.Random

internal class Phrasing private constructor(private val turn: Int) {
    companion object {
        private var nextTurn = Random.nextInt(1000)

        fun next(): Phrasing =
            Phrasing(nextTurn++)
    }

    fun pick(key: String, options: List<String>): String =
        options[Math.floorMod(turn + key.hashCode(), options.size)]

    fun pick(key: String, phrases: String): String =
        pick(key, phrases.split('|'))
}
