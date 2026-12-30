package ru.n08i40k.recap.storage

import android.content.Context
import org.json.JSONObject
import org.telegram.messenger.ApplicationLoader
import ru.n08i40k.recap.core.month.ChatMonthCodec
import java.time.LocalDate
import java.time.ZoneId

object CollectedChats {
    private const val PREFERENCES_NAME = "recap-collected"
    private const val VERSION_KEY = "version"
    private const val CHATS_KEY = "chats"

    private val preferences
        get() = ApplicationLoader.applicationContext
            .getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    // в новом месяце у каждого чата меняется список месяцев, поэтому всё читается заново
    fun versionOf(zone: ZoneId, today: LocalDate): String =
        "${ChatMonthCodec.ALGORITHM_VERSION}/${zone.id}/${today.year}-${today.monthValue}"

    fun load(ownerUserId: Long, version: String): Map<Long, String> {
        val chats = preferences.getString(ownerUserId.toString(), null)
            ?.let(::JSONObject)
            ?.takeIf { it.optString(VERSION_KEY) == version }
            ?.getJSONObject(CHATS_KEY)
            ?: return emptyMap()

        return chats.keys()
            .asSequence()
            .associate { it.toLong() to chats.getString(it) }
    }

    fun save(ownerUserId: Long, version: String, fingerprints: Map<Long, String>) {
        val chats = JSONObject()
        fingerprints.forEach { (chatId, fingerprint) -> chats.put(chatId.toString(), fingerprint) }

        val json = JSONObject()
            .put(VERSION_KEY, version)
            .put(CHATS_KEY, chats)

        preferences.edit()
            .putString(ownerUserId.toString(), json.toString())
            .apply()
    }

    fun deleteAllExcept(ownerUserIds: List<Long>) {
        val allowedKeys = ownerUserIds.map { it.toString() }
        val editor = preferences.edit()

        preferences.all.keys
            .filter { it !in allowedKeys }
            .forEach(editor::remove)

        editor.apply()
    }
}
