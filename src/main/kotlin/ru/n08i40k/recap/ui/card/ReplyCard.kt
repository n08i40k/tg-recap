package ru.n08i40k.recap.ui.card

import android.graphics.Canvas
import ru.n08i40k.recap.core.report.PersonStats
import ru.n08i40k.recap.i18n.Strings
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sin

internal class ReplyCard private constructor(
    environment: CardEnvironment,
    people: List<PersonStats>
) : RecapCard(environment) {
    companion object {
        private const val MAX_PEOPLE = 5
        private const val MIN_PEOPLE = 2
        private const val MIN_SENT = 30

        private const val RULER_X = 84f
        private const val NAME_WIDTH = 172f
        private const val RULER_TOP = 116f
        private const val RULER_BOTTOM = 496f
        private const val MIN_GAP = 58f
        private const val LAST_GAP = 70f
        private const val NOTE_SIZE = 17f
        private const val NOTE_NAME_WIDTH = 188f

        private const val FIRST_DROP = 0.4f
        private const val DROP_INTERVAL = 0.42f
        private const val FALL_SECONDS = 0.34f

        private val TICKS = listOf(1, 10, 60, 600, 3600, 6 * 3600)

        // у пары, где отвечают редко, медиана случайна
        fun create(environment: CardEnvironment): ReplyCard? {
            val people = environment.report.people.top
                .filter { !it.isNameHidden && it.sent >= MIN_SENT && it.myReplyMedianSeconds != null }
                .filter { environment.peers.nameOf(it.chatId).isNotEmpty() }
                .take(MAX_PEOPLE)
                .sortedBy { it.myReplyMedianSeconds }

            if (people.size < MIN_PEOPLE)
                return null

            return ReplyCard(environment, people)
        }
    }

    override val key = "reply"
    override val palette = environment.palette.plain()
    override val peerIds = people.map { it.chatId }

    private val labels = environment.labels
    private val fastest = secondsOf(people.first())
    private val slowest = secondsOf(people.last()).coerceAtLeast(fastest + 1)

    private val drops = arrange(people)
    private val slam = drops.last()

    override val images = drops.map { it.avatar }
    override val settledAt = slam.landsAt + 1.8f
    override val hapticBeats =
        drops.dropLast(1).map { HapticBeat(it.landsAt, 0.35f) } +
                HapticBeat(slam.landsAt, 1f, isBurst = true)

    private val title =
        title(Strings.title_reply_lead(), Strings.title_reply_main(), LetterMotions.rushed)

    private val ticks = TICKS
        .filter { it in fastest..slowest }
        .map { it to Label(labels.briefDuration(it), 14.5f, palette.secondaryText, CardFonts.regular) }

    private val slowestPaint = textPaint(66f, palette.accent, CardFonts.condensed).apply {
        val width = measureText(labels.briefDuration(slam.seconds))

        if (width > 312f)
            textSize = 66f * 312f / width
    }

    private val slowestNote = run {
        val name = Caption.fitName(environment.peers.nameOf(slam.chatId), NOTE_SIZE, NOTE_NAME_WIDTH)

        val phrases = listOf(
            Strings.card_reply_slowest(name),
            Strings.card_reply_slowest_longest(name)
        )

        caption(environment.phrasing.pick("reply.slowest", phrases), slam.landsAt + 0.35f, NOTE_SIZE)
    }

    private val usual = listOfNotNull(
        environment.report.people.myReplyMedianSeconds
            ?.let { Strings.card_reply_usual(labels.briefDuration(it)) },
        environment.report.people.peerReplyMedianSeconds
            ?.let { Strings.card_reply_peers(labels.briefDuration(it)) }
    )
        .takeIf { it.isNotEmpty() }
        ?.let { caption(environment.phrasing.pick("reply.usual", it), slam.landsAt + 0.8f, 15.5f) }

    override val description =
        "${Strings.title_reply_lead()} ${Strings.title_reply_main()}: " +
                drops.joinToString { "${environment.peers.nameOf(it.chatId)}, ${labels.briefDuration(it.seconds)}" }

    private fun secondsOf(person: PersonStats): Int =
        (person.myReplyMedianSeconds ?: 1).coerceAtLeast(1)

    private fun positionOf(seconds: Int): Float =
        lerp(
            RULER_TOP + 30f,
            RULER_BOTTOM - 40f,
            ln(seconds / fastest.toFloat()) / ln(slowest / fastest.toFloat())
        )

    private fun arrange(people: List<PersonStats>): List<Drop> {
        val centers = people.map { positionOf(secondsOf(it)) }.toFloatArray()

        fun gapAbove(index: Int) = if (index == centers.lastIndex) LAST_GAP else MIN_GAP

        for (index in 1 until centers.size)
            centers[index] = maxOf(centers[index], centers[index - 1] + gapAbove(index))

        val overflow = centers.last() - (RULER_BOTTOM - 40f)

        if (overflow > 0f) {
            centers[centers.lastIndex] = RULER_BOTTOM - 40f

            for (index in centers.lastIndex - 1 downTo 0)
                centers[index] = minOf(centers[index], centers[index + 1] - gapAbove(index + 1))
        }

        return people.mapIndexed { index, person -> Drop(index, person, centers[index], index == people.lastIndex) }
    }

    private inner class Drop(index: Int, person: PersonStats, val centerY: Float, val isLast: Boolean) {
        val chatId = person.chatId
        val seconds = secondsOf(person)
        val markY = positionOf(seconds)
        val startsAt = FIRST_DROP + index * DROP_INTERVAL + if (isLast) 0.55f else 0f
        val landsAt = startsAt + FALL_SECONDS

        val avatar = PeerImage(environment, chatId, if (isLast) 66f else 48f)
        val time = Label(labels.briefDuration(seconds), 22f, palette.text, maxWidth = NAME_WIDTH)

        val name = Label(
            environment.peers.nameOf(chatId),
            17f,
            palette.text,
            CardFonts.regular,
            maxWidth = NAME_WIDTH
        )
    }

    override fun draw(canvas: Canvas, frame: CardFrame) {
        val time = frame.time
        val impact = time - slam.landsAt
        val shake = if (impact > 0f) 8f * exp(-6f * impact) else 0f

        title.draw(canvas, time)

        canvas.save()
        canvas.translate(noise(time * 60f) * shake, sin(time * 55f) * shake)

        val drawn = Easing.outCubic(Span(0.1f, 0.6f).at(time))

        pen.line(
            canvas,
            RULER_X,
            RULER_TOP,
            RULER_X,
            lerp(RULER_TOP, RULER_BOTTOM, drawn),
            3f,
            palette.surfaceHighlight
        )

        for ((seconds, label) in ticks) {
            val y = positionOf(seconds)

            pen.line(canvas, RULER_X - 12f, y, RULER_X, y, 2.5f, palette.surfaceHighlight, drawn)
            label.draw(canvas, RULER_X - 20f - label.width, y + 5f, drawn)
        }

        drops.forEach { drawDrop(canvas, it, time, impact) }
        canvas.restore()

        if (impact > 0f) {
            canvas.placed(SIDE, 562f, scaleX = lerp(1.25f, 1f, springAt(impact, 9f, 18f))) {
                canvas.drawText(labels.briefDuration(slam.seconds), 0f, 0f, slowestPaint)
            }

            slowestNote.draw(canvas, time, SIDE, 592f)
            usual?.draw(canvas, time, SIDE, 622f)
        }
    }

    private fun drawDrop(canvas: Canvas, drop: Drop, time: Float, impact: Float) {
        val seconds = time - drop.startsAt

        if (seconds <= 0f)
            return

        val fall = (seconds / FALL_SECONDS).coerceAtMost(1f)
        val settled = seconds - FALL_SECONDS
        val bounce = if (settled > 0f && !drop.isLast) sin(settled * 22f) * 9f * exp(-6f * settled) else 0f
        val y = lerp(-90f, drop.centerY, fall * fall) + bounce
        val avatarX = RULER_X + if (drop.isLast) 52f else 46f
        val dim = if (drop.isLast) 1f else 1 - 0.25f * Easing.smooth((impact / 0.5f).coerceIn(0f, 1f))

        if (drop.isLast)
            pen.shockwave(canvas, avatarX, drop.centerY, 170f, impact / 0.7f, palette.accent)

        if (settled > 0f) {
            pen.line(canvas, RULER_X, drop.markY, avatarX - 25f, y, 3f, palette.accent, dim)
            pen.circle(canvas, RULER_X, drop.markY, 5f, palette.accent, dim)
        }

        if (drop.isLast)
            pen.circle(canvas, avatarX, y, 37f, palette.accent)

        drop.avatar.draw(canvas, avatarX, y, alpha = dim)

        if (!drop.isLast) {
            drop.time.draw(canvas, avatarX + 34f, y - 1f, (settled * 6).coerceAtMost(1f) * dim)
            drop.name.draw(canvas, avatarX + 34f, y + 19f, (settled * 6).coerceAtMost(1f) * dim)
        }
    }
}