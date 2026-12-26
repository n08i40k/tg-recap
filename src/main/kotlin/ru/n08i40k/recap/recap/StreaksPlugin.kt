package ru.n08i40k.recap.recap

import android.os.Bundle
import androidx.annotation.WorkerThread
import ru.n08i40k.recap.core.report.Streak
import ru.n08i40k.recap.core.report.StreakLevel
import ru.n08i40k.recap.core.report.Streaks
import ru.n08i40k.recap.util.Logger
import java.time.LocalDate
import java.util.function.Function

// tg-streaks может быть не установлен, выключен или без этого API
object StreaksPlugin {
    private const val API_KEY = "ru.n08i40k.streaks.api"
    private const val API_VERSION = 1

    @WorkerThread
    fun load(ownerUserId: Long): Streaks? =
        try {
            @Suppress("UNCHECKED_CAST")
            (System.getProperties()[API_KEY] as? Function<Long, Bundle>)
                ?.apply(ownerUserId)
                ?.takeIf { it.getInt("version") == API_VERSION }
                ?.let(::parse)
        } catch (e: Exception) {
            Logger.info("tg-streaks is unavailable: ${e.javaClass.simpleName}")
            null
        }

    private fun parse(response: Bundle) = Streaks(
        active = response.items("streaks").map { item ->
            Streak(
                chatId = item.getLong("peer_user_id"),
                firstDay = LocalDate.ofEpochDay(item.getLong("first_day")),
                lastDay = LocalDate.ofEpochDay(item.getLong("last_day")),
                days = item.getInt("length"),
                restoredDays = item.getLongArray("restored_days").orEmpty().map(LocalDate::ofEpochDay),
                petPoints = item.intOrNull("pet_points")
            )
        },
        levels = response.items("levels").map { item ->
            StreakLevel(item.getInt("length"), item.getLong("emoji_id"), item.intOrNull("color"))
        }
    )

    @Suppress("DEPRECATION")
    private fun Bundle.items(key: String): List<Bundle> =
        getParcelableArrayList<Bundle>(key).orEmpty()

    private fun Bundle.intOrNull(key: String): Int? =
        if (containsKey(key))
            getInt(key)
        else
            null

    private fun LongArray?.orEmpty(): LongArray =
        this ?: LongArray(0)
}
