package ru.n08i40k.recap.ui.build

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import org.telegram.ui.ActionBar.Theme
import ru.n08i40k.recap.core.report.RecapPeriod
import ru.n08i40k.recap.i18n.Strings
import ru.n08i40k.recap.ui.PeriodPicker
import ru.n08i40k.recap.ui.card.CardLabels
import ru.n08i40k.recap.ui.card.mix
import ru.n08i40k.recap.util.dp
import java.time.LocalDate

@SuppressLint("ViewConstructor")
internal class PeriodChips(
    context: Context,
    private var period: RecapPeriod,
    private val onChosen: (RecapPeriod) -> Unit
) : HorizontalScrollView(context) {
    private companion object {
        const val SIDE = 20
    }

    private val chips = LinearLayout(context)

    init {
        isHorizontalScrollBarEnabled = false
        chips.setPadding(dp(SIDE), 0, dp(SIDE - 8), 0)
        addView(chips)
        showPeriods()
    }

    private fun showPeriods() {
        val today = LocalDate.now()

        val periods = listOf(
            RecapPeriod.ofYear(today.year),
            RecapPeriod.ofYear(today.year - 1),
            RecapPeriod.ofMonth(today.year, today.monthValue),
            RecapPeriod.ALL_TIME
        )

        chips.removeAllViews()

        (listOf(period).filter { it !in periods } + periods).forEach { option ->
            val name = CardLabels(option).periodName.replaceFirstChar(Char::titlecase)

            addChip(name, isSelected = option == period) { choose(option) }
        }

        addChip(Strings.build_period_other(), isSelected = false) {
            PeriodPicker.showAll(context, ::choose)
        }
    }

    private fun choose(period: RecapPeriod) {
        this.period = period
        showPeriods()
        onChosen(period)
    }

    private fun addChip(title: String, isSelected: Boolean, onClick: () -> Unit) {
        chips.addView(
            sheetChip(context, title, isSelected, onClick),
            LinearLayout.LayoutParams(-2, dp(36)).apply { rightMargin = dp(8) }
        )
    }
}

private const val SURFACE_TINT = 0.07f

internal fun sheetSurface(radius: Int, isAccent: Boolean = false) =
    GradientDrawable().apply {
        cornerRadius = dp(radius).toFloat()
        setColor(
            if (isAccent)
                Theme.getColor(Theme.key_featuredStickers_addButton)
            else
                mix(
                    Theme.getColor(Theme.key_dialogBackground),
                    Theme.getColor(Theme.key_dialogTextBlack),
                    SURFACE_TINT
                )
        )
    }

internal fun sheetChip(context: Context, title: String, isSelected: Boolean, onClick: () -> Unit) =
    sheetText(
        context,
        title,
        15f,
        if (isSelected) Theme.key_featuredStickers_buttonText else Theme.key_dialogTextBlack,
        isBold = true
    ).apply {
        this.isSelected = isSelected
        gravity = Gravity.CENTER
        setPadding(dp(15), 0, dp(15), 0)
        setOnClickListener { onClick() }
        background = sheetSurface(radius = 18, isAccent = isSelected)
    }