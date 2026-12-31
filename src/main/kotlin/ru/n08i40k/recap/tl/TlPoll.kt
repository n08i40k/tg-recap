package ru.n08i40k.recap.tl

import org.telegram.tgnet.TLObject
import org.telegram.tgnet.TLRPC

internal class TlPoll(media: TLRPC.TL_messageMediaPoll) {
    private companion object {
        val POLL = TlClass($$"TLRPC$Poll", "TLGen_Poll")
        val RESULTS = TlClass($$"TLRPC$PollResults", "TLGen_PollResults")

        // у клиентов до 12.6 нет общего класса PollAnswerVoters
        val VOTERS = TlClass($$"TLRPC$TL_pollAnswerVoters", "TLGen_PollAnswerVoters_pollAnswerVoters")

        val MEDIA_POLL = TlField<TLObject>(TLRPC.TL_messageMediaPoll::class.java, "poll")
        val MEDIA_RESULTS = TlField<TLObject?>(TLRPC.TL_messageMediaPoll::class.java, "results")

        val QUESTION = POLL.field<TLRPC.TL_textWithEntities>("question")
        val ANSWERS = POLL.field<List<TLRPC.PollAnswer>>("answers")
        val ANSWER_RESULTS = RESULTS.field<List<TLObject>?>("results")
        val OPTION = VOTERS.field<ByteArray>("option")
        val COUNT = VOTERS.field<Int>("voters")
    }

    private val poll = MEDIA_POLL[media]

    private val votes = MEDIA_RESULTS[media]
        ?.let(ANSWER_RESULTS::get)
        .orEmpty()
        .filter(VOTERS::isInstance)

    val question: String = QUESTION[poll].text
    val answers: List<TLRPC.PollAnswer> = ANSWERS[poll]
    val totalVoters: Int = votes.sumOf { COUNT[it] }

    fun votersOf(answer: TLRPC.PollAnswer): Int =
        votes
            .firstOrNull { OPTION[it].contentEquals(answer.option) }
            ?.let(COUNT::get)
            ?: 0
}
