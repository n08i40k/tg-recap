package ru.n08i40k.recap.storage

import android.content.Context
import org.telegram.messenger.ApplicationLoader

object HiddenChats {
    private const val PREFERENCES_NAME = "tg-recap"
    private const val KEY_PREFIX = "hidden_chats_"

    private val preferences
        get() = ApplicationLoader.applicationContext
            .getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    fun get(ownerUserId: Long): Set<Long> =
        preferences.getStringSet(KEY_PREFIX + ownerUserId, null)
            .orEmpty()
            .mapTo(HashSet()) { it.toLong() }

    fun add(ownerUserId: Long, chatId: Long) {
        val hidden = (get(ownerUserId) + chatId).mapTo(HashSet()) { it.toString() }

        preferences.edit()
            .putStringSet(KEY_PREFIX + ownerUserId, hidden)
            .apply()
    }

    fun clear(ownerUserId: Long) =
        preferences.edit()
            .remove(KEY_PREFIX + ownerUserId)
            .apply()

    fun clearAllExcept(ownerUserIds: List<Long>) {
        val allowedKeys = ownerUserIds.map { KEY_PREFIX + it }
        val editor = preferences.edit()

        preferences.all.keys
            .filter { it.startsWith(KEY_PREFIX) && it !in allowedKeys }
            .forEach(editor::remove)

        editor.apply()
    }
}
