package in.metroroute.recorder.data

import org.json.JSONObject
import java.util.Locale

enum class CaptureMode {
    MANUAL_ONLY,
    LOCATION
}

enum class Freshness {
    FRESH,
    STALE
}

enum class ReviewState {
    UNREVIEWED,
    ACCEPTED,
    REJECTED
}

enum class Classification {
    UNCLASSIFIED,
    STATION,
    TRACK_HALT,
    OTHER
}

data class LocationSnapshot(
    val lat: Double?,
    val lon: Double?,
    val sourceEpochMs: Long?,
    val sourceElapsedRealtimeNs: Long?,
    val ageMs: Long?,
    val provider: String?,
    val accuracyM: Float?,
    val speedMps: Float?,
    val speedAccuracyMps: Float?,
    val mock: Boolean?,
    val freshness: Freshness?,
    val detectedStation: String? = null,
    val stationDistanceM: Double? = null
) {
    fun toJsonObject(): JSONObject {
        val json = JSONObject()
        if (lat != null && lon != null) {
            json.put("lat", lat)
            json.put("lon", lon)
        } else {
            json.put("lat", JSONObject.NULL)
            json.put("lon", JSONObject.NULL)
        }
        json.put("source_epoch_ms", sourceEpochMs ?: JSONObject.NULL)
        json.put("source_elapsed_realtime_ns", sourceElapsedRealtimeNs ?: JSONObject.NULL)
        json.put("age_ms", ageMs ?: JSONObject.NULL)
        json.put("provider", provider ?: JSONObject.NULL)
        json.put("accuracy_m", accuracyM?.toDouble() ?: JSONObject.NULL)
        json.put("speed_mps", speedMps?.toDouble() ?: JSONObject.NULL)
        json.put("speed_accuracy_mps", speedAccuracyMps?.toDouble() ?: JSONObject.NULL)
        json.put("mock", mock ?: JSONObject.NULL)
        json.put("freshness", freshness?.name ?: JSONObject.NULL)
        json.put("detected_station", detectedStation ?: JSONObject.NULL)
        json.put("station_distance_m", stationDistanceM ?: JSONObject.NULL)
        return json
    }

    fun toClipboardString(): String? {
        if (lat == null || lon == null) return null
        return String.format(Locale.US, "%.9f, %.9f", lat, lon)
    }

    companion object {
        fun fromJsonObject(json: JSONObject?): LocationSnapshot? {
            if (json == null) return null
            val lat = if (json.isNull("lat")) null else json.optDouble("lat")
            val lon = if (json.isNull("lon")) null else json.optDouble("lon")
            val sourceEpochMs = if (json.isNull("source_epoch_ms")) null else json.optLong("source_epoch_ms")
            val sourceElapsedRealtimeNs = if (json.isNull("source_elapsed_realtime_ns")) null else json.optLong("source_elapsed_realtime_ns")
            val ageMs = if (json.isNull("age_ms")) null else json.optLong("age_ms")
            val provider = if (json.isNull("provider")) null else json.optString("provider")
            val accuracyM = if (json.isNull("accuracy_m")) null else json.optDouble("accuracy_m").toFloat()
            val speedMps = if (json.isNull("speed_mps")) null else json.optDouble("speed_mps").toFloat()
            val speedAccuracyMps = if (json.isNull("speed_accuracy_mps")) null else json.optDouble("speed_accuracy_mps").toFloat()
            val mock = if (json.isNull("mock")) null else json.optBoolean("mock")
            val freshnessStr = json.optString("freshness", "")
            val freshness = if (freshnessStr.isNotEmpty()) Freshness.valueOf(freshnessStr) else null
            val detectedStation = if (json.isNull("detected_station")) null else json.optString("detected_station")
            val stationDistanceM = if (json.isNull("station_distance_m")) null else json.optDouble("station_distance_m")

            return LocationSnapshot(
                lat = lat,
                lon = lon,
                sourceEpochMs = sourceEpochMs,
                sourceElapsedRealtimeNs = sourceElapsedRealtimeNs,
                ageMs = ageMs,
                provider = provider,
                accuracyM = accuracyM,
                speedMps = speedMps,
                speedAccuracyMps = speedAccuracyMps,
                mock = mock,
                freshness = freshness,
                detectedStation = detectedStation,
                stationDistanceM = stationDistanceM
            )
        }
    }
}

data class EventEnvelope(
    val schemaVersion: Int = 2,
    val sessionId: String,
    val eventId: String,
    val seq: Long,
    val eventType: String,
    val recordEpochMs: Long,
    val recordElapsedRealtimeNs: Long,
    val deviceTimezoneId: String,
    val deviceUtcOffsetSeconds: Int,
    val payload: JSONObject
) {
    fun toJsonString(): String {
        val root = JSONObject()
        root.put("schema_version", schemaVersion)
        root.put("session_id", sessionId)
        root.put("event_id", eventId)
        root.put("seq", seq)
        root.put("event_type", eventType)
        root.put("record_epoch_ms", recordEpochMs)
        root.put("record_elapsed_realtime_ns", recordElapsedRealtimeNs)
        root.put("device_timezone_id", deviceTimezoneId)
        root.put("device_utc_offset_seconds", deviceUtcOffsetSeconds)
        root.put("payload", payload)
        return root.toString()
    }
}
