package ru.n08i40k.recap.ui.build

import android.app.Activity
import android.widget.FrameLayout
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.telegram.messenger.SharedConfig
import org.telegram.messenger.UserConfig
import org.telegram.ui.ActionBar.BottomSheet
import ru.n08i40k.recap.Plugin
import ru.n08i40k.recap.core.report.RecapPeriod
import ru.n08i40k.recap.download.DownloadMode
import ru.n08i40k.recap.download.DownloadRequest
import ru.n08i40k.recap.download.DownloadState
import ru.n08i40k.recap.event.eject.EjectNotifier
import ru.n08i40k.recap.i18n.Strings
import ru.n08i40k.recap.recap.RecapSubject
import ru.n08i40k.recap.ui.player.PlayerOptions
import ru.n08i40k.recap.ui.player.RecapPlayerDialog
import ru.n08i40k.recap.ui.stats.StatsFragment
import ru.n08i40k.recap.util.runOnMainThread
import java.time.LocalDate

internal class BuildSheet private constructor(
    private val activity: Activity,
    private val accountId: Int,
    private var period: RecapPeriod?,
    private var subject: RecapSubject,
    private val onReady: (() -> Unit)?
) : BottomSheet(activity, false), EjectNotifier.Delegate {
    companion object {
        fun open(
            activity: Activity,
            accountId: Int,
            period: RecapPeriod? = null,
            subject: RecapSubject = RecapSubject.Account,
            onReady: (() -> Unit)? = null
        ) {
            if (SharedConfig.appLocked || activity.isFinishing)
                return

            BuildSheet(activity, accountId, period, subject, onReady).show()
        }
    }

    private val downloads = Plugin.getInstance().downloadManager
    private val content = FrameLayout(activity)
    private var progressView: BuildProgressView? = null

    private var observing: Job? = null
    private var unsubscribeFromEject: (() -> Unit)? = null

    init {
        setCustomView(content)

        if (downloads.state.value is DownloadState.Running) {
            downloads.request?.let {
                period = it.period
                subject = it.subject
            }

            showProgress()
        } else {
            showModes()
        }
    }

    private fun showModes() {
        progressView = null
        content.removeAllViews()

        val shownPeriod = period ?: RecapPeriod.default(LocalDate.now())

        if (subject is RecapSubject.Person) {
            content.addView(PairOptionsView(activity, shownPeriod, ::start))
            return
        }

        if (subject is RecapSubject.Channel) {
            content.addView(
                ChannelOptionsView(
                    activity,
                    shownPeriod,
                    ::findSavedDate,
                    onDownload = { start(DownloadMode.EVERYTHING, it) },
                    onOpen = { start(null, it) }
                )
            )
            return
        }

        content.addView(
            BuildOptionsView(
                activity,
                shownPeriod,
                opensRecap = onReady == null,
                onStart = ::start,
                onStats = {
                    dismiss()
                    StatsFragment.open(accountId, it)
                }
            )
        )
    }

    private fun findSavedDate(period: RecapPeriod, onFound: (Int?) -> Unit) {
        val channelId = (subject as? RecapSubject.Channel)?.chatId
            ?: return

        val ownerUserId = UserConfig.getInstance(accountId).clientUserId

        Plugin.getInstance().backgroundScope.launch {
            val savedDate = Plugin.getInstance().recapRepository
                .loadChannel(ownerUserId, channelId, period)
                ?.savedAt

            runOnMainThread { onFound(savedDate) }
        }
    }

    private fun showProgress(): BuildProgressView {
        val view = BuildProgressView(
            activity,
            singleChatStatus = when (subject) {
                RecapSubject.Account -> null
                is RecapSubject.Person -> Strings.build_pair_progress()
                is RecapSubject.Channel -> Strings.build_channel_progress()
            },
            onPause = ::togglePause,
            onShow = ::showResult,
            onStop = {
                downloads.stop()
                dismiss()
            }
        )

        progressView = view
        content.removeAllViews()
        content.addView(view)

        return view
    }

    private fun render(state: DownloadState) {
        when (state) {
            is DownloadState.Running ->
                (progressView ?: showProgress()).show(state.progress)

            is DownloadState.Finished ->
                if (progressView != null)
                    showResult()

            is DownloadState.Failed ->
                progressView?.showFailure() ?: Unit

            DownloadState.Idle -> Unit
        }
    }

    private fun togglePause() {
        val state = downloads.state.value as? DownloadState.Running
            ?: return

        downloads.setPaused(!state.progress.isPaused)
    }

    private fun start(mode: DownloadMode?, period: RecapPeriod) {
        this.period = period

        if (mode == null) {
            showResult()

            return
        }

        downloads.start(DownloadRequest(accountId, subject, mode, period))
        showProgress()
    }

    private fun showResult() {
        dismiss()

        if (onReady != null)
            onReady()
        else
            RecapPlayerDialog.open(activity, accountId, PlayerOptions(period = period, subject = subject))
    }

    override fun onStart() {
        super.onStart()

        if (unsubscribeFromEject != null)
            return

        unsubscribeFromEject = EjectNotifier.subscribe(this)
        observing = Plugin.getInstance().backgroundScope.launch {
            downloads.state.collect { state -> runOnMainThread { render(state) } }
        }
    }

    override fun onStop() {
        observing?.cancel()
        unsubscribeFromEject?.invoke()
        unsubscribeFromEject = null

        super.onStop()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)

        if (SharedConfig.appLocked)
            dismiss()
    }

    override fun onEject() = runOnMainThread { dismiss() }
}