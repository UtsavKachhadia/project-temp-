package in.metroroute.recorder.data

enum class MetroLine(val lineCode: String, val displayName: String, val colorHex: String) {
    NORTH_SOUTH("RED", "North-South Corridor", "#F52532"),
    EAST_WEST("BLUE", "East-West Corridor", "#0983CE"),
    PHASE_2_MAIN("YELLOW", "Phase 2 Main Line", "#F2CB00"),
    PHASE_2_BRANCH("VIOLET", "Phase 2 GIFT City Branch", "#9C27B0")
}

enum class StationStatus {
    OPERATIONAL,
    UNDER_CONSTRUCTION,
    PLANNED
}

data class MetroStation(
    val id: String,
    val name: String,
    val primaryLine: MetroLine,
    val lines: List<MetroLine> = listOf(primaryLine),
    val latitude: Double,
    val longitude: Double,
    val radiusMeters: Double = 50.0,
    val isOperational: Boolean = true,
    val status: StationStatus = StationStatus.OPERATIONAL,
    val isInterchange: Boolean = lines.size > 1,
    val layout: String? = null
) {
    val lineName: String get() = primaryLine.displayName
    val lineId: String get() = primaryLine.lineCode
    val lat: Double get() = latitude
    val lon: Double get() = longitude
    val radiusM: Double get() = radiusMeters
}

data class StationMatch(
    val station: MetroStation,
    val distanceMeters: Double
) {
    val distanceM: Double get() = distanceMeters
}
