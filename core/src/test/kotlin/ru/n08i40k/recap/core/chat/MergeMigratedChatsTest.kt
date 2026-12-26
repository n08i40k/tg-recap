package ru.n08i40k.recap.core.chat

import org.junit.Assert.assertEquals
import org.junit.Test

class MergeMigratedChatsTest {
    private fun group(id: Long, migratedToId: Long? = null) =
        ChatCandidate(ChatInfo(id, ChatType.GROUP, isInDialogs = true), migratedToId)

    @Test
    fun basicGroupJoinsItsSupergroup() {
        val chats = mergeMigratedChats(listOf(group(-1, migratedToId = -2), group(-2), group(-3)))

        assertEquals(listOf(-2L, -3L), chats.map { it.id })
        assertEquals(listOf(-2L, -1L), chats.first().sourceIds)
    }

    @Test
    fun basicGroupStaysWhenItsSupergroupIsMissing() {
        val chats = mergeMigratedChats(listOf(group(-1, migratedToId = -2)))

        assertEquals(listOf(-1L), chats.map { it.id })
    }
}
