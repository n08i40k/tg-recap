package ru.n08i40k.recap.storage

import android.content.Context
import org.json.JSONObject
import org.telegram.messenger.ApplicationLoader
import ru.n08i40k.recap.core.account.AccountStats
import ru.n08i40k.recap.core.report.RecapPeriod

object AccountStatsStorage {
    private const val PREFERENCES_NAME = "tg-recap-account"

    private val preferences
        get() = ApplicationLoader.applicationContext
            .getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    private fun keyOf(ownerUserId: Long, period: RecapPeriod): String =
        "${ownerUserId}_${period.start}_${period.endExclusive}"

    fun save(ownerUserId: Long, period: RecapPeriod, stats: AccountStats) {
        val json = JSONObject()
            .putOpt("sessions", stats.sessions)
            .putOpt("starsSpent", stats.starsSpent)
            .putOpt("starsReceived", stats.starsReceived)
            .putOpt("gifts", stats.gifts)
            .putOpt("stories", stats.stories)

        preferences.edit()
            .putString(keyOf(ownerUserId, period), json.toString())
            .apply()
    }

    fun load(ownerUserId: Long, period: RecapPeriod): AccountStats? {
        val json = preferences.getString(keyOf(ownerUserId, period), null)
            ?.let(::JSONObject)
            ?: return null

        fun longOf(name: String): Long? =
            if (json.has(name))
                json.getLong(name)
            else
                null

        return AccountStats(
            longOf("sessions")?.toInt(),
            longOf("starsSpent"),
            longOf("starsReceived"),
            longOf("gifts")?.toInt(),
            longOf("stories")?.toInt()
        )
    }

    fun deleteAllExcept(ownerUserIds: List<Long>) {
        val allowedKeys = ownerUserIds.map { it.toString() }
        val editor = preferences.edit()

        preferences.all.keys
            .filter { it.substringBefore('_') !in allowedKeys }
            .forEach(editor::remove)

        editor.apply()
    }
}
