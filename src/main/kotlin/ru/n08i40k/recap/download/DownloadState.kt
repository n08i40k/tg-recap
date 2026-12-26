package ru.n08i40k.recap.download

import ru.n08i40k.recap.core.report.RecapPeriod
import ru.n08i40k.recap.recap.RecapSubject

enum class DownloadMode {
    PEOPLE_AND_OWN,
    EVERYTHING,
}

data class DownloadRequest(
    val accountId: Int,
    val subject: RecapSubject = RecapSubject.Account,
    // без режима только пересчитывается то, что уже есть на устройстве
    val mode: DownloadMode? = DownloadMode.PEOPLE_AND_OWN,
    val period: RecapPeriod? = null,
    val maxChats: Int = Int.MAX_VALUE,
)

data class DownloadProgress(
    val doneChats: Int = 0,
    val totalChats: Int = 0,
    val chatFraction: Float = 0f,
    val sentRequests: Int = 0,
    val waitSeconds: Int? = null,
    val isPaused: Boolean = false,
    val isCalculating: Boolean = false,
) {
    val fraction: Float
        get() = if (totalChats == 0) 0f else (doneChats + chatFraction) / totalChats
}

sealed interface DownloadState {
    data object Idle : DownloadState

    data class Running(val accountId: Int, val progress: DownloadProgress) : DownloadState

    data class Finished(val accountId: Int, val skippedChats: Int) : DownloadState

    data class Failed(val accountId: Int) : DownloadState
}
