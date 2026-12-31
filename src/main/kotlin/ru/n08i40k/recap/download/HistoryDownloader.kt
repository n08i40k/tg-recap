package ru.n08i40k.recap.download

import org.telegram.messenger.UserObject
import ru.n08i40k.recap.cache.CacheDatabase
import ru.n08i40k.recap.cache.CacheMessageReader
import ru.n08i40k.recap.cache.HistoryCoverageReader
import ru.n08i40k.recap.cache.MessageFactMapper
import ru.n08i40k.recap.core.account.LoginEvent
import ru.n08i40k.recap.core.account.LoginMessageParser
import ru.n08i40k.recap.core.chat.ChatInfo
import ru.n08i40k.recap.core.chat.ChatType
import ru.n08i40k.recap.core.history.Coverage
import ru.n08i40k.recap.core.history.HistoryCoverage
import ru.n08i40k.recap.core.message.MessageFact
import ru.n08i40k.recap.core.month.ChatHistoryBuilder
import ru.n08i40k.recap.core.month.monthOf
import ru.n08i40k.recap.core.month.startOfMonth
import ru.n08i40k.recap.core.report.RecapPeriod
import ru.n08i40k.recap.core.text.MessageTone
import ru.n08i40k.recap.recap.CollectedAccount
import ru.n08i40k.recap.storage.MonthStorage
import ru.n08i40k.recap.tl.TlInputPeer

internal class HistoryDownloader(
    private val accountId: Int,
    private val account: CollectedAccount,
    private val period: RecapPeriod,
    private val storage: MonthStorage,
    private val requester: TelegramRequester,
    private val onProgress: (done: Int, total: Int, chatFraction: Float) -> Unit
) {
    private class Task(
        val chat: ChatInfo,
        val target: Coverage,
        val months: List<Int>,
        val isMirrored: Boolean = false
    )

    private class Source(
        val dialogId: Long,
        val coverage: HistoryCoverage,
        val cursor: HistoryCursor
    ) {
        fun isStartKnown(untilDate: Int): Boolean =
            cursor.isStartReached || coverage.of(0, untilDate) == Coverage.FULL
    }

    private val now = account.now.epochSecond.toInt()
    private val mapper = MessageFactMapper(account.ownerUserId)
    private val peers = PeerResolver(accountId)
    private val tone = MessageTone()

    private val periodMonths: IntRange = period
        .clipTo(account.now.atZone(account.zone).toLocalDate())
        .let { clipped ->
            val lastDay = clipped.endExclusive.minusDays(1)

            monthOf(clipped.start.year, clipped.start.monthValue)..
                    monthOf(lastDay.year, lastDay.monthValue)
        }

    suspend fun download(mode: DownloadMode, maxChats: Int = Int.MAX_VALUE): Int =
        download(createTasks(mode).take(maxChats))

    suspend fun downloadPerson(chatId: Long): Int {
        val chat = account.findPerson(chatId)
            ?: throw RequestException("CHAT_NOT_FOUND")

        val task = createTask(chat, Coverage.FULL, isMirrored = true)

        return download(listOfNotNull(task))
    }

    private suspend fun download(tasks: List<Task>): Int {
        var skippedChats = 0

        tasks.forEachIndexed { index, task ->
            onProgress(index, tasks.size, 0f)

            try {
                val isDownloaded = download(task) { onProgress(index, tasks.size, it) }

                if (!isDownloaded)
                    skippedChats++
            } catch (e: AccountUnavailableException) {
                throw e
            } catch (_: RequestException) {
                skippedChats++
            }
        }

        onProgress(tasks.size, tasks.size, 0f)

        return skippedChats
    }

    private suspend fun createTasks(mode: DownloadMode): List<Task> =
        account.chats
            .filter { it.isInDialogs }
            .sortedWith(
                compareBy<ChatInfo> { it.type.ordinal }
                    .thenByDescending { it.lastMessageDate ?: 0 }
            )
            .mapNotNull { chat ->
                targetOf(chat, mode)
                    ?.let { createTask(chat, it, isMirrored = false) }
            }

    private suspend fun createTask(chat: ChatInfo, target: Coverage, isMirrored: Boolean): Task? {
        val months = storage.findMissingMonths(
            account.ownerUserId,
            chat.id,
            account.zone,
            periodMonths,
            target,
            chat.lastMessageDate,
            isMirrored
        )

        return Task(chat, target, months.sortedDescending(), isMirrored)
            .takeIf { months.isNotEmpty() }
    }

    private fun targetOf(chat: ChatInfo, mode: DownloadMode): Coverage? =
        when (chat.type) {
            ChatType.PERSON -> Coverage.FULL
            ChatType.SERVICE -> Coverage.FULL.takeIf { UserObject.isService(chat.id) }

            ChatType.GROUP ->
                if (mode == DownloadMode.EVERYTHING)
                    Coverage.FULL
                else
                    Coverage.OWN

            ChatType.BOT, ChatType.SAVED ->
                Coverage.FULL.takeIf { mode == DownloadMode.EVERYTHING }

            ChatType.CHANNEL, ChatType.UNKNOWN -> null
        }

    private suspend fun download(task: Task, onFraction: (Float) -> Unit): Boolean =
        CacheDatabase.use(accountId) { database ->
            val reader = CacheMessageReader(database, mapper)

            val sources = task.chat.sourceIds.mapNotNull { dialogId ->
                createSource(database, dialogId, task)
            }

            if (sources.size < task.chat.sourceIds.size)
                return@use false

            val history = ChatHistoryBuilder(task.chat.type, account.zone, tone)
            val mirroredHistory = ChatHistoryBuilder(task.chat.type, account.zone, tone)
                .takeIf { task.isMirrored }

            val logins = ArrayList<LoginEvent>()
            var oldestMonth: Int? = null

            suspend fun save(month: Int, coverage: Coverage, isHistoryStart: Boolean) {
                save(task.chat, history, month, coverage, isHistoryStart, isMirrored = false)

                if (mirroredHistory != null)
                    save(task.chat, mirroredHistory, month, coverage, isHistoryStart, isMirrored = true)
            }

            for ((index, month) in task.months.withIndex()) {
                onFraction(index / task.months.size.toFloat())

                val from = startOfMonth(month, account.zone)
                val to = minOf(startOfMonth(month + 1, account.zone) - 1, now)
                var messages = 0

                for (source in sources) {
                    val seenIds = HashSet<Int>()

                    fun add(fact: MessageFact) {
                        if (!seenIds.add(fact.id))
                            return

                        messages++
                        history.add(fact, source.dialogId)
                        mirroredHistory?.add(fact.mirrored(), source.dialogId)

                        if (task.chat.type == ChatType.SERVICE)
                            LoginMessageParser.parse(fact.text, fact.date)?.let(logins::add)
                    }

                    readRemote(source, task.chat, from, to, ::add)
                    reader.read(source.dialogId, from, to + 1, ::add)
                }

                // новые сообщения не должны сдвигать страницы закрытых месяцев
                if (startOfMonth(month + 1, account.zone) > now)
                    sources.forEach { it.cursor.restart() }

                if (messages > 0)
                    oldestMonth = month

                val isStart = task.target == Coverage.FULL
                        && sources.all { it.isStartKnown(to) }

                if (isStart && oldestMonth != null) {
                    save(oldestMonth, Coverage.FULL, isHistoryStart = true)
                    break
                }

                save(month, task.target, isHistoryStart = false)
            }

            storage.saveLogins(account.ownerUserId, logins)

            true
        }

    private suspend fun createSource(
        database: CacheDatabase,
        dialogId: Long,
        task: Task
    ): Source? {
        val peer = peers.resolve(dialogId)
            ?: return null

        val source =
            // в обычных группах поиск по отправителю находит не все сообщения
            if (task.target == Coverage.OWN && TlInputPeer.isChannel(peer))
                OwnMessagesSource(requester, peer, startOfMonth(periodMonths.first, account.zone))
            else
                FullHistorySource(requester, peer)

        return Source(
            dialogId,
            HistoryCoverageReader.read(database, dialogId),
            HistoryCursor(source)
        )
    }

    private suspend fun readRemote(
        source: Source,
        chat: ChatInfo,
        fromDate: Int,
        toDate: Int,
        onFact: (MessageFact) -> Unit
    ) {
        val lastDate = chat.lastMessageDate
            ?.takeIf { source.dialogId == chat.id }
            ?.let { minOf(it, toDate) }
            ?: toDate

        if (lastDate < fromDate)
            return

        source.coverage.gapsIn(fromDate, lastDate)
            .sortedByDescending { it.toDate }
            .forEach { gap ->
                source.cursor.read(gap.fromDate, gap.toDate) { message ->
                    mapper.map(message, source.dialogId)?.let(onFact)
                }
            }
    }

    private suspend fun save(
        chat: ChatInfo,
        history: ChatHistoryBuilder,
        month: Int,
        coverage: Coverage,
        isHistoryStart: Boolean,
        isMirrored: Boolean
    ) =
        storage.save(
            account.ownerUserId,
            chat.id,
            account.zone,
            listOf(history.buildMonth(month, coverage, isHistoryStart)),
            readAt = account.now,
            isMirrored = isMirrored
        )
}