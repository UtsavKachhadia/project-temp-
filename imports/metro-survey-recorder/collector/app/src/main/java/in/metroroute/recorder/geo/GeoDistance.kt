package in.metroroute.recorder.geo

import kotlin.math.*

object GeoDistance {
    const val EARTH_RADIUS_METERS: Double = 6371000.0

    /**
     * Calculates the great-circle Haversine distance in meters between two WGS-84 coordinates.
     * Pure Kotlin, zero Android dependencies.
     */
    fun haversineMeters(
        lat1: Double,
        lon1: Double,
        lat2: Double,
        lon2: Double
    ): Double {
        if (lat1 == lat2 && lon1 == lon2) return 0.0
        if (lat1.isNaN() || lon1.isNaN() || lat2.isNaN() || lon2.isNaN()) return Double.NaN
        if (lat1.isInfinite() || lon1.isInfinite() || lat2.isInfinite() || lon2.isInfinite()) return Double.NaN

        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val rLat1 = Math.toRadians(lat1)
        val rLat2 = Math.toRadians(lat2)

        val sinHalfDLat = sin(dLat / 2.0)
        val sinHalfDLon = sin(dLon / 2.0)

        val a = sinHalfDLat * sinHalfDLat +
                cos(rLat1) * cos(rLat2) * sinHalfDLon * sinHalfDLon

        val clampedA = a.coerceIn(0.0, 1.0)
        val c = 2.0 * atan2(sqrt(clampedA), sqrt(1.0 - clampedA))

        return EARTH_RADIUS_METERS * c
    }

    /**
     * Projects a destination coordinate given a starting WGS-84 coordinate, bearing in degrees,
     * and distance in meters using spherical forward geodesics.
     */
    fun destinationCoordinate(
        lat1: Double,
        lon1: Double,
        bearingDeg: Double,
        distanceMeters: Double
    ): Pair<Double, Double> {
        if (distanceMeters == 0.0) return Pair(lat1, lon1)

        val delta = distanceMeters / EARTH_RADIUS_METERS
        val theta = Math.toRadians(bearingDeg)
        val phi1 = Math.toRadians(lat1)
        val lambda1 = Math.toRadians(lon1)

        val sinPhi1 = sin(phi1)
        val cosPhi1 = cos(phi1)
        val sinDelta = sin(delta)
        val cosDelta = cos(delta)

        val phi2 = asin(sinPhi1 * cosDelta + cosPhi1 * sinDelta * cos(theta))
        val y = sin(theta) * sinDelta * cosPhi1
        val x = cosDelta - sinPhi1 * sin(phi2)
        val lambda2 = lambda1 + atan2(y, x)

        val lat2Deg = Math.toDegrees(phi2)
        val lon2Deg = ((Math.toDegrees(lambda2) + 540.0) % 360.0) - 180.0

        return Pair(lat2Deg, lon2Deg)
    }

    /**
     * Efficiently checks if two coordinates are within a specified threshold distance in meters.
     * Uses bounding box pre-filtering followed by exact Haversine distance.
     */
    fun isWithinDistance(
        lat1: Double,
        lon1: Double,
        lat2: Double,
        lon2: Double,
        maxDistanceMeters: Double
    ): Boolean {
        if (lat1.isNaN() || lon1.isNaN() || lat2.isNaN() || lon2.isNaN()) return false
        if (lat1 !in -90.0..90.0 || lon1 !in -180.0..180.0 || lat2 !in -90.0..90.0 || lon2 !in -180.0..180.0) return false

        // Bounding-box pre-filtering: 1 deg lat ~ 111,320m.
        val maxDeltaDegLat = (maxDistanceMeters / 111000.0) * 1.05
        if (abs(lat2 - lat1) > maxDeltaDegLat) return false

        val meanLatRad = Math.toRadians((lat1 + lat2) / 2.0)
        val cosMeanLat = max(0.01, cos(meanLatRad))
        val maxDeltaDegLon = (maxDistanceMeters / (111000.0 * cosMeanLat)) * 1.05
        if (abs(lon2 - lon1) > maxDeltaDegLon) return false

        return haversineMeters(lat1, lon1, lat2, lon2) <= maxDistanceMeters
    }
}
