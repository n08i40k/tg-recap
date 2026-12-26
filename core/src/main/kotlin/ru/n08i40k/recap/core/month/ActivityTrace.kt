package ru.n08i40k.recap.core.month

import ru.n08i40k.recap.core.message.MessageKind

object TraceFlag {
    const val KIND_MASK = 0b11111

    const val MINE = 1 shl 5
    const val SCHEDULED = 1 shl 6
    const val EDITED = 1 shl 7
    const val FORWARDED = 1 shl 8
    const val MISSED_CALL = 1 shl 9
    const val LAUGH = 1 shl 10
    const val PROFANE = 1 shl 11
    const val SHOUTING = 1 shl 12
    const val QUESTION = 1 shl 13
    const val ALBUM_PART = 1 shl 14
}

class ActivityTrace(
    val dates: IntArray,
    val flags: IntArray,
    val chars: IntArray,
    val words: IntArray,
    val durations: IntArray,
) {
    val size: Int
        get() = dates.size

    fun has(index: Int, flag: Int): Boolean =
        flags[index] and flag != 0

    fun kind(index: Int): MessageKind =
        MessageKind.entries[flags[index] and TraceFlag.KIND_MASK]
}
