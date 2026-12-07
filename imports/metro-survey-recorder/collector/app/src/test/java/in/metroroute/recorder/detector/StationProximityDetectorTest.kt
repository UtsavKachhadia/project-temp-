package in.metroroute.recorder.detector

import in.metroroute.recorder.data.Freshness
import in.metroroute.recorder.data.LocationSnapshot
import in.metroroute.recorder.data.MetroLine
import in.metroroute.recorder.data.MetroStation
import in.metroroute.recorder.data.MetroStationRepository
import in.metroroute.recorder.data.ReplayEngine
import in.metroroute.recorder.data.StationMatch
import in.metroroute.recorder.geo.GeoDistance
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.util.Locale

class StationProximityDetectorTest {

    private lateinit var detector: StationProximityDetector

    @Before
    fun setUp() {
        detector = StationProximityDetector(MetroStationRepository.STATIONS)
    }

    // =========================================================================
    // Tier 1: Dataset Completeness & Exact Center Matches across All 54 Stations
    // =========================================================================

    @Test
    fun testCompleteDatasetInventoryCountAndCorridors() {
        assertEquals("Total station count must be exactly 54", 54, MetroStationRepository.STATIONS.size)

        val redLine = MetroStationRepository.getStationsByLine(MetroLine.NORTH_SOUTH)
        assertEquals("North-South (Red) corridor must have 15 stations", 15, redLine.size)

        val blueLine = MetroStationRepository.getStationsByLine(MetroLine.EAST_WEST)
        assertEquals("East-West (Blue) corridor must have 18 stations (including Old High Court)", 18, blueLine.size)

        val yellowLine = MetroStationRepository.getStationsByLine(MetroLine.PHASE_2_MAIN)
        assertEquals("Phase 2 Main (Yellow) line must have 21 stations (including Motera Stadium)", 21, yellowLine.size)

        val violetLine = MetroStationRepository.getStationsByLine(MetroLine.PHASE_2_BRANCH)
        assertEquals("Phase 2 Branch (Violet) line must have 3 stations (including GNLU)", 3, violetLine.size)
    }

    @Test
    fun testEveryStationCenterMatchExactCoordinates() {
        for (station in MetroStationRepository.STATIONS) {
            val match = detector.detectStation(station.latitude, station.longitude)
            assertNotNull("Station ${station.name} (${station.id}) must be detected at exact coordinates", match)
            assertEquals("Station ID should match", station.id, match!!.station.id)
            assertEquals("Distance must be ~0m at exact coordinates", 0.0, match.distanceMeters, 1e-4)
            assertTrue("Distance must be <= 50m", match.distanceMeters <= 50.0)
        }
    }

    @Test
    fun testNonInterchangeStationsHaveMinimumSeparation() {
        val stations = MetroStationRepository.STATIONS
        val minRequiredSeparationMeters = 250.0

        for (i in stations.indices) {
            for (j in i + 1 until stations.size) {
                val s1 = stations[i]
                val s2 = stations[j]

                // Guard for distinct platforms of the same interchange hub
                if (s1.isInterchange && s2.isInterchange && s1.name == s2.name) {
                    continue
                }

                val distance = GeoDistance.haversineMeters(s1.latitude, s1.longitude, s2.latitude, s2.longitude)
                assertTrue(
                    "Stations '${s1.name}' (${s1.id}) and '${s2.name}' (${s2.id}) are only %.2fm apart; expected >= %.1fm separation".format(
                        Locale.US, distance, minRequiredSeparationMeters
                    ),
                    distance >= minRequiredSeparationMeters
                )
            }
        }
    }

    // =========================================================================
    // Tier 2: Boundary Value Analysis (<= 50.0m Inside, > 50.0m Outside)
    // =========================================================================

    @Test
    fun testInsideBoundarySyntheticOffsets() {
        val testStations = listOf(
            MetroStationRepository.findById("ns-apmc")!!,
            MetroStationRepository.findById("ew-thaltej-gam")!!,
            MetroStationRepository.findById("ew-vastral-gam")!!,
            MetroStationRepository.findById("p2-mahatma-mandir")!!,
            MetroStationRepository.findById("p2b-gift-city")!!
        )

        val bearings = listOf(0.0, 90.0, 180.0, 270.0)
        val insideDistances = listOf(5.0, 15.0, 25.0, 35.0, 45.0, 49.0, 49.9)

        for (st in testStations) {
            for (b in bearings) {
                for (d in insideDistances) {
                    val (testLat, testLon) = GeoDistance.destinationCoordinate(st.latitude, st.longitude, b, d)
                    val match = detector.detectStation(testLat, testLon)
                    assertNotNull("Point $d m away from ${st.name} bearing $b deg must match", match)
                    assertEquals("Matched station must be ${st.name}", st.id, match!!.station.id)
                    assertEquals("Distance must match synthetic offset", d, match.distanceMeters, 0.1)
                    assertTrue("Distance must be <= 50m", match.distanceMeters <= 50.0)
                }
            }
        }
    }

    @Test
    fun testOutsideBoundarySyntheticOffsets() {
        val testStations = listOf(
            MetroStationRepository.findById("ns-apmc")!!,
            MetroStationRepository.findById("ns-sabarmati")!!,
            MetroStationRepository.findById("ew-kalupur-rly")!!,
            MetroStationRepository.findById("p2-akshardham")!!,
            MetroStationRepository.findById("p2b-gift-city")!!
        )

        val bearings = listOf(0.0, 90.0, 180.0, 270.0)
        val outsideDistances = listOf(50.1, 51.0, 55.0, 75.0, 100.0, 500.0, 2000.0)

        for (st in testStations) {
            for (b in bearings) {
                for (d in outsideDistances) {
                    val (testLat, testLon) = GeoDistance.destinationCoordinate(st.latitude, st.longitude, b, d)
                    val match = detector.detectStation(testLat, testLon)
                    assertNull("Point $d m away from ${st.name} bearing $b deg must NOT match any station", match)
                }
            }
        }
    }

    @Test
    fun testExactBoundaryThreshold49_99Vs50_00Vs50_01() {
        val motera = MetroStationRepository.findById("int-motera-stadium")!!

        // 49.99m -> inside
        val (latInside, lonInside) = GeoDistance.destinationCoordinate(motera.latitude, motera.longitude, 45.0, 49.99)
        val matchInside = detector.detectStation(latInside, lonInside)
        assertNotNull("49.99m must be detected", matchInside)
        assertEquals("int-motera-stadium", matchInside!!.station.id)

        // 50.00m -> inside (inclusive boundary)
        val (latBoundary, lonBoundary) = GeoDistance.destinationCoordinate(motera.latitude, motera.longitude, 45.0, 50.0)
        val matchBoundary = detector.detectStation(latBoundary, lonBoundary)
        assertNotNull("50.00m must be detected (inclusive)", matchBoundary)
        assertEquals("int-motera-stadium", matchBoundary!!.station.id)

        // 50.01m -> outside
        val (latOutside, lonOutside) = GeoDistance.destinationCoordinate(motera.latitude, motera.longitude, 45.0, 50.01)
        val matchOutside = detector.detectStation(latOutside, lonOutside)
        assertNull("50.01m must NOT be detected", matchOutside)
    }

    // =========================================================================
    // Tier 3: Multi-Station Disambiguation, Interchanges, and Deterministic Tie-Breaking
    // =========================================================================

    @Test
    fun testInterchangeStationResolution() {
        // Old High Court (Interchange Red & Blue)
        val ohc = MetroStationRepository.findById("int-old-high-court")!!
        val matchOhc = detector.detectStation(ohc.latitude, ohc.longitude)
        assertNotNull(matchOhc)
        assertEquals("int-old-high-court", matchOhc!!.station.id)
        assertTrue("Old High Court must be an interchange", matchOhc.station.isInterchange)

        // Motera Stadium (Interchange Red & Yellow)
        val motera = MetroStationRepository.findById("int-motera-stadium")!!
        val matchMotera = detector.detectStation(motera.latitude, motera.longitude)
        assertNotNull(matchMotera)
        assertEquals("int-motera-stadium", matchMotera!!.station.id)
        assertTrue("Motera Stadium must be an interchange", matchMotera.station.isInterchange)

        // GNLU (Interchange Yellow & Violet)
        val gnlu = MetroStationRepository.findById("int-gnlu")!!
        val matchGnlu = detector.detectStation(gnlu.latitude, gnlu.longitude)
        assertNotNull(matchGnlu)
        assertEquals("int-gnlu", matchGnlu!!.station.id)
        assertTrue("GNLU must be an interchange", matchGnlu.station.isInterchange)
    }

    @Test
    fun testDeterministicTieBreakingWithSyntheticOverlappingStations() {
        // Synthetic stations with overlapping geofences
        val stNear = MetroStation("st-near", "Near Station", MetroLine.NORTH_SOUTH, listOf(MetroLine.NORTH_SOUTH), 23.00000, 72.00000, 50.0)
        val stFar = MetroStation("st-far", "Far Station", MetroLine.NORTH_SOUTH, listOf(MetroLine.NORTH_SOUTH), 23.00020, 72.00000, 50.0)

        val localDetector = StationProximityDetector(listOf(stFar, stNear))
        // Point is closer to stNear
        val match = localDetector.detectStation(23.00005, 72.00000)
        assertNotNull(match)
        assertEquals("Closest station must be selected", "st-near", match!!.station.id)

        // Equidistant tie-break: stA vs stB with different operational status
        val stPlanned = MetroStation("st-planned", "Planned", MetroLine.NORTH_SOUTH, listOf(MetroLine.NORTH_SOUTH), 23.00000, 72.00000, 50.0, isOperational = false)
        val stOper = MetroStation("st-oper", "Operational", MetroLine.NORTH_SOUTH, listOf(MetroLine.NORTH_SOUTH), 23.00000, 72.00000, 50.0, isOperational = true)
        val tieDetector = StationProximityDetector(listOf(stPlanned, stOper))
        val tieMatch = tieDetector.detectStation(23.00000, 72.00000)
        assertEquals("Operational station must win equidistant tie-break", "st-oper", tieMatch!!.station.id)

        // Lexicographical tie-break when distance and status are identical
        val st1 = MetroStation("st-alpha", "Alpha", MetroLine.NORTH_SOUTH, listOf(MetroLine.NORTH_SOUTH), 23.00000, 72.00000, 50.0)
        val st2 = MetroStation("st-beta", "Beta", MetroLine.NORTH_SOUTH, listOf(MetroLine.NORTH_SOUTH), 23.00000, 72.00000, 50.0)
        val lexDetector = StationProximityDetector(listOf(st2, st1))
        val lexMatch = lexDetector.detectStation(23.00000, 72.00000)
        assertEquals("Lexicographical ID 'st-alpha' must win deterministic tie-break", "st-alpha", lexMatch!!.station.id)
    }

    // =========================================================================
    // Tier 4: Real-World Application Scenarios (Transit Trajectories & Transitions)
    // =========================================================================

    @Test
    fun testCorridorTransitionSimulationSabarmatiToAEC() {
        val sabarmati = MetroStationRepository.findById("ns-sabarmati")!!
        val aec = MetroStationRepository.findById("ns-aec")!!

        // Compute step vectors along path from Sabarmati to AEC
        val totalDistance = GeoDistance.haversineMeters(sabarmati.latitude, sabarmati.longitude, aec.latitude, aec.longitude)
        assertTrue("Distance between Sabarmati and AEC should be > 500m", totalDistance > 500.0)

        val steps = 20
        var sabarmatiDetectedCount = 0
        var aecDetectedCount = 0
        var noMatchCount = 0

        for (i in 0..steps) {
            val fraction = i.toDouble() / steps
            val currentDist = fraction * totalDistance
            // Linear geodesic approximation along segment
            val curLat = sabarmati.latitude + fraction * (aec.latitude - sabarmati.latitude)
            val curLon = sabarmati.longitude + fraction * (aec.longitude - sabarmati.longitude)

            val match = detector.detectStation(curLat, curLon)
            if (currentDist <= 50.0) {
                assertNotNull("Within 50m of Sabarmati must be detected", match)
                assertEquals("ns-sabarmati", match!!.station.id)
                sabarmatiDetectedCount++
            } else if (totalDistance - currentDist <= 50.0) {
                assertNotNull("Within 50m of AEC must be detected", match)
                assertEquals("ns-aec", match!!.station.id)
                aecDetectedCount++
            } else {
                assertNull("Inter-station segment (>50m from both) must return null", match)
                noMatchCount++
            }
        }

        assertTrue("Sabarmati was detected on departure", sabarmatiDetectedCount > 0)
        assertTrue("AEC was detected on arrival", aecDetectedCount > 0)
        assertTrue("No match occurred during inter-station cruise", noMatchCount > 0)
    }

    @Test
    fun testCorridorTransitionPhase2GNLUToGiftCity() {
        val gnlu = MetroStationRepository.findById("int-gnlu")!!
        val pdpu = MetroStationRepository.findById("p2b-pdpu")!!
        val giftCity = MetroStationRepository.findById("p2b-gift-city")!!

        // Fix at GNLU
        val m1 = detector.detectStation(gnlu.latitude, gnlu.longitude)
        assertEquals("int-gnlu", m1?.station?.id)

        // Fix 200m east of GNLU (between GNLU and PDPU)
        val (latMid1, lonMid1) = GeoDistance.destinationCoordinate(gnlu.latitude, gnlu.longitude, 90.0, 200.0)
        assertNull(detector.detectStation(latMid1, lonMid1))

        // Fix at PDPU
        val m2 = detector.detectStation(pdpu.latitude, pdpu.longitude)
        assertEquals("p2b-pdpu", m2?.station?.id)

        // Fix 300m east of PDPU (between PDPU and GIFT City)
        val (latMid2, lonMid2) = GeoDistance.destinationCoordinate(pdpu.latitude, pdpu.longitude, 90.0, 300.0)
        assertNull(detector.detectStation(latMid2, lonMid2))

        // Fix at GIFT City
        val m3 = detector.detectStation(giftCity.latitude, giftCity.longitude)
        assertEquals("p2b-gift-city", m3?.station?.id)
    }

    @Test
    fun testCorridorTransitionBlueLineThaltejGamToThaltej() {
        val gam = MetroStationRepository.findById("ew-thaltej-gam")!!
        val thaltej = MetroStationRepository.findById("ew-thaltej")!!

        val mGam = detector.detectStation(gam.latitude, gam.longitude)
        assertEquals("ew-thaltej-gam", mGam?.station?.id)

        // Departure 20m towards Thaltej
        val (latDep, lonDep) = GeoDistance.destinationCoordinate(gam.latitude, gam.longitude, 90.0, 20.0)
        val mDep = detector.detectStation(latDep, lonDep)
        assertEquals("ew-thaltej-gam", mDep?.station?.id)

        // Midpoint 400m
        val (latMid, lonMid) = GeoDistance.destinationCoordinate(gam.latitude, gam.longitude, 90.0, 400.0)
        assertNull(detector.detectStation(latMid, lonMid))

        // Arrival at Thaltej
        val mThaltej = detector.detectStation(thaltej.latitude, thaltej.longitude)
        assertEquals("ew-thaltej", mThaltej?.station?.id)
    }

    // =========================================================================
    // Tier 5: Adversarial Coverage Hardening & Degenerate Coordinates
    // =========================================================================

    @Test
    fun testNullAndDegenerateCoordinates() {
        assertNull(detector.detectStation(null, 72.53725))
        assertNull(detector.detectStation(22.99773, null))
        assertNull(detector.detectStation(null, null))

        assertNull(detector.detectStation(Double.NaN, 72.53725))
        assertNull(detector.detectStation(22.99773, Double.NaN))
        assertNull(detector.detectStation(Double.NaN, Double.NaN))

        assertNull(detector.detectStation(Double.POSITIVE_INFINITY, 72.53725))
        assertNull(detector.detectStation(22.99773, Double.NEGATIVE_INFINITY))

        // Out-of-bounds coordinates
        assertNull(detector.detectStation(95.0, 72.0))
        assertNull(detector.detectStation(-95.0, 72.0))
        assertNull(detector.detectStation(23.0, 190.0))
        assertNull(detector.detectStation(23.0, -190.0))
    }

    @Test
    fun testFarOffGlobalLocations() {
        // London
        assertNull(detector.detectStation(51.5074, -0.1278))
        // New York
        assertNull(detector.detectStation(40.7128, -74.0060))
        // Tokyo
        assertNull(detector.detectStation(35.6762, 139.6503))
        // Null Island
        assertNull(detector.detectStation(0.0, 0.0))
    }

    @Test
    fun testFindAllMatchingStationsReturnsSortedList() {
        val motera = MetroStationRepository.findById("int-motera-stadium")!!
        val matches = detector.findAllMatchingStations(motera.latitude, motera.longitude, thresholdMeters = 50.0)
        assertFalse(matches.isEmpty())
        assertEquals("int-motera-stadium", matches[0].station.id)
    }

    // =========================================================================
    // Tier 6: Serialization, Event Contracts & CSV Export
    // =========================================================================

    @Test
    fun testLocationSnapshotSerializationWithStation() {
        // Case A: Fix inside station detection geofence (APMC station)
        val snapshotWithStation = LocationSnapshot(
            lat = 22.99780,
            lon = 72.53730,
            sourceEpochMs = 1700000001000L,
            sourceElapsedRealtimeNs = 5000000000L,
            ageMs = 45L,
            provider = "gps",
            accuracyM = 3.5f,
            speedMps = 0.5f,
            speedAccuracyMps = 0.2f,
            mock = false,
            freshness = Freshness.FRESH,
            detectedStation = "APMC",
            stationDistanceM = 9.85
        )

        val jsonWithStation = snapshotWithStation.toJsonObject()
        assertEquals(22.99780, jsonWithStation.optDouble("lat"), 1e-6)
        assertEquals(72.53730, jsonWithStation.optDouble("lon"), 1e-6)
        assertEquals(1700000001000L, jsonWithStation.optLong("source_epoch_ms"))
        assertEquals("gps", jsonWithStation.optString("provider"))
        assertEquals("FRESH", jsonWithStation.optString("freshness"))
        assertEquals("APMC", jsonWithStation.optString("detected_station"))
        assertFalse(jsonWithStation.isNull("detected_station"))
        assertEquals(9.85, jsonWithStation.optDouble("station_distance_m"), 1e-4)
        assertFalse(jsonWithStation.isNull("station_distance_m"))

        // Round-trip deserialization
        val deserializedWithStation = LocationSnapshot.fromJsonObject(jsonWithStation)
        assertNotNull("Deserialized LocationSnapshot must not be null", deserializedWithStation)
        assertEquals("APMC", deserializedWithStation!!.detectedStation)
        assertEquals(9.85, deserializedWithStation.stationDistanceM ?: 0.0, 1e-4)
        assertEquals(22.99780, deserializedWithStation.lat ?: 0.0, 1e-6)
        assertEquals(72.53730, deserializedWithStation.lon ?: 0.0, 1e-6)
        assertEquals(Freshness.FRESH, deserializedWithStation.freshness)
        assertEquals(false, deserializedWithStation.mock)
        assertEquals(3.5f, deserializedWithStation.accuracyM ?: 0.0f, 1e-4f)

        // Case B: Fix outside station detection geofence (cruise / null detected station)
        val snapshotWithoutStation = LocationSnapshot(
            lat = 23.08000,
            lon = 72.59000,
            sourceEpochMs = 1700000005000L,
            sourceElapsedRealtimeNs = 9000000000L,
            ageMs = 50L,
            provider = "gps",
            accuracyM = 4.0f,
            speedMps = 12.5f,
            speedAccuracyMps = 0.5f,
            mock = false,
            freshness = Freshness.FRESH,
            detectedStation = null,
            stationDistanceM = null
        )

        val jsonWithoutStation = snapshotWithoutStation.toJsonObject()
        assertTrue("detected_station must be null when outside geofence", jsonWithoutStation.isNull("detected_station"))
        assertTrue("station_distance_m must be null when outside geofence", jsonWithoutStation.isNull("station_distance_m"))

        val deserializedWithoutStation = LocationSnapshot.fromJsonObject(jsonWithoutStation)
        assertNotNull(deserializedWithoutStation)
        assertNull("deserialized detectedStation must be null outside geofence", deserializedWithoutStation!!.detectedStation)
        assertNull("deserialized stationDistanceM must be null outside geofence", deserializedWithoutStation.stationDistanceM)

        // Case C: Null JSON input safety
        assertNull("fromJsonObject(null) must return null", LocationSnapshot.fromJsonObject(null))
    }

    @Test
    fun testMarkersCsvExportIncludesDetectedStation() {
        val replayEngine = ReplayEngine()

        val jsonlLines = listOf(
            // Event 1: session_started
            """{"schema_version":2,"session_id":"sess-test-01","seq":1,"event_id":"e1","event_type":"session_started","payload":{"mode":"LOCATION"}}""",

            // Event 2: manual_marker inside 50m of APMC (station detected)
            """{"schema_version":2,"session_id":"sess-test-01","seq":2,"event_id":"e2","event_type":"manual_marker","payload":{"observation_epoch_ms":1700000001000,"observation_elapsed_realtime_ns":5000000000,"elapsed_ns":1000000000,"location":{"lat":22.99773,"lon":72.53725,"accuracy_m":4.0,"age_ms":50,"freshness":"FRESH","detected_station":"APMC","station_distance_m":0.0},"detected_station":"APMC","station_distance_m":0.0}}""",

            // Event 3: manual_marker in transit (> 50m away, no station detected)
            """{"schema_version":2,"session_id":"sess-test-01","seq":3,"event_id":"e3","event_type":"manual_marker","payload":{"observation_epoch_ms":1700000005000,"observation_elapsed_realtime_ns":9000000000,"elapsed_ns":5000000000,"location":{"lat":23.05000,"lon":72.55000,"accuracy_m":5.0,"age_ms":60,"freshness":"FRESH","detected_station":null,"station_distance_m":null}}}""",

            // Event 4: possible_stop at Sabarmati
            """{"schema_version":2,"session_id":"sess-test-01","seq":4,"event_id":"e4","event_type":"possible_stop","payload":{"onset_epoch_ms":1700000010000,"onset_elapsed_realtime_ns":14000000000,"onset_elapsed_ns":10000000000,"anchor_lat":23.08564,"anchor_lon":72.59228,"confidence":"CORROBORATED","stop_id":"stop-001","detected_station":"Sabarmati"}}""",

            // Event 5: review_change accepting marker e2
            """{"schema_version":2,"session_id":"sess-test-01","seq":5,"event_id":"e5","event_type":"review_change","payload":{"target_event_id":"e2","review_state":"ACCEPTED","classification":"STATION","station_label":"APMC"}}"""
        )

        val replayResult = replayEngine.replayLines(jsonlLines)
        assertTrue("Replay must be trusted", replayResult.isTrusted)
        assertEquals("Must parse 3 markers", 3, replayResult.markers.size)

        val csvOutput = replayEngine.exportMarkersCsv(replayResult)
        assertTrue("CSV must use CRLF line endings", csvOutput.contains("\r\n"))

        val rows = csvOutput.split("\r\n").filter { it.isNotEmpty() }
        assertEquals("CSV must contain header + 3 marker rows", 4, rows.size)

        // Verify Header: exactly 23 columns, ending with detected_station
        val headers = rows[0].split(",")
        assertEquals("CSV header must have exactly 23 columns", 23, headers.size)
        assertEquals("23rd column header must be 'detected_station'", "detected_station", headers[22])

        // Verify Row 1 (e2): manual_marker inside APMC
        val row1 = rows[1].split(",")
        assertEquals("Row 1 must have 23 columns", 23, row1.size)
        assertEquals("Row 1 event_id must be e2", "e2", row1[0])
        assertEquals("Row 1 source must be MANUAL", "MANUAL", row1[2])
        assertEquals("Row 1 review_state must be ACCEPTED", "ACCEPTED", row1[16])
        assertEquals("Row 1 classification must be STATION", "STATION", row1[17])
        assertEquals("Row 1 station_label must be APMC", "APMC", row1[18])
        assertEquals("Row 1 detected_station must be 'APMC'", "APMC", row1[22])

        // Verify Row 2 (e3): manual_marker in transit (outside station)
        val row2 = rows[2].split(",")
        assertEquals("Row 2 must have 23 columns", 23, row2.size)
        assertEquals("Row 2 event_id must be e3", "e3", row2[0])
        assertEquals("Row 2 detected_station must be empty string", "", row2[22])

        // Verify Row 3 (e4): possible_stop at Sabarmati
        val row3 = rows[3].split(",")
        assertEquals("Row 3 must have 23 columns", 23, row3.size)
        assertEquals("Row 3 event_id must be e4", "e4", row3[0])
        assertEquals("Row 3 source must be POSSIBLE_STOP", "POSSIBLE_STOP", row3[2])
        assertEquals("Row 3 detected_station must be 'Sabarmati'", "Sabarmati", row3[22])
    }
}
