package ru.n08i40k.recap.core.account

import java.util.Locale
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

data class GeoPoint(
    val latitude: Double,
    val longitude: Double,
) {
    private companion object {
        const val EARTH_RADIUS_KM = 6371.0
    }

    fun distanceKm(other: GeoPoint): Double {
        val latitudeFrom = Math.toRadians(latitude)
        val latitudeTo = Math.toRadians(other.latitude)
        val latitudeHalf = (latitudeTo - latitudeFrom) / 2
        val longitudeHalf = Math.toRadians(other.longitude - longitude) / 2

        val chord = sin(latitudeHalf).pow(2) +
                cos(latitudeFrom) * cos(latitudeTo) * sin(longitudeHalf).pow(2)

        return 2 * EARTH_RADIUS_KM * asin(sqrt(chord))
    }
}

data class LoginCountry(
    val code: String,
    val point: GeoPoint,
    val logins: Int,
)

data class InstantTrip(
    val from: LoginCountry,
    val to: LoginCountry,
    val seconds: Int,
)

object LoginGeography {
    private const val MIN_DISTANCE_KM = 800.0

    // точки стоят в столицах, поэтому запас по скорости большой
    private const val IMPOSSIBLE_KM_PER_HOUR = 3000.0

    private val CAPITALS = (
            "RU55.8,37.6 UA50.5,30.5 BY53.9,27.6 KZ51.2,71.4 UZ41.3,69.2 KG42.9,74.6 TJ38.6,68.8 " +
                    "TM37.9,58.4 GE41.7,44.8 AM40.2,44.5 AZ40.4,49.9 MD47.0,28.8 LT54.7,25.3 LV56.9,24.1 " +
                    "EE59.4,24.8 FI60.2,24.9 SE59.3,18.1 NO59.9,10.8 DK55.7,12.6 IS64.1,-21.9 PL52.2,21.0 " +
                    "DE52.5,13.4 NL52.4,4.9 BE50.8,4.4 LU49.6,6.1 FR48.9,2.4 GB51.5,-0.1 IE53.3,-6.3 " +
                    "ES40.4,-3.7 PT38.7,-9.1 IT41.9,12.5 CH46.9,7.4 AT48.2,16.4 CZ50.1,14.4 SK48.1,17.1 " +
                    "HU47.5,19.0 RO44.4,26.1 BG42.7,23.3 RS44.8,20.5 HR45.8,16.0 SI46.1,14.5 BA43.9,18.4 " +
                    "ME42.4,19.3 MK42.0,21.4 AL41.3,19.8 GR38.0,23.7 CY35.2,33.4 MT35.9,14.5 TR39.9,32.9 " +
                    "IL31.8,35.2 AE24.5,54.4 SA24.7,46.7 QA25.3,51.5 KW29.4,48.0 BH26.2,50.6 OM23.6,58.4 " +
                    "JO32.0,35.9 LB33.9,35.5 SY33.5,36.3 IQ33.3,44.4 IR35.7,51.4 AF34.5,69.2 PK33.7,73.1 " +
                    "IN28.6,77.2 BD23.8,90.4 LK6.9,79.9 NP27.7,85.3 CN39.9,116.4 HK22.3,114.2 TW25.0,121.6 " +
                    "JP35.7,139.7 KR37.6,127.0 MN47.9,106.9 VN21.0,105.9 TH13.8,100.5 KH11.6,104.9 " +
                    "MY3.1,101.7 SG1.4,103.8 ID-6.2,106.8 PH14.6,121.0 AU-35.3,149.1 NZ-41.3,174.8 " +
                    "US38.9,-77.0 CA45.4,-75.7 MX19.4,-99.1 CU23.1,-82.4 PA9.0,-79.5 CO4.7,-74.1 " +
                    "VE10.5,-66.9 EC-0.2,-78.5 PE-12.0,-77.0 BO-16.5,-68.1 CL-33.4,-70.7 AR-34.6,-58.4 " +
                    "UY-34.9,-56.2 PY-25.3,-57.6 BR-15.8,-47.9 EG30.0,31.2 MA34.0,-6.8 DZ36.8,3.1 " +
                    "TN36.8,10.2 NG9.1,7.4 GH5.6,-0.2 KE-1.3,36.8 ET9.0,38.7 TZ-6.2,35.7 ZA-25.7,28.2 " +
                    "SC-4.6,55.5 MV4.2,73.5"
            )
        .split(' ')
        .associate { entry ->
            val (latitude, longitude) = entry.drop(2).split(',').map { it.toDouble() }

            entry.take(2) to GeoPoint(latitude, longitude)
        }

    private val ALIASES = mapOf(
        "usa" to "US",
        "united states of america" to "US",
        "сша" to "US",
        "uk" to "GB",
        "turkey" to "TR",
        "türkiye" to "TR",
        "czech republic" to "CZ",
        "чехия" to "CZ",
        "беларусь" to "BY",
        "белоруссия" to "BY",
        "молдова" to "MD",
        "молдавия" to "MD",
        "the netherlands" to "NL",
        "hong kong" to "HK",
        "гонконг" to "HK",
        "south korea" to "KR",
        "южная корея" to "KR",
        "оаэ" to "AE",
        "uae" to "AE"
    )

    private val codeByName: Map<String, String> by lazy {
        val locales = listOf(Locale.ENGLISH, Locale.forLanguageTag("ru"))

        CAPITALS.keys
            .flatMap { code ->
                val country = Locale.Builder().setRegion(code).build()

                locales.map { country.getDisplayCountry(it).lowercase() to code }
            }
            .toMap() + ALIASES
    }

    fun countryOf(place: String?): String? =
        place
            ?.substringAfterLast(',')
            ?.trim()
            ?.lowercase()
            ?.let(codeByName::get)

    fun countries(logins: List<LoginEvent>): List<LoginCountry> =
        logins
            .mapNotNull { countryOf(it.place) }
            .groupingBy { it }
            .eachCount()
            .map { (code, count) -> LoginCountry(code, CAPITALS.getValue(code), count) }
            .sortedWith(compareByDescending<LoginCountry> { it.logins }.thenBy { it.code })

    fun instantTrip(logins: List<LoginEvent>): InstantTrip? {
        val countries = countries(logins).associateBy { it.code }

        return logins
            .sortedBy { it.date }
            .mapNotNull { login -> countryOf(login.place)?.let { countries.getValue(it) to login.date } }
            .zipWithNext { (from, leftAt), (to, arrivedAt) -> InstantTrip(from, to, arrivedAt - leftAt) }
            .filter(::isImpossible)
            .minByOrNull { it.seconds }
    }

    private fun isImpossible(trip: InstantTrip): Boolean {
        val distance = trip.from.point.distanceKm(trip.to.point)

        return distance >= MIN_DISTANCE_KM
                && distance / (trip.seconds.coerceAtLeast(1) / 3600.0) >= IMPOSSIBLE_KM_PER_HOUR
    }
}
