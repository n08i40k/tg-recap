package ru.n08i40k.recap.debug

import org.telegram.messenger.UserConfig
import ru.n08i40k.recap.Plugin
import ru.n08i40k.recap.core.report.RecapPeriod
import ru.n08i40k.recap.core.report.RecapReport
import ru.n08i40k.recap.recap.CacheCollector
import ru.n08i40k.recap.recap.ReportLoader
import ru.n08i40k.recap.recap.StreaksPlugin
import ru.n08i40k.recap.util.Logger
import kotlin.time.measureTimedValue

internal object ReportProbe {
    suspend fun run(accountId: Int) {
        logStreaks(accountId)

        val storage = Plugin.getInstance().monthStorage
        val loader = ReportLoader(storage)

        val (account, collectTime) = measureTimedValue { CacheCollector(accountId, storage).collect() }
        Logger.info("[Report] collected ${account.chats.size} chats in $collectTime")

        val today = account.now.atZone(account.zone).toLocalDate()
        val period = RecapPeriod.default(today)

        val (report, reportTime) = measureTimedValue { loader.load(account, period) }
        Logger.info("[Report] built in $reportTime")
        logReport(report)

        val (month, monthTime) = measureTimedValue {
            loader.load(account, RecapPeriod.ofMonth(today.year, today.monthValue))
        }
        Logger.info("[Report] month: ${month.volume.sent} sent, built in $monthTime")

        val sameData = loader.load(account, period)
        CacheCollector(accountId, storage).collect()
        val repeated = loader.load(account, period)

        Logger.info("[Report] differs without new reading: ${differenceOf(report, sameData)}")
        Logger.info("[Report] differs after new reading: ${differenceOf(report, repeated)}")
        Logger.info("[Report] repeated build is equal: ${repeated == report}")
    }

    private fun logStreaks(accountId: Int) {
        val ownerUserId = UserConfig.getInstance(accountId).clientUserId
        val streaks = StreaksPlugin.load(ownerUserId)

        Logger.info(
            "[Report] streaks: ${streaks?.active?.map { it.days }}, " +
                    "levels ${streaks?.levels?.map { it.days }}, " +
                    "restored ${streaks?.restoredDays}, best pet ${streaks?.bestPetPoints}"
        )
    }

    private fun differenceOf(first: RecapReport, second: RecapReport): List<String> {
        val fields = listOf<Pair<String, (RecapReport) -> Any?>>(
            "completeness" to { it.completeness },
            "volume" to { it.volume },
            "rhythm" to { it.rhythm },
            "people" to { it.people },
            "text" to { it.text },
            "expression" to { it.expression },
            "media" to { it.media },
            "calls" to { it.calls },
            "groups" to { it.groups },
            "logins" to { it.logins },
            "account" to { it.account }
        )

        return fields
            .filter { (_, value) -> value(first) != value(second) }
            .map { it.first }
            .plus("sent ${second.volume.sent - first.volume.sent}, received ${second.volume.received - first.volume.received}")
    }

    private fun logReport(report: RecapReport) = with(report) {
        val fields = listOf(
            "completeness" to completeness,
            "volume" to volume.copy(recordDay = null),
            "record" to volume.recordDay?.count,
            "comparable" to (previousVolume != null),
            "hours" to List(24) { hour -> rhythm.heatmap.sumOf { it[hour] } },
            "by month" to rhythm.sentByMonth.values,
            "chronotype" to "${rhythm.chronotype} ${rhythm.shareByDayPart}",
            "days" to listOf(rhythm.activeDays, rhythm.longestStreakDays, rhythm.longestPauseDays),
            "people" to people.top.size,
            "top totals" to people.top.take(5).map { listOf(it.sent, it.received, it.longestStreakDays) },
            "new, faded, returned" to listOf(
                people.top.count { it.isNew },
                people.top.count { it.isFaded },
                people.top.count { it.isReturned }
            ),
            "reply medians" to listOf(people.myReplyMedianSeconds, people.peerReplyMedianSeconds),
            "words" to listOf(
                text.favoriteWords.size,
                text.signatureWords.size,
                text.wordByMonth.size,
                text.phrases.size,
                text.vocabularySize
            ),
            "tone" to listOf(text.laughs, text.profane, text.shouting, text.questions, text.edited),
            "cyrillic" to text.cyrillicShare,
            "emojis" to expression.emojis.take(3).map { it.count },
            "stickers" to expression.stickers.take(3).map { it.count },
            "reactions" to listOf(
                expression.myReactions.sumOf { it.count },
                expression.receivedReactions.sumOf { it.count },
                expression.mostReactedMessage?.value
            ),
            "sent media" to media.sentByKind,
            "voice seconds" to listOf(media.sentVoiceSeconds, media.receivedVoiceSeconds),
            "calls" to listOf(calls.count, calls.missed, calls.totalSeconds, calls.longest?.seconds),
            "groups" to listOf(groups.top.size, groups.channels, groups.joined, groups.left),
            "logins" to logins.groupingBy { it.kind }.eachCount(),
            "login fields" to listOf(logins.count { it.device != null }, logins.count { it.place != null })
        )

        for ((name, value) in fields)
            Logger.info("[Report] $name: $value")
    }
}