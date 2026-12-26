package ru.n08i40k.recap.core.text

import java.util.TreeSet
import kotlin.math.roundToInt

class VocabularySketch(hashes: LongArray = LongArray(0)) {
    companion object {
        const val CAPACITY = 512

        private const val FNV_OFFSET = -0x340d631b7bdddcdbL
        private const val FNV_PRIME = 0x100000001b3L
    }

    private val smallest = TreeSet<Long>().apply { hashes.forEach(::add) }

    fun add(word: String) = addHash(hash(word))

    fun merge(hashes: LongArray) = hashes.forEach(::addHash)

    fun toHashes(): LongArray = smallest.toLongArray()

    fun estimate(): Int {
        if (smallest.size < CAPACITY)
            return smallest.size

        val fraction = smallest.last().toDouble() / Long.MAX_VALUE

        return ((CAPACITY - 1) / fraction).roundToInt()
    }

    private fun addHash(hash: Long) {
        if (smallest.size == CAPACITY && hash >= smallest.last())
            return

        smallest.add(hash)

        if (smallest.size > CAPACITY)
            smallest.pollLast()
    }

    private fun hash(word: String): Long {
        var hash = FNV_OFFSET

        for (byte in word.toByteArray())
            hash = (hash xor (byte.toLong() and 0xFF)) * FNV_PRIME

        hash = (hash xor (hash ushr 33)) * -0xae502812aa7333L
        hash = (hash xor (hash ushr 33)) * -0x3b314601e57a13adL

        return (hash xor (hash ushr 33)) and Long.MAX_VALUE
    }
}