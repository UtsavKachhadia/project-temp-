package in.metroroute.recorder.geo

import org.junit.Assert.*
import org.junit.Test

class GeoDistanceTest {

    @Test
    fun testZeroDistanceSameCoordinates() {
        val dist = GeoDistance.haversineMeters(23.03733, 72.56704, 23.03733, 72.56704)
        assertEquals(0.0, dist, 1e-6)
    }

    @Test
    fun testKnownReferenceDistance() {
        // 1 degree along the equator: 6371000 * (PI / 180) ~ 111194.9266 m
        val expected = GeoDistance.EARTH_RADIUS_METERS * Math.PI / 180.0
        val actual = GeoDistance.haversineMeters(0.0, 0.0, 0.0, 1.0)
        assertEquals(expected, actual, 0.01)

        // 1 degree latitude from equator to 1 deg N: same expected length
        val latActual = GeoDistance.haversineMeters(0.0, 0.0, 1.0, 0.0)
        assertEquals(expected, latActual, 0.01)
    }

    @Test
    fun testDestinationCoordinateAndRoundTrip() {
        val originLat = 23.09654
        val originLon = 72.60071

        val bearings = listOf(0.0, 45.0, 90.0, 135.0, 180.0, 225.0, 270.0, 315.0)
        val targetDistances = listOf(10.0, 25.0, 49.9, 50.0, 50.1, 100.0, 500.0)

        for (b in bearings) {
            for (d in targetDistances) {
                val (destLat, destLon) = GeoDistance.destinationCoordinate(originLat, originLon, b, d)
                val roundTripDist = GeoDistance.haversineMeters(originLat, originLon, destLat, destLon)
                assertEquals("Bearing $b deg, distance $d m mismatch", d, roundTripDist, 0.05)
            }
        }
    }

    @Test
    fun testDestinationCoordinateZeroDistanceReturnsOrigin() {
        val (lat, lon) = GeoDistance.destinationCoordinate(23.0, 72.0, 45.0, 0.0)
        assertEquals(23.0, lat, 1e-9)
        assertEquals(72.0, lon, 1e-9)
    }

    @Test
    fun testIsWithinDistance() {
        val originLat = 23.03733
        val originLon = 72.56704

        // Exact center
        assertTrue(GeoDistance.isWithinDistance(originLat, originLon, originLat, originLon, 50.0))

        // 49.9m offset
        val (lat49, lon49) = GeoDistance.destinationCoordinate(originLat, originLon, 90.0, 49.9)
        assertTrue(GeoDistance.isWithinDistance(originLat, originLon, lat49, lon49, 50.0))

        // 50.0m offset
        val (lat50, lon50) = GeoDistance.destinationCoordinate(originLat, originLon, 90.0, 50.0)
        assertTrue(GeoDistance.isWithinDistance(originLat, originLon, lat50, lon50, 50.0))

        // 50.1m offset
        val (lat51, lon51) = GeoDistance.destinationCoordinate(originLat, originLon, 90.0, 50.1)
        assertFalse(GeoDistance.isWithinDistance(originLat, originLon, lat51, lon51, 50.0))

        // Far point
        assertFalse(GeoDistance.isWithinDistance(originLat, originLon, 40.7128, -74.0060, 50.0))
    }

    @Test
    fun testInvalidAndDegenerateCoordinates() {
        assertTrue(GeoDistance.haversineMeters(Double.NaN, 72.0, 23.0, 72.0).isNaN())
        assertTrue(GeoDistance.haversineMeters(23.0, Double.NaN, 23.0, 72.0).isNaN())
        assertTrue(GeoDistance.haversineMeters(23.0, 72.0, Double.NaN, 72.0).isNaN())
        assertTrue(GeoDistance.haversineMeters(23.0, 72.0, 23.0, Double.NaN).isNaN())
        assertTrue(GeoDistance.haversineMeters(Double.POSITIVE_INFINITY, 72.0, 23.0, 72.0).isNaN())

        assertFalse(GeoDistance.isWithinDistance(Double.NaN, 72.0, 23.0, 72.0, 50.0))
        assertFalse(GeoDistance.isWithinDistance(23.0, 72.0, 95.0, 72.0, 50.0))
        assertFalse(GeoDistance.isWithinDistance(-95.0, 72.0, 23.0, 72.0, 50.0))
    }
}
