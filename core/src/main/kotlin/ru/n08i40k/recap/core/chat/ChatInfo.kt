package ru.n08i40k.recap.core.chat

enum class ChatType {
    PERSON,
    BOT,
    SAVED,
    SERVICE,
    GROUP,
    CHANNEL,
    UNKNOWN,
}

data class ChatInfo(
    val id: Long,
    val type: ChatType,
    val isInDialogs: Boolean,
    val isArchived: Boolean = false,
    val isNameHidden: Boolean = false,
    val migratedFromIds: List<Long> = emptyList(),
    val lastMessageDate: Int? = null,
) {
    val sourceIds: List<Long>
        get() = listOf(id) + migratedFromIds
}

class ChatCandidate(
    val info: ChatInfo,
    val migratedToId: Long? = null,
)

fun mergeMigratedChats(candidates: List<ChatCandidate>): List<ChatInfo> {
    val knownIds = candidates.mapTo(HashSet()) { it.info.id }

    val (migrated, current) = candidates.partition { it.migratedToId in knownIds }
    val sourcesByTarget = migrated.groupBy({ it.migratedToId }, { it.info.id })

    return current.map {
        it.info.copy(migratedFromIds = sourcesByTarget[it.info.id].orEmpty())
    }
}
