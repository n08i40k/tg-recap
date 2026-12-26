package ru.n08i40k.recap.core.channel

import ru.n08i40k.recap.core.month.ChatMonth
import ru.n08i40k.recap.core.report.DayCount
import java.time.LocalDate

data class NamedCount(
    val name: String,
    val count: Long,
)

// графики Telegram охватывают только последние месяцы
data class ChannelAudience(
    val firstDay: LocalDate,
    val lastDay: LocalDate,
    val growth: List<DayCount>,
    val joined: List<DayCount>,
    val left: List<DayCount>,
    val followerSources: List<NamedCount>,
    val languages: List<NamedCount>,
    val notificationsShare: Double?,
)

class ChannelSnapshot(
    val savedAt: Int,
    val subscribers: Int,
    val posts: List<ChannelPost>,
    val months: List<ChatMonth>,
    val audience: ChannelAudience?,
)