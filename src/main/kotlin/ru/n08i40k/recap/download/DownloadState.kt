package ru.n08i40k.recap.download

enum class DownloadMode {
    PEOPLE_AND_OWN,
    EVERYTHING,
}

data class DownloadProgress(
    val doneChats: Int = 0,
    val totalChats: Int = 0,
    val chatFraction: Float = 0f,
    val sentRequests: Int = 0,
    val waitSeconds: Int? = null,
    val isPaused: Boolean = false,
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
