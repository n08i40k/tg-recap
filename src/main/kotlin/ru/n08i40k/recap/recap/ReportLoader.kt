package ru.n08i40k.recap.recap

import ru.n08i40k.recap.core.account.LoginEvent
import ru.n08i40k.recap.core.chat.ChatInfo
import ru.n08i40k.recap.core.report.PairReport
import ru.n08i40k.recap.core.report.PairReportBuilder
import ru.n08i40k.recap.core.report.RecapPeriod
import ru.n08i40k.recap.core.report.RecapReport
import ru.n08i40k.recap.core.report.ReportBuilder
import ru.n08i40k.recap.storage.MonthStorage

class ReportLoader(
    private val storage: MonthStorage
) {
    suspend fun load(
        account: CollectedAccount,
        period: RecapPeriod,
        excludedChatIds: Set<Long> = emptySet()
    ): RecapReport =
        build(
            account,
            period,
            account.chats.filter { it.id !in excludedChatIds },
            storage.loadLogins(account.ownerUserId)
        )

    suspend fun loadChat(
        account: CollectedAccount,
        period: RecapPeriod,
        chatId: Long
    ): RecapReport =
        build(
            account,
            period,
            account.chats.filter { chatId in it.sourceIds },
            emptyList()
        )

    suspend fun loadPair(
        account: CollectedAccount,
        period: RecapPeriod,
        chat: ChatInfo
    ): PairReport? =
        PairReportBuilder(period, account.zone, account.now).build(
            chat,
            storage.load(account.ownerUserId, chat.id, account.zone),
            storage.load(account.ownerUserId, chat.id, account.zone, isMirrored = true)
        )

    private suspend fun build(
        account: CollectedAccount,
        period: RecapPeriod,
        chats: List<ChatInfo>,
        logins: List<LoginEvent>
    ): RecapReport {
        val builder = ReportBuilder(period, account.zone, account.now)

        for (chat in chats) {
            val months = storage.load(account.ownerUserId, chat.id, account.zone)

            if (months.isNotEmpty())
                builder.addChat(chat, months)
        }

        return builder.build(logins)
    }
}