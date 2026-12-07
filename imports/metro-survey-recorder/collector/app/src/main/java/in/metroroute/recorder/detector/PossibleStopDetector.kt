package in.metroroute.recorder.detector

import in.metroroute.recorder.data.LocationSnapshot
import java.util.UUID
import kotlin.math.*

data class DetectorConfig(
    val minSamples: Int = 4,
    val minSpanNs: Long = 10_000_000_000L,
    val maxGapNs: Long = 5_000_000_000L,
    val maxAccuracyM: Float = 30.0f,
    val maxDistanceM: Double = 25.0,
    val maxSpeedMps: Float = 1.5f,
    val rearmMinSamples: Int = 2,
    val rearmMinSpanNs: Long = 5_000_000_000L,
    val rearmMaxGapNs: Long = 5_000_000_000L,
    val rearmMinSpeedMps: Float = 3.0f,
    val rearmMinDistanceM: Double = 75.0,
    val version: String = "1.0.0"
)

sealed class DetectorEvent {
    data class PossibleStop(
        val stopId: String,
        val onsetEpochMs: Long,
        val onsetElapsedRealtimeNs: Long,
        val onsetElapsedNs: Long,
        val confirmationEpochMs: Long,
        val confirmationElapsedRealtimeNs: Long,
        val anchorLat: Double,
        val anchorLon: Double,
        val confidence: String,
        val candidateEventIds: List<String>,
        val detectorVersion: String
    ) : DetectorEvent()

    data class StopRearmed(
        val stopId: String,
        val rearmEpochMs: Long,
        val rearmElapsedRealtimeNs: Long,
        val speedMps: Float?,
        val distanceFromAnchorM: Double
    ) : DetectorEvent()
}

class PossibleStopDetector(
    private val startElapsedRealtimeNs: Long,
    val config: DetectorConfig = DetectorConfig()
) {
    private var lastFixNs: Long? = null
    private val candidateSamples = mutableListOf<Pair<String, LocationSnapshot>>()

    var isLatched: Boolean = false
        private set
    private var lastStopAnchor: Pair<Double, Double>? = null
    private var lastStopId: String? = null
    private val rearmSamples = mutableListOf<Pair<String, LocationSnapshot>>()

    fun isValidFix(loc: LocationSnapshot): Boolean {
        val lat = loc.lat ?: return false
        val lon = loc.lon ?: return false
        if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return false
        if (lat.isNaN() || lon.isNaN() || lat.isInfinite() || lon.isInfinite()) return false

        val sourceNs = loc.sourceElapsedRealtimeNs ?: return false
        if (sourceNs < startElapsedRealtimeNs) return false

        val lastNs = lastFixNs
        if (lastNs != null && sourceNs <= lastNs) return false

        val ageMs = loc.ageMs ?: return false
        if (ageMs < 0 || ageMs > 5000) return false

        val acc = loc.accuracyM ?: return false
        if (acc > config.maxAccuracyM) return false

        return true
    }

    fun processFix(eventId: String, loc: LocationSnapshot): DetectorEvent? {
        if (!isValidFix(loc)) return null

        val sourceNs = loc.sourceElapsedRealtimeNs!!
        lastFixNs = sourceNs

        return if (!isLatched) {
            handleCandidateState(eventId, loc)
        } else {
            handleLatchedState(eventId, loc)
        }
    }

    private fun handleCandidateState(eventId: String, loc: LocationSnapshot): DetectorEvent? {
        if (candidateSamples.isEmpty()) {
            if (loc.speedMps != null && loc.speedMps > config.maxSpeedMps) return null
            candidateSamples.add(eventId to loc)
            return null
        }

        val prev = candidateSamples.last().second
        val gapNs = loc.sourceElapsedRealtimeNs!! - prev.sourceElapsedRealtimeNs!!
        if (gapNs > config.maxGapNs) {
            candidateSamples.clear()
            candidateSamples.add(eventId to loc)
            return null
        }

        val anchor = candidateSamples.first().second
        val dist = haversineDistanceMeters(anchor.lat!!, anchor.lon!!, loc.lat!!, loc.lon!!)
        if (dist > config.maxDistanceM) {
            candidateSamples.clear()
            candidateSamples.add(eventId to loc)
            return null
        }

        if (loc.speedMps != null && loc.speedMps > config.maxSpeedMps) {
            candidateSamples.clear()
            return null
        }

        candidateSamples.add(eventId to loc)

        val spanNs = loc.sourceElapsedRealtimeNs - anchor.sourceElapsedRealtimeNs!!
        if (candidateSamples.size >= config.minSamples && spanNs >= config.minSpanNs) {
            val stopId = UUID.randomUUID().toString()
            isLatched = true
            lastStopId = stopId
            lastStopAnchor = Pair(anchor.lat, anchor.lon)
            rearmSamples.clear()

            val hasSpeedAll = candidateSamples.all { it.second.speedMps != null }
            val confidence = if (hasSpeedAll) "CORROBORATED" else "LIMITED"

            val event = DetectorEvent.PossibleStop(
                stopId = stopId,
                onsetEpochMs = anchor.sourceEpochMs ?: 0L,
                onsetElapsedRealtimeNs = anchor.sourceElapsedRealtimeNs,
                onsetElapsedNs = anchor.sourceElapsedRealtimeNs - startElapsedRealtimeNs,
                confirmationEpochMs = loc.sourceEpochMs ?: 0L,
                confirmationElapsedRealtimeNs = loc.sourceElapsedRealtimeNs,
                anchorLat = anchor.lat,
                anchorLon = anchor.lon,
                confidence = confidence,
                candidateEventIds = candidateSamples.map { it.first },
                detectorVersion = config.version
            )
            candidateSamples.clear()
            return event
        }
        return null
    }

    private fun handleLatchedState(eventId: String, loc: LocationSnapshot): DetectorEvent? {
        if (rearmSamples.isEmpty()) {
            if (hasMovementEvidence(loc)) {
                rearmSamples.add(eventId to loc)
            }
            return null
        }

        val prev = rearmSamples.last().second
        val gapNs = loc.sourceElapsedRealtimeNs!! - prev.sourceElapsedRealtimeNs!!
        if (gapNs > config.rearmMaxGapNs) {
            rearmSamples.clear()
            if (hasMovementEvidence(loc)) {
                rearmSamples.add(eventId to loc)
            }
            return null
        }

        if (!hasMovementEvidence(loc)) {
            rearmSamples.clear()
            return null
        }

        rearmSamples.add(eventId to loc)
        val spanNs = loc.sourceElapsedRealtimeNs - rearmSamples.first().second.sourceElapsedRealtimeNs!!

        if (rearmSamples.size >= config.rearmMinSamples && spanNs >= config.rearmMinSpanNs) {
            val anchor = lastStopAnchor!!
            val dist = haversineDistanceMeters(anchor.first, anchor.second, loc.lat!!, loc.lon!!)
            val rearm = DetectorEvent.StopRearmed(
                stopId = lastStopId ?: "",
                rearmEpochMs = loc.sourceEpochMs ?: 0L,
                rearmElapsedRealtimeNs = loc.sourceElapsedRealtimeNs,
                speedMps = loc.speedMps,
                distanceFromAnchorM = dist
            )
            isLatched = false
            rearmSamples.clear()
            candidateSamples.clear()
            return rearm
        }
        return null
    }

    private fun hasMovementEvidence(loc: LocationSnapshot): Boolean {
        if (loc.speedMps != null && loc.speedMps >= config.rearmMinSpeedMps) return true
        val anchor = lastStopAnchor ?: return false
        val dist = haversineDistanceMeters(anchor.first, anchor.second, loc.lat!!, loc.lon!!)
        return dist > config.rearmMinDistanceM
    }

    companion object {
        private const val EARTH_RADIUS_M = 6371000.0

        fun haversineDistanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
            val dLat = Math.toRadians(lat2 - lat1)
            val dLon = Math.toRadians(lon2 - lon1)
            val rLat1 = Math.toRadians(lat1)
            val rLat2 = Math.toRadians(lat2)

            val a = sin(dLat / 2.0).pow(2.0) + cos(rLat1) * cos(rLat2) * sin(dLon / 2.0).pow(2.0)
            val c = 2.0 * atan2(sqrt(a), sqrt(1.0 - a))
            return EARTH_RADIUS_M * c
        }
    }
}
