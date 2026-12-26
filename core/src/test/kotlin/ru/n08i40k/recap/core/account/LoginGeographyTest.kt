package ru.n08i40k.recap.core.account

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LoginGeographyTest {
    private fun login(date: Int, place: String?) =
        LoginEvent(date, LoginKind.ACCOUNT, "Pixel", place)

    @Test
    fun recognizesCountriesInBothLanguages() {
        assertEquals("RU", LoginGeography.countryOf("Moscow, Russia"))
        assertEquals("RU", LoginGeography.countryOf("Москва, Россия"))
        assertEquals("NL", LoginGeography.countryOf("Нидерланды"))
        assertEquals("US", LoginGeography.countryOf("New York, USA"))
        assertNull(LoginGeography.countryOf("Atlantis"))
        assertNull(LoginGeography.countryOf(null))
    }

    @Test
    fun countsLoginsByCountry() {
        val countries = LoginGeography.countries(
            listOf(login(1, "Oslo, Norway"), login(2, "Paris, France"), login(3, "Лион, Франция"))
        )

        assertEquals(listOf("FR" to 2, "NO" to 1), countries.map { it.code to it.logins })
    }

    @Test
    fun findsOnlyImpossibleTrips() {
        val flight = listOf(login(0, "Russia"), login(4 * 3600, "Netherlands"))
        val instant = flight + login(4 * 3600 + 240, "Russia")

        assertNull(LoginGeography.instantTrip(flight))
        assertEquals(240, LoginGeography.instantTrip(instant)?.seconds)
        assertNull(LoginGeography.instantTrip(listOf(login(0, "Lithuania"), login(60, "Latvia"))))
    }
}
