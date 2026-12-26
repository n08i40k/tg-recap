package ru.n08i40k.recap.debug

import org.telegram.messenger.UserConfig
import ru.n08i40k.recap.Plugin
import ru.n08i40k.recap.core.report.RecapReport
import ru.n08i40k.recap.recap.FirstMessages
import ru.n08i40k.recap.ui.card.pair.PairStartsCard
import ru.n08i40k.recap.util.Logger

internal object PairProbe {
    suspend fun findChatId(accountId: Int, place: Int): Long? =
        Plugin.getInstance().recapRepository
            .load(accountId, UserConfig.getInstance(accountId).clientUserId) { _, _ -> }
            .people.top
            .getOrNull(place)
            ?.chatId

    suspend fun run(accountId: Int, place: Int) {
        val chatId = findChatId(accountId, place)
            ?: return

        val pair = Plugin.getInstance().recapRepository
            .loadPair(accountId, UserConfig.getInstance(accountId).clientUserId, null, chatId) { _, _ -> }

        if (pair == null) {
            Logger.info("[Pair] no data")
            return
        }

        val person = pair.person

        Logger.info("[Pair] person: ${listOf(person.sent, person.received, person.conversations, person.startedByMe)}")
        Logger.info("[Pair] replies: ${listOf(person.myReplyMedianSeconds, person.peerReplyMedianSeconds)}")
        Logger.info("[Pair] days: ${listOf(pair.streak?.days, pair.pause?.days, pair.recordDay?.count)}")
        Logger.info("[Pair] common words: ${pair.commonWords.size}")

        val dates = PairStartsCard.shownStarts(pair).map { it.date }
        val texts = HashMap<Int, String>()
        val startedAt = System.currentTimeMillis()

        FirstMessages(accountId).loadStarts(chatId, dates, texts::put)
        Logger.info("[Pair] start texts: ${texts.size} of ${dates.size} in ${System.currentTimeMillis() - startedAt} ms")

        logSide("mine", pair.mine)
        logSide("theirs", pair.theirs)
    }

    private fun logSide(name: String, report: RecapReport) = with(report) {
        val values = listOf(
            volume.sent,
            volume.received,
            text.favoriteWords.size,
            expression.emojis.sumOf { it.count },
            expression.myReactions.sumOf { it.count },
            expression.receivedReactions.sumOf { it.count },
            listOf(text.laughs, text.profane, text.shouting, text.questions, text.edited),
            media.sentVoiceSeconds + media.sentRoundSeconds,
            calls.totalSeconds,
            completeness.fullChats
        )

        Logger.info("[Pair] $name: $values")
    }
}