package ru.n08i40k.recap.ui.card.channel

import android.graphics.Canvas
import android.graphics.Paint
import ru.n08i40k.recap.i18n.Strings
import ru.n08i40k.recap.ui.card.CardEnvironment
import ru.n08i40k.recap.ui.card.CardFrame
import ru.n08i40k.recap.ui.card.HapticBeat
import ru.n08i40k.recap.ui.card.Label
import ru.n08i40k.recap.ui.card.LetterMotions
import ru.n08i40k.recap.ui.card.Slap
import ru.n08i40k.recap.ui.card.Span
import ru.n08i40k.recap.ui.card.lerp
import ru.n08i40k.recap.ui.card.placed
import ru.n08i40k.recap.ui.card.scatter
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.sin

internal class ChannelPostsCard private constructor(
    environment: CardEnvironment,
    content: ChannelContent
) : ChannelCard(environment, content) {
    companion object {
        private const val MAX_MONTHS = 12
        private const val MAX_SHEETS = 34
        private const val FLOOR = 506f
        private const val SHEET_STEP = 10f
        private const val FIRST_SHEET = 0.3f
        private const val MONTH_DELAY = 0.09f
        private const val SHEET_DELAY = 0.075f
        private const val FALL_SECONDS = 0.35f

        fun create(environment: CardEnvironment, content: ChannelContent): ChannelPostsCard? =
            content.report
                .takeIf { it.postsByMonth.size >= 2 }
                ?.let { ChannelPostsCard(environment, content) }
    }

    override val key = "channel_posts"
    override val palette = environment.palette.plain()

    private val months = run {
        val shown = channel.postsByMonth.keys
        val last = shown.max()

        (maxOf(shown.min(), last - MAX_MONTHS + 1)..last).toList()
    }

    private val counts = months.map { channel.postsByMonth[it] ?: 0 }
    private val busiest = counts.indices.maxBy { counts[it] }
    private val postsPerSheet = ceil(counts.max() / MAX_SHEETS.toFloat()).toInt().coerceAtLeast(1)
    private val sheets = counts.map { ceil(it / postsPerSheet.toFloat()).toInt() }
    private val columnWidth = (STAGE_WIDTH - SIDE * 2) / months.size
    private val sheetWidth = minOf(columnWidth - 3f, 40f)

    private val lastLanding = sheets
        .mapIndexed { index, count -> FIRST_SHEET + index * MONTH_DELAY + count * SHEET_DELAY + FALL_SECONDS }
        .max()

    private val slap = Slap(lastLanding + 0.15f)

    override val settledAt = slap.landsAt + 1.6f
    override val hapticBeats =
        List(12) { HapticBeat(FIRST_SHEET + FALL_SECONDS + it * (lastLanding - FALL_SECONDS) / 12, 0.2f) } +
                HapticBeat(slap.landsAt, 0.9f, isBurst = true)

    private val count = Strings.title_channel_posts_main(channel.posts, labels.number(channel.posts))
    private val title = title(Strings.title_channel_posts_lead(), count, LetterMotions.stacked)
    private val sticker = stickerOf(labels.number(counts[busiest]), 58f, 120f)

    private val monthLabels = months.map { Label(labels.shortMonth(it), 16f, palette.text, align = Paint.Align.CENTER) }

    private val busiestNote = caption(
        Strings.card_channel_posts_busiest(labels.monthName(months[busiest]).lowercase()),
        slap.landsAt + 0.2f,
        18f
    )

    private val pauseNote = channel.pause
        ?.takeIf { it.days >= 2 }
        ?.let { caption(Strings.card_channel_posts_pause(it.days), slap.landsAt + 0.6f, 18f) }

    override val description = "${Strings.title_channel_posts_lead()} $count"

    private fun centerOf(index: Int): Float =
        SIDE + columnWidth * (index + 0.5f)

    override fun draw(canvas: Canvas, frame: CardFrame) {
        val time = frame.time

        for (month in months.indices) {
            for (sheet in 0 until sheets[month])
                drawSheet(canvas, month, sheet, time)

            monthLabels[month].draw(canvas, centerOf(month), 534f)
        }

        val stickerX = centerOf(busiest).coerceIn(74f, 286f)
        val stickerY = maxOf(FLOOR - sheets[busiest] * SHEET_STEP - 34f, 126f)

        pen.shockwave(canvas, stickerX, stickerY, 110f, Span(slap.landsAt, 0.6f).at(time), palette.accent)
        sticker.drawSlapped(canvas, slap, time, stickerX, stickerY, 5f)

        title.draw(canvas, time)
        busiestNote.draw(canvas, time, SIDE, 576f)
        pauseNote?.draw(canvas, time, SIDE, 610f)
    }

    private fun drawSheet(canvas: Canvas, month: Int, sheet: Int, time: Float) {
        val start = FIRST_SHEET + month * MONTH_DELAY + sheet * SHEET_DELAY
        val fall = Span(start, FALL_SECONDS).at(time)

        if (fall <= 0f)
            return

        val landed = time - start - FALL_SECONDS
        val bounce =
            if (landed > 0f)
                6f * exp(-landed * 14) * abs(sin(landed * 26))
            else
                0f

        val seed = sheet + month * 40
        val isBusiest = month == busiest && slap.isVisible(time)
        val color = when {
            isBusiest -> palette.outBubble
            sheet % 2 == 0 -> palette.surfaceHighlight
            else -> palette.accent
        }
        val line = when {
            isBusiest -> palette.onOutBubble
            sheet % 2 == 0 -> palette.surfaceText
            else -> palette.onAccent
        }

        canvas.placed(
            centerOf(month) + (scatter(seed) - 0.5f) * 4f,
            lerp(-80f, FLOOR - sheet * SHEET_STEP, fall * fall) - bounce,
            (scatter(seed + 7) - 0.5f) * 8f + (1 - fall) * (scatter(seed) - 0.5f) * 110f
        ) {
            pen.box(canvas, -sheetWidth / 2, -4.8f, sheetWidth, 9.6f, 2f, color)
            pen.box(canvas, -sheetWidth / 3, -1f, sheetWidth * (if (sheet % 3 == 0) 0.62f else 0.46f), 1.8f, 0.9f, line, 0.45f)
        }
    }
}