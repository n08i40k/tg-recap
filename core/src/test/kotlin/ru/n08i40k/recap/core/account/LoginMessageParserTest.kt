package ru.n08i40k.recap.core.account

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LoginMessageParserTest {
    @Test
    fun parsesAccountLogin() {
        val event = LoginMessageParser.parse(
            """
            New login. Dear User, we detected a login into your account from a new device on 01/02/2026 at 10:00:00 UTC.

            Device: Telegram Android, Pixel 9
            Location: Berlin, Germany (IP = 192.0.2.10)

            If this wasn't you, you can terminate that session.
            """.trimIndent(),
            100
        )

        assertEquals(LoginEvent(100, LoginKind.ACCOUNT, "Telegram Android, Pixel 9", "Berlin, Germany"), event)
    }

    @Test
    fun parsesRussianLogin() {
        val event = LoginMessageParser.parse(
            "Новый вход.\n\nУстройство: Desktop\nМесто: Москва, Россия (IP = 192.0.2.1)",
            1
        )

        assertEquals(LoginEvent(1, LoginKind.ACCOUNT, "Desktop", "Москва, Россия"), event)
    }

    @Test
    fun separatesWebsiteLogin() {
        val event = LoginMessageParser.parse("You logged in on example.com\n\nBrowser: Firefox\nIP: 192.0.2.1", 1)

        assertEquals(LoginEvent(1, LoginKind.WEBSITE, "Firefox", null), event)
    }

    @Test
    fun separatesIncompleteLogin() {
        val event = LoginMessageParser.parse(
            "Incomplete login attempt.\n\nDevice: Desktop\nLocation: Berlin, Germany",
            1
        )

        assertEquals(LoginKind.INCOMPLETE, event?.kind)
    }

    @Test
    fun parsesUnknownLanguageByStructure() {
        val event = LoginMessageParser.parse(
            "Neue Anmeldung.\n\nGerät: Desktop\nStandort: Wien, Austria (IP = 192.0.2.1)",
            1
        )

        assertEquals(LoginEvent(1, LoginKind.ACCOUNT, "Desktop", "Wien, Austria"), event)
    }

    @Test
    fun ignoresAddedPasskeys() {
        assertNull(
            LoginMessageParser.parse(
                "Passkey provider: Example\nDevice: Desktop\nLocation: Berlin, Germany",
                1
            )
        )
    }

    @Test
    fun ignoresLoginCodes() {
        assertNull(LoginMessageParser.parse("Login code: 12345. Do not give this code to anyone.", 1))
    }
}
