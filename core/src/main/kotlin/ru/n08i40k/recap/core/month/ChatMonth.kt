package ru.n08i40k.recap.core.month

import ru.n08i40k.recap.core.history.Coverage
import java.time.LocalDate
import java.time.ZoneId

enum class CounterKind(val limit: Int) {
    MY_WORDS(1000),
    PEER_WORDS(300),
    MY_PHRASES(300),
    MY_EMOJIS(200),
    MY_STICKERS(100),
    MY_STICKER_SETS(50),
    MY_REACTIONS(50),
    RECEIVED_REACTIONS(50),
    MY_EFFECTS(20),
    MY_DOMAINS(100),
    MY_PERFORMERS(100),
    FORWARD_SOURCES(100),
}

data class TermCount(
    val term: String,
    val count: Int,
    // бит на каждый день месяца, в который термин встречался
    val days: Int,
)

data class MessageRef(
    val dialogId: Long,
    val messageId: Int,
    val value: Int,
)

class ChatMonth(
    val month: Int,
    val coverage: Coverage,
    val isHistoryStart: Boolean,
    val trace: ActivityTrace,
    val othersByDay: IntArray,
    val counters: Map<CounterKind, List<TermCount>>,
    val vocabulary: LongArray,
    val cyrillicLetters: Int,
    val latinLetters: Int,
    val longestMessage: MessageRef?,
    val mostReactedMessage: MessageRef?,
)

fun monthOf(year: Int, monthValue: Int): Int =
    year * 12 + monthValue - 1

fun startOfMonth(month: Int, zone: ZoneId): Int =
    LocalDate.of(month / 12, month % 12 + 1, 1)
        .atStartOfDay(zone)
        .toEpochSecond()
        .toInt()
