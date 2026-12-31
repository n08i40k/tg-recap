package ru.n08i40k.recap.settings

import android.app.Activity
import kotlinx.coroutines.launch
import org.telegram.messenger.UserConfig
import org.telegram.messenger.browser.Browser
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.LaunchActivity
import ru.n08i40k.recap.Plugin
import ru.n08i40k.recap.i18n.Strings
import ru.n08i40k.recap.storage.HiddenChats
import ru.n08i40k.recap.tl.TlUser
import ru.n08i40k.recap.ui.build.BuildSheet
import ru.n08i40k.recap.ui.share.ShareTarget
import ru.n08i40k.recap.ui.stats.StatsFragment
import ru.n08i40k.recap.ui.support.SupportBottomSheet
import ru.n08i40k.recap.util.BulletinHelper
import ru.n08i40k.recap.util.runOnMainThread
import ru.n08i40k.shim.settings.SettingsScope

class PluginSettingsScreen {
    companion object {
        private const val REPOSITORY_URL = "https://github.com/n08i40k/tg-recap"
    }

    fun SettingsScope.build() {
        header(Strings.settings_recap_header())

        text {
            text = Strings.settings_recap_open()
            icon = "msg_menu_stories"
            accent = true

            onClick {
                withActivity { BuildSheet.open(it, UserConfig.selectedAccount) }
            }
        }

        text {
            text = Strings.settings_stats_open()
            icon = "msg_stats"

            onClick { StatsFragment.open(UserConfig.selectedAccount) }
        }

        divider(Strings.settings_recap_info())

        header(Strings.settings_data_header())

        text {
            text = Strings.settings_hidden_reset()
            icon = "msg_contacts"

            onClick {
                HiddenChats.clear(UserConfig.getInstance(UserConfig.selectedAccount).clientUserId)
                BulletinHelper.success(Strings.settings_hidden_reset_done())
            }
        }

        text {
            text = Strings.settings_data_delete()
            icon = "msg_delete"
            red = true

            onClick { withActivity(::confirmDeletion) }
        }

        divider(Strings.settings_data_info())

        header(Strings.settings_project_header())

        text {
            text = Strings.settings_project_github()
            icon = "msg_link"
            linkAlias = "github"

            onClick { withActivity { Browser.openUrl(it, REPOSITORY_URL) } }
        }

        text {
            text = Strings.settings_project_support()
            icon = "media_like_active"
            accent = true
            linkAlias = "support"

            onClick { openSupport() }
        }
    }

    private fun openSupport() = runOnMainThread {
        val fragment = LaunchActivity.getSafeLastFragment()
            ?: return@runOnMainThread

        val accountId = UserConfig.selectedAccount
        val user = TlUser.current(accountId)
            ?: return@runOnMainThread

        SupportBottomSheet.open(fragment, accountId, user.raw)
    }

    private fun withActivity(block: (Activity) -> Unit) = runOnMainThread {
        LaunchActivity.getSafeLastFragment()
            ?.parentActivity
            ?.let(block)
    }

    private fun confirmDeletion(activity: Activity) {
        AlertDialog.Builder(activity)
            .setTitle(Strings.settings_data_delete())
            .setMessage(Strings.settings_data_delete_message())
            .setNegativeButton(Strings.dialog_cancel(), null)
            .setPositiveButton(Strings.settings_data_delete_confirm()) { _, _ -> deleteData() }
            .show()
    }

    private fun deleteData() {
        val plugin = Plugin.getInstance()

        plugin.backgroundScope.launch {
            plugin.downloadManager.stop()
            plugin.recapRepository.deleteAll()
            HiddenChats.clearAllExcept(emptyList())
            ShareTarget.deleteFiles()
            BulletinHelper.success(Strings.settings_data_delete_done())
        }
    }
}
