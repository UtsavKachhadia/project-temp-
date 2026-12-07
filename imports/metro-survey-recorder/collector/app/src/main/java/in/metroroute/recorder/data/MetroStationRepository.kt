package in.metroroute.recorder.data

import in.metroroute.recorder.geo.GeoDistance

object MetroStationRepository {

    const val TOTAL_STATION_COUNT: Int = 54

    val STATIONS: List<MetroStation> = listOf(
        // ==========================================
        // Phase 1: North-South Corridor (Red Line) - 15 stations
        // ==========================================
        MetroStation(
            id = "ns-apmc",
            name = "APMC",
            primaryLine = MetroLine.NORTH_SOUTH,
            lines = listOf(MetroLine.NORTH_SOUTH),
            latitude = 22.99773,
            longitude = 72.53725,
            radiusMeters = 50.0,
            layout = "Elevated"
        ),
        MetroStation(
            id = "ns-jivraj",
            name = "Jivraj Park",
            primaryLine = MetroLine.NORTH_SOUTH,
            lines = listOf(MetroLine.NORTH_SOUTH),
            latitude = 23.00551,
            longitude = 72.53357,
            radiusMeters = 50.0,
            layout = "Elevated"
        ),
        MetroStation(
            id = "ns-rajiv",
            name = "Rajiv Nagar",
            primaryLine = MetroLine.NORTH_SOUTH,
            lines = listOf(MetroLine.NORTH_SOUTH),
            latitude = 23.00973,
            longitude = 72.53686,
            radiusMeters = 50.0,
            layout = "Elevated"
        ),
        MetroStation(
            id = "ns-shreyas",
            name = "Shreyas",
            primaryLine = MetroLine.NORTH_SOUTH,
            lines = listOf(MetroLine.NORTH_SOUTH),
            latitude = 23.01364,
            longitude = 72.54944,
            radiusMeters = 50.0,
            layout = "Elevated"
        ),
        MetroStation(
            id = "ns-paldi",
            name = "Paldi",
            primaryLine = MetroLine.NORTH_SOUTH,
            lines = listOf(MetroLine.NORTH_SOUTH),
            latitude = 23.01846,
            longitude = 72.56216,
            radiusMeters = 50.0,
            layout = "Elevated"
        ),
        MetroStation(
            id = "ns-gandhigram",
            name = "Gandhigram",
            primaryLine = MetroLine.NORTH_SOUTH,
            lines = listOf(MetroLine.NORTH_SOUTH),
            latitude = 23.02667,
            longitude = 72.56890,
            radiusMeters = 50.0,
            layout = "Elevated"
        ),
        MetroStation(
            id = "int-old-high-court",
            name = "Old High Court",
            primaryLine = MetroLine.NORTH_SOUTH,
            lines = listOf(MetroLine.NORTH_SOUTH, MetroLine.EAST_WEST),
            latitude = 23.03733,
            longitude = 72.56704,
            radiusMeters = 50.0,
            isInterchange = true,
            layout = "Elevated"
        ),
        MetroStation(
            id = "ns-usmanpura",
            name = "Usmanpura",
            primaryLine = MetroLine.NORTH_SOUTH,
            lines = listOf(MetroLine.NORTH_SOUTH),
            latitude = 23.04600,
            longitude = 72.56498,
            radiusMeters = 50.0,
            layout = "Elevated"
        ),
        MetroStation(
            id = "ns-vijay-nagar",
            name = "Vijay Nagar",
            primaryLine = MetroLine.NORTH_SOUTH,
            lines = listOf(MetroLine.NORTH_SOUTH),
            latitude = 23.05618,
            longitude = 72.56239,
            radiusMeters = 50.0,
            layout = "Elevated"
        ),
        MetroStation(
            id = "ns-vadaj",
            name = "Vadaj",
            primaryLine = MetroLine.NORTH_SOUTH,
            lines = listOf(MetroLine.NORTH_SOUTH),
            latitude = 23.06766,
            longitude = 72.56580,
            radiusMeters = 50.0,
            layout = "Elevated"
        ),
        MetroStation(
            id = "ns-ranip",
            name = "Ranip",
            primaryLine = MetroLine.NORTH_SOUTH,
            lines = listOf(MetroLine.NORTH_SOUTH),
            latitude = 23.06774,
            longitude = 72.57410,
            radiusMeters = 50.0,
            layout = "Elevated"
        ),
        MetroStation(
            id = "ns-sabarmati-rly",
            name = "Sabarmati Railway Station",
            primaryLine = MetroLine.NORTH_SOUTH,
            lines = listOf(MetroLine.NORTH_SOUTH),
            latitude = 23.06950,
            longitude = 72.58630,
            radiusMeters = 50.0,
            layout = "Elevated"
        ),
        MetroStation(
            id = "ns-aec",
            name = "AEC",
            primaryLine = MetroLine.NORTH_SOUTH,
            lines = listOf(MetroLine.NORTH_SOUTH),
            latitude = 23.07511,
            longitude = 72.59321,
            radiusMeters = 50.0,
            layout = "Elevated"
        ),
        MetroStation(
            id = "ns-sabarmati",
            name = "Sabarmati",
            primaryLine = MetroLine.NORTH_SOUTH,
            lines = listOf(MetroLine.NORTH_SOUTH),
            latitude = 23.08564,
            longitude = 72.59228,
            radiusMeters = 50.0,
            layout = "Elevated"
        ),
        MetroStation(
            id = "int-motera-stadium",
            name = "Motera Stadium",
            primaryLine = MetroLine.NORTH_SOUTH,
            lines = listOf(MetroLine.NORTH_SOUTH, MetroLine.PHASE_2_MAIN),
            latitude = 23.09654,
            longitude = 72.60071,
            radiusMeters = 50.0,
            isInterchange = true,
            layout = "Elevated"
        ),

        // ==========================================
        // Phase 1: East-West Corridor (Blue Line) - 17 additional unique stations
        // ==========================================
        MetroStation(
            id = "ew-thaltej-gam",
            name = "Thaltej Gam",
            primaryLine = MetroLine.EAST_WEST,
            lines = listOf(MetroLine.EAST_WEST),
            latitude = 23.05040,
            longitude = 72.50780,
            radiusMeters = 50.0,
            layout = "Elevated"
        ),
        MetroStation(
            id = "ew-thaltej",
            name = "Thaltej",
            primaryLine = MetroLine.EAST_WEST,
            lines = listOf(MetroLine.EAST_WEST),
            latitude = 23.04974,
            longitude = 72.51621,
            radiusMeters = 50.0,
            layout = "Elevated"
        ),
        MetroStation(
            id = "ew-doordarshan",
            name = "Doordarshan Kendra",
            primaryLine = MetroLine.EAST_WEST,
            lines = listOf(MetroLine.EAST_WEST),
            latitude = 23.04817,
            longitude = 72.52447,
            radiusMeters = 50.0,
            layout = "Elevated"
        ),
        MetroStation(
            id = "ew-gurukul",
            name = "Gurukul Road",
            primaryLine = MetroLine.EAST_WEST,
            lines = listOf(MetroLine.EAST_WEST),
            latitude = 23.04587,
            longitude = 72.53493,
            radiusMeters = 50.0,
            layout = "Elevated"
        ),
        MetroStation(
            id = "ew-gujarat-univ",
            name = "Gujarat University",
            primaryLine = MetroLine.EAST_WEST,
            lines = listOf(MetroLine.EAST_WEST),
            latitude = 23.04486,
            longitude = 72.54361,
            radiusMeters = 50.0,
            layout = "Elevated"
        ),
        MetroStation(
            id = "ew-commerce-six",
            name = "Commerce Six Road",
            primaryLine = MetroLine.EAST_WEST,
            lines = listOf(MetroLine.EAST_WEST),
            latitude = 23.04070,
            longitude = 72.55302,
            radiusMeters = 50.0,
            layout = "Elevated"
        ),
        MetroStation(
            id = "ew-sp-stadium",
            name = "SP Stadium",
            primaryLine = MetroLine.EAST_WEST,
            lines = listOf(MetroLine.EAST_WEST),
            latitude = 23.03987,
            longitude = 72.56164,
            radiusMeters = 50.0,
            layout = "Elevated"
        ),
        MetroStation(
            id = "ew-shahpur",
            name = "Shahpur",
            primaryLine = MetroLine.EAST_WEST,
            lines = listOf(MetroLine.EAST_WEST),
            latitude = 23.03920,
            longitude = 72.58124,
            radiusMeters = 50.0,
            layout = "Underground"
        ),
        MetroStation(
            id = "ew-gheekanta",
            name = "Gheekanta",
            primaryLine = MetroLine.EAST_WEST,
            lines = listOf(MetroLine.EAST_WEST),
            latitude = 23.02860,
            longitude = 72.58683,
            radiusMeters = 50.0,
            layout = "Underground"
        ),
        MetroStation(
            id = "ew-kalupur-rly",
            name = "Kalupur Railway Station",
            primaryLine = MetroLine.EAST_WEST,
            lines = listOf(MetroLine.EAST_WEST),
            latitude = 23.02512,
            longitude = 72.60305,
            radiusMeters = 50.0,
            layout = "Underground"
        ),
        MetroStation(
            id = "ew-kankaria-east",
            name = "Kankaria East",
            primaryLine = MetroLine.EAST_WEST,
            lines = listOf(MetroLine.EAST_WEST),
            latitude = 23.01520,
            longitude = 72.60442,
            radiusMeters = 50.0,
            layout = "Underground"
        ),
        MetroStation(
            id = "ew-apparel-park",
            name = "Apparel Park",
            primaryLine = MetroLine.EAST_WEST,
            lines = listOf(MetroLine.EAST_WEST),
            latitude = 23.01069,
            longitude = 72.61807,
            radiusMeters = 50.0,
            layout = "Elevated"
        ),
        MetroStation(
            id = "ew-amraiwadi",
            name = "Amraiwadi",
            primaryLine = MetroLine.EAST_WEST,
            lines = listOf(MetroLine.EAST_WEST),
            latitude = 23.00776,
            longitude = 72.62866,
            radiusMeters = 50.0,
            layout = "Elevated"
        ),
        MetroStation(
            id = "ew-rabari-colony",
            name = "Rabari Colony",
            primaryLine = MetroLine.EAST_WEST,
            lines = listOf(MetroLine.EAST_WEST),
            latitude = 23.00553,
            longitude = 72.63545,
            radiusMeters = 50.0,
            layout = "Elevated"
        ),
        MetroStation(
            id = "ew-vastral",
            name = "Vastral",
            primaryLine = MetroLine.EAST_WEST,
            lines = listOf(MetroLine.EAST_WEST),
            latitude = 23.00360,
            longitude = 72.64761,
            radiusMeters = 50.0,
            layout = "Elevated"
        ),
        MetroStation(
            id = "ew-nirant-cross",
            name = "Nirant Cross Road",
            primaryLine = MetroLine.EAST_WEST,
            lines = listOf(MetroLine.EAST_WEST),
            latitude = 22.99982,
            longitude = 72.65891,
            radiusMeters = 50.0,
            layout = "Elevated"
        ),
        MetroStation(
            id = "ew-vastral-gam",
            name = "Vastral Gam",
            primaryLine = MetroLine.EAST_WEST,
            lines = listOf(MetroLine.EAST_WEST),
            latitude = 22.99724,
            longitude = 72.66766,
            radiusMeters = 50.0,
            layout = "Elevated"
        ),

        // ==========================================
        // Phase 2: Main Line (Yellow Line) - 20 additional unique stations
        // ==========================================
        MetroStation(
            id = "p2-koteshwar",
            name = "Koteshwar Road",
            primaryLine = MetroLine.PHASE_2_MAIN,
            lines = listOf(MetroLine.PHASE_2_MAIN),
            latitude = 23.10595,
            longitude = 72.60091,
            radiusMeters = 50.0,
            layout = "Elevated"
        ),
        MetroStation(
            id = "p2-vishwakarma",
            name = "Vishwakarma College",
            primaryLine = MetroLine.PHASE_2_MAIN,
            lines = listOf(MetroLine.PHASE_2_MAIN),
            latitude = 23.11447,
            longitude = 72.60613,
            radiusMeters = 50.0,
            layout = "Elevated"
        ),
        MetroStation(
            id = "p2-tapovan",
            name = "Tapovan Circle",
            primaryLine = MetroLine.PHASE_2_MAIN,
            lines = listOf(MetroLine.PHASE_2_MAIN),
            latitude = 23.12013,
            longitude = 72.61324,
            radiusMeters = 50.0,
            layout = "Elevated"
        ),
        MetroStation(
            id = "p2-narmada-canal",
            name = "Narmada Canal",
            primaryLine = MetroLine.PHASE_2_MAIN,
            lines = listOf(MetroLine.PHASE_2_MAIN),
            latitude = 23.12516,
            longitude = 72.61957,
            radiusMeters = 50.0,
            layout = "Elevated"
        ),
        MetroStation(
            id = "p2-koba-circle",
            name = "Koba Circle",
            primaryLine = MetroLine.PHASE_2_MAIN,
            lines = listOf(MetroLine.PHASE_2_MAIN),
            latitude = 23.13226,
            longitude = 72.62849,
            radiusMeters = 50.0,
            layout = "Elevated"
        ),
        MetroStation(
            id = "p2-juna-koba",
            name = "Juna Koba",
            primaryLine = MetroLine.PHASE_2_MAIN,
            lines = listOf(MetroLine.PHASE_2_MAIN),
            latitude = 23.14182,
            longitude = 72.63361,
            radiusMeters = 50.0,
            layout = "Elevated"
        ),
        MetroStation(
            id = "p2-koba-gam",
            name = "Koba Gam",
            primaryLine = MetroLine.PHASE_2_MAIN,
            lines = listOf(MetroLine.PHASE_2_MAIN),
            latitude = 23.14655,
            longitude = 72.64120,
            radiusMeters = 50.0,
            layout = "Elevated"
        ),
        MetroStation(
            id = "int-gnlu",
            name = "GNLU",
            primaryLine = MetroLine.PHASE_2_MAIN,
            lines = listOf(MetroLine.PHASE_2_MAIN, MetroLine.PHASE_2_BRANCH),
            latitude = 23.15440,
            longitude = 72.64740,
            radiusMeters = 50.0,
            isInterchange = true,
            layout = "Elevated"
        ),
        MetroStation(
            id = "p2-raysan",
            name = "Raysan",
            primaryLine = MetroLine.PHASE_2_MAIN,
            lines = listOf(MetroLine.PHASE_2_MAIN),
            latitude = 23.16710,
            longitude = 72.64250,
            radiusMeters = 50.0,
            layout = "Elevated"
        ),
        MetroStation(
            id = "p2-randesan",
            name = "Randesan",
            primaryLine = MetroLine.PHASE_2_MAIN,
            lines = listOf(MetroLine.PHASE_2_MAIN),
            latitude = 23.17910,
            longitude = 72.64730,
            radiusMeters = 50.0,
            layout = "Elevated"
        ),
        MetroStation(
            id = "p2-dholakuva",
            name = "Dholakuva Circle",
            primaryLine = MetroLine.PHASE_2_MAIN,
            lines = listOf(MetroLine.PHASE_2_MAIN),
            latitude = 23.18730,
            longitude = 72.64680,
            radiusMeters = 50.0,
            layout = "Elevated"
        ),
        MetroStation(
            id = "p2-infocity",
            name = "Infocity",
            primaryLine = MetroLine.PHASE_2_MAIN,
            lines = listOf(MetroLine.PHASE_2_MAIN),
            latitude = 23.19200,
            longitude = 72.63430,
            radiusMeters = 50.0,
            layout = "Elevated"
        ),
        MetroStation(
            id = "p2-sector-1",
            name = "Sector 1",
            primaryLine = MetroLine.PHASE_2_MAIN,
            lines = listOf(MetroLine.PHASE_2_MAIN),
            latitude = 23.19990,
            longitude = 72.64460,
            radiusMeters = 50.0,
            layout = "Elevated"
        ),
        MetroStation(
            id = "p2-sector-10a",
            name = "Sector 10A",
            primaryLine = MetroLine.PHASE_2_MAIN,
            lines = listOf(MetroLine.PHASE_2_MAIN),
            latitude = 23.21090,
            longitude = 72.64639,
            radiusMeters = 50.0,
            layout = "Elevated"
        ),
        MetroStation(
            id = "p2-sachivalaya",
            name = "Sachivalaya",
            primaryLine = MetroLine.PHASE_2_MAIN,
            lines = listOf(MetroLine.PHASE_2_MAIN),
            latitude = 23.21510,
            longitude = 72.65651,
            radiusMeters = 50.0,
            layout = "Elevated"
        ),
        MetroStation(
            id = "p2-akshardham",
            name = "Akshardham",
            primaryLine = MetroLine.PHASE_2_MAIN,
            lines = listOf(MetroLine.PHASE_2_MAIN),
            latitude = 23.22368,
            longitude = 72.66418,
            radiusMeters = 50.0,
            layout = "Elevated"
        ),
        MetroStation(
            id = "p2-juna-sachivalaya",
            name = "Juna Sachivalaya",
            primaryLine = MetroLine.PHASE_2_MAIN,
            lines = listOf(MetroLine.PHASE_2_MAIN),
            latitude = 23.22893,
            longitude = 72.65942,
            radiusMeters = 50.0,
            layout = "Elevated"
        ),
        MetroStation(
            id = "p2-sector-16",
            name = "Sector 16",
            primaryLine = MetroLine.PHASE_2_MAIN,
            lines = listOf(MetroLine.PHASE_2_MAIN),
            latitude = 23.23388,
            longitude = 72.65017,
            radiusMeters = 50.0,
            layout = "Elevated"
        ),
        MetroStation(
            id = "p2-sector-24",
            name = "Sector 24",
            primaryLine = MetroLine.PHASE_2_MAIN,
            lines = listOf(MetroLine.PHASE_2_MAIN),
            latitude = 23.24215,
            longitude = 72.64387,
            radiusMeters = 50.0,
            layout = "Elevated"
        ),
        MetroStation(
            id = "p2-mahatma-mandir",
            name = "Mahatma Mandir",
            primaryLine = MetroLine.PHASE_2_MAIN,
            lines = listOf(MetroLine.PHASE_2_MAIN),
            latitude = 23.23232,
            longitude = 72.63140,
            radiusMeters = 50.0,
            layout = "Elevated"
        ),

        // ==========================================
        // Phase 2: Branch Line (Violet Line - GIFT City Branch) - 2 additional unique stations
        // ==========================================
        MetroStation(
            id = "p2b-pdpu",
            name = "PDPU",
            primaryLine = MetroLine.PHASE_2_BRANCH,
            lines = listOf(MetroLine.PHASE_2_BRANCH),
            latitude = 23.15490,
            longitude = 72.66120,
            radiusMeters = 50.0,
            layout = "Elevated"
        ),
        MetroStation(
            id = "p2b-gift-city",
            name = "GIFT City",
            primaryLine = MetroLine.PHASE_2_BRANCH,
            lines = listOf(MetroLine.PHASE_2_BRANCH),
            latitude = 23.15336,
            longitude = 72.68555,
            radiusMeters = 50.0,
            layout = "Elevated"
        )
    )

    private val stationsById: Map<String, MetroStation> by lazy {
        STATIONS.associateBy { it.id }
    }

    private val stationsByName: Map<String, MetroStation> by lazy {
        STATIONS.associateBy { it.name.lowercase() }
    }

    fun findById(id: String): MetroStation? = stationsById[id]

    fun findByName(name: String): MetroStation? = stationsByName[name.lowercase()]

    fun getStationsByLine(line: MetroLine): List<MetroStation> =
        STATIONS.filter { line in it.lines }

    fun findNearestStation(lat: Double, lon: Double, thresholdMeters: Double = 50.0): MetroStation? {
        var closestStation: MetroStation? = null
        var minDistance = Double.MAX_VALUE

        for (station in STATIONS) {
            val dist = GeoDistance.haversineMeters(lat, lon, station.latitude, station.longitude)
            val effectiveRadius = if (station.radiusMeters > 0.0) station.radiusMeters else thresholdMeters
            if (dist <= effectiveRadius && dist < minDistance) {
                minDistance = dist
                closestStation = station
            }
        }
        return closestStation
    }
}
