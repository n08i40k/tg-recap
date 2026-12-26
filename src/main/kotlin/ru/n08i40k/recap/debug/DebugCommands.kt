package ru.n08i40k.recap.debug

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.UserConfig
import org.telegram.ui.LaunchActivity
import ru.n08i40k.recap.core.palette.ThemeColors
import ru.n08i40k.recap.core.report.RecapPeriod
import ru.n08i40k.recap.event.eject.EjectNotifier
import ru.n08i40k.recap.storage.HiddenChats
import ru.n08i40k.recap.ui.build.BuildSheet
import ru.n08i40k.recap.ui.player.PlayerOptions
import ru.n08i40k.recap.ui.player.RecapPlayerDialog
import ru.n08i40k.recap.ui.stats.StatsFragment
import ru.n08i40k.recap.ui.stats.StatsOptions
import ru.n08i40k.recap.util.Logger

// adb shell am broadcast -a ru.n08i40k.recap.DEBUG --es command report
internal object DebugCommands : BroadcastReceiver() {
    private const val ACTION = "ru.n08i40k.recap.DEBUG"

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    fun register() {
        val context = ApplicationLoader.applicationContext
        val filter = IntentFilter(ACTION)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
            context.registerReceiver(this, filter, Context.RECEIVER_EXPORTED)
        else
            context.registerReceiver(this, filter)

        EjectNotifier.subscribe { context.unregisterReceiver(this) }
    }

    private val themes = mapOf(
        "light" to themeOf(0xFFFFFF, 0x3390EC, 0xEFFDDE),
        "dark" to themeOf(0x17212B, 0x5EB5F7, 0x2B5278),
        "gray" to themeOf(0x1C1C1C, 0x9A9A9A, 0x333333),
        "acid" to themeOf(0x00FF00, 0xFF00FF, 0xFFFF00),
        "beige" to themeOf(0xF3EADB, 0xB98A4E, 0xE8D5B5)
    )

    private fun themeOf(background: Int, accent: Int, outBubble: Int) =
        ThemeColors(background, accent, outBubble, 0x3390EC)

    private fun optionsOf(intent: Intent): PlayerOptions {
        val isDemo = intent.getBooleanExtra("demo", false)

        return PlayerOptions(
            intent.getIntExtra("card", 0),
            intent.getFloatExtra("time", -1f).takeIf { it >= 0 },
            themes[intent.getStringExtra("theme")],
            DemoPeerDirectory.takeIf { isDemo },
            if (isDemo) ::withDemoTexts else { report -> report }
        )
    }

    override fun onReceive(context: Context, intent: Intent) {
        try {
            run(intent)
        } catch (e: Exception) {
            Logger.info("[Debug] command failed: ${e.stackTraceToString()}")
        }
    }

    private fun run(intent: Intent) {
        val accountId = UserConfig.selectedAccount

        when (intent.getStringExtra("command")) {
            "report" -> DebugTasks.buildReport(accountId)
            "channel" -> DebugTasks.probeChannel(accountId, intent.getStringExtra("name").orEmpty())
            "pair" -> DebugTasks.buildPair(accountId, intent.getIntExtra("place", 0))
            "download-pair" -> DebugTasks.downloadPair(accountId, intent.getIntExtra("place", 0))
            "unhide" -> HiddenChats.clear(UserConfig.getInstance(accountId).clientUserId)
            "server" -> DebugTasks.compareWithServer(accountId)
            "download" -> DebugTasks.download(
                accountId,
                intent.getIntExtra("limit", Int.MAX_VALUE),
                intent.getIntExtra("month", 0)
                    .takeIf { it != 0 }
                    ?.let { RecapPeriod.ofMonth(it / 100, it % 100) }
            )
            "responses" -> Logger.info("[Server] ${FileResponseCache.describe()}")
            "forget" -> DebugTasks.forgetReport()
            "clear-responses" -> FileResponseCache.clear()

            "render" -> DebugTasks.renderCards(
                accountId,
                themes.getValue(intent.getStringExtra("theme") ?: "dark"),
                intent.getStringExtra("shots") ?: "card:0:9"
            )

            "render-channel" -> DebugTasks.renderChannel(
                accountId,
                themes.getValue(intent.getStringExtra("theme") ?: "dark"),
                intent.getStringExtra("shots") ?: "card:0:9"
            )

            "render-pair" -> DebugTasks.renderPair(
                accountId,
                themes.getValue(intent.getStringExtra("theme") ?: "dark"),
                intent.getStringExtra("shots") ?: "card:0:9"
            )

            "stats" -> LaunchActivity.getSafeLastFragment()?.presentFragment(
                StatsFragment(
                    accountId,
                    chatId = intent.getLongExtra("chat", 0L).takeIf { it != 0L },
                    options = StatsOptions(DemoPeerDirectory, ::withDemoTexts)
                )
            )

            "render-build" -> LaunchActivity.getSafeLastFragment()
                ?.parentActivity
                ?.let(DebugTasks::renderBuildSheet)

            "build" -> LaunchActivity.getSafeLastFragment()
                ?.parentActivity
                ?.let { BuildSheet.open(it, accountId) }

            "player" -> LaunchActivity.getSafeLastFragment()
                ?.parentActivity
                ?.let { RecapPlayerDialog.open(it, accountId, optionsOf(intent)) }
        }
    }
}