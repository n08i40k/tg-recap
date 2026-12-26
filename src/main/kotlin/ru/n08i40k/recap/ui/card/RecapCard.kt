package ru.n08i40k.recap.ui.card

import android.graphics.Canvas
import android.graphics.Paint
import android.text.Layout
import android.view.View
import org.telegram.tgnet.TLRPC
import ru.n08i40k.recap.core.month.MessageRef
import ru.n08i40k.recap.core.palette.CardPalette
import ru.n08i40k.recap.core.palette.RecapPalette
import ru.n08i40k.recap.core.report.PairReport
import ru.n08i40k.recap.core.report.RecapReport
import ru.n08i40k.recap.ui.card.channel.ChannelContent
import ru.n08i40k.recap.ui.card.channel.ChannelIntroCard
import ru.n08i40k.recap.ui.card.channel.createChannelCards
import ru.n08i40k.recap.ui.card.pair.PairIntroCard
import ru.n08i40k.recap.ui.card.pair.createPairCards
import kotlin.math.roundToInt

internal class CardEnvironment(
    val accountId: Int,
    val report: RecapReport,
    val palette: RecapPalette,
    val peers: PeerDirectory,
    val labels: CardLabels,
    val phrasing: Phrasing,
    val firstMessages: Map<Long, String> = emptyMap(),
    val gifts: List<TLRPC.Document> = emptyList(),
    val openMessage: ((MessageRef, cardKey: String) -> Unit)? = null,
    val pair: PairReport? = null,
    val startTexts: Map<Int, String> = emptyMap(),
    val channel: ChannelContent? = null,
)

internal class CardFrame(
    val time: Float,
    val tilt: Float,
    val bottomBleed: Float,
    val sideBleed: Float,
    val pixelScale: Float,
    val bottomInset: Float = 0f,
    val topBleed: Float = 0f,
)

internal abstract class RecapCard(
    protected val environment: CardEnvironment
) {
    companion object {
        const val STAGE_WIDTH = 360f
        const val STAGE_HEIGHT = 640f

        const val SIDE = 24f

        private const val READING_SECONDS = 5f
    }

    abstract val key: String
    abstract val palette: CardPalette
    abstract val settledAt: Float
    abstract val description: String

    open val peerIds: List<Long> = emptyList()

    protected open val images: List<CardImage> = emptyList()

    open val isReady: Boolean
        get() = images.all { it.isReady }

    open val hapticBeats: List<HapticBeat> = emptyList()

    val duration: Float
        get() = settledAt + READING_SECONDS

    protected val pen = Pen()

    protected fun title(lead: String?, main: String, motion: LetterMotion, maxWidth: Float = 312f) =
        Lettering(lead, main, palette.text, palette.accent, motion, maxWidth = maxWidth)

    protected fun caption(
        text: String,
        startsAt: Float,
        size: Float = 17f,
        width: Float = STAGE_WIDTH - SIDE * 2,
        alignment: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL
    ) = Caption(text, CaptionStyle(palette.text, palette.accent, size), startsAt, width, alignment)

    protected fun stat(
        value: Int,
        label: String,
        startsAt: Float,
        size: Float = 46f,
        align: Paint.Align = Paint.Align.LEFT,
        maxWidth: Float = 150f,
        format: (Int) -> String = environment.labels::number
    ) = StatFigure(
        { progress -> format((value * progress).roundToInt()) },
        label,
        size,
        palette.accent,
        palette.text,
        startsAt,
        align,
        maxWidth
    )

    abstract fun draw(canvas: Canvas, frame: CardFrame)

    open fun attach(view: View) = images.forEach { it.attach(view) }

    open fun detach() = images.forEach { it.detach() }

    open fun onTap(x: Float, y: Float, time: Float): Boolean = false
}

internal fun createCards(environment: CardEnvironment): List<RecapCard> {
    if (environment.pair != null)
        return createPairCards(environment, environment.pair)

    if (environment.channel != null)
        return createChannelCards(environment, environment.channel)

    if (environment.report.volume.sent == 0)
        return emptyList()

    val cards = listOfNotNull(
        VolumeCard(environment),
        ToneCard.create(environment),
        LongestCard.create(environment),
        RhythmCard.create(environment),
        DaysCard.create(environment),
        PeopleCard.create(environment),
        MonthPeopleCard.create(environment),
        StreaksCard.create(environment),
        NewPeopleCard.create(environment),
        FadedChatsCard.create(environment),
        ReplyCard.create(environment),
        WordsCard.create(environment),
        MonthWordsCard.create(environment),
        EmojiCard.create(environment),
        ReactionsCard.create(environment),
        MediaCard.create(environment),
        VoiceCard.create(environment),
        CallsCard.create(environment),
        GroupsCard.create(environment),
        LoginsCard.create(environment),
        GiftsCard.create(environment),
        SummaryCard.create(environment)
    )

    val wall = WallCard(environment, cards.filter { it !is SummaryCard })

    return cards + wall
}

internal fun createPlayerCards(environment: CardEnvironment): List<RecapCard> {
    val cards = createCards(environment)

    if (cards.isEmpty())
        return cards

    val intro = environment.pair
        ?.let { PairIntroCard(environment, it) }
        ?: environment.channel?.let { ChannelIntroCard(environment, it) }
        ?: IntroCard(environment)

    return listOf(intro) + cards
}