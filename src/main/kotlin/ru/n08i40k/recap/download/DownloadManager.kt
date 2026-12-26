package ru.n08i40k.recap.download

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.UserConfig
import org.telegram.tgnet.ConnectionsManager
import ru.n08i40k.recap.cache.CacheInvalidatedException
import ru.n08i40k.recap.core.report.RecapPeriod
import ru.n08i40k.recap.i18n.Strings
import ru.n08i40k.recap.recap.CollectedAccount
import ru.n08i40k.recap.recap.RecapRepository
import ru.n08i40k.recap.recap.RecapSubject
import ru.n08i40k.recap.storage.AccountStatsStorage
import ru.n08i40k.recap.storage.MonthStorage
import ru.n08i40k.recap.util.BulletinHelper
import ru.n08i40k.recap.util.Logger
import java.time.LocalDate

class DownloadManager(
    private val scope: CoroutineScope,
    private val storage: MonthStorage,
    private val repository: RecapRepository,
    private val responseCache: ResponseCache?
) {
    private companion object {
        const val PAUSE_CHECK_MS = 500L
    }

    private val mutableState = MutableStateFlow<DownloadState>(DownloadState.Idle)
    val state: StateFlow<DownloadState> = mutableState.asStateFlow()

    var request: DownloadRequest? = null
        private set

    @Volatile
    private var isPaused = false
    private var job: Job? = null

    @Synchronized
    fun start(request: DownloadRequest) {
        if (job?.isActive == true)
            return

        isPaused = false
        this.request = request

        val accountId = request.accountId
        mutableState.value = DownloadState.Running(accountId, DownloadProgress(isCalculating = request.mode == null))

        job = scope.launch {
            mutableState.value = try {
                val skippedChats = run(request)

                if (request.mode != null)
                    BulletinHelper.success(Strings.build_done())

                DownloadState.Finished(accountId, skippedChats)
            } catch (_: CacheInvalidatedException) {
                DownloadState.Failed(accountId)
            } catch (e: RequestException) {
                Logger.info("[Download] stopped: ${e.reason}")
                DownloadState.Failed(accountId)
            }
        }
    }

    fun setPaused(isPaused: Boolean) {
        this.isPaused = isPaused
        updateProgress { it.copy(isPaused = isPaused) }
    }

    @Synchronized
    fun stop() {
        job?.cancel()
        mutableState.value = DownloadState.Idle
    }

    private suspend fun run(request: DownloadRequest): Int {
        if (request.subject is RecapSubject.Channel) {
            downloadChannel(request, request.subject.chatId)
            return 0
        }

        val skippedChats = request.mode?.let { download(request, it) } ?: 0

        calculate(request.accountId)

        return skippedChats
    }

    // за долгую загрузку в кеше появляются новые сообщения
    private suspend fun calculate(accountId: Int) {
        val ownerUserId = UserConfig.getInstance(accountId).clientUserId

        repository.collect(accountId, ownerUserId) { done, total ->
            updateProgress {
                it.copy(doneChats = done, totalChats = total, chatFraction = 0f, isCalculating = true)
            }
        }
    }

    private suspend fun download(request: DownloadRequest, mode: DownloadMode): Int {
        val accountId = request.accountId
        val ownerUserId = UserConfig.getInstance(accountId).clientUserId
        val account = repository.collect(accountId, ownerUserId) { _, _ -> }
        val today = account.now.atZone(account.zone).toLocalDate()

        val requester = createRequester(accountId, responseCache)
        val period = request.period ?: RecapPeriod.default(today)

        if (request.subject == RecapSubject.Account)
            downloadAccountStats(requester, account, period)

        val downloader = HistoryDownloader(
            accountId,
            account,
            period,
            storage,
            requester
        ) { done, total, chatFraction ->
            updateProgress {
                it.copy(
                    doneChats = done,
                    totalChats = total,
                    chatFraction = chatFraction
                )
            }
        }

        return when (val subject = request.subject) {
            RecapSubject.Account -> downloader.download(mode, request.maxChats)
            is RecapSubject.Person -> downloader.downloadPerson(subject.chatId)
            is RecapSubject.Channel -> error("channels are downloaded separately")
        }
    }

    // просмотры меняются, поэтому сохранённые ответы сервера для канала не подходят
    private suspend fun downloadChannel(request: DownloadRequest, dialogId: Long) =
        ChannelDownloader(
            request.accountId,
            dialogId,
            request.period ?: RecapPeriod.default(LocalDate.now()),
            storage,
            createRequester(request.accountId, responseCache = null)
        ) { fraction ->
            updateProgress { it.copy(totalChats = 1, chatFraction = fraction) }
        }.download()

    private fun createRequester(accountId: Int, responseCache: ResponseCache?) =
        TelegramRequester(
            accountId,
            responseCache,
            awaitAllowed = { awaitAllowed(accountId) },
            onWait = { seconds -> updateProgress { it.copy(waitSeconds = seconds) } },
            onSent = { count -> updateProgress { it.copy(sentRequests = count) } }
        )

    private suspend fun downloadAccountStats(
        requester: TelegramRequester,
        account: CollectedAccount,
        period: RecapPeriod
    ) {
        val lastDate = period.endExclusive.atStartOfDay(account.zone).toEpochSecond() - 1

        val accountStats = AccountStatsDownloader(
            requester,
            fromDate = period.start.atStartOfDay(account.zone).toEpochSecond().toInt(),
            toDate = minOf(account.now.epochSecond, lastDate).toInt()
        ).download()

        AccountStatsStorage.save(account.ownerUserId, period, accountStats)
    }

    private suspend fun awaitAllowed(accountId: Int) {
        while (isPaused || isClientInBackground() || !isConnected(accountId))
            delay(PAUSE_CHECK_MS)
    }

    private fun isClientInBackground(): Boolean =
        ApplicationLoader.mainInterfacePaused || ApplicationLoader.mainInterfaceStopped

    private fun isConnected(accountId: Int): Boolean {
        val state = ConnectionsManager.getInstance(accountId).connectionState

        return state == ConnectionsManager.ConnectionStateConnected
                || state == ConnectionsManager.ConnectionStateUpdating
    }

    private fun updateProgress(change: (DownloadProgress) -> DownloadProgress) =
        mutableState.update { state ->
            if (state is DownloadState.Running)
                state.copy(progress = change(state.progress))
            else
                state
        }
}