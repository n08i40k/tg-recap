package ru.n08i40k.recap.core.message

enum class MessageKind {
    TEXT,
    PHOTO,
    VIDEO,
    ROUND_VIDEO,
    VOICE,
    MUSIC,
    GIF,
    STICKER,
    FILE,
    OTHER_MEDIA,
    CALL,
    GROUP_CALL,
    JOIN,
    LEAVE,
    SERVICE,
}

data class ReactionFact(
    val key: String,
    val count: Int,
    val isMine: Boolean,
) {
    fun mirrored(): ReactionFact {
        val myCount =
            if (isMine)
                1
            else
                0

        return copy(isMine = count > myCount)
    }
}

class StickerFact(
    val documentId: Long,
    val setId: Long,
    val emoji: String,
)

class MusicFact(
    val performer: String,
    val title: String,
)

data class MessageFact(
    val id: Int,
    val date: Int,
    val isMine: Boolean,
    val senderId: Long,
    val kind: MessageKind,
    val text: String = "",
    val nonWordRanges: List<IntRange> = emptyList(),
    val emojis: List<String> = emptyList(),
    val links: List<String> = emptyList(),
    val durationSeconds: Int = 0,
    val albumId: Long = 0L,
    val forwardedFromId: Long = 0L,
    val isForwarded: Boolean = false,
    val isAutomatic: Boolean = false,
    val isScheduled: Boolean = false,
    val isViaBot: Boolean = false,
    val isEdited: Boolean = false,
    val isMissedCall: Boolean = false,
    val isProtected: Boolean = false,
    val effectId: Long = 0L,
    val sticker: StickerFact? = null,
    val music: MusicFact? = null,
    val reactions: List<ReactionFact> = emptyList(),
) {
    // то же сообщение глазами собеседника
    fun mirrored(): MessageFact =
        copy(isMine = !isMine, reactions = reactions.map { it.mirrored() })
}
