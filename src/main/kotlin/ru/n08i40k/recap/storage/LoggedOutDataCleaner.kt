package ru.n08i40k.recap.storage

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.NotificationCenter.NotificationCenterDelegate
import org.telegram.messenger.UserConfig
import ru.n08i40k.recap.event.eject.EjectNotifier
import ru.n08i40k.recap.util.runOnMainThread

class LoggedOutDataCleaner(
    private val storage: MonthStorage,
    private val scope: CoroutineScope
) {
    private val observer = NotificationCenterDelegate { _, _, _ -> clean() }

    fun start() {
        clean()

        runOnMainThread {
            forEachAccount { it.addObserver(observer, NotificationCenter.appDidLogout) }
        }

        EjectNotifier.subscribe {
            runOnMainThread {
                forEachAccount { it.removeObserver(observer, NotificationCenter.appDidLogout) }
            }
        }
    }

    private fun clean() {
        scope.launch { storage.deleteUnusable() }
    }

    private fun forEachAccount(block: (NotificationCenter) -> Unit) =
        (0 until UserConfig.MAX_ACCOUNT_COUNT)
            .map(NotificationCenter::getInstance)
            .forEach(block)
}
