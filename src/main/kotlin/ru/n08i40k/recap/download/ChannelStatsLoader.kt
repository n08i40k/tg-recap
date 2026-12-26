package ru.n08i40k.recap.download

import org.json.JSONObject
import org.telegram.messenger.MessagesController
import org.telegram.tgnet.TLRPC
import org.telegram.tgnet.tl.TL_stats
import ru.n08i40k.recap.core.channel.ChannelAudience
import ru.n08i40k.recap.core.channel.NamedCount
import ru.n08i40k.recap.core.report.DayCount
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.math.abs

internal class ChannelStatsLoader(
    private val requester: TelegramRequester,
    private val channel: TLRPC.Chat,
    private val datacenterId: Int
) {
    private class Column(
        val name: String,
        val values: List<Long>,
    )

    private class Graph(
        val days: List<LocalDate>,
        val columns: List<Column>,
    ) {
        fun daysOf(index: Int): List<DayCount> =
            columns.getOrNull(index)
                ?.let { column -> days.zip(column.values) { day, value -> DayCount(day, abs(value).toInt()) } }
                .orEmpty()

        fun totals(): List<NamedCount> =
            columns
                .map { NamedCount(it.name, it.values.sum()) }
                .filter { it.count > 0 }
                .sortedByDescending { it.count }
    }

    suspend fun load(): ChannelAudience? {
        val stats = requester.request(
            TL_stats.TL_getBroadcastStats().apply { channel = MessagesController.getInputChannel(this@ChannelStatsLoader.channel) },
            datacenterId
        ) as TL_stats.TL_broadcastStats

        val growth = loadGraph(stats.growth_graph)
            ?: return null

        val followers = loadGraph(stats.followers_graph)

        return ChannelAudience(
            firstDay = growth.days.first(),
            lastDay = growth.days.last(),
            growth = growth.daysOf(0),
            joined = followers?.daysOf(0).orEmpty(),
            left = followers?.daysOf(1).orEmpty(),
            followerSources = loadGraph(stats.new_followers_by_source_graph)?.totals().orEmpty(),
            languages = loadGraph(stats.languages_graph)?.totals().orEmpty(),
            notificationsShare = stats.enabled_notifications
                ?.takeIf { it.total > 0 }
                ?.let { it.part / it.total }
        )
    }

    private suspend fun loadGraph(source: TL_stats.StatsGraph): Graph? {
        val graph =
            if (source is TL_stats.TL_statsGraphAsync)
                requester.request(
                    TL_stats.TL_loadAsyncGraph().apply { token = source.token },
                    datacenterId
                )
            else
                source

        return (graph as? TL_stats.TL_statsGraph)
            ?.let { parse(JSONObject(it.json.data)) }
            ?.takeIf { it.days.isNotEmpty() }
    }

    private fun parse(json: JSONObject): Graph {
        val names = json.getJSONObject("names")
        val columns = json.getJSONArray("columns")
        var days = emptyList<LocalDate>()

        val values = (0 until columns.length()).mapNotNull { index ->
            val column = columns.getJSONArray(index)
            val key = column.getString(0)
            val numbers = (1 until column.length()).map { column.optLong(it) }

            if (key == "x") {
                days = numbers.map { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                return@mapNotNull null
            }

            Column(names.optString(key), numbers)
        }

        return Graph(days, values)
    }
}