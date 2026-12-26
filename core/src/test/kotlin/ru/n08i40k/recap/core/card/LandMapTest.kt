package ru.n08i40k.recap.core.card

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2

class LandMapTest {
    private fun hasLand(latitude: Double, longitude: Double): Boolean {
        val points = LandMap.points

        return (0 until points.size).any {
            val pointLatitude = Math.toDegrees(asin(points.latitudeSin[it].toDouble()))
            val pointLongitude = Math.toDegrees(
                atan2(points.longitudeSin[it].toDouble(), points.longitudeCos[it].toDouble())
            )

            abs(pointLatitude - latitude) < 1.1 && abs(pointLongitude - longitude) < 1.6
        }
    }

    @Test
    fun landIsWhereItShouldBe() {
        assertTrue(hasLand(55.8, 37.6))
        assertTrue(hasLand(-15.8, -47.9))
        assertTrue(hasLand(-25.0, 135.0))
        assertFalse(hasLand(30.0, -45.0))
        assertFalse(hasLand(-40.0, 80.0))
    }
}
