package ru.n08i40k.recap.ui.card.channel

import android.graphics.Canvas
import android.graphics.Path
import ru.n08i40k.recap.core.channel.ChannelAudience
import ru.n08i40k.recap.core.channel.NamedCount
import ru.n08i40k.recap.i18n.Strings
import ru.n08i40k.recap.ui.card.CardEnvironment
import ru.n08i40k.recap.ui.card.CardFonts
import ru.n08i40k.recap.ui.card.CardFrame
import ru.n08i40k.recap.ui.card.Easing
import ru.n08i40k.recap.ui.card.HapticBeat
import ru.n08i40k.recap.ui.card.Label
import ru.n08i40k.recap.ui.card.LetterMotions
import ru.n08i40k.recap.ui.card.Span
import ru.n08i40k.recap.ui.card.WHITE
import ru.n08i40k.recap.ui.card.placed
import ru.n08i40k.recap.ui.card.springAt
import ru.n08i40k.recap.ui.card.textPaint
import ru.n08i40k.recap.ui.card.withAlpha
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

internal class ChannelSourcesCard private constructor(
    environment: CardEnvironment,
    content: ChannelContent,
    audience: ChannelAudience
) : ChannelCard(environment, content) {
    companion object {
        private const val MAX_LINES = 5
        private const val MIN_LINES = 2
        private const val START_X = 30f
        private const val TURN_X = 196f
        private const val HUB_X = 286f
        private const val HUB_Y = 336f
        private const val FIRST_Y = 168f
        private const val LINE_STEP = 84f
        private const val HUB_RADIUS = 48f
        private const val URL_SOURCE = "URL"

        fun create(environment: CardEnvironment, content: ChannelContent): ChannelSourcesCard? =
            content.report.audience
                ?.takeIf { it.followerSources.size >= MIN_LINES }
                ?.let { ChannelSourcesCard(environment, content, it) }
    }

    private inner class Line(index: Int, val share: Double, name: String) {
        val y = FIRST_Y + index * LINE_STEP
        val startsAt = 0.2f + index * 0.16f
        val color = environment.palette.companion(index * 67.0, if (palette.isDark) 0.66 else 0.58)
        val width = 5f + (share * 20f).toFloat()
        val trains = (share * 11).roundToInt().coerceAtLeast(1)

        val percentPaint = textPaint(38f, palette.text, CardFonts.condensed)
        val name = Label(name, 17f, palette.text, CardFonts.regular, maxWidth = 170f)
        val nameX = 22f + percentPaint.measureText(labels.percent(share)) + 8f

        private val straight = TURN_X - START_X
        private val slanted = hypot(HUB_X - TURN_X, HUB_Y - y)
        private val slope = Math.toDegrees(atan2(HUB_Y - y, HUB_X - TURN_X).toDouble()).toFloat()

        val length = straight + slanted

        fun xAt(distance: Float): Float =
            if (distance < straight)
                START_X + distance
            else
                TURN_X + (HUB_X - TURN_X) * (distance - straight) / slanted

        fun yAt(distance: Float): Float =
            if (distance < straight)
                y
            else
                y + (HUB_Y - y) * (distance - straight) / slanted

        fun rotationAt(distance: Float): Float =
            if (distance < straight)
                0f
            else
                slope

        fun trackTo(distance: Float, path: Path) {
            path.rewind()
            path.moveTo(START_X, y)

            if (distance > straight)
                path.lineTo(TURN_X, y)

            path.lineTo(xAt(distance), yAt(distance))
        }
    }

    override val key = "channel_sources"
    override val palette = environment.palette.plain()

    private val lines = shownSources(audience.followerSources).let { sources ->
        val total = sources.sumOf { it.count }.toDouble()

        sources.mapIndexed { index, source -> Line(index, source.count / total, nameOf(source)) }
    }

    override val settledAt = 4f
    override val hapticBeats = lines.map { HapticBeat(it.startsAt + 0.9f, 0.4f) } + HapticBeat(1.3f, 0.8f)

    private val title = title(
        Strings.title_channel_sources_lead(),
        Strings.title_channel_sources_main(),
        LetterMotions.flown
    )

    private val photo = channelPhoto(HUB_RADIUS)
    override val images = listOf(photo)

    private val language = audience.languages.firstOrNull()?.let { top ->
        val share = top.count / audience.languages.sumOf { it.count }.toDouble()

        caption(Strings.card_channel_sources_language(top.name.lowercase(), labels.percent(share)), 2.6f, 18f)
    }

    private val dates = statsDates()
    private val track = Path()

    override val description =
        "${Strings.title_channel_sources_lead()} ${Strings.title_channel_sources_main()}"

    private fun shownSources(sources: List<NamedCount>): List<NamedCount> {
        if (sources.size <= MAX_LINES)
            return sources

        val others = sources.drop(MAX_LINES - 1).sumOf { it.count }

        return sources.take(MAX_LINES - 1) + NamedCount(Strings.card_channel_sources_other(), others)
    }

    // названия приходят от Telegram уже переведёнными, кроме этого
    private fun nameOf(source: NamedCount): String =
        if (source.name == URL_SOURCE)
            Strings.card_channel_sources_links()
        else
            source.name.lowercase()

    override fun draw(canvas: Canvas, frame: CardFrame) {
        val time = frame.time

        lines.forEach { drawTrack(canvas, it, time) }
        lines.forEach { drawStation(canvas, it, time) }
        drawHub(canvas, time)

        title.draw(canvas, time)
        dates?.draw(canvas, SIDE, 580f, Span(1f, 0.4f).at(time))
        language?.draw(canvas, time, SIDE, 612f)
    }

    private fun drawTrack(canvas: Canvas, line: Line, time: Float) {
        val progress = Easing.outCubic(Span(line.startsAt, 1f).at(time))

        if (progress <= 0f)
            return

        line.trackTo(line.length * progress, track)
        pen.stroke.color = line.color
        pen.stroke.strokeWidth = line.width
        canvas.drawPath(track, pen.stroke)

        if (progress < 1f)
            return

        for (train in 0 until line.trains) {
            val passed = (time * 0.24f + train / line.trains.toFloat()) % 1f

            for (carriage in 0 until 3) {
                val distance = (passed * line.length - carriage * 13f).coerceAtLeast(0f)

                canvas.placed(line.xAt(distance), line.yAt(distance), line.rotationAt(distance)) {
                    pen.box(canvas, -5.5f, -2.6f, 11f, 5.2f, 2f, WHITE)
                }
            }
        }
    }

    private fun drawStation(canvas: Canvas, line: Line, time: Float) {
        pen.circle(canvas, START_X, line.y, 11f, line.color)
        pen.circle(canvas, START_X, line.y, 5.5f, palette.gradient.first())

        val alpha = Span(line.startsAt + 0.2f, 0.4f).at(time)

        if (alpha <= 0f)
            return

        val counted = Easing.outCubic(Span(line.startsAt + 0.2f, 0.8f).at(time))

        line.percentPaint.color = withAlpha(palette.text, alpha)
        canvas.drawText(labels.percent(line.share * counted), 22f, line.y - 18f, line.percentPaint)
        line.name.draw(canvas, line.nameX, line.y - 20f, alpha)
    }

    private fun drawHub(canvas: Canvas, time: Float) {
        val scale = springAt(time - 1.2f, 7f, 12f) * (1 + 0.03f * sin(time * 5).coerceAtLeast(0f))

        if (scale <= 0f)
            return

        pen.circle(canvas, HUB_X, HUB_Y, 58f * scale, palette.text)
        pen.circle(canvas, HUB_X, HUB_Y, 53f * scale, palette.gradient.first())
        photo.draw(canvas, HUB_X, HUB_Y, scale)
    }
}