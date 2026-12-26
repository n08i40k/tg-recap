package ru.n08i40k.recap.menu

import org.telegram.messenger.UserConfig
import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.ChatActivity
import org.telegram.ui.LaunchActivity
import ru.n08i40k.recap.i18n.Strings
import ru.n08i40k.recap.ui.build.BuildSheet
import ru.n08i40k.recap.ui.stats.StatsFragment
import ru.n08i40k.recap.util.runOnMainThread
import ru.n08i40k.shim.menu.MenuScope

class DrawerMenu {
    fun MenuScope.build() {
        inDrawerMenu("recap") {
            text = Strings.menu_recap_title()
            icon = "msg_stats"
            priority = 900

            onClick(::openRecap)
        }

        inChatActionMenu("recap_chat") {
            text = Strings.menu_chat_title()
            icon = "msg_stats"
            priority = 900

            onClick(::openChatStats)
        }
    }

    private fun openChatStats(context: Map<String, Any>) {
        val dialogId = (context["dialog_id"] as? Number)?.toLong()
            ?: (context["fragment"] as? ChatActivity)?.dialogId
            ?: return

        StatsFragment.open(UserConfig.selectedAccount, chatId = dialogId)
    }

    private fun openRecap(context: Map<String, Any>) = runOnMainThread {
        val activity = (context["fragment"] as? BaseFragment ?: LaunchActivity.getSafeLastFragment())
            ?.parentActivity
            ?: return@runOnMainThread

        val accountId = context["account"] as? Int
            ?: UserConfig.selectedAccount

        BuildSheet.open(activity, accountId)
    }
}
