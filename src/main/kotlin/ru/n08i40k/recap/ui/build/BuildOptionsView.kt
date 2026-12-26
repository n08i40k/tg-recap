package ru.n08i40k.recap.ui.build

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Outline
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import org.telegram.messenger.AndroidUtilities
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.SlideChooseView
import org.telegram.ui.Stories.recorder.ButtonWithCounterView
import ru.n08i40k.recap.core.report.RecapPeriod
import ru.n08i40k.recap.download.DownloadMode
import ru.n08i40k.recap.i18n.Strings
import ru.n08i40k.recap.ui.PeriodPicker
import ru.n08i40k.recap.ui.card.CardLabels
import ru.n08i40k.recap.ui.card.mix
import ru.n08i40k.recap.util.dp
import java.time.LocalDate

@SuppressLint("ViewConstructor")
internal class BuildOptionsView(
    context: Context,
    private var period: RecapPeriod,
    private val opensRecap: Boolean,
    private val onStart: (DownloadMode?, RecapPeriod) -> Unit,
    private val onStats: (RecapPeriod) -> Unit
) : LinearLayout(context) {
    private companion object {
        const val SIDE = 20
        const val CHIP_TINT = 0.07f
    }

    private enum class Mode(
        val download: DownloadMode?,
        val people: HistoryScope,
        val groups: HistoryScope,
        val others: HistoryScope,
    ) {
        FAST(null, HistoryScope.RECENT, HistoryScope.RECENT, HistoryScope.RECENT),
        NORMAL(DownloadMode.PEOPLE_AND_OWN, HistoryScope.ALL, HistoryScope.OWN, HistoryScope.RECENT),
        FULL(DownloadMode.EVERYTHING, HistoryScope.ALL, HistoryScope.ALL, HistoryScope.ALL),
    }

    private class ScopeRow(val strip: HistoryStripView, val status: TextView)

    private val modes = if (opensRecap) Mode.entries else Mode.entries - Mode.FAST
    private var mode = modes.first()

    private val chips = LinearLayout(context)
    private val people: ScopeRow
    private val groups: ScopeRow
    private val others: ScopeRow
    private val startButton = sheetButton(context, isFilled = true)

    init {
        orientation = VERTICAL
        setPadding(0, dp(20), 0, dp(10))

        addView(
            sheetText(context, Strings.build_title(), 24f, Theme.key_dialogTextBlack, isBold = true),
            sideParams(bottom = 14)
        )

        chips.setPadding(dp(SIDE), 0, dp(SIDE - 8), 0)
        addView(
            HorizontalScrollView(context).apply {
                isHorizontalScrollBarEnabled = false
                addView(chips)
            },
            LayoutParams(-1, -2).apply { bottomMargin = dp(8) }
        )

        addView(
            SlideChooseView(context).apply {
                setNeedDivider(false)
                setOptions(modes.indexOf(mode), *modes.map(::titleOf).toTypedArray())
                setCallback(object : SlideChooseView.Callback {
                    override fun onOptionSelected(index: Int) {
                        mode = modes[index]
                        showMode(isAnimated = true)
                    }

                    // в старых версиях клиента у метода нет реализации по умолчанию
                    override fun onTouchEnd() = Unit
                })
            },
            LayoutParams(-1, -2).apply { bottomMargin = dp(12) }
        )

        people = addScope(Strings.build_scope_people(), seed = 11)
        groups = addScope(Strings.build_scope_groups(), seed = 140)
        others = addScope(Strings.build_scope_others(), seed = 270)

        startButton.setOnClickListener { onStart(mode.download, period) }
        addView(startButton, sideParams(top = 6, height = dp(52)))

        if (opensRecap) {
            val statsButton = sheetButton(context, isFilled = false).apply {
                setText(Strings.build_stats(), false)
                setOnClickListener { onStats(period) }
            }

            addView(statsButton, sideParams(top = 6, height = dp(46)))
        }

        showPeriods()
        showMode(isAnimated = false)
    }

    private fun sideParams(top: Int = 0, bottom: Int = 0, height: Int = -2) =
        LayoutParams(-1, height).apply {
            setMargins(dp(SIDE), dp(top), dp(SIDE), dp(bottom))
        }

    private fun titleOf(mode: Mode): String =
        when (mode) {
            Mode.FAST -> Strings.build_mode_fast()
            Mode.NORMAL -> Strings.build_mode_normal()
            Mode.FULL -> Strings.build_mode_full()
        }

    private fun durationOf(mode: Mode): String =
        when (mode) {
            Mode.FAST -> Strings.build_mode_fast_time()
            Mode.NORMAL -> Strings.build_mode_normal_time()
            Mode.FULL -> Strings.build_mode_full_time()
        }

    private fun statusOf(scope: HistoryScope): String =
        when (scope) {
            HistoryScope.RECENT -> Strings.build_scope_recent()
            HistoryScope.OWN -> Strings.build_scope_own()
            HistoryScope.ALL -> Strings.build_scope_all()
        }

    private fun addScope(title: String, seed: Int): ScopeRow {
        val row = ScopeRow(
            HistoryStripView(context, seed),
            sheetText(context, "", 14f, Theme.key_dialogTextGray3)
        )

        val header = LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(
                sheetText(context, title, 15f, Theme.key_dialogTextBlack, isBold = true),
                LayoutParams(0, -2, 1f)
            )
            addView(row.status)
        }

        addView(header, sideParams(bottom = 6))
        addView(row.strip, sideParams(bottom = 16, height = dp(30)))

        return row
    }

    private fun showMode(isAnimated: Boolean) {
        for ((row, scope) in listOf(people to mode.people, groups to mode.groups, others to mode.others)) {
            row.strip.setScope(scope, isAnimated)
            row.status.text = statusOf(scope)
        }

        val title =
            if (mode == Mode.FAST)
                Strings.build_start_open()
            else
                Strings.build_start_download()

        startButton.setText(title, isAnimated)
        startButton.setSubText(durationOf(mode), isAnimated)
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
    }

    private fun addChip(title: String, isSelected: Boolean, onClick: () -> Unit) {
        val surface = Theme.getColor(Theme.key_dialogBackground)
        val accent = Theme.getColor(Theme.key_featuredStickers_addButton)

        val chip = sheetText(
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

            background = GradientDrawable().apply {
                cornerRadius = dp(18).toFloat()
                setColor(
                    if (isSelected)
                        accent
                    else
                        mix(surface, Theme.getColor(Theme.key_dialogTextBlack), CHIP_TINT)
                )
            }
        }

        chips.addView(chip, LayoutParams(-2, dp(36)).apply { rightMargin = dp(8) })
    }
}

internal fun sheetText(
    context: Context,
    value: String,
    size: Float,
    colorKey: Int,
    isBold: Boolean = false
) =
    TextView(context).apply {
        text = value
        textSize = size
        setTextColor(Theme.getColor(colorKey))

        if (isBold)
            typeface = AndroidUtilities.bold()
    }

internal fun sheetButton(context: Context, isFilled: Boolean) =
    ButtonWithCounterView(context, isFilled, null)
        .apply {
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) =
                    outline.setRoundRect(0, 0, view.width, view.height, view.height / 2f)
            }
        }
