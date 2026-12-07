package in.metroroute.recorder.data

import org.json.JSONObject
import java.util.Locale

class ReplayEngine {

    data class ReplayResult(
        var sessionId: String? = null,
        var sessionStarted: JSONObject? = null,
        var sessionEnded: JSONObject? = null,
        val events: MutableList<JSONObject> = mutableListOf(),
        val markers: MutableList<JSONObject> = mutableListOf(),
        val reviews: MutableMap<String, MutableList<JSONObject>> = mutableMapOf(),
        var isInterrupted: Boolean = false,
        var isTrusted: Boolean = true,
        var cutoffSeq: Long = 0,
        var totalLinesRead: Int = 0,
        var validLinesCount: Int = 0,
        var ignoredBytes: Long = 0,
        var corruptionReason: String? = null
    ) {
        fun toReportJson(): JSONObject {
            val json = JSONObject()
            json.put("session_id", sessionId ?: JSONObject.NULL)
            json.put("is_trusted", isTrusted)
            json.put("is_interrupted", isInterrupted)
            json.put("cutoff_seq", cutoffSeq)
            json.put("total_lines_read", totalLinesRead)
            json.put("valid_lines_count", validLinesCount)
            json.put("ignored_bytes", ignoredBytes)
            json.put("corruption_reason", corruptionReason ?: JSONObject.NULL)
            json.put("marker_count", markers.size)
            return json
        }
    }

    fun replayLines(lines: List<String>): ReplayResult {
        val result = ReplayResult()
        var expectedSeq = 1L
        val seenEventIds = mutableSetOf<String>()

        for ((index, rawLine) in lines.withIndex()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            result.totalLinesRead++

            val event = try {
                JSONObject(line)
            } catch (e: Exception) {
                result.isTrusted = false
                result.corruptionReason = "JSON parse error at line ${index + 1}: ${e.message}"
                result.ignoredBytes += rawLine.toByteArray(Charsets.UTF_8).size
                break
            }

            if (event.optInt("schema_version") != 2) {
                result.isTrusted = false
                result.corruptionReason = "Unsupported schema version at line ${index + 1}"
                break
            }

            val sessId = event.optString("session_id")
            if (sessId.isEmpty()) {
                result.isTrusted = false
                result.corruptionReason = "Missing session_id at line ${index + 1}"
                break
            }
            if (result.sessionId == null) {
                result.sessionId = sessId
            } else if (result.sessionId != sessId) {
                result.isTrusted = false
                result.corruptionReason = "Session UUID mismatch at line ${index + 1}"
                break
            }

            val seq = event.optLong("seq")
            if (seq != expectedSeq) {
                result.isTrusted = false
                result.corruptionReason = "Sequence break: expected $expectedSeq, found $seq at line ${index + 1}"
                break
            }

            val eventId = event.optString("event_id")
            if (eventId.isEmpty() || seenEventIds.contains(eventId)) {
                result.isTrusted = false
                result.corruptionReason = "Duplicate or missing event_id at line ${index + 1}"
                break
            }
            seenEventIds.add(eventId)

            val eventType = event.optString("event_type")
            val payload = event.optJSONObject("payload") ?: JSONObject()

            when (eventType) {
                "session_started" -> result.sessionStarted = event
                "manual_marker", "possible_stop" -> result.markers.add(event)
                "review_change" -> {
                    val targetId = payload.optString("target_event_id")
                    if (targetId.isNotEmpty()) {
                        result.reviews.getOrPut(targetId) { mutableListOf() }.add(payload)
                    }
                }
                "session_ended" -> result.sessionEnded = event
                "recovery_observed" -> result.isInterrupted = true
            }

            result.events.add(event)
            result.validLinesCount++
            result.cutoffSeq = seq
            expectedSeq++
        }

        if (result.sessionStarted != null && result.sessionEnded == null) {
            result.isInterrupted = true
        }

        return result
    }

    fun exportMarkersCsv(result: ReplayResult): String {
        val sb = StringBuilder()
        val headers = listOf(
            "marker_event_id", "seq", "source", "observation_epoch_ms",
            "observation_elapsed_realtime_ns", "elapsed_ns", "elapsed_formatted",
            "latitude", "longitude", "location_provider", "accuracy_m", "age_ms",
            "freshness", "missing_reason", "confidence", "stop_id", "review_state",
            "classification", "station_label", "event_definition", "notes", "linked_marker_event_id",
            "detected_station"
        )
        sb.append(headers.joinToString(",")).append("\r\n")

        for (marker in result.markers) {
            val eventId = marker.optString("event_id")
            val seq = marker.optLong("seq")
            val eventType = marker.optString("event_type")
            val payload = marker.optJSONObject("payload") ?: JSONObject()

            val latestReview = result.reviews[eventId]?.lastOrNull() ?: JSONObject()
            val reviewState = latestReview.optString("review_state", "UNREVIEWED")
            val classification = latestReview.optString("classification", "UNCLASSIFIED")
            val stationLabel = latestReview.optString("station_label", "")
            val eventDefinition = latestReview.optString("event_definition", "")
            val notes = latestReview.optString("notes", "")
            val linkedMarkerId = latestReview.optString("linked_marker_event_id", "")

            val source: String
            val obsEpochMs: Long
            val obsRealtimeNs: Long
            val elapsedNs: Long
            val latStr: String
            val lonStr: String
            val provider: String
            val accuracyStr: String
            val ageStr: String
            val freshness: String
            val missingReason: String
            val confidence: String
            val stopId: String
            val detectedStation: String

            if (eventType == "manual_marker") {
                source = "MANUAL"
                obsEpochMs = payload.optLong("observation_epoch_ms")
                obsRealtimeNs = payload.optLong("observation_elapsed_realtime_ns")
                elapsedNs = payload.optLong("elapsed_ns")
                val loc = payload.optJSONObject("location")
                missingReason = payload.optString("missing_location_reason", "")
                confidence = ""
                stopId = ""

                if (loc != null && !loc.isNull("lat") && !loc.isNull("lon")) {
                    latStr = String.format(Locale.US, "%.9f", loc.getDouble("lat"))
                    lonStr = String.format(Locale.US, "%.9f", loc.getDouble("lon"))
                    provider = loc.optString("provider", "")
                    accuracyStr = if (loc.isNull("accuracy_m")) "" else String.format(Locale.US, "%.2f", loc.getDouble("accuracy_m"))
                    ageStr = if (loc.isNull("age_ms")) "" else loc.getLong("age_ms").toString()
                    freshness = loc.optString("freshness", "")
                } else {
                    latStr = ""
                    lonStr = ""
                    provider = ""
                    accuracyStr = ""
                    ageStr = ""
                    freshness = ""
                }

                detectedStation = when {
                    !payload.isNull("detected_station") -> payload.optString("detected_station")
                    loc != null && !loc.isNull("detected_station") -> loc.optString("detected_station")
                    else -> ""
                }
            } else {
                source = "POSSIBLE_STOP"
                obsEpochMs = payload.optLong("onset_epoch_ms")
                obsRealtimeNs = payload.optLong("onset_elapsed_realtime_ns")
                elapsedNs = payload.optLong("onset_elapsed_ns")
                missingReason = ""
                confidence = payload.optString("confidence", "")
                stopId = payload.optString("stop_id", "")

                latStr = String.format(Locale.US, "%.9f", payload.optDouble("anchor_lat", 0.0))
                lonStr = String.format(Locale.US, "%.9f", payload.optDouble("anchor_lon", 0.0))
                provider = "detector"
                accuracyStr = "<=30.0"
                ageStr = "0"
                freshness = "FRESH"
                detectedStation = payload.optString("detected_station", "")
            }

            val row = listOf(
                escapeCsv(eventId),
                seq.toString(),
                source,
                obsEpochMs.toString(),
                obsRealtimeNs.toString(),
                elapsedNs.toString(),
                formatElapsedHhMmSs(elapsedNs),
                latStr,
                lonStr,
                escapeCsv(provider),
                accuracyStr,
                ageStr,
                freshness,
                escapeCsv(missingReason),
                confidence,
                stopId,
                reviewState,
                classification,
                escapeCsv(stationLabel),
                escapeCsv(eventDefinition),
                escapeCsv(notes),
                linkedMarkerId,
                escapeCsv(detectedStation)
            )
            sb.append(row.joinToString(",")).append("\r\n")
        }
        return sb.toString()
    }

    private fun escapeCsv(value: String): String {
        return if (value.contains(",") || value.contains("\"") || value.contains("\n") || value.contains("\r")) {
            "\"" + value.replace("\"", "\"\"") + "\""
        } else {
            value
        }
    }

    private fun formatElapsedHhMmSs(elapsedNs: Long): String {
        val totalSec = maxOf(0L, elapsedNs / 1_000_000_000L)
        val h = totalSec / 3600
        val m = (totalSec % 3600) / 60
        val s = totalSec % 60
        return String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
    }
}
