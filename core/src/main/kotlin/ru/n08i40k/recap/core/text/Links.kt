package ru.n08i40k.recap.core.text

import java.util.Locale

object Links {
    private val HOST = Regex("^(?:[a-z][a-z0-9+.-]*://)?(?:[^/@]*@)?([^/:?#]+)")

    fun domainOf(url: String): String? =
        HOST.find(url.trim().lowercase(Locale.ROOT))
            ?.groupValues
            ?.get(1)
            ?.removePrefix("www.")
            ?.takeIf { '.' in it }
}
