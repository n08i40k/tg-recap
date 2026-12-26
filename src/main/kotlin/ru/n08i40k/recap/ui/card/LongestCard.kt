package ru.n08i40k.recap.ui.card

import android.graphics.Canvas
import android.graphics.Paint
import ru.n08i40k.recap.core.month.MessageRef
import ru.n08i40k.recap.i18n.Strings
import kotlin.math.roundToInt

internal class LongestCard(
    environment: CardEnvironment,
    private val message: MessageRef
) : RecapCard(environment) {
    companion object {
        private const val MIN_CHARS = 300
        private const val MAX_LINES = 120

        private const val SHEET_TOP = 96f
        private const val SHEET_BOTTOM = 432f
        private const val BUBBLE_LEFT = 24f
        private const val BUBBLE_WIDTH = STAGE_WIDTH - 48f
        private const val TEXT_SIZE = 17f
        private const val LINE_HEIGHT = 23f
        private const val PADDING = 15f

        private const val BUTTON_HEIGHT = 50f
        private const val BUTTON_MARGIN = 20f
        private const val SPACE_BELOW_SHEET = 140f

        private const val NOTE_SIZE = 17f
        private const val NOTE_NAME_WIDTH = 180f

        fun create(environment: CardEnvironment): LongestCard? =
            environment.report.text.longestMessage
                ?.takeIf { it.value >= MIN_CHARS }
                ?.let { LongestCard(environment, it) }
    }

    override val key = "longest"
    override val palette = environment.palette.plain()

    private val labels = environment.labels
    private val scroll = Span(0.5f, 3.4f)
    private val buttonIn = Span(3.9f, 0.4f)

    override val settledAt = 4.6f
    override val hapticBeats = listOf(HapticBeat(3.9f, 0.7f))

    private val title =
        title(Strings.title_longest_lead(), Strings.title_longest_main(), LetterMotions.risen)

    private val textPaint = textPaint(TEXT_SIZE, palette.onOutBubble, CardFonts.regular)
    private val lines = fillerLines()
    private val bubbleHeight = lines.size * LINE_HEIGHT + PADDING * 2
    private var buttonTop = STAGE_HEIGHT - BUTTON_MARGIN - BUTTON_HEIGHT

    private val counterPaint = textPaint(84f, palette.accent, CardFonts.condensed)

    private val note = environment.peers.nameOf(message.dialogId).let { name ->
        caption(
            if (name.isEmpty())
                Strings.card_longest_symbols()
            else
                Strings.card_longest_chat(Caption.fitName(name, NOTE_SIZE, NOTE_NAME_WIDTH)),
            0.6f,
            NOTE_SIZE
        )
    }

    private val button = Label(
        Strings.card_longest_open(),
        23f,
        palette.onAccent,
        align = Paint.Align.CENTER
    )

    override val description =
        "${Strings.title_longest_lead()} ${Strings.title_longest_main()}: ${labels.number(message.value)}"

    // настоящий текст с разметкой показывает сам чат, здесь только его объём
    private fun fillerLines(): List<String> {
        val phrases = Strings.card_longest_filler().split('|')
        val lines = ArrayList<String>()
        val line = StringBuilder()
        var charsLeft = message.value
        var index = 0

        while (charsLeft > 0 && lines.size < MAX_LINES) {
            val phrase = phrases[(scatter(index * 4) * phrases.size).toInt()]
            index++

            if (line.isNotEmpty() && textPaint.measureText("$line $phrase") > BUBBLE_WIDTH - PADDING * 2) {
                lines.add(line.toString())
                line.clear()
            }

            if (line.isNotEmpty())
                line.append(' ')

            line.append(phrase)
            charsLeft -= phrase.length + 1
        }

        lines.add(line.toString())

        return lines
    }

    override fun draw(canvas: Canvas, frame: CardFrame) {
        val time = frame.time
        val progress = Easing.inOut(scroll.at(time))

        buttonTop = STAGE_HEIGHT + frame.bottomBleed - frame.bottomInset - BUTTON_MARGIN - BUTTON_HEIGHT

        val sheetBottom =
            if (environment.openMessage == null)
                SHEET_BOTTOM
            else
                minOf(buttonTop - SPACE_BELOW_SHEET, SHEET_TOP + 26f + bubbleHeight)
                    .coerceAtLeast(SHEET_BOTTOM)

        val restTop = sheetBottom - bubbleHeight
        val top = lerp(SHEET_TOP + 26f, minOf(restTop, SHEET_TOP + 26f), progress)

        canvas.save()
        canvas.clipRect(0f, SHEET_TOP, STAGE_WIDTH, sheetBottom + 8f)
        pen.box(canvas, BUBBLE_LEFT, top, BUBBLE_WIDTH, bubbleHeight, 18f, palette.outBubble)

        lines.forEachIndexed { index, line ->
            val baseline = top + PADDING + index * LINE_HEIGHT + TEXT_SIZE

            if (baseline in SHEET_TOP - LINE_HEIGHT..sheetBottom + LINE_HEIGHT * 2)
                canvas.drawText(line, BUBBLE_LEFT + PADDING, baseline, textPaint)
        }

        drawSheetFade(canvas)
        canvas.restore()

        title.draw(canvas, time)

        canvas.drawText(
            labels.number((message.value * progress).roundToInt()),
            SIDE,
            sheetBottom + 82f,
            counterPaint
        )
        note.draw(canvas, time, SIDE, sheetBottom + 114f)

        if (environment.openMessage != null)
            drawButton(canvas, time)
    }

    private fun drawSheetFade(canvas: Canvas) {
        for (step in 0 until 12)
            pen.box(
                canvas,
                0f,
                SHEET_TOP + step * 2.5f,
                STAGE_WIDTH,
                2.6f,
                0f,
                palette.gradient.first(),
                1 - step / 12f
            )
    }

    private fun drawButton(canvas: Canvas, time: Float) {
        val scale = springAt(time - 3.9f, 9f, 13f)

        if (buttonIn.at(time) <= 0f)
            return

        canvas.placed(STAGE_WIDTH / 2, buttonTop + BUTTON_HEIGHT / 2, scaleX = scale) {
            pen.box(canvas, -156f, -BUTTON_HEIGHT / 2, 312f, BUTTON_HEIGHT, 13f, palette.accent)
            button.draw(canvas, 0f, 8f)
        }
    }

    override fun onTap(x: Float, y: Float, time: Float): Boolean {
        val open = environment.openMessage
            ?: return false

        if (y !in buttonTop - 6f..buttonTop + BUTTON_HEIGHT + 6f || buttonIn.at(time) < 1f)
            return false

        open(message, key)

        return true
    }
}
