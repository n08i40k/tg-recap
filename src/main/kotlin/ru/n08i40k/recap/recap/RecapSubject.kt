package ru.n08i40k.recap.recap

sealed interface RecapSubject {
    data object Account : RecapSubject

    data class Person(val chatId: Long) : RecapSubject

    data class Channel(val chatId: Long) : RecapSubject
}
