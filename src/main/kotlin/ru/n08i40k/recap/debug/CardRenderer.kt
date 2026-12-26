package ru.n08i40k.recap.debug

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.UserConfig
import org.telegram.ui.Components.AvatarDrawable
import ru.n08i40k.recap.Plugin
import ru.n08i40k.recap.core.palette.RecapPalette
import ru.n08i40k.recap.core.palette.ThemeColors
import ru.n08i40k.recap.core.report.PairReport
import ru.n08i40k.recap.core.report.RecapReport
import ru.n08i40k.recap.ui.card.CardBackground
import ru.n08i40k.recap.ui.card.CardEnvironment
import ru.n08i40k.recap.ui.card.CardLabels
import ru.n08i40k.recap.ui.card.RecapCard
import ru.n08i40k.recap.ui.card.channel.ChannelContent
import ru.n08i40k.recap.ui.card.createPlayerCards
import ru.n08i40k.recap.ui.player.PlayerOptions
import ru.n08i40k.recap.ui.player.RecapPlayerView
import ru.n08i40k.recap.util.Logger
import java.io.File

internal object CardRenderer {
    private const val WIDTH = 1080
    private const val HEIGHT = 2400
    private const val EMBLEM_LOADING_MS = 1500L

    private val mutex = Mutex()

    private class Shot(val name: String, val card: Int, val time: Float)

    // формат: имя:карточка:секунда через запятую
    private fun parse(shots: String): List<Shot> =
        shots.split(',').map {
            val (name, card, time) = it.split(':')
            Shot(name, card.toInt(), time.toFloat())
        }

    suspend fun render(
        accountId: Int,
        colors: ThemeColors,
        shots: String,
        pair: PairReport? = null,
        channel: ChannelContent? = null
    ) = mutex.withLock {
        val ownerUserId = UserConfig.getInstance(accountId).clientUserId
        val report = pair?.mine
            ?: channel?.report?.content
            ?: Plugin.getInstance().recapRepository
                .load(accountId, ownerUserId) { _, _ -> }
                .let(::withDemoTexts)
        val pattern = CardBackground.loadPattern()

        for (shot in parse(shots)) {
            val isSaved = CompletableDeferred<Unit>()

            AndroidUtilities.runOnUIThread {
                val (view, cards) = viewOf(accountId, report, colors, pattern, shot, pair, channel)

                AndroidUtilities.runOnUIThread({
                    save(view, shot.name)
                    cards.forEach { it.detach() }
                    isSaved.complete(Unit)
                }, EMBLEM_LOADING_MS)
            }

            isSaved.await()
        }

        Logger.info("[Render] all done")
    }

    private fun viewOf(
        accountId: Int,
        report: RecapReport,
        colors: ThemeColors,
        pattern: Bitmap?,
        shot: Shot,
        pair: PairReport?,
        channel: ChannelContent?
    ): Pair<View, List<RecapCard>> {
        val palette = RecapPalette(colors)
        val labels = CardLabels(report.period)

        val options = PlayerOptions(shot.card, shot.time)

        val environment = CardEnvironment(
            accountId,
            report,
            palette,
            DemoPeerDirectory,
            labels,
            options.phrasing,
            demoFirstMessages(report),
            openMessage = { _, _ -> },
            pair = pair,
            startTexts = pair?.let(DemoPair::startTexts).orEmpty(),
            channel = channel
        )

        val view = RecapPlayerView(
            ApplicationLoader.applicationContext,
            palette.card(0.0),
            options,
            {},
            {},
            {},
            {},
            {}
        )

        val cards = createPlayerCards(environment)
        val header = RecapPlayerView.Header("Рекап · ${labels.periodName}", "359 дней с сообщениями") {
            it.setImageBitmap(AvatarDrawable().apply { setInfo(3L, "Я", null) })
        }

        view.showCards(cards, header, pattern)

        // стена снимает остальные карточки, поэтому картинки нужны всем
        if (shot.card == cards.lastIndex)
            cards.forEach { it.attach(view) }
        else
            cards.getOrNull(shot.card)?.attach(view)

        return view to cards
    }

    private fun save(view: View, name: String) {
        view.measure(
            View.MeasureSpec.makeMeasureSpec(WIDTH, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(HEIGHT, View.MeasureSpec.EXACTLY)
        )
        view.layout(0, 0, WIDTH, HEIGHT)

        val bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)

        // первые кадры проигрывают переход между карточками
        repeat(12) {
            view.draw(Canvas(bitmap))
            Thread.sleep(30)
        }

        val directory = ApplicationLoader.applicationContext.getExternalFilesDir("recap-debug")
        File(directory, "$name.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        bitmap.recycle()

        Logger.info("[Render] $name is ready")
    }
}