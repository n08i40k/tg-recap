package ru.n08i40k.recap.ui.stats

import android.app.Activity
import android.content.Context
import android.os.Bundle
import android.view.View
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import org.telegram.messenger.UserConfig
import org.telegram.ui.ChatActivity
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import org.telegram.ui.Components.UniversalFragment
import org.telegram.ui.LaunchActivity
import ru.n08i40k.recap.Plugin
import ru.n08i40k.recap.cache.CacheInvalidatedException
import ru.n08i40k.recap.core.month.MessageRef
import ru.n08i40k.recap.core.report.RecapPeriod
import ru.n08i40k.recap.core.report.RecapReport
import ru.n08i40k.recap.download.DownloadState
import ru.n08i40k.recap.event.eject.EjectNotifier
import ru.n08i40k.recap.i18n.Strings
import ru.n08i40k.recap.ui.PeriodPicker
import ru.n08i40k.recap.ui.build.BuildSheet
import ru.n08i40k.recap.ui.card.CardLabels
import ru.n08i40k.recap.ui.card.PeerDirectory
import ru.n08i40k.recap.ui.card.TelegramPeerDirectory
import ru.n08i40k.recap.util.runOnMainThread
import java.time.LocalDate

internal class StatsFragment(
    private val accountId: Int,
    private var period: RecapPeriod? = null,
    private val chatId: Long? = null,
    private val options: StatsOptions = StatsOptions()
) : UniversalFragment(), EjectNotifier.Delegate {
    companion object {
        private const val PERIOD_ID = 1
        private const val COMPARE_ID = 2
        private const val DOWNLOAD_ID = 3
        private const val FIRST_DYNAMIC_ID = 1000

        private const val COLLAPSED_ROWS = 5

        fun open(accountId: Int, period: RecapPeriod? = null, chatId: Long? = null) = runOnMainThread {
            LaunchActivity.getSafeLastFragment()
                ?.presentFragment(StatsFragment(accountId, period, chatId))
        }
    }

    private class Content(
        val report: RecapReport,
        val comparison: StatsSection?,
        val sections: List<StatsSection>,
        val peers: PeerDirectory,
        val months: List<Int>,
    )

    private class ItemView(val id: Int, val view: View)

    private val ownerUserId = UserConfig.getInstance(accountId).clientUserId

    private var content: Content? = null
    private var progressPercent = 0
    private var comparedPeriod: RecapPeriod? = null

    private val expandedSections = HashSet<String>()
    private val expandButtons = HashMap<Int, String>()
    private val views = HashMap<StatsItem, ItemView>()
    private var nextId = FIRST_DYNAMIC_ID

    private var loading: Job? = null
    private var observing: Job? = null
    private var unsubscribeFromEject: (() -> Unit)? = null

    init {
        currentAccount = accountId
    }

    override fun onFragmentCreate(): Boolean {
        unsubscribeFromEject = EjectNotifier.subscribe(this)

        observing = Plugin.getInstance().backgroundScope.launch {
            Plugin.getInstance().downloadManager.state
                .drop(1)
                .collect { state ->
                    if (state is DownloadState.Finished)
                        runOnMainThread { load() }
                }
        }

        load()

        return super.onFragmentCreate()
    }

    override fun onFragmentDestroy() {
        loading?.cancel()
        observing?.cancel()
        unsubscribeFromEject?.invoke()

        super.onFragmentDestroy()
    }

    // смена темы создаёт экран заново, а цвета строк берутся при создании
    override fun createView(context: Context): View {
        views.clear()

        return super.createView(context)
    }

    override fun getTitle(): CharSequence =
        chatId
            ?.let { content?.peers?.nameOf(it) }
            ?.ifEmpty { null }
            ?: Strings.stats_title()

    private fun load() {
        loading?.cancel()

        loading = Plugin.getInstance().backgroundScope.launch {
            try {
                val loaded = loadContent()

                runOnMainThread { show(loaded) }
            } catch (_: CacheInvalidatedException) {
                runOnMainThread { close() }
            }
        }
    }

    private suspend fun loadContent(): Content {
        val repository = Plugin.getInstance().recapRepository

        val report = loadReport(period)
        val comparison = comparedPeriod
            ?.let { StatsComparison.build(report, loadReport(it)) }

        val peers = options.peers
            ?: TelegramPeerDirectory.load(accountId, chatIdsOf(report))

        return Content(
            report,
            comparison,
            StatsSections(accountId, report, peers, isChat = chatId != null).build(),
            peers,
            repository.findMonths(ownerUserId)
        )
    }

    private suspend fun loadReport(period: RecapPeriod?): RecapReport =
        Plugin.getInstance().recapRepository
            .load(accountId, ownerUserId, period, chatId, ::showProgress)
            .let(options.prepareReport)

    private fun showProgress(done: Int, total: Int) {
        val percent = done * 100 / total.coerceAtLeast(1)

        if (content != null || percent == progressPercent)
            return

        progressPercent = percent
        runOnMainThread { listView?.adapter?.update(false) }
    }

    private fun chatIdsOf(report: RecapReport): List<Long> =
        listOfNotNull(chatId) +
                report.people.top.map { it.chatId } +
                report.groups.top.map { it.chatId } +
                report.calls.top.map { it.chatId } +
                report.groups.forwardSources.map { it.term.toLong() }

    private fun show(loaded: Content) {
        content = loaded
        views.clear()

        actionBar?.setTitle(title)
        listView?.adapter?.update(true)
    }

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        val content = content

        if (content == null) {
            items.add(UItem.asShadow(Strings.stats_loading(progressPercent)))
            return
        }

        addHeader(items, content)

        content.comparison?.let { addSection(items, it, content) }
        content.sections.forEach { addSection(items, it, content) }

        if (content.sections.isEmpty())
            items.add(UItem.asShadow(Strings.stats_empty()))
    }

    private fun addHeader(items: ArrayList<UItem>, content: Content) {
        val periodName = CardLabels(content.report.period).periodName

        items.add(UItem.asButton(PERIOD_ID, Strings.period_title(), periodName))
        items.add(
            UItem.asButton(
                COMPARE_ID,
                Strings.stats_compare(),
                comparedPeriod?.let { CardLabels(it).periodName } ?: Strings.stats_compare_none()
            )
        )

        val completeness = content.report.completeness
        val isPartial = completeness.partialChats + completeness.unknownChats > 0

        if (isPartial)
            items.add(UItem.asButton(DOWNLOAD_ID, Strings.stats_download()).accent())

        items.add(UItem.asShadow(describeCompleteness(content.report, isPartial)))
    }

    private fun describeCompleteness(report: RecapReport, isPartial: Boolean): String {
        val completeness = report.completeness

        if (chatId != null)
            return if (isPartial)
                Strings.stats_completeness_chat_partial()
            else
                Strings.stats_completeness_chat_full()

        return Strings.stats_completeness(
            completeness.daysWithData,
            completeness.elapsedDays,
            completeness.fullChats,
            completeness.fullChats + completeness.partialChats + completeness.unknownChats
        )
    }

    private fun addSection(items: ArrayList<UItem>, section: StatsSection, content: Content) {
        items.add(UItem.asHeader(section.title))

        val isCollapsed = section.isCollapsible
                && section.items.size > COLLAPSED_ROWS + 1
                && section.title !in expandedSections

        val shown =
            if (isCollapsed)
                section.items.take(COLLAPSED_ROWS)
            else
                section.items

        for (item in shown) {
            val itemView = views.getOrPut(item) { ItemView(nextId++, createItemView(item, content)) }

            items.add(UItem.asCustom(itemView.id, itemView.view))
        }

        if (isCollapsed) {
            val id = expandButtons.entries
                .firstOrNull { it.value == section.title }
                ?.key
                ?: nextId++.also { expandButtons[it] = section.title }

            items.add(UItem.asButton(id, Strings.stats_show_all(section.items.size)).accent())
        }

        items.add(UItem.asShadow(section.info))
    }

    private fun createItemView(item: StatsItem, content: Content): View {
        val context = requireNotNull(context)

        return when (item) {
            is StatsItem.Row -> StatsRowView(context, item, accountId, content.peers, ::open)
            is StatsItem.Bars -> BarChartView(context, item)
            is StatsItem.Heatmap -> HeatmapView(context, item)
        }
    }

    private fun open(target: StatsTarget) {
        when (target) {
            is StatsTarget.Chat ->
                presentFragment(StatsFragment(accountId, period, target.chatId, options))

            is StatsTarget.Message -> openMessage(target.message)
        }
    }

    private fun openMessage(message: MessageRef) {
        val arguments = Bundle().apply {
            if (message.dialogId > 0)
                putLong("user_id", message.dialogId)
            else
                putLong("chat_id", -message.dialogId)

            putInt("message_id", message.messageId)
        }

        if (accountId == UserConfig.selectedAccount)
            presentFragment(ChatActivity(arguments))
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        val activity = parentActivity
            ?: return

        when (item.id) {
            PERIOD_ID -> pickPeriod(activity)
            COMPARE_ID -> pickComparedPeriod(activity)

            DOWNLOAD_ID ->
                BuildSheet.open(activity, accountId, period ?: RecapPeriod.default(LocalDate.now())) {}

            else -> {
                expandedSections.add(expandButtons[item.id] ?: return)
                listView.adapter.update(true)
            }
        }
    }

    private fun pickPeriod(activity: Activity) =
        PeriodPicker.showStored(activity, Strings.period_title(), content?.months.orEmpty()) {
            period = it
            load()
        }

    private fun pickComparedPeriod(activity: Activity) {
        val onReset = { compareWith(null) }

        PeriodPicker.showStored(
            activity,
            Strings.stats_compare(),
            content?.months.orEmpty(),
            onReset.takeIf { comparedPeriod != null },
            ::compareWith
        )
    }

    private fun compareWith(period: RecapPeriod?) {
        comparedPeriod = period
        load()
    }

    override fun onLongClick(item: UItem, view: View, position: Int, x: Float, y: Float): Boolean =
        false

    private fun close() {
        if (LaunchActivity.getSafeLastFragment() === this)
            finishFragment(false)
        else
            removeSelfFromStack()
    }

    override fun onEject() = runOnMainThread { close() }
}