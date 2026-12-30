package ru.n08i40k.recap.ui.stats

import org.telegram.messenger.MediaDataController
import ru.n08i40k.recap.core.message.MessageKind
import ru.n08i40k.recap.core.month.MessageRef
import ru.n08i40k.recap.core.month.monthOf
import ru.n08i40k.recap.core.report.DayPart
import ru.n08i40k.recap.core.report.PersonStats
import ru.n08i40k.recap.core.report.RecapReport
import ru.n08i40k.recap.core.report.TermStats
import ru.n08i40k.recap.i18n.Strings
import ru.n08i40k.recap.ui.card.CardLabels
import ru.n08i40k.recap.ui.card.PeerDirectory
import ru.n08i40k.recap.ui.card.RowIcon
import ru.n08i40k.recap.ui.card.iconOf
import java.time.LocalDate

internal class StatsSections(
    private val accountId: Int,
    private val report: RecapReport,
    private val peers: PeerDirectory,
    private val isChat: Boolean
) {
    private companion object {
        const val HOUR_LABEL_STEP = 6
        const val MAX_MONTH_LABELS = 12
        const val MONTHS_IN_YEAR = 12
    }

    private val labels = CardLabels(report.period)

    fun build(): List<StatsSection> =
        listOfNotNull(
            volume(),
            relation(),
            byMonth(),
            byHour(),
            heatmap(),
            rhythm(),
            people(Strings.stats_people_title(), Strings.stats_people_info()) { true },
            peopleByMonth(),
            people(Strings.stats_people_new()) { it.isNew },
            people(Strings.stats_people_faded()) { it.isFaded },
            people(Strings.stats_people_returned()) { it.isReturned && !it.isFaded },
            groups(),
            terms(Strings.stats_words_favorite(), report.text.favoriteWords),
            signatureWords(),
            wordsByMonth(),
            terms(Strings.stats_words_phrases(), report.text.phrases),
            tone(),
            icons(Strings.stats_emojis(), report.expression.emojis),
            stickerSets(),
            icons(Strings.stats_reactions_mine(), report.expression.myReactions),
            icons(Strings.stats_reactions_received(), report.expression.receivedReactions),
            media(),
            voice(),
            terms(Strings.stats_performers(), report.media.performers),
            terms(Strings.stats_domains(), report.media.domains),
            calls(),
            callsByPerson(),
            forwards(),
            logins(),
            account()
        )

    private fun section(
        title: String,
        items: List<StatsItem>,
        info: String? = null,
        isCollapsible: Boolean = false
    ): StatsSection? =
        StatsSection(title, items, info, isCollapsible)
            .takeIf { items.isNotEmpty() }

    private fun number(title: String, value: Number): StatsItem.Row? =
        StatsItem.Row(title, labels.number(value))
            .takeIf { value.toLong() > 0 }

    private fun duration(title: String, seconds: Int?): StatsItem.Row? =
        seconds
            ?.takeIf { it > 0 }
            ?.let { StatsItem.Row(title, labels.duration(it)) }

    private fun message(
        title: String,
        message: MessageRef?,
        describe: (value: String) -> String
    ): StatsItem.Row? =
        message?.let {
            StatsItem.Row(
                title,
                describe(labels.number(it.value)),
                Strings.stats_message_open(),
                target = StatsTarget.Message(it)
            )
        }

    private fun volume(): StatsSection? {
        val volume = report.volume

        return section(
            Strings.stats_volume_title(),
            listOfNotNull(
                number(Strings.stats_volume_sent(), volume.sent),
                number(Strings.stats_volume_received(), volume.received),
                number(Strings.stats_volume_words(), volume.sentWords),
                number(Strings.stats_volume_chars(), volume.sentChars),
                StatsItem.Row(Strings.stats_volume_average(), labels.decimal(volume.sentPerDay))
                    .takeIf { volume.sent > 0 },
                volume.recordDay?.let {
                    StatsItem.Row(
                        Strings.stats_volume_record(),
                        labels.number(it.count),
                        labels.fullDate(it.day)
                    )
                },
                number(Strings.stats_volume_saved(), volume.savedNotes),
                number(Strings.stats_volume_bots(), volume.sentToBots)
            )
        )
    }

    private fun relation(): StatsSection? {
        val person = report.people.top.firstOrNull()
            ?.takeIf { isChat }
            ?: return null

        val longest = person.longestConversation
        val longestDates = longest
            ?.let { listOf(it.startDate, it.endDate) }
            ?.map { labels.fullDate(it) }
            ?.distinct()
            ?.joinToString(" – ")

        return section(
            Strings.stats_relation_title(),
            listOfNotNull(
                number(Strings.stats_relation_conversations(), person.conversations),
                StatsItem.Row(
                    Strings.stats_relation_started(),
                    labels.percent(person.startedByMe / person.conversations.coerceAtLeast(1).toDouble())
                ).takeIf { person.conversations > 0 },
                duration(Strings.stats_reply_mine(), person.myReplyMedianSeconds),
                duration(Strings.stats_reply_peer(), person.peerReplyMedianSeconds),
                longest?.let {
                    StatsItem.Row(
                        Strings.stats_relation_longest(),
                        Strings.stats_relation_longest_value(labels.number(it.messages)),
                        "$longestDates, ${labels.duration(it.endDate - it.startDate)}"
                    )
                },
                number(Strings.stats_relation_streak(), person.longestStreakDays)
            )
        )
    }

    private fun byMonth(): StatsSection? {
        val counts = report.rhythm.sentByMonth
        val today = LocalDate.now()
        val first = report.period.start
        val last = report.period.clipTo(today).endExclusive.minusDays(1)

        val months = (monthOf(first.year, first.monthValue)..monthOf(last.year, last.monthValue)).toList()

        if (months.size < 2 || counts.isEmpty())
            return null

        val axisLabels = months.map { month ->
            when {
                months.size <= MAX_MONTH_LABELS -> labels.shortMonth(month)
                month % MONTHS_IN_YEAR == 0 -> (month / MONTHS_IN_YEAR).toString()
                else -> null
            }
        }

        val chart = StatsItem.Bars(months.map { counts[it] ?: 0 }, axisLabels) {
            "${labels.monthAndYear(months[it])}: ${labels.number(counts[months[it]] ?: 0)}"
        }

        return section(Strings.stats_rhythm_months(), listOf(chart))
    }

    private fun byHour(): StatsSection? {
        val counts = List(24) { hour -> report.rhythm.heatmap.sumOf { it[hour] } }

        if (counts.sum() == 0)
            return null

        val axisLabels = counts.indices.map { hour ->
            hour.toString().takeIf { hour % HOUR_LABEL_STEP == 0 }
        }

        val chart = StatsItem.Bars(counts, axisLabels) {
            "${labels.hour(it)}: ${labels.number(counts[it])}"
        }

        return section(Strings.stats_rhythm_hours(), listOf(chart))
    }

    private fun heatmap(): StatsSection? {
        val heatmap = report.rhythm.heatmap

        if (heatmap.sumOf { it.sum() } == 0)
            return null

        val chart = StatsItem.Heatmap(heatmap, heatmap.indices.map(labels::weekday)) { day, hour ->
            "${labels.weekday(day)}, ${labels.hour(hour)}: ${labels.number(heatmap[day][hour])}"
        }

        return section(Strings.stats_rhythm_week(), listOf(chart), Strings.stats_rhythm_week_info())
    }

    private fun rhythm(): StatsSection? {
        val rhythm = report.rhythm

        if (rhythm.activeDays == 0)
            return null

        val parts = listOf(
            Strings.stats_part_morning() to DayPart.MORNING,
            Strings.stats_part_day() to DayPart.DAY,
            Strings.stats_part_evening() to DayPart.EVENING,
            Strings.stats_part_night() to DayPart.NIGHT
        ).map { (title, part) ->
            val share = rhythm.shareByDayPart[part] ?: 0.0

            StatsItem.Row(title, labels.percent(share), share = share.toFloat())
        }

        return section(
            Strings.stats_rhythm_title(),
            parts + listOfNotNull(
                number(Strings.stats_rhythm_days(), rhythm.activeDays),
                number(Strings.stats_rhythm_streak(), rhythm.longestStreakDays),
                number(Strings.stats_rhythm_pause(), rhythm.longestPauseDays),
                duration(Strings.stats_reply_mine(), report.people.myReplyMedianSeconds)
                    .takeIf { !isChat },
                duration(Strings.stats_reply_peer(), report.people.peerReplyMedianSeconds)
                    .takeIf { !isChat },
                rhythm.firstMessageDate
                    ?.let { StatsItem.Row(Strings.stats_rhythm_first(), labels.fullDate(it)) },
                rhythm.lastMessageDate
                    ?.let { StatsItem.Row(Strings.stats_rhythm_last(), labels.fullDate(it)) }
            )
        )
    }

    private fun peerRow(chatId: Long, value: String, subtitle: String?, share: Float? = null) =
        StatsItem.Row(
            peers.nameOf(chatId),
            value,
            subtitle,
            share,
            RowIcon.Peer(chatId),
            StatsTarget.Chat(chatId)
        ).takeIf { it.title.isNotEmpty() }

    private fun people(
        title: String,
        info: String? = null,
        filter: (PersonStats) -> Boolean
    ): StatsSection? {
        if (isChat)
            return null

        val rows = report.people.top
            .filterNot { it.isNameHidden }
            .filter(filter)
            .mapNotNull {
                peerRow(
                    it.chatId,
                    labels.number(it.total),
                    Strings.stats_people_details(labels.number(it.received), labels.number(it.sent))
                )
            }

        return section(title, rows, info, isCollapsible = true)
    }

    private fun peopleByMonth(): StatsSection? {
        if (isChat || report.people.bestByMonth.size < 2)
            return null

        val totals = report.people.top.associateBy { it.chatId }

        val rows = report.people.bestByMonth.mapNotNull { (month, chatId) ->
            peerRow(
                chatId,
                labels.number(totals[chatId]?.totalByMonth?.get(month) ?: 0),
                labels.monthAndYear(month)
            )
        }

        return section(Strings.stats_people_months(), rows, isCollapsible = true)
    }

    private fun groups(): StatsSection? {
        if (isChat)
            return null

        val groups = report.groups
        val max = groups.top.firstOrNull()?.sent ?: 0

        val rows = groups.top.mapNotNull {
            peerRow(it.chatId, labels.number(it.sent), null, it.sent / max.toFloat())
        }

        val info = Strings.stats_groups_info(
            labels.number(groups.channels),
            labels.number(groups.joined),
            labels.number(groups.left)
        )

        return section(Strings.stats_groups_title(), rows, info, isCollapsible = true)
    }

    private fun signatureWords(): StatsSection? =
        section(
            Strings.stats_words_signature(),
            report.text.signatureWords.map { StatsItem.Row(it.term, labels.number(it.count)) },
            Strings.stats_words_signature_info(),
            isCollapsible = true
        )

    private fun terms(title: String, terms: List<TermStats>, info: String? = null): StatsSection? {
        val max = terms.maxOfOrNull { it.count } ?: 0

        return section(
            title,
            terms.map { StatsItem.Row(it.term, labels.number(it.count), share = it.count / max.toFloat()) },
            info,
            isCollapsible = true
        )
    }

    private fun wordsByMonth(): StatsSection? =
        section(
            Strings.stats_words_months(),
            report.text.wordByMonth.map { (month, word) -> StatsItem.Row(labels.monthAndYear(month), word.term) },
            Strings.stats_words_months_info(),
            isCollapsible = true
        )

    private fun tone(): StatsSection? {
        val text = report.text

        return section(
            Strings.stats_tone_title(),
            listOfNotNull(
                number(Strings.stats_tone_vocabulary(), text.vocabularySize),
                number(Strings.stats_tone_laughs(), text.laughs),
                number(Strings.stats_tone_questions(), text.questions),
                number(Strings.stats_tone_profane(), text.profane),
                number(Strings.stats_tone_shouting(), text.shouting),
                number(Strings.stats_tone_edited(), text.edited),
                message(Strings.stats_message_longest(), text.longestMessage) {
                    Strings.stats_message_longest_value(it)
                },
                message(Strings.stats_message_reacted(), report.expression.mostReactedMessage) { it }
            )
        )
    }

    private fun icons(title: String, terms: List<TermStats>): StatsSection? {
        val max = terms.maxOfOrNull { it.count } ?: 0

        return section(
            title,
            terms.map {
                StatsItem.Row(
                    "",
                    labels.number(it.count),
                    share = it.count / max.toFloat(),
                    icon = iconOf(it.term)
                )
            },
            isCollapsible = true
        )
    }

    private fun stickerSets(): StatsSection? {
        val controller = MediaDataController.getInstance(accountId)

        val sets = report.expression.stickerSets.mapNotNull { term ->
            controller.getStickerSetById(term.term.toLong())
                ?.set
                ?.title
                ?.let { term.copy(term = it) }
        }

        return terms(Strings.stats_sticker_sets(), sets, Strings.stats_sticker_sets_info())
    }

    private fun media(): StatsSection? {
        val media = report.media

        val rows = listOf(
            Strings.card_media_photos() to MessageKind.PHOTO,
            Strings.card_media_videos() to MessageKind.VIDEO,
            Strings.card_media_files() to MessageKind.FILE,
            Strings.card_media_gifs() to MessageKind.GIF,
            Strings.card_media_music() to MessageKind.MUSIC,
            Strings.stats_media_stickers() to MessageKind.STICKER,
            Strings.stats_media_voices() to MessageKind.VOICE,
            Strings.stats_media_rounds() to MessageKind.ROUND_VIDEO
        ).mapNotNull { (title, kind) ->
            val sent = media.sentByKind[kind] ?: 0
            val received = media.receivedByKind[kind] ?: 0

            StatsItem.Row(
                title,
                labels.number(sent + received),
                Strings.stats_people_details(labels.number(received), labels.number(sent))
            ).takeIf { sent + received > 0 }
        }

        return section(Strings.stats_media_title(), rows)
    }

    private fun voice(): StatsSection? {
        val media = report.media

        return section(
            Strings.stats_voice_title(),
            listOfNotNull(
                duration(Strings.card_voice_sent(), media.sentVoiceSeconds),
                duration(Strings.card_voice_received(), media.receivedVoiceSeconds),
                duration(Strings.card_voice_rounds_sent(), media.sentRoundSeconds),
                duration(Strings.card_voice_rounds_received(), media.receivedRoundSeconds)
            )
        )
    }

    private fun calls(): StatsSection? {
        val calls = report.calls

        return section(
            Strings.stats_calls_title(),
            listOfNotNull(
                number(Strings.stats_calls_count(), calls.count),
                number(Strings.stats_calls_missed(), calls.missed),
                duration(Strings.stats_calls_total(), calls.totalSeconds),
                duration(Strings.stats_calls_longest(), calls.longest?.seconds)
            )
        )
    }

    private fun callsByPerson(): StatsSection? {
        if (isChat)
            return null

        val hiddenIds = report.people.top
            .filter { it.isNameHidden }
            .mapTo(HashSet()) { it.chatId }

        val max = report.calls.top.firstOrNull()?.seconds ?: 0

        val rows = report.calls.top
            .filter { it.chatId !in hiddenIds }
            .mapNotNull {
                peerRow(it.chatId, labels.duration(it.seconds), null, it.seconds / max.toFloat())
            }

        return section(Strings.stats_calls_people(), rows, isCollapsible = true)
    }

    private fun forwards(): StatsSection? {
        val sources = report.groups.forwardSources
            .map { it.copy(term = peers.nameOf(it.term.toLong())) }
            .filter { it.term.isNotEmpty() }

        return terms(Strings.stats_forwards_title(), sources)
    }

    private fun logins(): StatsSection? =
        section(
            Strings.stats_logins_title(),
            report.logins
                .reversed()
                .map { StatsItem.Row(labels.login(it), labels.date(it.date)) },
            isCollapsible = true
        )

    private fun account(): StatsSection? {
        val account = report.account
            ?: return null

        return section(
            Strings.stats_account_title(),
            listOfNotNull(
                number(Strings.stats_account_sessions(), account.sessions ?: 0),
                number(Strings.card_account_stars_spent(), account.starsSpent ?: 0),
                number(Strings.card_account_stars_received(), account.starsReceived ?: 0),
                number(Strings.card_account_gifts(), account.gifts ?: 0),
                number(Strings.card_account_stories(), account.stories ?: 0)
            )
        )
    }
}
