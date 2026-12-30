package ru.n08i40k.recap.ui.build

import android.app.Activity
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.SharedConfig
import org.telegram.ui.ActionBar.BottomSheet
import ru.n08i40k.recap.Plugin
import ru.n08i40k.recap.event.eject.EjectNotifier
import ru.n08i40k.recap.recap.RecapSubject
import ru.n08i40k.recap.recap.SubjectCatalog
import ru.n08i40k.recap.util.runOnMainThread

internal class SubjectPicker(
    activity: Activity,
    private val accountId: Int,
    private val selected: RecapSubject,
    onPicked: (RecapSubject) -> Unit
) : BottomSheet(activity, true), EjectNotifier.Delegate {
    private val catalog = SubjectCatalog(accountId)

    private val content = SubjectPickerView(activity, catalog.find(RecapSubject.Account)) {
        dismiss()
        onPicked(it)
    }

    private var loading: Job? = null
    private var unsubscribeFromEject: (() -> Unit)? = null

    init {
        setCustomView(content)
    }

    // иначе лист перехватывает прокрутку списка
    override fun canDismissWithSwipe(): Boolean =
        false

    override fun onStart() {
        super.onStart()

        if (unsubscribeFromEject != null)
            return

        unsubscribeFromEject = EjectNotifier.subscribe(this)
        loading = Plugin.getInstance().backgroundScope.launch {
            val options = catalog.load()

            runOnMainThread { content.show(options, showsChannels = selected is RecapSubject.Channel) }
        }
    }

    override fun onStop() {
        loading?.cancel()
        unsubscribeFromEject?.invoke()
        unsubscribeFromEject = null

        super.onStop()
    }

    override fun dismiss() {
        AndroidUtilities.hideKeyboard(content)
        super.dismiss()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)

        if (SharedConfig.appLocked)
            dismiss()
    }

    override fun onEject() = runOnMainThread { dismiss() }
}
