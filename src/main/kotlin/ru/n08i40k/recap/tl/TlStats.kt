package ru.n08i40k.recap.tl

import org.telegram.tgnet.TLObject

internal object TlStats {
    private val GET_STATS = TlClass($$"tl.TL_stats$TL_getBroadcastStats", "TLMethod_stats_getBroadcastStats")
    private val LOAD_GRAPH = TlClass($$"tl.TL_stats$TL_loadAsyncGraph", "TLMethod_stats_loadAsyncGraph")

    private val GRAPH = TlClass($$"tl.TL_stats$TL_statsGraph", "TLGen_StatsGraph_statsGraph")
    private val ASYNC_GRAPH = TlClass($$"tl.TL_stats$TL_statsGraphAsync", "TLGen_StatsGraph_statsGraphAsync")
    private val JSON = TlClass($$"TLRPC$TL_dataJSON", "TLGen_DataJSON")

    private val GRAPH_JSON = GRAPH.field<TLObject>("json")
    private val GRAPH_TOKEN = ASYNC_GRAPH.field<String>("token")
    private val JSON_DATA = JSON.field<String>("data")

    fun request(channel: TlChat): TLObject =
        GET_STATS.create("channel" to channel.inputChannel)

    fun graphRequest(token: String): TLObject =
        LOAD_GRAPH.create("token" to token)

    fun tokenOf(graph: TLObject): String? =
        graph
            .takeIf(ASYNC_GRAPH::isInstance)
            ?.let(GRAPH_TOKEN::get)

    fun jsonOf(graph: TLObject): String? =
        graph
            .takeIf(GRAPH::isInstance)
            ?.let(GRAPH_JSON::get)
            ?.let(JSON_DATA::get)
}

@JvmInline
internal value class TlBroadcastStats(private val raw: TLObject) {
    private companion object {
        val CLASS = TlClass($$"tl.TL_stats$TL_broadcastStats", "TLGen_stats_BroadcastStats")
        val PERCENT = TlClass($$"tl.TL_stats$TL_statsPercentValue", "TLGen_StatsPercentValue")

        val GROWTH = CLASS.field<TLObject>("growth_graph")
        val FOLLOWERS = CLASS.field<TLObject>("followers_graph")
        val FOLLOWER_SOURCES = CLASS.field<TLObject>("new_followers_by_source_graph")
        val LANGUAGES = CLASS.field<TLObject>("languages_graph")
        val NOTIFICATIONS = CLASS.field<TLObject?>("enabled_notifications")

        val PART = PERCENT.field<Double>("part")
        val TOTAL = PERCENT.field<Double>("total")
    }

    val growth: TLObject
        get() = GROWTH[raw]

    val followers: TLObject
        get() = FOLLOWERS[raw]

    val followerSources: TLObject
        get() = FOLLOWER_SOURCES[raw]

    val languages: TLObject
        get() = LANGUAGES[raw]

    val notificationsShare: Double?
        get() = NOTIFICATIONS[raw]
            ?.takeIf { TOTAL[it] > 0 }
            ?.let { PART[it] / TOTAL[it] }
}
