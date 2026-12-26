package ru.n08i40k.recap.ui.card.channel

import android.graphics.Canvas
import ru.n08i40k.recap.core.palette.CardTone
import ru.n08i40k.recap.core.report.RecapPeriod
import ru.n08i40k.recap.i18n.Strings
import ru.n08i40k.recap.ui.card.BLACK
import ru.n08i40k.recap.ui.card.CardEnvironment
import ru.n08i40k.recap.ui.card.CardFrame
import ru.n08i40k.recap.ui.card.Easing
import ru.n08i40k.recap.ui.card.HapticBeat
import ru.n08i40k.recap.ui.card.LetterMotions
import ru.n08i40k.recap.ui.card.Slap
import ru.n08i40k.recap.ui.card.Span
import ru.n08i40k.recap.ui.card.WHITE

internal class ChannelIntroCard(
    environment: CardEnvironment,
    content: ChannelContent
) : ChannelCard(environment, content) {
    private enum class Wish { PICTURE, VIDEO, POLL, TEXT }

    private class Place(
        val x: Float,
        val y: Float,
        val rotation: Float,
        val width: Float,
        val height: Float,
        val wish: Wish,
    )

    private class Scrap(
        val place: Place,
        val slap: Slap,
        val tile: PostTile?,
        val poll: PollTile?,
    )

    private companion object {
        const val FIRST_SCRAP = 0.15f
        const val SCRAP_INTERVAL = 0.13f
        const val PHOTO_RADIUS = 90f
        const val PHOTO_X = 180f
        const val PHOTO_Y = 308f

        val PLACES = listOf(
            Place(74f, 162f, -9f, 108f, 136f, Wish.PICTURE),
            Place(186f, 136f, -3f, 112f, 78f, Wish.VIDEO),
            Place(298f, 156f, 8f, 118f, 96f, Wish.TEXT),
            Place(52f, 304f, 6f, 112f, 112f, Wish.TEXT),
            Place(310f, 276f, -6f, 104f, 128f, Wish.PICTURE),
            Place(60f, 452f, -7f, 126f, 104f, Wish.POLL),
            Place(304f, 418f, 7f, 124f, 84f, Wish.TEXT),
            Place(290f, 540f, -5f, 118f, 132f, Wish.PICTURE),
            Place(96f, 562f, 6f, 140f, 84f, Wish.TEXT),
            Place(196f, 510f, -3f, 92f, 112f, Wish.PICTURE)
        )
    }

    override val key = "intro"
    override val palette = environment.palette.solid(CardTone.ACCENT)

    private val scraps = arrange()

    private val photo = channelPhoto(PHOTO_RADIUS)
    private val photoSlap = Slap(FIRST_SCRAP + scraps.size * SCRAP_INTERVAL + 0.2f)
    private val periodSlap = Slap(photoSlap.landsAt + 0.4f)
    private val period = stickerOf(labels.periodName, 66f)

    override val settledAt = periodSlap.landsAt + 1.2f
    override val hapticBeats =
        scraps.map { HapticBeat(it.slap.landsAt, 0.4f) } +
                HapticBeat(photoSlap.landsAt, 1f, isBurst = true) +
                HapticBeat(periodSlap.landsAt, 0.8f)

    override val images = scraps.mapNotNull { it.tile?.image } + photo

    private val lead =
        if (channel.period == RecapPeriod.ofYear(channel.period.start.year))
            Strings.title_channel_intro_year()
        else
            Strings.title_channel_intro_lead()

    private val title = title(lead, channelName, LetterMotions.blastedAt(photoSlap.landsAt))

    override val description = "$lead. $channelName, ${labels.periodName}"

    // место берёт пост нужного вида, а если таких нет, любой оставшийся
    private fun arrange(): List<Scrap> {
        val left = (channel.gallery + channel.topPosts)
            .distinctBy { it.id }
            .filter { it.id in content.previews }
            .toMutableList()

        return PLACES.mapNotNull { place ->
            val post = left.firstOrNull { wishOf(content.previews.getValue(it.id)) == place.wish }
                ?: left.firstOrNull()
                ?: return@mapNotNull null

            left.remove(post)
            place to post
        }.mapIndexed { index, (place, post) ->
            val preview = content.previews.getValue(post.id)

            Scrap(
                place,
                Slap(FIRST_SCRAP + index * SCRAP_INTERVAL),
                tile = tileOf(post, place.width, place.height).takeIf { preview.poll == null },
                poll = preview.poll?.let {
                    PollTile(it, place.width, place.height, palette.surface, palette.surfaceText, palette.surfaceAccent)
                }
            )
        }
    }

    private fun wishOf(preview: PostPreview): Wish =
        when {
            preview.poll != null -> Wish.POLL
            preview.picture == null -> Wish.TEXT
            preview.videoSeconds != null -> Wish.VIDEO
            else -> Wish.PICTURE
        }

    override fun draw(canvas: Canvas, frame: CardFrame) {
        val time = frame.time

        for (scrap in scraps) {
            if (!scrap.slap.isVisible(time))
                continue

            val place = scrap.place
            val scale = scrap.slap.scaleAt(time)
            val rotation = place.rotation + frame.tilt * 1.5f

            scrap.tile?.draw(canvas, pen, place.x, place.y, rotation, scale, scrap.slap.liftAt(time))
            scrap.poll?.draw(
                canvas,
                pen,
                place.x,
                place.y,
                rotation,
                scale,
                Easing.outCubic(Span(scrap.slap.landsAt + 0.3f, 0.8f).at(time))
            )
        }

        drawPhoto(canvas, frame)
        pen.shockwave(canvas, PHOTO_X, PHOTO_Y, 240f, Span(photoSlap.landsAt, 0.65f).at(time), WHITE)
        period.drawSlapped(canvas, periodSlap, time, 238f, 396f, 6f)
        title.draw(canvas, time)
    }

    private fun drawPhoto(canvas: Canvas, frame: CardFrame) {
        if (!photoSlap.isVisible(frame.time))
            return

        val lift = photoSlap.liftAt(frame.time)
        val scale = photoSlap.scaleAt(frame.time)

        for (layer in 1..5)
            pen.circle(
                canvas,
                PHOTO_X,
                PHOTO_Y + 3f + lift * 20f,
                (PHOTO_RADIUS * 1.1f + layer * (1.2f + lift * 4f)) * scale,
                BLACK,
                0.06f
            )

        pen.circle(canvas, PHOTO_X, PHOTO_Y, PHOTO_RADIUS * 1.1f * scale, WHITE)
        photo.draw(canvas, PHOTO_X, PHOTO_Y, scale, -3f + frame.tilt * 2f)
    }
}
