package in.metroroute.recorder.detector

import in.metroroute.recorder.data.MetroLine
import in.metroroute.recorder.data.MetroStation
import in.metroroute.recorder.data.MetroStationRepository
import in.metroroute.recorder.data.StationStatus
import in.metroroute.recorder.data.LocationSnapshot
import in.metroroute.recorder.data.Freshness
import in.metroroute.recorder.geo.GeoDistance
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.json.JSONObject

/**
 * Adversarial Trajectory, Transition, Interchange & Event Logging Test Suite.
 * Exercises Trajectories 1, 2, 3, boundary hysteresis, interchange tie-breaking,
 * and event logging station tagging contracts.
 */
class AdversarialTrajectoryTest {

    private lateinit var detector: StationProximityDetector

    @Before
    fun setUp() {
        detector = StationProximityDetector(MetroStationRepository.STATIONS)
    }

    // =========================================================================
    // 1. Trajectory 1: Red Line Transit (Sabarmati to AEC Station)
    // =========================================================================

    @Test
    fun testTrajectory1_SabarmatiToAecCompleteTransit() {
        val sabarmati = MetroStationRepository.findById("ns-sabarmati")!!
        val aec = MetroStationRepository.findById("ns-aec")!!

        // Step 1: Approach from 200m North of Sabarmati along track
        val approachBearings = listOf(0.0, 355.0) // Approach from north
        for (bearing in approachBearings) {
            // 200m approach -> outside
            val (lat200, lon200) = GeoDistance.destinationCoordinate(sabarmati.latitude, sabarmati.longitude, bearing, 200.0)
            assertNull("200m approach must be outside 50m", detector.detectStation(lat200, lon200))

            // 100m approach -> outside
            val (lat100, lon100) = GeoDistance.destinationCoordinate(sabarmati.latitude, sabarmati.longitude, bearing, 100.0)
            assertNull("100m approach must be outside 50m", detector.detectStation(lat100, lon100))

            // 50.1m approach -> outside
            val (lat50_1, lon50_1) = GeoDistance.destinationCoordinate(sabarmati.latitude, sabarmati.longitude, bearing, 50.1)
            assertNull("50.1m approach must be outside 50m", detector.detectStation(lat50_1, lon50_1))

            // 50.0m approach -> clean entry trigger
            val (lat50_0, lon50_0) = GeoDistance.destinationCoordinate(sabarmati.latitude, sabarmati.longitude, bearing, 50.0)
            val match50_0 = detector.detectStation(lat50_0, lon50_0)
            assertNotNull("50.0m crossing must trigger detection", match50_0)
            assertEquals("ns-sabarmati", match50_0!!.station.id)
            assertTrue("Distance must be <= 50.0m", match50_0.distanceMeters <= 50.001)

            // 49.9m approach -> inside
            val (lat49_9, lon49_9) = GeoDistance.destinationCoordinate(sabarmati.latitude, sabarmati.longitude, bearing, 49.9)
            val match49_9 = detector.detectStation(lat49_9, lon49_9)
            assertNotNull("49.9m must be detected inside", match49_9)
            assertEquals("ns-sabarmati", match49_9!!.station.id)

            // 25m approach -> inside
            val (lat25, lon25) = GeoDistance.destinationCoordinate(sabarmati.latitude, sabarmati.longitude, bearing, 25.0)
            val match25 = detector.detectStation(lat25, lon25)
            assertNotNull("25m must be detected inside", match25)
            assertEquals("ns-sabarmati", match25!!.station.id)
        }

        // Step 2: Station Center (0m)
        val centerMatch = detector.detectStation(sabarmati.latitude, sabarmati.longitude)
        assertNotNull("Center (0m) must be detected", centerMatch)
        assertEquals("ns-sabarmati", centerMatch!!.station.id)
        assertEquals("Center distance must be 0m", 0.0, centerMatch.distanceMeters, 1e-4)

        // Step 3: Exit towards AEC (South: bearing ~175 deg)
        val exitBearing = 175.35

        // Inside exit path (25m, 49.9m, 50.0m)
        val (latExit25, lonExit25) = GeoDistance.destinationCoordinate(sabarmati.latitude, sabarmati.longitude, exitBearing, 25.0)
        assertEquals("ns-sabarmati", detector.detectStation(latExit25, lonExit25)?.station?.id)

        val (latExit49_9, lonExit49_9) = GeoDistance.destinationCoordinate(sabarmati.latitude, sabarmati.longitude, exitBearing, 49.9)
        assertEquals("ns-sabarmati", detector.detectStation(latExit49_9, lonExit49_9)?.station?.id)

        val (latExit50_0, lonExit50_0) = GeoDistance.destinationCoordinate(sabarmati.latitude, sabarmati.longitude, exitBearing, 50.0)
        assertEquals("ns-sabarmati", detector.detectStation(latExit50_0, lonExit50_0)?.station?.id)

        // Step 4: Exiting 50m -> clean clear at 50.1m
        val (latExit50_1, lonExit50_1) = GeoDistance.destinationCoordinate(sabarmati.latitude, sabarmati.longitude, exitBearing, 50.1)
        assertNull("50.1m south must cleanly clear detection", detector.detectStation(latExit50_1, lonExit50_1))

        // Step 5: Inter-station cruise gap between Sabarmati and AEC
        val totalDistance = GeoDistance.haversineMeters(sabarmati.latitude, sabarmati.longitude, aec.latitude, aec.longitude)
        assertTrue("Distance Sabarmati to AEC must be > 1000m", totalDistance > 1000.0)

        val gapOffsets = listOf(100.0, 200.0, 350.0, 500.0, 700.0, 900.0, 1000.0)
        for (offset in gapOffsets) {
            val (gapLat, gapLon) = GeoDistance.destinationCoordinate(sabarmati.latitude, sabarmati.longitude, exitBearing, offset)
            val gapMatch = detector.detectStation(gapLat, gapLon)
            assertNull("Inter-station point at offset ${offset}m must return null", gapMatch)
        }

        // Step 6: Approaching AEC from North
        val (latAec50_1, lonAec50_1) = GeoDistance.destinationCoordinate(aec.latitude, aec.longitude, 355.35, 50.1)
        assertNull("50.1m north of AEC must be outside", detector.detectStation(latAec50_1, lonAec50_1))

        val (latAec50_0, lonAec50_0) = GeoDistance.destinationCoordinate(aec.latitude, aec.longitude, 355.35, 50.0)
        val matchAec50_0 = detector.detectStation(latAec50_0, lonAec50_0)
        assertNotNull("50.0m north of AEC must trigger entry", matchAec50_0)
        assertEquals("ns-aec", matchAec50_0!!.station.id)

        val matchAecCenter = detector.detectStation(aec.latitude, aec.longitude)
        assertNotNull("AEC center must be detected", matchAecCenter)
        assertEquals("ns-aec", matchAecCenter!!.station.id)
        assertEquals(0.0, matchAecCenter.distanceMeters, 1e-4)

        // Exiting AEC south
        val (latAecExit50_1, lonAecExit50_1) = GeoDistance.destinationCoordinate(aec.latitude, aec.longitude, 175.0, 50.1)
        assertNull("50.1m south of AEC must clear cleanly", detector.detectStation(latAecExit50_1, lonAecExit50_1))
    }

    // =========================================================================
    // 2. Trajectory 2: Blue Line Transit (Thaltej Gam to Thaltej)
    // =========================================================================

    @Test
    fun testTrajectory2_ThaltejGamToThaltejCompleteTransit() {
        val gam = MetroStationRepository.findById("ew-thaltej-gam")!!
        val thaltej = MetroStationRepository.findById("ew-thaltej")!!

        // Step 1: Approach from 200m West of Thaltej Gam (bearing ~270 deg)
        val westBearing = 270.0
        val (latWest200, lonWest200) = GeoDistance.destinationCoordinate(gam.latitude, gam.longitude, westBearing, 200.0)
        assertNull("200m west must be null", detector.detectStation(latWest200, lonWest200))

        val (latWest100, lonWest100) = GeoDistance.destinationCoordinate(gam.latitude, gam.longitude, westBearing, 100.0)
        assertNull("100m west must be null", detector.detectStation(latWest100, lonWest100))

        val (latWest50_1, lonWest50_1) = GeoDistance.destinationCoordinate(gam.latitude, gam.longitude, westBearing, 50.1)
        assertNull("50.1m west must be null", detector.detectStation(latWest50_1, lonWest50_1))

        // Step 2: Clean entry at 50.0m
        val (latWest50_0, lonWest50_0) = GeoDistance.destinationCoordinate(gam.latitude, gam.longitude, westBearing, 50.0)
        val matchGam50_0 = detector.detectStation(latWest50_0, lonWest50_0)
        assertNotNull("50.0m west must trigger Thaltej Gam entry", matchGam50_0)
        assertEquals("ew-thaltej-gam", matchGam50_0!!.station.id)

        // Step 3: Center of Thaltej Gam
        val matchGamCenter = detector.detectStation(gam.latitude, gam.longitude)
        assertEquals("ew-thaltej-gam", matchGamCenter?.station?.id)
        assertEquals(0.0, matchGamCenter!!.distanceMeters, 1e-4)

        // Step 4: Departure East towards Thaltej (bearing ~94.9 deg)
        val eastBearing = 94.9
        val (latExit50_0, lonExit50_0) = GeoDistance.destinationCoordinate(gam.latitude, gam.longitude, eastBearing, 50.0)
        assertEquals("ew-thaltej-gam", detector.detectStation(latExit50_0, lonExit50_0)?.station?.id)

        val (latExit50_1, lonExit50_1) = GeoDistance.destinationCoordinate(gam.latitude, gam.longitude, eastBearing, 50.1)
        assertNull("50.1m east of Thaltej Gam must cleanly clear detection", detector.detectStation(latExit50_1, lonExit50_1))

        // Step 5: Inter-station cruise gap (~863m between stations)
        val gapDistances = listOf(100.0, 200.0, 300.0, 450.0, 600.0, 750.0)
        for (d in gapDistances) {
            val (gapLat, gapLon) = GeoDistance.destinationCoordinate(gam.latitude, gam.longitude, eastBearing, d)
            assertNull("Inter-station at ${d}m must be null", detector.detectStation(gapLat, gapLon))
        }

        // Step 6: Approaching Thaltej from West
        val (latThaltej50_1, lonThaltej50_1) = GeoDistance.destinationCoordinate(thaltej.latitude, thaltej.longitude, 274.9, 50.1)
        assertNull("50.1m west of Thaltej must be null", detector.detectStation(latThaltej50_1, lonThaltej50_1))

        val (latThaltej50_0, lonThaltej50_0) = GeoDistance.destinationCoordinate(thaltej.latitude, thaltej.longitude, 274.9, 50.0)
        val matchThaltej50_0 = detector.detectStation(latThaltej50_0, lonThaltej50_0)
        assertNotNull("50.0m west of Thaltej must trigger entry", matchThaltej50_0)
        assertEquals("ew-thaltej", matchThaltej50_0!!.station.id)

        val matchThaltejCenter = detector.detectStation(thaltej.latitude, thaltej.longitude)
        assertEquals("ew-thaltej", matchThaltejCenter?.station?.id)
        assertEquals(0.0, matchThaltejCenter!!.distanceMeters, 1e-4)

        // Clean exit east of Thaltej
        val (latThaltejExit50_1, lonThaltejExit50_1) = GeoDistance.destinationCoordinate(thaltej.latitude, thaltej.longitude, eastBearing, 50.1)
        assertNull("50.1m east of Thaltej must clear", detector.detectStation(latThaltejExit50_1, lonThaltejExit50_1))
    }

    // =========================================================================
    // 3. Trajectory 3: Phase 2 Yellow Line to GIFT Branch Transfer at GNLU -> PDPU -> GIFT City
    // =========================================================================

    @Test
    fun testTrajectory3_Phase2TransferGNLUToPdpuToGiftCity() {
        val gnlu = MetroStationRepository.findById("int-gnlu")!!
        val pdpu = MetroStationRepository.findById("p2b-pdpu")!!
        val giftCity = MetroStationRepository.findById("p2b-gift-city")!!

        // Step 1: Approach GNLU from South (Phase 2 Main Line from Koba Gam)
        val (latGnluSouth200, lonGnluSouth200) = GeoDistance.destinationCoordinate(gnlu.latitude, gnlu.longitude, 180.0, 200.0)
        assertNull("200m south of GNLU must be null", detector.detectStation(latGnluSouth200, lonGnluSouth200))

        val (latGnluSouth50_1, lonGnluSouth50_1) = GeoDistance.destinationCoordinate(gnlu.latitude, gnlu.longitude, 180.0, 50.1)
        assertNull("50.1m south of GNLU must be null", detector.detectStation(latGnluSouth50_1, lonGnluSouth50_1))

        val (latGnluSouth50_0, lonGnluSouth50_0) = GeoDistance.destinationCoordinate(gnlu.latitude, gnlu.longitude, 180.0, 50.0)
        val matchGnlu50_0 = detector.detectStation(latGnluSouth50_0, lonGnluSouth50_0)
        assertNotNull("50.0m south of GNLU must trigger entry", matchGnlu50_0)
        assertEquals("int-gnlu", matchGnlu50_0!!.station.id)

        // Step 2: Dwell and Platform Transfer at GNLU
        val matchGnluCenter = detector.detectStation(gnlu.latitude, gnlu.longitude)
        assertEquals("int-gnlu", matchGnluCenter?.station?.id)
        assertTrue("GNLU must be marked as interchange", matchGnluCenter!!.station.isInterchange)
        assertTrue("GNLU must include Yellow Line", MetroLine.PHASE_2_MAIN in matchGnluCenter.station.lines)
        assertTrue("GNLU must include Violet Line", MetroLine.PHASE_2_BRANCH in matchGnluCenter.station.lines)

        // Step 3: Exit GNLU East onto GIFT City Branch (bearing ~87.7 deg)
        val eastBearing = 87.7
        val (latGnluExit50_1, lonGnluExit50_1) = GeoDistance.destinationCoordinate(gnlu.latitude, gnlu.longitude, eastBearing, 50.1)
        assertNull("50.1m east of GNLU must clear cleanly", detector.detectStation(latGnluExit50_1, lonGnluExit50_1))

        // Step 4: Inter-station cruise between GNLU and PDPU (~1413m)
        val gnluPdpuGaps = listOf(150.0, 300.0, 600.0, 900.0, 1200.0)
        for (gap in gnluPdpuGaps) {
            val (gapLat, gapLon) = GeoDistance.destinationCoordinate(gnlu.latitude, gnlu.longitude, eastBearing, gap)
            assertNull("Inter-station GNLU-PDPU at ${gap}m must be null", detector.detectStation(gapLat, gapLon))
        }

        // Step 5: Arrival at PDPU
        val (latPdpu50_1, lonPdpu50_1) = GeoDistance.destinationCoordinate(pdpu.latitude, pdpu.longitude, 267.7, 50.1)
        assertNull("50.1m west of PDPU must be null", detector.detectStation(latPdpu50_1, lonPdpu50_1))

        val (latPdpu50_0, lonPdpu50_0) = GeoDistance.destinationCoordinate(pdpu.latitude, pdpu.longitude, 267.7, 50.0)
        val matchPdpu50_0 = detector.detectStation(latPdpu50_0, lonPdpu50_0)
        assertNotNull("50.0m west of PDPU must trigger entry", matchPdpu50_0)
        assertEquals("p2b-pdpu", matchPdpu50_0!!.station.id)

        val matchPdpuCenter = detector.detectStation(pdpu.latitude, pdpu.longitude)
        assertEquals("p2b-pdpu", matchPdpuCenter?.station?.id)

        // Step 6: Departure East from PDPU towards GIFT City (bearing ~94.0 deg)
        val pdpuGiftBearing = 94.0
        val (latPdpuExit50_1, lonPdpuExit50_1) = GeoDistance.destinationCoordinate(pdpu.latitude, pdpu.longitude, pdpuGiftBearing, 50.1)
        assertNull("50.1m east of PDPU must clear cleanly", detector.detectStation(latPdpuExit50_1, lonPdpuExit50_1))

        // Inter-station cruise between PDPU and GIFT City (~2498m)
        val pdpuGiftGaps = listOf(200.0, 500.0, 1000.0, 1500.0, 2000.0, 2300.0)
        for (gap in pdpuGiftGaps) {
            val (gapLat, gapLon) = GeoDistance.destinationCoordinate(pdpu.latitude, pdpu.longitude, pdpuGiftBearing, gap)
            assertNull("Inter-station PDPU-GIFT at ${gap}m must be null", detector.detectStation(gapLat, gapLon))
        }

        // Step 7: Arrival at GIFT City terminus
        val (latGift50_1, lonGift50_1) = GeoDistance.destinationCoordinate(giftCity.latitude, giftCity.longitude, 274.0, 50.1)
        assertNull("50.1m west of GIFT City must be null", detector.detectStation(latGift50_1, lonGift50_1))

        val (latGift50_0, lonGift50_0) = GeoDistance.destinationCoordinate(giftCity.latitude, giftCity.longitude, 274.0, 50.0)
        val matchGift50_0 = detector.detectStation(latGift50_0, lonGift50_0)
        assertNotNull("50.0m west of GIFT City must trigger entry", matchGift50_0)
        assertEquals("p2b-gift-city", matchGift50_0!!.station.id)

        val matchGiftCenter = detector.detectStation(giftCity.latitude, giftCity.longitude)
        assertEquals("p2b-gift-city", matchGiftCenter?.station?.id)
        assertEquals(0.0, matchGiftCenter!!.distanceMeters, 1e-4)
    }

    // =========================================================================
    // 4. Interchange Station Resolution & Deterministic Tie-Breaking (No Jitter)
    // =========================================================================

    @Test
    fun testInterchangeMultiPlatformDeterminism_OldHighCourt() {
        // Old High Court interchange: Red & Blue lines
        val ohc = MetroStationRepository.findById("int-old-high-court")!!
        assertTrue(ohc.isInterchange)
        assertEquals(2, ohc.lines.size)

        // Simulate two separate platform centroids separated by 24 meters
        // Platform A: Red Line (North-South)
        val platRed = MetroStation("int-ohc-red", "Old High Court Red", MetroLine.NORTH_SOUTH, listOf(MetroLine.NORTH_SOUTH), 23.03733, 72.56700, 50.0)
        // Platform B: Blue Line (East-West)
        val platBlue = MetroStation("int-ohc-blue", "Old High Court Blue", MetroLine.EAST_WEST, listOf(MetroLine.EAST_WEST), 23.03733, 72.56724, 50.0)

        val multiPlatformDetector = StationProximityDetector(listOf(platRed, platBlue))

        // Position 1: Slightly closer to Red platform (7m from Red, 17m from Blue)
        val fixCloserRedLat = 23.03733
        val fixCloserRedLon = 72.56707
        for (i in 1..100) {
            val match = multiPlatformDetector.detectStation(fixCloserRedLat, fixCloserRedLon)
            assertNotNull(match)
            assertEquals("Should strictly resolve Red platform without jitter", "int-ohc-red", match!!.station.id)
        }

        // Position 2: Slightly closer to Blue platform (7m from Blue, 17m from Red)
        val fixCloserBlueLat = 23.03733
        val fixCloserBlueLon = 72.56717
        for (i in 1..100) {
            val match = multiPlatformDetector.detectStation(fixCloserBlueLat, fixCloserBlueLon)
            assertNotNull(match)
            assertEquals("Should strictly resolve Blue platform without jitter", "int-ohc-blue", match!!.station.id)
        }

        // Position 3: Exact geometric midpoint (12m from both)
        val fixMidLat = 23.03733
        val fixMidLon = 72.56712 // Equidistant
        val distRed = GeoDistance.haversineMeters(fixMidLat, fixMidLon, platRed.latitude, platRed.longitude)
        val distBlue = GeoDistance.haversineMeters(fixMidLat, fixMidLon, platBlue.latitude, platBlue.longitude)
        assertEquals("Distances must be equal at midpoint", distRed, distBlue, 0.05)

        val firstMidMatch = multiPlatformDetector.detectStation(fixMidLat, fixMidLon)!!.station.id
        // 100 consecutive queries must NEVER flicker
        for (i in 1..100) {
            val match = multiPlatformDetector.detectStation(fixMidLat, fixMidLon)
            assertNotNull(match)
            assertEquals("Midpoint resolution must be 100% deterministic (no jitter)", firstMidMatch, match!!.station.id)
        }
    }

    @Test
    fun testInterchangeMultiPlatformDeterminism_MoteraStadium() {
        val motera = MetroStationRepository.findById("int-motera-stadium")!!
        assertTrue(motera.isInterchange)

        // Simulate Red Line platform vs Yellow Line platform
        val platRed = MetroStation("motera-p1-red", "Motera Red", MetroLine.NORTH_SOUTH, listOf(MetroLine.NORTH_SOUTH), 23.09650, 72.60071, 50.0)
        val platYellow = MetroStation("motera-p2-yellow", "Motera Yellow", MetroLine.PHASE_2_MAIN, listOf(MetroLine.PHASE_2_MAIN), 23.09670, 72.60071, 50.0)

        val detectorMotera = StationProximityDetector(listOf(platRed, platYellow))

        // Near Red platform
        val matchRed = detectorMotera.detectStation(23.09652, 72.60071)
        assertEquals("motera-p1-red", matchRed?.station?.id)

        // Near Yellow platform
        val matchYellow = detectorMotera.detectStation(23.09668, 72.60071)
        assertEquals("motera-p2-yellow", matchYellow?.station?.id)

        // Midpoint
        val midMatch = detectorMotera.detectStation(23.09660, 72.60071)
        assertNotNull(midMatch)
        for (i in 1..50) {
            assertEquals(midMatch!!.station.id, detectorMotera.detectStation(23.09660, 72.60071)?.station?.id)
        }
    }

    @Test
    fun testInterchangeMultiPlatformDeterminism_GNLU() {
        val gnlu = MetroStationRepository.findById("int-gnlu")!!
        assertTrue(gnlu.isInterchange)

        // Simulate Yellow Line platform vs Violet Line platform
        val platYellow = MetroStation("gnlu-p1-yellow", "GNLU Yellow", MetroLine.PHASE_2_MAIN, listOf(MetroLine.PHASE_2_MAIN), 23.15440, 72.64730, 50.0)
        val platViolet = MetroStation("gnlu-p2-violet", "GNLU Violet", MetroLine.PHASE_2_BRANCH, listOf(MetroLine.PHASE_2_BRANCH), 23.15440, 72.64750, 50.0)

        val detectorGnlu = StationProximityDetector(listOf(platYellow, platViolet))

        // Near Yellow
        val matchYellow = detectorGnlu.detectStation(23.15440, 72.64732)
        assertEquals("gnlu-p1-yellow", matchYellow?.station?.id)

        // Near Violet
        val matchViolet = detectorGnlu.detectStation(23.15440, 72.64748)
        assertEquals("gnlu-p2-violet", matchViolet?.station?.id)
    }

    // =========================================================================
    // 5. Event Logging Contract Verification (location_sample & manual_marker)
    // =========================================================================

    @Test
    fun testLocationSampleEventLoggingStationTaggingInsideAndOutside() {
        val apmc = MetroStationRepository.findById("ns-apmc")!!

        // Case A: Inside 50m of APMC (15m offset)
        val (latIn, lonIn) = GeoDistance.destinationCoordinate(apmc.latitude, apmc.longitude, 0.0, 15.0)
        val matchIn = detector.detectStation(latIn, lonIn)
        assertNotNull(matchIn)

        val snapshotIn = LocationSnapshot(
            lat = latIn,
            lon = lonIn,
            sourceEpochMs = 1000L,
            sourceElapsedRealtimeNs = 2000L,
            ageMs = 100L,
            provider = "gps",
            accuracyM = 5.0f,
            speedMps = 1.0f,
            speedAccuracyMps = 0.5f,
            mock = false,
            freshness = Freshness.FRESH,
            detectedStation = matchIn?.station?.name,
            stationDistanceM = matchIn?.distanceMeters
        )

        val jsonIn = snapshotIn.toJsonObject()
        assertEquals("APMC", jsonIn.optString("detected_station"))
        assertFalse("detected_station must not be null when inside 50m", jsonIn.isNull("detected_station"))
        assertEquals(15.0, jsonIn.optDouble("station_distance_m"), 0.2)

        // Round-trip deserialization
        val deserializedIn = LocationSnapshot.fromJsonObject(jsonIn)
        assertNotNull(deserializedIn)
        assertEquals("APMC", deserializedIn?.detectedStation)
        assertEquals(15.0, deserializedIn?.stationDistanceM ?: 0.0, 0.2)

        // Case B: Outside 50m (75m offset)
        val (latOut, lonOut) = GeoDistance.destinationCoordinate(apmc.latitude, apmc.longitude, 0.0, 75.0)
        val matchOut = detector.detectStation(latOut, lonOut)
        assertNull(matchOut)

        val snapshotOut = LocationSnapshot(
            lat = latOut,
            lon = lonOut,
            sourceEpochMs = 1000L,
            sourceElapsedRealtimeNs = 2000L,
            ageMs = 100L,
            provider = "gps",
            accuracyM = 5.0f,
            speedMps = 1.0f,
            speedAccuracyMps = 0.5f,
            mock = false,
            freshness = Freshness.FRESH,
            detectedStation = matchOut?.station?.name,
            stationDistanceM = matchOut?.distanceMeters
        )

        val jsonOut = snapshotOut.toJsonObject()
        assertTrue("detected_station must be null when outside 50m", jsonOut.isNull("detected_station"))
        assertTrue("station_distance_m must be null when outside 50m", jsonOut.isNull("station_distance_m"))

        // Round-trip deserialization
        val deserializedOut = LocationSnapshot.fromJsonObject(jsonOut)
        assertNotNull(deserializedOut)
        assertNull("deserialized detectedStation must be null outside 50m", deserializedOut?.detectedStation)
        assertNull("deserialized stationDistanceM must be null outside 50m", deserializedOut?.stationDistanceM)
    }

    @Test
    fun testManualMarkerEventLoggingPayloadInsideAndOutside() {
        val sabarmati = MetroStationRepository.findById("ns-sabarmati")!!

        // Marker 1: Created inside 50m of Sabarmati
        val (latIn, lonIn) = GeoDistance.destinationCoordinate(sabarmati.latitude, sabarmati.longitude, 90.0, 20.0)
        val matchIn = detector.detectStation(latIn, lonIn)
        assertNotNull(matchIn)

        val snapshotIn = LocationSnapshot(
            lat = latIn,
            lon = lonIn,
            sourceEpochMs = 1000L,
            sourceElapsedRealtimeNs = 2000L,
            ageMs = 50L,
            provider = "gps",
            accuracyM = 4.0f,
            speedMps = 0.2f,
            speedAccuracyMps = 0.1f,
            mock = false,
            freshness = Freshness.FRESH,
            detectedStation = matchIn?.station?.name,
            stationDistanceM = matchIn?.distanceMeters
        )

        val markerPayloadIn = JSONObject().apply {
            put("observation_epoch_ms", 1000L)
            put("observation_elapsed_realtime_ns", 2000L)
            put("elapsed_ns", 500000000L)
            put("location", snapshotIn.toJsonObject())
            put("missing_location_reason", JSONObject.NULL)
            if (matchIn != null) {
                put("detected_station", matchIn.station.name)
                put("station_line", matchIn.station.primaryLine.displayName)
                put("station_distance_m", matchIn.distanceMeters)
            }
        }

        assertEquals("Sabarmati", markerPayloadIn.optString("detected_station"))
        assertEquals("North-South Corridor", markerPayloadIn.optString("station_line"))
        assertEquals(20.0, markerPayloadIn.optDouble("station_distance_m"), 0.2)
        assertEquals("Sabarmati", markerPayloadIn.getJSONObject("location").optString("detected_station"))

        // Marker 2: Created outside 50m (in inter-station cruise, 250m away)
        val (latOut, lonOut) = GeoDistance.destinationCoordinate(sabarmati.latitude, sabarmati.longitude, 90.0, 250.0)
        val matchOut = detector.detectStation(latOut, lonOut)
        assertNull(matchOut)

        val snapshotOut = LocationSnapshot(
            lat = latOut,
            lon = lonOut,
            sourceEpochMs = 2000L,
            sourceElapsedRealtimeNs = 4000L,
            ageMs = 50L,
            provider = "gps",
            accuracyM = 4.0f,
            speedMps = 10.0f,
            speedAccuracyMps = 0.5f,
            mock = false,
            freshness = Freshness.FRESH,
            detectedStation = matchOut?.station?.name,
            stationDistanceM = matchOut?.distanceMeters
        )

        val markerPayloadOut = JSONObject().apply {
            put("observation_epoch_ms", 2000L)
            put("observation_elapsed_realtime_ns", 4000L)
            put("elapsed_ns", 1000000000L)
            put("location", snapshotOut.toJsonObject())
            put("missing_location_reason", JSONObject.NULL)
            if (matchOut != null) {
                put("detected_station", matchOut.station.name)
                put("station_line", matchOut.station.primaryLine.displayName)
                put("station_distance_m", matchOut.distanceMeters)
            }
        }

        // Must be null/empty outside 50m
        assertTrue("Marker payload detected_station must be null/empty outside 50m", markerPayloadOut.isNull("detected_station"))
        assertTrue("Marker payload location.detected_station must be null outside 50m", markerPayloadOut.getJSONObject("location").isNull("detected_station"))
    }
}
