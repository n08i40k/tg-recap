package ru.n08i40k.recap.ui.build

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.telegram.messenger.ApplicationLoader
import org.telegram.ui.LaunchActivity
import ru.n08i40k.recap.download.DownloadManager
import ru.n08i40k.recap.download.DownloadRequest
import ru.n08i40k.recap.download.DownloadState
import ru.n08i40k.recap.event.eject.EjectNotifier
import ru.n08i40k.recap.ui.player.PlayerOptions
import ru.n08i40k.recap.ui.player.RecapPlayerDialog
import ru.n08i40k.recap.util.dp
import ru.n08i40k.recap.util.runOnMainThread

class ProgressBubble(
    private val scope: CoroutineScope,
    private val downloads: DownloadManager
) : EjectNotifier.Delegate {
    // новое окно открывается без кружка
    private val activityCallbacks = object : Application.ActivityLifecycleCallbacks {
        override fun onActivityResumed(activity: Activity) = render()
        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
        override fun onActivityStarted(activity: Activity) = Unit
        override fun onActivityPaused(activity: Activity) = Unit
        override fun onActivityStopped(activity: Activity) = Unit
        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
        override fun onActivityDestroyed(activity: Activity) = Unit
    }

    private val application = ApplicationLoader.applicationContext as Application

    private var view: ProgressBubbleView? = null
    private var state: DownloadState = DownloadState.Idle
    private var hiddenRequest: DownloadRequest? = null

    var isSheetOpen = false
        set(value) {
            field = value
            render()
        }

    fun start() {
        EjectNotifier.subscribe(this)
        application.registerActivityLifecycleCallbacks(activityCallbacks)

        scope.launch {
            downloads.state.collect { newState ->
                runOnMainThread {
                    state = newState
                    render()
                }
            }
        }
    }

    // пока идёт загрузка, кружок остаётся и после просмотра готовой части
    fun markSeen() {
        if (downloads.state.value !is DownloadState.Running)
            hide()
    }

    private fun hide() {
        hiddenRequest = downloads.request
        render()
    }

    private fun render() {
        val isShown = state != DownloadState.Idle
                && !isSheetOpen
                && hiddenRequest !== downloads.request

        val activity = LaunchActivity.instance

        if (!isShown || activity == null || activity.isDestroyed) {
            remove()
            return
        }

        attachTo(activity).show(state)
    }

    private fun attachTo(activity: Activity): ProgressBubbleView {
        val container = activity.window.decorView as ViewGroup

        view
            ?.takeIf { it.parent === container }
            ?.let { return it }

        remove()

        val size = dp(ProgressBubbleView.SIZE)

        return ProgressBubbleView(activity, onTap = { open(activity) }, onThrownAway = ::hide)
            .also {
                view = it
                container.addView(it, FrameLayout.LayoutParams(size, size, Gravity.TOP or Gravity.LEFT))
            }
    }

    private fun remove() {
        (view?.parent as? ViewGroup)?.removeView(view)
        view = null
    }

    private fun open(activity: Activity) {
        val request = downloads.request
            ?: return

        if (state !is DownloadState.Finished) {
            val hasFailed = state is DownloadState.Failed

            if (hasFailed)
                hide()

            BuildSheet.open(
                activity,
                request.accountId,
                request.period,
                request.subject,
                showsFailure = hasFailed
            )
            return
        }

        hide()
        RecapPlayerDialog.open(
            activity,
            request.accountId,
            PlayerOptions(period = request.period, subject = request.subject)
        )
    }

    override fun onEject() {
        application.unregisterActivityLifecycleCallbacks(activityCallbacks)
        runOnMainThread(::remove)
    }
}
