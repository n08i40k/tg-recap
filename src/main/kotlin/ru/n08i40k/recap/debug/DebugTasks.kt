package ru.n08i40k.recap.debug

import android.app.Activity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import ru.n08i40k.recap.Plugin
import ru.n08i40k.recap.core.palette.ThemeColors
import ru.n08i40k.recap.core.report.RecapPeriod
import ru.n08i40k.recap.download.DownloadRequest
import ru.n08i40k.recap.download.DownloadState
import ru.n08i40k.recap.recap.RecapSubject
import ru.n08i40k.recap.util.Logger

internal object DebugTasks {
    fun forgetReport() = launch("forget") { Plugin.getInstance().recapRepository.deleteAll() }

    fun compareWithServer(accountId: Int) = launch("server") { ServerProbe(accountId).run() }

    fun download(accountId: Int, maxChats: Int, period: RecapPeriod?) =
        download(DownloadRequest(accountId, period = period, maxChats = maxChats))

    // чат выбирается по месту в топе, чтобы не передавать и не печатать id
    fun downloadPair(accountId: Int, place: Int) = launch("pair") {
        PairProbe.findChatId(accountId, place)
            ?.let { download(DownloadRequest(accountId, RecapSubject.Person(it))) }
    }

    fun probeChannel(accountId: Int, username: String) =
        launch("channel") {
            val dialogId = ChannelProbe.findDialogId(accountId, username)
            val manager = Plugin.getInstance().downloadManager

            manager.start(DownloadRequest(accountId, RecapSubject.Channel(dialogId)))
            Logger.info("[Channel] ${manager.state.first { it !is DownloadState.Running }}")
            ChannelProbe.logReport(accountId, dialogId)
        }

    fun renderChannel(accountId: Int, colors: ThemeColors, shots: String) =
        launch("render") { CardRenderer.render(accountId, colors, shots, channel = DemoChannel.build()) }

    fun buildPair(accountId: Int, place: Int) = launch("pair") { PairProbe.run(accountId, place) }

    private fun download(request: DownloadRequest) = launch("download") {
        val manager = Plugin.getInstance().downloadManager
        val startedAt = System.currentTimeMillis()

        manager.start(request)

        var lastDone = -1

        manager.state
            .onEach { state ->
                if (state is DownloadState.Running && state.progress.doneChats != lastDone) {
                    lastDone = state.progress.doneChats
                    Logger.info("[Download] ${state.progress}")
                }
            }
            .first { it !is DownloadState.Running }
            .let { Logger.info("[Download] $it in ${(System.currentTimeMillis() - startedAt) / 1000} s") }
    }

    fun buildReport(accountId: Int) = launch("report") { ReportProbe.run(accountId) }

    fun renderCards(accountId: Int, colors: ThemeColors, shots: String) =
        launch("render") { CardRenderer.render(accountId, colors, shots) }

    fun renderPair(accountId: Int, colors: ThemeColors, shots: String) =
        launch("render") { CardRenderer.render(accountId, colors, shots, DemoPair.build()) }

    fun renderBuildSheet(activity: Activity) =
        launch("render") { BuildSheetRenderer.render(activity) }

    private fun launch(name: String, block: suspend () -> Unit) {
        Plugin.getInstance().backgroundScope.launch {
            try {
                block()
            } catch (e: Throwable) {
                Logger.info("[Debug] $name failed: ${e.stackTraceToString()}")
            }
        }
    }
}