package ru.n08i40k.recap.ui.card

import org.telegram.messenger.LocaleController
import ru.n08i40k.recap.core.account.LoginEvent
import ru.n08i40k.recap.core.account.LoginKind
import ru.n08i40k.recap.core.report.RecapPeriod
import ru.n08i40k.recap.i18n.Strings
import java.text.NumberFormat
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.Month
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

internal class CardLabels(
    private val period: RecapPeriod,
    private val showsExactNumbers: Boolean = true
) {
    private companion object {
        const val MINUTE_SECONDS = 60
        const val HOUR_SECONDS = 60 * MINUTE_SECONDS
    }

    private val locale: Locale = LocaleController.getInstance().currentLocale
    private val integers = NumberFormat.getIntegerInstance(locale)
    private val decimals = NumberFormat.getNumberInstance(locale)
        .apply { maximumFractionDigits = 1 }

    private val dates = DateTimeFormatter.ofPattern("d MMM", locale)
    private val daysAndMonths = DateTimeFormatter.ofPattern("d MMMM", locale)
    private val fullDates = DateTimeFormatter.ofPattern("d MMM yyyy", locale)

    val periodName: String
        get() = when {
            period == RecapPeriod.ofYear(period.start.year) -> period.start.year.toString()

            period == RecapPeriod.ofMonth(period.start.year, period.start.monthValue) ->
                "${monthName(period.start.monthValue - 1)} ${period.start.year}"

            else -> Strings.period_all_time()
        }

    // в шрифте цифр нет неразрывных пробелов, которыми локаль делит разряды
    fun number(value: Number): String {
        val shown =
            if (showsExactNumbers)
                value.toLong()
            else
                roundToTwoDigits(value.toLong())

        return integers.format(shown).map { if (it.isWhitespace() || it.code == 160) ' ' else it }.joinToString("")
    }

    private fun roundToTwoDigits(value: Long): Long {
        var step = 1L

        while (value / step >= 100)
            step *= 10

        return (value + step / 2) / step * step
    }

    fun hour(hour: Int): String =
        "%02d:00".format(hour)

    fun date(seconds: Int): String =
        dates.format(Instant.ofEpochSecond(seconds.toLong()).atZone(ZoneId.systemDefault()))

    fun decimal(value: Double): String =
        decimals.format(value)

    fun percent(share: Double): String =
        "${number((share * 100).roundToInt())}%"

    fun monthName(monthIndex: Int): String =
        Month.of(monthIndex % 12 + 1)
            .getDisplayName(TextStyle.FULL_STANDALONE, locale)
            .replaceFirstChar { it.titlecase(locale) }

    fun login(login: LoginEvent): String {
        val kind = when (login.kind) {
            LoginKind.ACCOUNT -> Strings.card_logins_account()
            LoginKind.WEBSITE -> Strings.card_logins_website()
            LoginKind.INCOMPLETE -> Strings.card_logins_incomplete()
        }

        return listOfNotNull(login.device ?: kind, login.place).joinToString(" · ")
    }

    fun shortMonth(monthIndex: Int): String =
        Month.of(monthIndex % 12 + 1)
            .getDisplayName(TextStyle.NARROW_STANDALONE, locale)
            .uppercase(locale)

    fun monthAndYear(monthIndex: Int): String =
        "${monthName(monthIndex)} ${monthIndex / 12}"

    fun weekday(dayIndex: Int): String =
        DayOfWeek.of(dayIndex + 1)
            .getDisplayName(TextStyle.SHORT_STANDALONE, locale)
            .replaceFirstChar { it.titlecase(locale) }

    fun country(code: String): String =
        Locale.Builder().setRegion(code).build().getDisplayCountry(locale)

    fun fullWeekday(dayIndex: Int): String =
        DayOfWeek.of(dayIndex + 1).getDisplayName(TextStyle.FULL_STANDALONE, locale)

    fun brieflyMonth(monthIndex: Int): String =
        Month.of(monthIndex % 12 + 1)
            .getDisplayName(TextStyle.SHORT_STANDALONE, locale)
            .trimEnd('.')

    fun dayAndMonth(day: LocalDate): String =
        daysAndMonths.format(day)

    fun dayAndMonth(seconds: Int): String =
        dayAndMonth(Instant.ofEpochSecond(seconds.toLong()).atZone(ZoneId.systemDefault()).toLocalDate())

    fun fullDate(seconds: Int): String =
        fullDate(Instant.ofEpochSecond(seconds.toLong()).atZone(ZoneId.systemDefault()).toLocalDate())

    fun fullDate(day: LocalDate): String =
        fullDates.format(day)

    fun briefDuration(seconds: Int): String =
        if (seconds < HOUR_SECONDS)
            duration(seconds)
        else
            Strings.duration_brief_hours(decimal(seconds / HOUR_SECONDS.toDouble()))

    fun duration(seconds: Int): String =
        when {
            seconds < MINUTE_SECONDS -> Strings.duration_seconds(seconds)
            seconds < HOUR_SECONDS -> Strings.duration_minutes(seconds / MINUTE_SECONDS)

            seconds % HOUR_SECONDS < MINUTE_SECONDS ->
                Strings.duration_brief_hours(number(seconds / HOUR_SECONDS))

            else -> Strings.duration_hours(
                seconds / HOUR_SECONDS,
                seconds % HOUR_SECONDS / MINUTE_SECONDS
            )
        }
}