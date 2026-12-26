package ru.n08i40k.recap.ui.card

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import ru.n08i40k.recap.core.report.GroupStats
import ru.n08i40k.recap.i18n.Strings
import kotlin.math.sin
import kotlin.math.sqrt

internal class GroupsCard private constructor(
    environment: CardEnvironment,
    groups: List<GroupStats>
) : RecapCard(environment) {
    companion object {
        private const val MAX_GROUPS = 5
        private const val MIN_GROUPS = 3
        private const val MIN_MESSAGES = 100
        private const val LISTED = 3

        private const val POUR_START = 0.7f
        private const val POUR_SECONDS = 2f

        private val PLACES = listOf(
            Triple(122f, 210f, 98f),
            Triple(274f, 158f, 66f),
            Triple(270f, 318f, 60f),
            Triple(112f, 382f, 52f),
            Triple(206f, 432f, 40f)
        )

        fun create(environment: CardEnvironment): GroupsCard? {
            val groups = environment.report.groups.top

            return groups
                .filter { environment.peers.nameOf(it.chatId).isNotEmpty() }
                .take(MAX_GROUPS)
                .takeIf { it.size >= MIN_GROUPS && groups.sumOf { group -> group.sent } >= MIN_MESSAGES }
                ?.let { GroupsCard(environment, it) }
        }
    }

    override val key = "groups"
    override val palette = environment.palette.plain()
    override val peerIds = groups.map { it.chatId }

    private val labels = environment.labels
    private val colors = environment.palette.sticker
    private val total = environment.report.groups.top.sumOf { it.sent }
    private val vessels = groups.mapIndexed(::Vessel)

    override val images = vessels.flatMap { listOf(it.avatar, it.icon) }
    override val settledAt = POUR_START + POUR_SECONDS + 2.2f
    override val hapticBeats = vessels.map { HapticBeat(it.percentSlap.landsAt, 0.5f) }

    private val title =
        title(Strings.title_groups_lead(), Strings.title_groups_main(), LetterMotions.poured)

    private val rest = (total - groups.sumOf { it.sent })
        .takeIf { it > 0 }
        ?.let {
            val others = environment.report.groups.top.size - groups.size

            caption(
                Strings.card_groups_rest(labels.number(others), labels.percent(it / total.toDouble())),
                settledAt - 0.9f,
                14.5f
            )
        }

    override val description =
        "${Strings.title_groups_lead()} ${Strings.title_groups_main()}: " +
                groups.joinToString { "${environment.peers.nameOf(it.chatId)}, ${labels.number(it.sent)}" }

    private inner class Vessel(val index: Int, group: GroupStats) {
        private val share = group.sent / total.toFloat()
        private val leaderShare = environment.report.groups.top.first().sent / total.toFloat()

        val centerX = PLACES[index].first
        val centerY = PLACES[index].second
        val level = share / leaderShare
        val radius = PLACES[index].third * lerp(0.72f, 1f, sqrt(level))

        val avatar = PeerImage(environment, group.chatId, radius * 2)
        val icon = PeerImage(environment, group.chatId, 22f)

        val percent = Sticker(
            listOf(labels.percent(share.toDouble())),
            maxOf(25f, radius * 0.46f),
            if (index == 0) colors.vivid else colors.deep,
            colors.die
        )

        val percentSlap = Slap(POUR_START + POUR_SECONDS * 0.8f + index * 0.14f)

        val name = Label(environment.peers.nameOf(group.chatId), 17f, palette.text, maxWidth = 214f)
        val count = Label(
            labels.number(group.sent),
            17f,
            palette.accent,
            align = Paint.Align.RIGHT
        )
    }

    private val wave = Path()

    override fun draw(canvas: Canvas, frame: CardFrame) {
        val time = frame.time

        title.draw(canvas, time)
        vessels.forEach { drawVessel(canvas, it, time, frame.tilt) }

        vessels.forEach {
            if (it.percentSlap.isVisible(time))
                it.percent.draw(
                    canvas,
                    it.centerX + it.radius * if (it.index == 0) 0.3f else 0.55f,
                    it.centerY + it.radius * 0.78f,
                    if (it.index % 2 == 0) -5f else 5f,
                    it.percentSlap.scaleAt(time),
                    it.percentSlap.liftAt(time)
                )
        }

        vessels.take(LISTED).forEach { vessel ->
            val progress = Easing.outCubic(Span(POUR_START + POUR_SECONDS + 0.5f + vessel.index * 0.12f, 0.4f).at(time))
            val y = 512f + vessel.index * 30f

            vessel.icon.draw(canvas, SIDE + 11f, y, progress, alpha = progress)
            vessel.name.draw(canvas, SIDE + 32f, y + 6f, progress)
            vessel.count.draw(canvas, STAGE_WIDTH - SIDE, y + 6f, progress)
        }

        rest?.draw(canvas, time, SIDE, 616f)
    }

    private fun drawVessel(canvas: Canvas, vessel: Vessel, time: Float, tilt: Float) {
        val pop = springAt(time - 0.15f - vessel.index * 0.12f, 7f, 11f)

        if (pop <= 0f)
            return

        val radius = vessel.radius
        val poured = Easing.outCubic(Span(POUR_START + vessel.index * 0.15f, POUR_SECONDS).at(time))
        val fill = vessel.level * poured
        val surface = radius - 2 * radius * fill * 0.97f

        canvas.placed(
            vessel.centerX,
            vessel.centerY + noise(time * 0.9f + vessel.index * 3) * 2f,
            scaleX = pop
        ) {
            pen.circle(canvas, 0f, 0f, radius + 4f, palette.surfaceHighlight)
            vessel.avatar.draw(canvas, 0f, 0f, alpha = 0.28f)

            wave.rewind()
            wave.moveTo(-radius - 4f, radius + 4f)

            var x = -radius - 4f

            while (x <= radius + 4f) {
                val ripple = sin(x * 0.07f + time * 2.6f + vessel.index) * 3.4f
                wave.lineTo(x, surface + (ripple + x * tilt * 0.3f) * if (fill < 0.99f) 1f else 0f)
                x += 4f
            }

            wave.lineTo(radius + 4f, radius + 4f)
            wave.close()

            canvas.save()
            canvas.clipPath(wave)
            vessel.avatar.draw(canvas, 0f, 0f)
            canvas.restore()

            pen.ring(canvas, 0f, 0f, radius + 3f, 3f, palette.accent, 0.25f + 0.75f * fill)
        }
    }
}