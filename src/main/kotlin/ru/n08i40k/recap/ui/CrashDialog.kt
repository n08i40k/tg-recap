package ru.n08i40k.recap.ui

import org.telegram.messenger.AndroidUtilities
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.LaunchActivity
import ru.n08i40k.recap.Plugin
import ru.n08i40k.recap.extension.format
import ru.n08i40k.recap.i18n.Strings
import ru.n08i40k.recap.util.getClientVersionName

object CrashDialog {
    fun show(message: String, exception: Throwable) {
        AndroidUtilities.runOnUIThread {
            val fragment = LaunchActivity.getSafeLastFragment()
                ?: return@runOnUIThread

            val dialog = AlertDialog.Builder(fragment.context)
                .setTitle(Strings.dialog_crash_title())
                .setMessage(Strings.dialog_crash_message(message))
                .setPositiveButton(Strings.dialog_crash_copy()) { _, _ ->
                    AndroidUtilities.addToClipboard(buildReport(message, exception))
                }
                .setNegativeButton(Strings.dialog_crash_close(), null)
                .create()

            fragment.showDialog(dialog)
        }
    }

    private fun buildReport(message: String, exception: Throwable): String =
        """
        |#crash_report
        |
        |Reason: $message
        |Client version: ${getClientVersionName()}
        |Plugin version: ${Plugin.getVersion()}
        |Plugin build date: ${Plugin.getBuildDate()}
        |
        |${exception.format()}
        """.trimMargin()
}
