package ru.n08i40k.recap.ui

import android.content.Context
import org.telegram.ui.ActionBar.AlertDialog
import ru.n08i40k.recap.core.month.monthOf
import ru.n08i40k.recap.core.report.RecapPeriod
import ru.n08i40k.recap.i18n.Strings
import ru.n08i40k.recap.ui.card.CardLabels
import java.time.LocalDate

internal object PeriodPicker {
    private const val MONTHS_IN_YEAR = 12

    fun showAll(context: Context, onPicked: (RecapPeriod) -> Unit) {
        val today = LocalDate.now()
        val currentMonth = monthOf(today.year, today.monthValue)
        val firstYear = RecapPeriod.ALL_TIME.start.year

        show(
            context,
            Strings.period_title(),
            years = (firstYear..today.year).toList(),
            months = (currentMonth - MONTHS_IN_YEAR + 1..currentMonth).toList(),
            onReset = null,
            onPicked
        )
    }

    fun showStored(
        context: Context,
        title: String,
        months: List<Int>,
        onReset: (() -> Unit)? = null,
        onPicked: (RecapPeriod) -> Unit
    ) =
        show(
            context,
            title,
            months.map { it / MONTHS_IN_YEAR }.distinct(),
            months,
            onReset,
            onPicked
        )

    private fun show(
        context: Context,
        title: String,
        years: List<Int>,
        months: List<Int>,
        onReset: (() -> Unit)?,
        onPicked: (RecapPeriod) -> Unit
    ) {
        val periods = listOf(RecapPeriod.ALL_TIME) +
                years.sortedDescending().map(RecapPeriod::ofYear) +
                months.sortedDescending()
                    .map { RecapPeriod.ofMonth(it / MONTHS_IN_YEAR, it % MONTHS_IN_YEAR + 1) }

        val names = periods
            .map { CardLabels(it).periodName.replaceFirstChar(Char::titlecase) }
            .toTypedArray<CharSequence>()

        val builder = AlertDialog.Builder(context)
            .setTitle(title)
            .setItems(names) { _, index -> onPicked(periods[index]) }
            .setNegativeButton(Strings.dialog_cancel(), null)

        if (onReset != null)
            builder.setNeutralButton(Strings.period_reset()) { _, _ -> onReset() }

        builder.show()
    }
}
