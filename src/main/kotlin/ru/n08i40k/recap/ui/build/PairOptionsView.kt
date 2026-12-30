package ru.n08i40k.recap.ui.build

import android.annotation.SuppressLint
import android.content.Context
import android.widget.LinearLayout
import org.telegram.ui.ActionBar.Theme
import ru.n08i40k.recap.core.report.RecapPeriod
import ru.n08i40k.recap.download.DownloadMode
import ru.n08i40k.recap.i18n.Strings
import ru.n08i40k.recap.recap.SubjectOption
import ru.n08i40k.recap.util.dp

@SuppressLint("ViewConstructor")
internal class PairOptionsView(
    context: Context,
    subject: SubjectOption,
    private var period: RecapPeriod,
    onPickSubject: (RecapPeriod) -> Unit,
    onStart: (DownloadMode?, RecapPeriod) -> Unit
) : LinearLayout(context) {
    private companion object {
        const val SIDE = 20
        const val STRIP_SEED = 11
    }

    init {
        orientation = VERTICAL
        setPadding(0, dp(20), 0, dp(10))

        addView(
            sheetText(context, Strings.build_pair_title(), 24f, Theme.key_dialogTextBlack, isBold = true),
            sideParams(bottom = 14)
        )
        addView(
            SubjectRowView.createButton(context, subject) { onPickSubject(period) },
            sideParams(bottom = 14, height = dp(SubjectRowView.HEIGHT))
        )
        addView(
            PeriodChips(context, period) { period = it },
            LayoutParams(-1, -2).apply { bottomMargin = dp(20) }
        )

        val strip = HistoryStripView(context, STRIP_SEED)
            .apply { setScope(HistoryScope.ALL, isAnimated = false) }

        addView(strip, sideParams(bottom = 14, height = dp(48)))
        addView(
            sheetText(context, Strings.build_pair_info(), 14f, Theme.key_dialogTextGray3),
            sideParams(bottom = 18)
        )

        val startButton = sheetButton(context, isFilled = true).apply {
            setText(Strings.build_pair_start(), false)
            setOnClickListener { onStart(DownloadMode.PEOPLE_AND_OWN, period) }
        }

        val openButton = sheetButton(context, isFilled = false).apply {
            setText(Strings.build_show_now(), false)
            setOnClickListener { onStart(null, period) }
        }

        addView(startButton, sideParams(height = dp(52)))
        addView(openButton, sideParams(top = 6, height = dp(46)))
    }

    private fun sideParams(top: Int = 0, bottom: Int = 0, height: Int = -2) =
        LayoutParams(-1, height).apply {
            setMargins(dp(SIDE), dp(top), dp(SIDE), dp(bottom))
        }
}
