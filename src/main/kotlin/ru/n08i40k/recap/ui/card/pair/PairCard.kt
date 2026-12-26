package ru.n08i40k.recap.ui.card.pair

import android.graphics.Canvas
import android.graphics.Paint
import ru.n08i40k.recap.core.report.PairReport
import ru.n08i40k.recap.i18n.Strings
import ru.n08i40k.recap.ui.card.CardEnvironment
import ru.n08i40k.recap.ui.card.CardFonts
import ru.n08i40k.recap.ui.card.CardFrame
import ru.n08i40k.recap.ui.card.Label
import ru.n08i40k.recap.ui.card.PeerImage
import ru.n08i40k.recap.ui.card.RecapCard
import ru.n08i40k.recap.ui.card.WHITE
import ru.n08i40k.recap.ui.card.textPaint

internal fun nameOf(environment: CardEnvironment, pair: PairReport): String =
    environment.peers.nameOf(pair.person.chatId)
        .trim()
        .substringBefore(' ')
        .replace("*", "")
        .ifEmpty { Strings.peer_partner() }

internal abstract class PairCard(
    environment: CardEnvironment,
    protected val pair: PairReport
) : RecapCard(environment) {
    protected val labels = environment.labels
    protected val colors = environment.palette.pair
    protected val peerName = nameOf(environment, pair)

    protected inner class Avatar(isMine: Boolean, private val radius: Float) {
        val image = PeerImage(environment, pair.person.chatId.takeIf { !isMine }, radius * 2)

        fun draw(canvas: Canvas, x: Float, y: Float, scale: Float = 1f, alpha: Float = 1f, rotation: Float = 0f) {
            pen.circle(canvas, x, y, radius * RING_SCALE * scale, WHITE, alpha)
            image.draw(canvas, x, y, scale, rotation, alpha)
        }
    }

    private val myLegend by lazy { Label(Strings.pair_you(), 17f, palette.text, CardFonts.regular) }

    private val peerLegend by lazy {
        Label(peerName, 17f, palette.text, CardFonts.regular, maxWidth = 130f)
    }

    protected fun drawLegend(
        canvas: Canvas,
        baseline: Float,
        alpha: Float,
        mine: Int = colors.mine,
        theirs: Int = colors.theirs
    ): Float {
        val peerX = SIDE + 20f + myLegend.width + 20f

        pen.circle(canvas, SIDE + 7f, baseline - 5.5f, 6f, mine, alpha)
        myLegend.draw(canvas, SIDE + 20f, baseline, alpha)
        pen.circle(canvas, peerX + 7f, baseline - 5.5f, 6f, theirs, alpha)
        peerLegend.draw(canvas, peerX + 20f, baseline, alpha)

        return peerX + 20f + peerLegend.width + 20f
    }

    protected fun fillStage(canvas: Canvas, frame: CardFrame, color: Int) {
        pen.fill.color = color
        canvas.drawRect(
            -frame.sideBleed,
            -frame.topBleed,
            STAGE_WIDTH + frame.sideBleed,
            STAGE_HEIGHT + frame.bottomBleed,
            pen.fill
        )
    }

    protected fun fittedPaint(
        text: String,
        size: Float,
        maxWidth: Float,
        color: Int,
        align: Paint.Align = Paint.Align.LEFT
    ) =
        textPaint(size, color, CardFonts.condensed).apply {
            textAlign = align

            val width = measureText(text)

            if (width > maxWidth)
                textSize = size * maxWidth / width
        }

    protected companion object {
        const val RING_SCALE = 1.1f
    }
}

internal fun createPairCards(environment: CardEnvironment, pair: PairReport): List<RecapCard> {
    val isOneSided = pair.mine.volume.sent == 0 || pair.theirs.volume.sent == 0

    if (isOneSided || pair.total < MIN_PAIR_MESSAGES)
        return emptyList()

    return listOfNotNull(
        PairVolumeCard(environment, pair),
        PairMonthsCard.create(environment, pair),
        PairStartsCard.create(environment, pair),
        PairReplyCard.create(environment, pair),
        PairHoursCard.create(environment, pair),
        PairDaysCard.create(environment, pair),
        PairRecordCard.create(environment, pair),
        PairWordsCard.create(environment, pair),
        PairEmojiCard.create(environment, pair),
        PairToneCard.create(environment, pair),
        PairVoiceCard.create(environment, pair),
        PairSummaryCard(environment, pair)
    )
}

private const val MIN_PAIR_MESSAGES = 30
