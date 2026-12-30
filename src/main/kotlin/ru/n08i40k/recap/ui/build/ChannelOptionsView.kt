package ru.n08i40k.recap.ui.build

import android.annotation.SuppressLint
import android.content.Context
import android.widget.LinearLayout
import org.telegram.ui.ActionBar.Theme
import ru.n08i40k.recap.core.report.RecapPeriod
import ru.n08i40k.recap.i18n.Strings
import ru.n08i40k.recap.recap.SubjectOption
import ru.n08i40k.recap.ui.card.CardLabels
import ru.n08i40k.recap.util.dp

@SuppressLint("ViewConstructor")
internal class ChannelOptionsView(
    context: Context,
    subject: SubjectOption,
    private var period: RecapPeriod,
    onPickSubject: (RecapPeriod) -> Unit,
    private val findSavedDate: (RecapPeriod, onFound: (Int?) -> Unit) -> Unit,
    onDownload: (RecapPeriod) -> Unit,
    onOpen: (RecapPeriod) -> Unit
) : LinearLayout(context) {
    private companion object {
        const val SIDE = 20
    }

    private val startButton = sheetButton(context, isFilled = true)
    private val refreshButton = sheetButton(context, isFilled = false).apply {
        setOnClickListener { onDownload(period) }
    }

    private var isSaved = false

    init {
        orientation = VERTICAL
        setPadding(0, dp(20), 0, dp(10))

        addView(
            sheetText(context, Strings.build_channel_title(), 24f, Theme.key_dialogTextBlack, isBold = true),
            sideParams(bottom = 14)
        )
        addView(
            SubjectRowView.createButton(context, subject) { onPickSubject(period) },
            sideParams(bottom = 14, height = dp(SubjectRowView.HEIGHT))
        )
        addView(
            PeriodChips(context, period) {
                period = it
                refreshButtons()
            },
            LayoutParams(-1, -2).apply { bottomMargin = dp(20) }
        )
        addView(
            sheetText(context, Strings.build_channel_info(), 14f, Theme.key_dialogTextGray3),
            sideParams(bottom = 18)
        )

        startButton.setOnClickListener {
            if (isSaved)
                onOpen(period)
            else
                onDownload(period)
        }

        addView(startButton, sideParams(height = dp(52)))
        addView(refreshButton, sideParams(top = 6, height = dp(46)))

        show(savedDate = null)
        refreshButtons()
    }

    private fun refreshButtons() {
        val requested = period

        findSavedDate(requested) { savedDate ->
            if (requested == period)
                show(savedDate)
        }
    }

    private fun show(savedDate: Int?) {
        isSaved = savedDate != null
        startButton.setText(
            if (isSaved) Strings.build_channel_open() else Strings.build_channel_start(),
            false
        )

        // место под кнопкой сохраняется, чтобы лист не прыгал
        refreshButton.visibility = if (isSaved) VISIBLE else INVISIBLE

        if (savedDate != null)
            refreshButton.setText(
                Strings.build_channel_refresh(CardLabels(period).dayAndMonth(savedDate)),
                false
            )
    }

    private fun sideParams(top: Int = 0, bottom: Int = 0, height: Int = -2) =
        LayoutParams(-1, height).apply {
            setMargins(dp(SIDE), dp(top), dp(SIDE), dp(bottom))
        }
}
