package ru.n08i40k.recap.core.report

import ru.n08i40k.recap.core.account.AccountStats
import ru.n08i40k.recap.core.account.LoginEvent
import ru.n08i40k.recap.core.message.MessageKind
import ru.n08i40k.recap.core.month.MessageRef
import java.time.LocalDate

data class RecapReport(
    val period: RecapPeriod,
    val completeness: Completeness,
    val volume: Volume,
    val previousVolume: Volume?,
    val rhythm: Rhythm,
    val people: People,
    val text: TextStats,
    val expression: Expression,
    val media: MediaStats,
    val calls: CallStats,
    val groups: GroupsStats,
    val logins: List<LoginEvent>,
    val account: AccountStats? = null,
    val streaks: Streaks? = null,
)

data class Completeness(
    val elapsedDays: Int,
    val daysWithData: Int,
    val fullChats: Int,
    val partialChats: Int,
    val unknownChats: Int,
)

data class DayCount(
    val day: LocalDate,
    val count: Int,
)

data class Volume(
    val sent: Int,
    val received: Int,
    val sentChars: Long,
    val sentWords: Long,
    val sentPerDay: Double,
    val recordDay: DayCount?,
    val savedNotes: Int,
    val sentToBots: Int,
)

enum class DayPart {
    MORNING,
    DAY,
    EVENING,
    NIGHT,
}

data class WeekHour(
    val weekday: Int,
    val hour: Int,
)

data class Rhythm(
    // [день недели, начиная с понедельника][час]
    val heatmap: List<List<Int>>,
    val sentByMonth: Map<Int, Int>,
    val sentByDay: Map<LocalDate, Int>,
    val peak: WeekHour?,
    val shareByDayPart: Map<DayPart, Double>,
    val chronotype: DayPart?,
    val activeDays: Int,
    val longestStreakDays: Int,
    val longestPauseDays: Int,
    val firstMessageDate: Int?,
    val lastMessageDate: Int?,
) {
    val sentByHour: List<Int>
        get() = List(24) { hour -> heatmap.sumOf { it[hour] } }
}

data class Conversation(
    val startDate: Int,
    val endDate: Int,
    val messages: Int,
)

data class ConversationStart(
    val date: Int,
    val isMine: Boolean,
)

data class PersonStats(
    val chatId: Long,
    val isNameHidden: Boolean,
    val sent: Int,
    val received: Int,
    val conversationStarts: List<ConversationStart>,
    val myReplyMedianSeconds: Int?,
    val peerReplyMedianSeconds: Int?,
    val longestConversation: Conversation?,
    val longestStreakDays: Int,
    val totalByMonth: Map<Int, Int>,
    val firstMessageDate: Int,
    val lastMessageDate: Int,
    val isNew: Boolean,
    val isFaded: Boolean,
    val isReturned: Boolean,
) {
    val total: Int
        get() = sent + received

    val conversations: Int
        get() = conversationStarts.size

    val startedByMe: Int
        get() = conversationStarts.count { it.isMine }
}

data class People(
    val top: List<PersonStats>,
    val bestByMonth: Map<Int, Long>,
    val myReplyMedianSeconds: Int?,
    val peerReplyMedianSeconds: Int?,
)

data class TermStats(
    val term: String,
    val count: Int,
    val days: Int,
)

data class TextStats(
    val favoriteWords: List<TermStats>,
    val signatureWords: List<TermStats>,
    val wordByMonth: Map<Int, TermStats>,
    val phrases: List<TermStats>,
    val vocabularySize: Int,
    val laughs: Int,
    val profane: Int,
    val shouting: Int,
    val questions: Int,
    val edited: Int,
    val cyrillicShare: Double?,
    val longestMessage: MessageRef?,
)

data class Expression(
    val emojis: List<TermStats>,
    val stickers: List<TermStats>,
    val stickerSets: List<TermStats>,
    val effects: List<TermStats>,
    val myReactions: List<TermStats>,
    val receivedReactions: List<TermStats>,
    val mostReactedMessage: MessageRef?,
)

data class MediaStats(
    val sentByKind: Map<MessageKind, Int>,
    val receivedByKind: Map<MessageKind, Int>,
    val sentVoiceSeconds: Int,
    val receivedVoiceSeconds: Int,
    val sentRoundSeconds: Int,
    val receivedRoundSeconds: Int,
    val performers: List<TermStats>,
    val domains: List<TermStats>,
)

data class ChatDuration(
    val chatId: Long,
    val seconds: Int,
)

data class CallStats(
    val count: Int,
    val missed: Int,
    val totalSeconds: Int,
    val longest: ChatDuration?,
    val top: List<ChatDuration>,
)

data class GroupStats(
    val chatId: Long,
    val sent: Int,
    val others: Int,
)

data class GroupsStats(
    val top: List<GroupStats>,
    val channels: Int,
    val joined: Int,
    val left: Int,
    val forwardSources: List<TermStats>,
)
