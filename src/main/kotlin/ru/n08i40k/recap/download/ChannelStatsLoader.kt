package ru.n08i40k.recap.download

import org.json.JSONObject
import org.telegram.tgnet.TLObject
import ru.n08i40k.recap.core.channel.ChannelAudience
import ru.n08i40k.recap.core.channel.NamedCount
import ru.n08i40k.recap.core.report.DayCount
import ru.n08i40k.recap.tl.TlBroadcastStats
import ru.n08i40k.recap.tl.TlChat
import ru.n08i40k.recap.tl.TlStats
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.math.abs

internal class ChannelStatsLoader(
    private val requester: TelegramRequester,
    private val channel: TlChat,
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
        val stats = TlBroadcastStats(requester.request(TlStats.request(channel), datacenterId))

        val growth = loadGraph(stats.growth)
            ?: return null

        val followers = loadGraph(stats.followers)

        return ChannelAudience(
            firstDay = growth.days.first(),
            lastDay = growth.days.last(),
            growth = growth.daysOf(0),
            joined = followers?.daysOf(0).orEmpty(),
            left = followers?.daysOf(1).orEmpty(),
            followerSources = loadGraph(stats.followerSources)?.totals().orEmpty(),
            languages = loadGraph(stats.languages)?.totals().orEmpty(),
            notificationsShare = stats.notificationsShare
        )
    }

    private suspend fun loadGraph(source: TLObject): Graph? {
        val graph = TlStats.tokenOf(source)
            ?.let { requester.request(TlStats.graphRequest(it), datacenterId) }
            ?: source

        return TlStats.jsonOf(graph)
            ?.let { parse(JSONObject(it)) }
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