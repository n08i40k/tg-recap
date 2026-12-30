package ru.n08i40k.recap.menu

import org.telegram.messenger.MessagesController
import org.telegram.messenger.R
import org.telegram.messenger.UserConfig
import org.telegram.messenger.UserObject
import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.ChatActivity
import org.telegram.ui.LaunchActivity
import ru.n08i40k.recap.i18n.Strings
import ru.n08i40k.recap.recap.ChannelAccess
import ru.n08i40k.recap.recap.RecapSubject
import ru.n08i40k.recap.ui.build.BuildSheet
import ru.n08i40k.recap.ui.stats.StatsFragment
import ru.n08i40k.recap.util.BulletinHelper
import ru.n08i40k.recap.util.runOnMainThread
import ru.n08i40k.shim.menu.MenuScope

class DrawerMenu {
    private companion object {
        const val PERSON_CONDITION =
            "isdef user && user != null && !user.bot && !user.self && !user.support" +
                    " && user.id != 777000 && (!(isdef encryptedChat) || encryptedChat == null)"

        const val CHANNEL_CONDITION =
            "isdef chat && chat != null && chat.broadcast && !chat.megagroup" +
                    " && (chat.creator || chat.admin_rights != null)"
    }

    fun MenuScope.build() {
        inDrawerMenu("recap") {
            text = Strings.menu_recap_title()
            subtext = Strings.menu_recap_info()
            icon = "msg_menu_stories"
            priority = 900

            onClick(::openRecap)
        }

        inClientSettings("recap") {
            text = Strings.menu_recap_title()
            subtext = Strings.menu_recap_info()
            icon = "msg_filled_stories"

            onClick(::openRecap)
        }

        inChatActionMenu("recap_pair") {
            text = Strings.menu_pair_title()
            subtext = Strings.menu_pair_subtitle()
            icon = "msg_menu_stories"
            priority = 901
            condition = PERSON_CONDITION

            onClick(::openPairRecap)
        }

        inChatActionMenu("recap_channel") {
            text = Strings.menu_channel_title()
            subtext = Strings.menu_channel_subtitle()
            icon = "msg_menu_stories"
            priority = 902
            condition = CHANNEL_CONDITION

            onClick(::openChannelRecap)
        }

        inChatActionMenu("recap_chat") {
            text = Strings.menu_chat_title()
            subtext = Strings.menu_chat_subtitle()
            icon = "msg_stats"
            priority = 900

            onClick(::openChatStats)
        }
    }

    private fun dialogIdOf(context: Map<String, Any>): Long? =
        (context["dialog_id"] as? Number)?.toLong()
            ?: (context["fragment"] as? ChatActivity)?.dialogId

    private fun openPairRecap(context: Map<String, Any>) = runOnMainThread {
        val activity = LaunchActivity.getSafeLastFragment()?.parentActivity
            ?: return@runOnMainThread

        val accountId = UserConfig.selectedAccount
        val dialogId = dialogIdOf(context)
            ?.takeIf { isPerson(accountId, it) }

        if (dialogId == null) {
            BulletinHelper.show(R.raw.error, Strings.pair_unavailable())
            return@runOnMainThread
        }

        BuildSheet.open(activity, accountId, subject = RecapSubject.Person(dialogId))
    }

    private fun openChannelRecap(context: Map<String, Any>) = runOnMainThread {
        val activity = LaunchActivity.getSafeLastFragment()?.parentActivity
            ?: return@runOnMainThread

        val accountId = UserConfig.selectedAccount
        val dialogId = dialogIdOf(context)
            ?.takeIf { ChannelAccess.find(accountId, it) != null }

        if (dialogId == null) {
            BulletinHelper.show(R.raw.error, Strings.channel_unavailable())
            return@runOnMainThread
        }

        BuildSheet.open(activity, accountId, subject = RecapSubject.Channel(dialogId))
    }

    private fun isPerson(accountId: Int, dialogId: Long): Boolean {
        val user = MessagesController.getInstance(accountId).getUser(dialogId)
            ?: return false

        return !user.bot && !UserObject.isUserSelf(user) && !UserObject.isService(user.id)
    }

    private fun openChatStats(context: Map<String, Any>) {
        val dialogId = dialogIdOf(context)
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