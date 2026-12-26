package ru.n08i40k.recap.core.report

import ru.n08i40k.recap.core.month.TraceFlag

internal class ConversationAnalyzer {
    private companion object {
        const val CONVERSATION_GAP_SECONDS = 6 * 60 * 60
        const val MAX_REPLY_SECONDS = 24 * 60 * 60
    }

    val myReplies = ArrayList<Int>()
    val peerReplies = ArrayList<Int>()

    var conversations = 0
        private set

    var startedByMe = 0
        private set

    var longest: Conversation? = null
        private set

    private var current: Conversation? = null

    private var lastSenderIsMe: Boolean? = null
    private var unansweredSince = 0

    fun add(date: Int, flags: Int) {
        // отложенное сообщение ушло без участия человека
        if (flags and TraceFlag.SCHEDULED != 0)
            return

        val isMine = flags and TraceFlag.MINE != 0

        addToConversation(date, isMine)
        addReply(date, isMine)
    }

    private fun addToConversation(date: Int, isMine: Boolean) {
        val previous = current

        val next =
            if (previous == null || date - previous.endDate > CONVERSATION_GAP_SECONDS) {
                conversations++

                if (isMine)
                    startedByMe++

                Conversation(date, date, 1)
            } else {
                previous.copy(endDate = date, messages = previous.messages + 1)
            }

        current = next

        if (next.messages > (longest?.messages ?: 0))
            longest = next
    }

    private fun addReply(date: Int, isMine: Boolean) {
        if (isMine == lastSenderIsMe)
            return

        if (lastSenderIsMe != null) {
            val delay = date - unansweredSince

            if (delay <= MAX_REPLY_SECONDS) {
                if (isMine)
                    myReplies.add(delay)
                else
                    peerReplies.add(delay)
            }
        }

        lastSenderIsMe = isMine
        unansweredSince = date
    }
}

internal fun List<Int>.median(): Int? {
    if (isEmpty())
        return null

    val sorted = sorted()
    val middle = size / 2

    return if (size % 2 == 1)
        sorted[middle]
    else
        ((sorted[middle - 1].toLong() + sorted[middle]) / 2).toInt()
}