package in.metroroute.recorder.detector

import in.metroroute.recorder.data.MetroStation
import in.metroroute.recorder.data.MetroStationRepository
import in.metroroute.recorder.data.StationMatch
import in.metroroute.recorder.geo.GeoDistance

/**
 * Proximity detector for Ahmedabad Metro stations.
 * Pure Kotlin, zero Android dependencies, fully testable on JVM.
 */
class StationProximityDetector(
    val stations: List<MetroStation> = MetroStationRepository.STATIONS,
    val defaultRadiusM: Double = 50.0
) {

    private val tieBreakComparator = compareBy<StationMatch> { it.distanceMeters }
        .thenByDescending { it.station.isOperational }
        .thenBy { it.station.id }

    /**
     * Identifies the closest matching metro station within the geofence radius (default <= 50.0m).
     * Disambiguates between multiple stations using deterministic tie-breaking:
     * 1. Distance ascending (closest platform)
     * 2. Operational status descending (operational over planned)
     * 3. Station ID ascending (lexicographical determinism)
     *
     * Returns null if no station is within the geofence radius or coordinates are invalid.
     */
    fun detectStation(latitude: Double?, longitude: Double?): StationMatch? {
        if (latitude == null || longitude == null) return null
        if (latitude.isNaN() || longitude.isNaN() || latitude.isInfinite() || longitude.isInfinite()) return null
        if (latitude !in -90.0..90.0 || longitude !in -180.0..180.0) return null

        val matches = mutableListOf<StationMatch>()

        for (station in stations) {
            val effectiveRadius = if (station.radiusMeters > 0.0) station.radiusMeters else defaultRadiusM
            if (GeoDistance.isWithinDistance(latitude, longitude, station.latitude, station.longitude, effectiveRadius)) {
                val distance = GeoDistance.haversineMeters(latitude, longitude, station.latitude, station.longitude)
                if (distance <= effectiveRadius) {
                    matches.add(StationMatch(station, distance))
                }
            }
        }

        return matches.minWithOrNull(tieBreakComparator)
    }

    /**
     * Alias for detectStation with configurable threshold override.
     */
    fun findNearestStation(latitude: Double?, longitude: Double?, thresholdMeters: Double = defaultRadiusM): StationMatch? {
        if (latitude == null || longitude == null) return null
        if (latitude.isNaN() || longitude.isNaN() || latitude.isInfinite() || longitude.isInfinite()) return null
        if (latitude !in -90.0..90.0 || longitude !in -180.0..180.0) return null

        val matches = mutableListOf<StationMatch>()

        for (station in stations) {
            val effectiveRadius = if (thresholdMeters > 0.0) thresholdMeters else station.radiusMeters
            if (GeoDistance.isWithinDistance(latitude, longitude, station.latitude, station.longitude, effectiveRadius)) {
                val distance = GeoDistance.haversineMeters(latitude, longitude, station.latitude, station.longitude)
                if (distance <= effectiveRadius) {
                    matches.add(StationMatch(station, distance))
                }
            }
        }

        return matches.minWithOrNull(tieBreakComparator)
    }

    /**
     * Returns all matching stations within geofence radius sorted deterministically.
     */
    fun findAllMatchingStations(latitude: Double?, longitude: Double?, thresholdMeters: Double = defaultRadiusM): List<StationMatch> {
        if (latitude == null || longitude == null) return emptyList()
        if (latitude.isNaN() || longitude.isNaN() || latitude.isInfinite() || longitude.isInfinite()) return emptyList()
        if (latitude !in -90.0..90.0 || longitude !in -180.0..180.0) return emptyList()

        val matches = mutableListOf<StationMatch>()

        for (station in stations) {
            val effectiveRadius = if (thresholdMeters > 0.0) thresholdMeters else station.radiusMeters
            if (GeoDistance.isWithinDistance(latitude, longitude, station.latitude, station.longitude, effectiveRadius)) {
                val distance = GeoDistance.haversineMeters(latitude, longitude, station.latitude, station.longitude)
                if (distance <= effectiveRadius) {
                    matches.add(StationMatch(station, distance))
                }
            }
        }

        return matches.sortedWith(tieBreakComparator)
    }
}
