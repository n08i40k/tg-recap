package ru.n08i40k.recap.debug

import ru.n08i40k.recap.core.account.LoginEvent
import ru.n08i40k.recap.core.account.LoginKind
import ru.n08i40k.recap.core.report.RecapReport
import ru.n08i40k.recap.core.report.TermStats

private val demoWords = listOf("котик", "завтра", "пельмени", "работает", "почему", "деплой")

private fun List<TermStats>.withDemoTerms() =
    mapIndexed { index, term -> term.copy(term = "${demoWords[index % demoWords.size]} ${index + 1}") }

internal fun withDemoTexts(report: RecapReport): RecapReport =
    report.copy(
        text = report.text.copy(
            favoriteWords = report.text.favoriteWords
                .take(demoWords.size)
                .mapIndexed { index, word -> word.copy(term = demoWords[index]) },
            signatureWords = report.text.signatureWords.withDemoTerms(),
            phrases = report.text.phrases.withDemoTerms(),
            wordByMonth = report.text.wordByMonth.mapValues { (month, word) -> word.copy(term = demoWords[month % demoWords.size]) }
        ),
        media = report.media.copy(
            performers = report.media.performers.withDemoTerms(),
            domains = report.media.domains.withDemoTerms()
        ),
        expression = report.expression.copy(stickerSets = emptyList()),
        streaks = demoStreaks(),
        logins = listOf(
            LoginEvent(1_772_000_000, LoginKind.ACCOUNT, "Nokia 3310", "Reykjavik, Iceland"),
            LoginEvent(1_779_000_000, LoginKind.WEBSITE, null, null),
            LoginEvent(1_786_000_000, LoginKind.INCOMPLETE, "Telegram Desktop", "Oslo, Norway"),
            LoginEvent(1_786_000_240, LoginKind.ACCOUNT, "Pixel 9", "Moscow, Russia")
        )
    )

private val demoGreetings = listOf(
    "Привет, это Лера с курсов",
    "Вы продаёте велосипед? А то мне срочно надо",
    "ты в каком подъезде",
    "🐈 Стикер"
)

internal fun demoFirstMessages(report: RecapReport): Map<Long, String> =
    report.people.top
        .filter { it.isNew }
        .mapIndexed { index, person -> person.chatId to demoGreetings[index % demoGreetings.size] }
        .toMap()
