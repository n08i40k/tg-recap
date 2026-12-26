package ru.n08i40k.recap.core.month

import ru.n08i40k.recap.core.history.Coverage
import ru.n08i40k.recap.core.message.MessageFact
import ru.n08i40k.recap.core.message.MessageKind
import ru.n08i40k.recap.core.text.Links
import ru.n08i40k.recap.core.text.MessageTone
import ru.n08i40k.recap.core.text.StopWords
import ru.n08i40k.recap.core.text.Tokenizer
import ru.n08i40k.recap.core.text.VocabularySketch

internal class ChatMonthBuilder(
    private val month: Int,
    private val keepsOthersTrace: Boolean,
    private val tone: MessageTone
) {
    private companion object {
        const val MIN_WORD_LENGTH = 3
        const val MAX_PHRASE_WORDS = 3

        val UNCOUNTED_KINDS = setOf(
            MessageKind.GROUP_CALL,
            MessageKind.JOIN,
            MessageKind.LEAVE,
            MessageKind.SERVICE
        )
    }

    private class Entry(
        val id: Int,
        val date: Int,
        val albumId: Long,
        val flags: Int,
        val chars: Int,
        val words: Int,
        val duration: Int
    )

    private class MutableTerm(
        var count: Int = 0,
        var days: Int = 0
    )

    private val entries = ArrayList<Entry>()
    private val othersByDay = IntArray(31)
    private val othersAlbumIds = HashSet<Long>()
    private val counters = HashMap<CounterKind, HashMap<String, MutableTerm>>()
    private val vocabulary = VocabularySketch()

    private var cyrillicLetters = 0
    private var latinLetters = 0

    private var longestMessage: MessageRef? = null
    private var mostReactedMessage: MessageRef? = null

    fun add(fact: MessageFact, dialogId: Long, dayOfMonth: Int) {
        val dayBit = 1 shl (dayOfMonth - 1)

        fact.reactions
            .filter { it.isMine }
            .forEach { count(CounterKind.MY_REACTIONS, it.key, dayBit) }

        if (!fact.isMine && !keepsOthersTrace) {
            val isAlbumPart = fact.albumId != 0L && !othersAlbumIds.add(fact.albumId)

            if (fact.kind !in UNCOUNTED_KINDS && !isAlbumPart)
                othersByDay[dayOfMonth - 1]++

            return
        }

        val tokens = Tokenizer.tokenize(fact.text, fact.nonWordRanges)
        val words = tokens.words
        val isOwnText = !fact.isForwarded && !fact.isViaBot

        entries.add(
            Entry(
                fact.id,
                fact.date,
                fact.albumId,
                flagsOf(fact, words, isOwnText),
                chars = if (isOwnText) fact.text.length else 0,
                words = if (isOwnText) words.size else 0,
                fact.durationSeconds
            )
        )

        if (isOwnText) {
            val kind =
                if (fact.isMine)
                    CounterKind.MY_WORDS
                else
                    CounterKind.PEER_WORDS

            words
                .filter { it.length >= MIN_WORD_LENGTH && it !in StopWords }
                .forEach { count(kind, it, dayBit) }
        }

        if (fact.isMine)
            addMine(fact, dialogId, dayBit, tokens.segments, isOwnText)
    }

    private fun addMine(
        fact: MessageFact,
        dialogId: Long,
        dayBit: Int,
        segments: List<List<String>>,
        isOwnText: Boolean
    ) {
        val receivedReactions = fact.reactions.filter { !it.isMine || it.count > 1 }

        receivedReactions.forEach {
            count(CounterKind.RECEIVED_REACTIONS, it.key, dayBit, receivedCount(it.count, it.isMine))
        }

        mostReactedMessage = maxRef(
            mostReactedMessage,
            MessageRef(
                dialogId,
                fact.id,
                receivedReactions.sumOf { receivedCount(it.count, it.isMine) }
            )
        )

        if (fact.isForwarded) {
            if (fact.forwardedFromId != 0L)
                count(CounterKind.FORWARD_SOURCES, fact.forwardedFromId.toString(), dayBit)

            return
        }

        fact.sticker?.let {
            count(CounterKind.MY_STICKERS, it.documentId.toString(), dayBit)

            if (it.setId != 0L)
                count(CounterKind.MY_STICKER_SETS, it.setId.toString(), dayBit)
        }

        fact.music?.performer
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?.let { count(CounterKind.MY_PERFORMERS, it, dayBit) }

        if (fact.effectId != 0L)
            count(CounterKind.MY_EFFECTS, fact.effectId.toString(), dayBit)

        if (!isOwnText)
            return

        fact.links
            .mapNotNull(Links::domainOf)
            .forEach { count(CounterKind.MY_DOMAINS, it, dayBit) }

        fact.emojis.forEach { count(CounterKind.MY_EMOJIS, it, dayBit) }

        segments.forEach { segment ->
            segment.forEach(vocabulary::add)
            countPhrases(segment, dayBit)
        }

        countLetters(fact.text)
        longestMessage = maxRef(longestMessage, MessageRef(dialogId, fact.id, fact.text.length))
    }

    private fun receivedCount(count: Int, isMine: Boolean): Int =
        if (isMine)
            count - 1
        else
            count

    private fun countPhrases(segment: List<String>, dayBit: Int) {
        for (length in 2..MAX_PHRASE_WORDS) {
            segment.windowed(length)
                .filter { phrase -> phrase.any { it !in StopWords } && phrase.toSet().size > 1 }
                .forEach { count(CounterKind.MY_PHRASES, it.joinToString(" "), dayBit) }
        }
    }

    private fun countLetters(text: String) {
        for (char in text) {
            if (!char.isLetter())
                continue

            when (Character.UnicodeScript.of(char.code)) {
                Character.UnicodeScript.CYRILLIC -> cyrillicLetters++
                Character.UnicodeScript.LATIN -> latinLetters++
                else -> Unit
            }
        }
    }

    private fun flagsOf(
        fact: MessageFact,
        words: List<String>,
        isOwnText: Boolean
    ): Int {
        var flags = fact.kind.ordinal

        fun set(flag: Int, condition: Boolean) {
            if (condition)
                flags = flags or flag
        }

        set(TraceFlag.MINE, fact.isMine)
        set(TraceFlag.SCHEDULED, fact.isScheduled)
        set(TraceFlag.EDITED, fact.isEdited)
        set(TraceFlag.FORWARDED, fact.isForwarded)
        set(TraceFlag.MISSED_CALL, fact.isMissedCall)

        if (isOwnText) {
            set(TraceFlag.LAUGH, tone.isLaugh(fact.text, words))
            set(TraceFlag.PROFANE, tone.isProfane(words))
            set(TraceFlag.SHOUTING, tone.isShouting(fact.text))
            set(TraceFlag.QUESTION, '?' in fact.text)
        }

        return flags
    }

    private fun count(kind: CounterKind, term: String, dayBit: Int, amount: Int = 1) {
        val entry = counters
            .getOrPut(kind, ::HashMap)
            .getOrPut(term, ::MutableTerm)

        entry.count += amount
        entry.days = entry.days or dayBit
    }

    // при равенстве выбор не должен зависеть от порядка загрузки
    private fun maxRef(current: MessageRef?, candidate: MessageRef): MessageRef? =
        listOfNotNull(current, candidate.takeIf { it.value > 0 })
            .maxWithOrNull(compareBy({ it.value }, { it.dialogId }, { it.messageId }))

    fun build(coverage: Coverage, isHistoryStart: Boolean): ChatMonth {
        val sorted = entries.sortedWith(compareBy({ it.date }, { it.id }))
        val albumIds = HashSet<Long>()

        return ChatMonth(
            month,
            coverage,
            isHistoryStart,
            ActivityTrace(
                sorted.mapToIntArray { it.date },
                sorted.mapToIntArray {
                    if (it.albumId != 0L && !albumIds.add(it.albumId))
                        it.flags or TraceFlag.ALBUM_PART
                    else
                        it.flags
                },
                sorted.mapToIntArray { it.chars },
                sorted.mapToIntArray { it.words },
                sorted.mapToIntArray { it.duration }
            ),
            othersByDay,
            counters.mapValues { (kind, terms) ->
                terms.entries
                    .map { (term, entry) -> TermCount(term, entry.count, entry.days) }
                    .sortedWith(compareByDescending<TermCount> { it.count }.thenBy { it.term })
                    .take(kind.limit)
            },
            vocabulary.toHashes(),
            cyrillicLetters,
            latinLetters,
            longestMessage,
            mostReactedMessage
        )
    }

    private inline fun <T> List<T>.mapToIntArray(transform: (T) -> Int): IntArray =
        IntArray(size) { transform(this[it]) }
}
