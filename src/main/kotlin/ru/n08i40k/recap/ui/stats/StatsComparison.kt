package ru.n08i40k.recap.ui.stats

import ru.n08i40k.recap.core.report.RecapReport
import ru.n08i40k.recap.i18n.Strings
import ru.n08i40k.recap.ui.card.CardLabels
import kotlin.math.roundToInt

internal object StatsComparison {
    private class Metric(
        val title: String,
        val valueOf: (RecapReport) -> Int?,
        val format: (CardLabels, Int) -> String = { labels, value -> labels.number(value) },
    )

    private fun metrics() = listOf(
        Metric(Strings.stats_volume_sent(), { it.volume.sent }),
        Metric(Strings.stats_volume_received(), { it.volume.received }),
        Metric(Strings.stats_volume_words(), { it.volume.sentWords.toInt() }),
        Metric(Strings.stats_rhythm_days(), { it.rhythm.activeDays }),
        Metric(Strings.stats_rhythm_streak(), { it.rhythm.longestStreakDays }),
        Metric(Strings.card_summary_people(), { it.people.top.size }),
        Metric(Strings.stats_reply_mine(), { it.people.myReplyMedianSeconds }, CardLabels::duration),
        Metric(Strings.stats_reply_peer(), { it.people.peerReplyMedianSeconds }, CardLabels::duration),
        Metric(Strings.card_voice_sent(), { it.media.sentVoiceSeconds }, CardLabels::duration),
        Metric(Strings.stats_calls_total(), { it.calls.totalSeconds }, CardLabels::duration)
    )

    fun build(first: RecapReport, second: RecapReport): StatsSection {
        val labels = CardLabels(first.period)
        val otherLabels = CardLabels(second.period)

        val rows = metrics().mapNotNull { metric ->
            val value = metric.valueOf(first)
            val other = metric.valueOf(second)

            if ((value ?: 0) == 0 && (other ?: 0) == 0)
                return@mapNotNull null

            StatsItem.Row(
                metric.title,
                listOf(value, other)
                    .joinToString(" / ") { shown -> shown?.let { metric.format(labels, it) } ?: "—" },
                changeOf(value, other)
            )
        }

        val isComplete = listOf(first, second)
            .all { it.completeness.partialChats + it.completeness.unknownChats == 0 }

        return StatsSection(
            "${labels.periodName} / ${otherLabels.periodName}",
            rows,
            Strings.stats_compare_partial().takeIf { !isComplete }
        )
    }

    private fun changeOf(value: Int?, other: Int?): String? {
        if (value == null || other == null || other == 0)
            return null

        val percent = ((value - other) * 100.0 / other).roundToInt()

        return when {
            percent > 0 -> "+$percent%"
            percent < 0 -> "−${-percent}%"
            else -> null
        }
    }
}
