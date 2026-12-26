package ru.n08i40k.recap.ui.player

import android.app.Activity
import android.app.Dialog
import android.content.DialogInterface
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.Window
import android.view.WindowManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.FlagSecureReason
import org.telegram.messenger.ImageReceiver
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.NotificationCenter.NotificationCenterDelegate
import org.telegram.messenger.R
import org.telegram.messenger.SharedConfig
import org.telegram.messenger.UserConfig
import org.telegram.tgnet.TLRPC
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.Components.AvatarDrawable
import org.telegram.ui.LaunchActivity
import org.telegram.ui.StatisticActivity
import ru.n08i40k.recap.Plugin
import ru.n08i40k.recap.cache.CacheInvalidatedException
import ru.n08i40k.recap.core.month.MessageRef
import ru.n08i40k.recap.core.palette.CardPalette
import ru.n08i40k.recap.core.palette.RecapPalette
import ru.n08i40k.recap.core.report.PairReport
import ru.n08i40k.recap.core.report.RecapPeriod
import ru.n08i40k.recap.core.report.RecapReport
import ru.n08i40k.recap.event.eject.EjectNotifier
import ru.n08i40k.recap.i18n.Strings
import ru.n08i40k.recap.recap.ChannelAccess
import ru.n08i40k.recap.recap.ChannelPosts
import ru.n08i40k.recap.recap.FirstMessages
import ru.n08i40k.recap.recap.RecapSubject
import ru.n08i40k.recap.recap.ReceivedGifts
import ru.n08i40k.recap.storage.HiddenChats
import ru.n08i40k.recap.ui.card.CardBackground
import ru.n08i40k.recap.ui.card.CardEnvironment
import ru.n08i40k.recap.ui.card.CardLabels
import ru.n08i40k.recap.ui.card.NewPeopleCard
import ru.n08i40k.recap.ui.card.PeerDirectory
import ru.n08i40k.recap.ui.card.RecapCard
import ru.n08i40k.recap.ui.card.StreaksCard
import ru.n08i40k.recap.ui.card.TelegramPeerDirectory
import ru.n08i40k.recap.ui.card.channel.ChannelContent
import ru.n08i40k.recap.ui.card.createPlayerCards
import ru.n08i40k.recap.ui.card.currentThemeColors
import ru.n08i40k.recap.ui.card.pair.PairStartsCard
import ru.n08i40k.recap.ui.card.pair.nameOf
import ru.n08i40k.recap.ui.share.ShareSheet
import ru.n08i40k.recap.ui.stats.StatsFragment
import ru.n08i40k.recap.util.BulletinHelper
import ru.n08i40k.recap.util.Logger
import ru.n08i40k.recap.util.runOnMainThread
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap

internal class RecapPlayerDialog private constructor(
    private val activity: Activity,
    private val accountId: Int,
    private val options: PlayerOptions
) : Dialog(activity), EjectNotifier.Delegate {
    companion object {
        private const val PRELOADED_CHATS = 20
        private const val HEADER_LETTERS_SIZE = 16f
        private const val INTRO_KEY = "intro"
        private const val FIRST_SHARED_KEY = "volume"

        fun open(activity: Activity, accountId: Int, options: PlayerOptions = PlayerOptions()) {
            if (SharedConfig.appLocked || activity.isFinishing)
                return

            RecapPlayerDialog(activity, accountId, options).show()
        }
    }

    private class Content(
        val report: RecapReport,
        val peers: PeerDirectory,
        val firstMessages: Map<Long, String>,
        val gifts: List<TLRPC.Document>,
        val pattern: Bitmap?,
        val pair: PairReport? = null,
        val startTexts: MutableMap<Int, String> = ConcurrentHashMap(),
        val channel: ChannelContent? = null,
    )

    private val playerView = RecapPlayerView(
        context,
        recapPalette().card(0.0),
        options,
        ::dismiss,
        ::share,
        ::hide,
        ::openStats,
        ::applySystemBars
    )

    private val themeObserver = NotificationCenterDelegate { _, _, _ -> onThemeChanged() }

    private var content: Content? = null
    private var loading: Job? = null
    private var shareSheet: ShareSheet? = null
    private var unsubscribeFromEject: (() -> Unit)? = null
    private var flagSecure: FlagSecureReason? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        requestWindowFeature(Window.FEATURE_NO_TITLE)

        super.onCreate(savedInstanceState)

        setContentView(playerView)

        window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            decorView.setPadding(0, 0, 0, 0)
            setLayout(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT
            )
            addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            drawBehindSystemBars(this)

            flagSecure = FlagSecureReason(this) { !AndroidUtilities.allowScreenCapture() }
        }

        applySystemBars(recapPalette().card(0.0))
        load()
    }

    @Suppress("DEPRECATION")
    private fun drawBehindSystemBars(window: Window) {
        window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT

        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                    View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
            window.isNavigationBarContrastEnforced = false

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
    }

    private fun applySystemBars(palette: CardPalette) {
        val decorView = window?.decorView
            ?: return

        AndroidUtilities.setLightStatusBar(decorView, !palette.isDark)
        AndroidUtilities.setLightNavigationBar(decorView, !palette.isDark)
    }

    private fun recapPalette() = RecapPalette(
        options.themeColors ?: currentThemeColors()
    )

    private fun load() {
        val plugin = Plugin.getInstance()
        val ownerUserId = UserConfig.getInstance(accountId).clientUserId

        fun showProgress(done: Int, total: Int) {
            playerView.post { playerView.showProgress(done / total.toFloat()) }
        }

        loading = plugin.backgroundScope.launch {
            try {
                val loaded = when (val subject = options.subject) {
                    RecapSubject.Account ->
                        loadAccount(
                            plugin.recapRepository
                                .load(accountId, ownerUserId, options.period, onProgress = ::showProgress)
                                .let(options.prepareReport)
                        )

                    is RecapSubject.Person ->
                        plugin.recapRepository
                            .loadPair(accountId, ownerUserId, options.period, subject.chatId, ::showProgress)
                            ?.let(::loadPair)

                    is RecapSubject.Channel -> loadChannel(plugin, ownerUserId, subject.chatId)
                }

                runOnMainThread {
                    content = loaded

                    if (loaded != null)
                        showContent()
                    else
                        playerView.showMessage(emptyMessage())
                }

                loaded?.let { loadStartTexts(it) }
            } catch (_: CacheInvalidatedException) {
                runOnMainThread { dismiss() }
            }
        }
    }

    private suspend fun loadAccount(report: RecapReport): Content = coroutineScope {
        val peers = options.peers ?: TelegramPeerDirectory.load(
            accountId,
            chatIdsOf(report)
        )

        val firstMessages = async {
            if (options.peers == null)
                FirstMessages(accountId).load(NewPeopleCard.shownIds(report.people.top))
            else
                emptyMap()
        }

        val gifts = async {
            if ((report.account?.gifts ?: 0) > 0)
                ReceivedGifts(accountId).load(report.period)
            else
                emptyList()
        }

        Content(
            report,
            peers,
            firstMessages.await(),
            gifts.await(),
            CardBackground.loadPattern()
        )
    }

    private fun loadPair(pair: PairReport): Content =
        Content(
            pair.mine,
            options.peers ?: TelegramPeerDirectory.load(accountId, listOf(pair.person.chatId)),
            emptyMap(),
            emptyList(),
            CardBackground.loadPattern(),
            pair
        )

    private suspend fun loadChannel(plugin: Plugin, ownerUserId: Long, dialogId: Long): Content? {
        val chat = ChannelAccess.find(accountId, dialogId)
            ?: return null

        val period = options.period ?: RecapPeriod.default(LocalDate.now())

        val report = plugin.recapRepository.loadChannel(ownerUserId, dialogId, period)
            ?: return null

        val posts = ChannelPosts(accountId, chat)

        return coroutineScope {
            val previews = async { posts.loadPreviews(report) }

            val subscriberIds = async {
                if (report.audience != null)
                    posts.loadSubscribers()
                else
                    emptyList()
            }

            val shownSubscribers = subscriberIds.await()

            Content(
                report.content,
                options.peers ?: TelegramPeerDirectory.load(accountId, shownSubscribers + dialogId),
                emptyMap(),
                emptyList(),
                CardBackground.loadPattern(),
                channel = ChannelContent(report, previews.await(), shownSubscribers)
            )
        }
    }

    private fun emptyMessage(): String =
        when (options.subject) {
            RecapSubject.Account -> Strings.player_empty()
            is RecapSubject.Person -> Strings.pair_empty()

            is RecapSubject.Channel ->
                if (ChannelAccess.find(accountId, options.subject.chatId) == null)
                    Strings.channel_unavailable()
                else
                    Strings.channel_empty()
        }

    private suspend fun loadStartTexts(content: Content) {
        val pair = content.pair
            ?: return

        val dates = PairStartsCard.shownStarts(pair).map { it.date }

        FirstMessages(accountId).loadStarts(pair.person.chatId, dates, content.startTexts::put)
    }

    private fun chatIdsOf(report: RecapReport): List<Long> =
        report.people.top.map { it.chatId } +
                report.people.bestByMonth.values +
                report.streaks?.active.orEmpty().take(StreaksCard.SHOWN_STREAKS).map { it.chatId } +
                listOfNotNull(report.text.longestMessage?.dialogId) +
                report.groups.top.take(PRELOADED_CHATS).map { it.chatId } +
                report.calls.top.take(PRELOADED_CHATS).map { it.chatId }

    private fun share(card: RecapCard) {
        val content = content
            ?: return

        playerView.isPaused = true

        shareSheet = ShareSheet(
            activity,
            accountId,
            content.report,
            content.peers,
            content.gifts,
            recapPalette(),
            options.phrasing,
            content.pattern,
            card.key.takeIf { it != INTRO_KEY } ?: FIRST_SHARED_KEY,
            content.pair,
            content.startTexts,
            content.channel,
            onShared = ::dismiss
        ).apply {
            setOnDismissListener(DialogInterface.OnDismissListener { playerView.isPaused = false })
            show()
        }
    }

    private fun openMessage(message: MessageRef, cardKey: String) {
        dismiss()

        ReturnButton.openChat(activity, message) {
            open(
                activity,
                accountId,
                PlayerOptions(
                    subject = options.subject,
                    period = options.period,
                    firstKey = cardKey,
                    phrasing = options.phrasing
                )
            )
        }
    }

    private fun openStats() {
        val subject = options.subject

        if (subject is RecapSubject.Channel) {
            openChannelStats(subject.chatId)
            return
        }

        dismiss()
        StatsFragment.open(accountId, options.period, (options.subject as? RecapSubject.Person)?.chatId)
    }

    // подробная статистика канала есть в самом клиенте
    private fun openChannelStats(dialogId: Long) {
        val chat = ChannelAccess.find(accountId, dialogId)
            ?.takeIf { content?.channel?.report?.audience != null && accountId == UserConfig.selectedAccount }

        if (chat == null) {
            BulletinHelper.show(R.raw.error, Strings.channel_stats_unavailable())
            return
        }

        dismiss()
        LaunchActivity.getSafeLastFragment()?.presentFragment(StatisticActivity.create(chat, false))
    }

    private fun hide(card: RecapCard) {
        val content = content
            ?: return

        playerView.isPaused = true

        val names = card.peerIds
            .map { Strings.player_hide_item(content.peers.nameOf(it)) }
            .toTypedArray<CharSequence>()

        AlertDialog.Builder(context)
            .setTitle(Strings.player_hide_title())
            .setItems(names) { _, index ->
                HiddenChats.add(
                    UserConfig.getInstance(accountId).clientUserId,
                    card.peerIds[index]
                )
                load()
            }
            .setNegativeButton(Strings.dialog_cancel(), null)
            .show()
            .setOnDismissListener(DialogInterface.OnDismissListener { playerView.isPaused = false })
    }

    private fun showContent() {
        val content = content
            ?: return

        if (!isShowing)
            return

        val labels = CardLabels(content.report.period)
        val environment =
            CardEnvironment(
                accountId,
                content.report,
                recapPalette(),
                content.peers,
                labels,
                options.phrasing,
                content.firstMessages,
                content.gifts,
                ::openMessage.takeIf { accountId == UserConfig.selectedAccount },
                content.pair,
                content.startTexts,
                content.channel
            )
        val cards = createPlayerCards(environment)

        Logger.info(
            "[Player] cards: ${cards.joinToString { it.key }}; " +
                    "first messages: ${content.firstMessages.size}; gifts: ${content.gifts.size}"
        )

        if (cards.isEmpty()) {
            playerView.showMessage(emptyMessage())
            return
        }

        val names = content.pair?.let { Strings.pair_names(nameOf(environment, it)) }
            ?: content.channel?.let { content.peers.nameOf(it.report.channelId) }

        val header = RecapPlayerView.Header(
            names
                ?.let { Strings.player_pair_title(it, labels.periodName) }
                ?: Strings.player_title(labels.periodName),
            content.channel
                ?.let { Strings.player_channel_subtitle(labels.dayAndMonth(it.report.savedAt)) }
                ?: subtitleOf(content.report)
        ) { bindHeaderAvatar(it, content) }

        val firstIndex = cards.indexOfFirst { it.key == options.firstKey }
            .takeIf { it >= 0 }
            ?: options.firstCard

        playerView.showCards(cards, header, content.pattern, firstIndex)
    }

    private fun bindHeaderAvatar(receiver: ImageReceiver, content: Content) {
        val chatId = content.pair?.person?.chatId
            ?: content.channel?.report?.channelId

        if (chatId != null) {
            content.peers.bindAvatar(chatId, receiver, AndroidUtilities.dp(HEADER_LETTERS_SIZE))
            return
        }

        val user = UserConfig.getInstance(accountId).currentUser

        receiver.setForUserOrChat(user, AvatarDrawable(user))
    }

    private fun subtitleOf(report: RecapReport): String {
        val completeness = report.completeness

        return if (completeness.partialChats + completeness.unknownChats > 0)
            Strings.player_subtitle_cache(completeness.daysWithData)
        else
            Strings.player_subtitle_full(completeness.daysWithData)
    }

    private fun onThemeChanged() {
        playerView.setStartPalette(recapPalette().card(0.0))
        showContent()
    }

    override fun onStart() {
        super.onStart()

        unsubscribeFromEject = EjectNotifier.subscribe(this)
        flagSecure?.attach()
        NotificationCenter.getGlobalInstance()
            .addObserver(themeObserver, NotificationCenter.didSetNewTheme)
    }

    override fun onStop() {
        NotificationCenter.getGlobalInstance()
            .removeObserver(themeObserver, NotificationCenter.didSetNewTheme)
        loading?.cancel()
        shareSheet?.dismiss()
        flagSecure?.detach()
        unsubscribeFromEject?.invoke()
        unsubscribeFromEject = null

        super.onStop()
    }

    // код-пароль открывается поверх плеера и забирает фокус
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)

        if (SharedConfig.appLocked)
            dismiss()
    }

    override fun onEject() = runOnMainThread { dismiss() }
}