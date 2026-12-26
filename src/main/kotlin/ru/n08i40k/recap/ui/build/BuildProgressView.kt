package ru.n08i40k.recap.ui.build

import android.annotation.SuppressLint
import android.content.Context
import android.view.View
import android.widget.LinearLayout
import org.telegram.ui.ActionBar.Theme
import ru.n08i40k.recap.download.DownloadProgress
import ru.n08i40k.recap.i18n.Strings
import ru.n08i40k.recap.util.dp

@SuppressLint("ViewConstructor")
internal class BuildProgressView(
    context: Context,
    private val singleChatStatus: String?,
    onMinimize: () -> Unit,
    onPause: () -> Unit,
    onShow: () -> Unit,
    onStop: () -> Unit
) : LinearLayout(context) {
    private companion object {
        const val SIDE = 20
        const val STRIP_SEED = 11
    }

    private val percent = sheetText(context, "", 52f, Theme.key_dialogTextBlack, isBold = true)
    private val status = sheetText(context, "", 15f, Theme.key_dialogTextGray3)
    private val strip = HistoryStripView(context, STRIP_SEED)
    private val title =
        sheetText(context, "", 18f, Theme.key_dialogTextBlack, isBold = true)

    private val showButton = secondaryButton(Strings.build_show_now(), onShow)
    private val pauseButton = secondaryButton(Strings.build_pause(), onPause)
    private val controls = LinearLayout(context)

    init {
        orientation = VERTICAL
        setPadding(0, dp(20), 0, dp(10))

        addView(title, sideParams())

        percent.includeFontPadding = false
        addView(percent, sideParams(top = 14))
        addView(status, sideParams(top = 4))
        addView(strip, sideParams(top = 16, height = dp(56)))
        addView(
            sheetText(context, Strings.build_progress_info(), 13f, Theme.key_dialogTextGray3),
            sideParams(top = 14)
        )

        val minimizeButton = sheetButton(context, isFilled = true).apply {
            setText(Strings.build_minimize(), false)
            setOnClickListener { onMinimize() }
        }

        addView(minimizeButton, sideParams(top = 18, height = dp(52)))
        addView(showButton, sideParams(top = 6, height = dp(46)))

        val stopButton = secondaryButton(Strings.build_stop(), onStop)
            .apply { setTextColor(Theme.getColor(Theme.key_text_RedRegular)) }

        controls.addView(pauseButton, LayoutParams(0, -1, 1f))
        controls.addView(stopButton, LayoutParams(0, -1, 1f))
        addView(controls, sideParams(height = dp(46)))
    }

    private fun secondaryButton(title: String, onClick: () -> Unit) =
        sheetButton(context, isFilled = false).apply {
            setText(title, false)
            setOnClickListener { onClick() }
        }

    private fun sideParams(top: Int = 0, height: Int = -2) =
        LayoutParams(-1, height).apply { setMargins(dp(SIDE), dp(top), dp(SIDE), 0) }

    fun show(progress: DownloadProgress) {
        val chats = Strings.build_progress_chats(progress.doneChats, progress.totalChats)

        title.text =
            if (progress.isCalculating)
                Strings.build_calculating_title()
            else
                Strings.build_progress_title()

        val loadingVisibility = if (progress.isCalculating) View.GONE else View.VISIBLE

        showButton.visibility = loadingVisibility
        pauseButton.visibility = loadingVisibility

        percent.text = "${(progress.fraction * 100).toInt()}%"
        strip.setProgress(progress.fraction, isAnimated = true)

        status.text = when {
            progress.isPaused -> Strings.build_progress_paused(chats)
            progress.waitSeconds != null -> Strings.build_progress_wait(progress.waitSeconds)
            progress.totalChats == 0 -> Strings.build_progress_preparing()
            progress.isCalculating -> Strings.build_calculating_chats(chats)
            singleChatStatus != null -> singleChatStatus
            else -> Strings.build_progress_running(chats)
        }

        val pauseTitle =
            if (progress.isPaused)
                Strings.build_resume()
            else
                Strings.build_pause()

        if (pauseButton.text.text != pauseTitle)
            pauseButton.setText(pauseTitle, true)
    }

    fun showFailure() {
        title.text = Strings.build_progress_title()
        status.text = Strings.build_failed()
        controls.visibility = View.GONE
    }
}