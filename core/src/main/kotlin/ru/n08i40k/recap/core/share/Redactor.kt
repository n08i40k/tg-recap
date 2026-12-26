package ru.n08i40k.recap.core.share

import ru.n08i40k.recap.core.channel.ChannelReport
import ru.n08i40k.recap.core.report.PairReport
import ru.n08i40k.recap.core.report.RecapReport

data class ShareOptions(
    val showsNames: Boolean = false,
    val showsWords: Boolean = false,
    val showsLogins: Boolean = false,
    val showsAccount: Boolean = false,
    val showsExactNumbers: Boolean = true,
    val showsSelf: Boolean = true,
    val showsPosts: Boolean = true,
    val showsAudience: Boolean = false,
)

object Redactor {
    fun redact(report: RecapReport, options: ShareOptions): RecapReport {
        var redacted = report.copy(
            // ссылки на сообщения раскрывают чат и на картинках не нужны
            text = report.text.copy(longestMessage = null),
            expression = report.expression.copy(mostReactedMessage = null)
        )

        if (!options.showsNames)
            redacted = hideChats(redacted)

        if (!options.showsWords)
            redacted = hideWords(redacted)

        if (!options.showsLogins)
            redacted = redacted.copy(logins = emptyList())

        if (!options.showsAccount)
            redacted = redacted.copy(account = null)

        return redacted
    }

    fun redact(pair: PairReport, options: ShareOptions): PairReport {
        val person =
            if (options.showsNames)
                pair.person
            else
                pair.person.copy(chatId = 1L)

        return pair.copy(
            person = person,
            mine = redact(pair.mine, options),
            theirs = redact(pair.theirs, options),
            commonWords = if (options.showsWords) pair.commonWords else emptyList()
        )
    }

    fun redact(channel: ChannelReport, options: ShareOptions): ChannelReport {
        var redacted = channel

        if (!options.showsPosts)
            redacted = redacted.copy(content = hideWords(redacted.content))

        if (!options.showsAudience)
            redacted = redacted.copy(audience = null, reach = null, subscribers = 0)

        return redacted
    }

    private fun hideChats(report: RecapReport): RecapReport {
        // скрытые люди в конце, чтобы в нумерации на карточках не было пропусков
        val personIds = report.people.top.sortedBy { it.isNameHidden }.map { it.chatId } +
                report.calls.top.map { it.chatId } +
                report.streaks?.active.orEmpty().map { it.chatId }
        val groupIds = report.groups.top.map { it.chatId }

        val aliases = personIds.distinct()
            .mapIndexed { index, id -> id to index + 1L }
            .toMap() +
                groupIds.distinct().mapIndexed { index, id -> id to -(index + 1L) }

        fun aliasOf(id: Long): Long =
            aliases[id] ?: 0L

        return report.copy(
            people = report.people.copy(
                top = report.people.top.map { it.copy(chatId = aliasOf(it.chatId)) },
                bestByMonth = report.people.bestByMonth.mapValues { aliasOf(it.value) }
            ),
            calls = report.calls.copy(
                longest = report.calls.longest?.let { it.copy(chatId = aliasOf(it.chatId)) },
                top = report.calls.top.map { it.copy(chatId = aliasOf(it.chatId)) }
            ),
            groups = report.groups.copy(
                top = report.groups.top.map { it.copy(chatId = aliasOf(it.chatId)) },
                forwardSources = emptyList()
            ),
            streaks = report.streaks?.let { streaks ->
                streaks.copy(active = streaks.active.map { it.copy(chatId = aliasOf(it.chatId)) })
            }
        )
    }

    private fun hideWords(report: RecapReport): RecapReport =
        report.copy(
            text = report.text.copy(
                favoriteWords = emptyList(),
                signatureWords = emptyList(),
                wordByMonth = emptyMap(),
                phrases = emptyList()
            ),
            media = report.media.copy(
                performers = emptyList(),
                domains = emptyList()
            )
        )
}
