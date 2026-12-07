"""
Station proximity detector module for Ahmedabad Metro stations.
Chaquopy parity module matching in.metroroute.recorder.detector.StationProximityDetector.
"""

import math
from dataclasses import dataclass
from typing import List, Optional, Tuple
from metro_stations import MetroStation, ALL_STATIONS

EARTH_RADIUS_M = 6371000.0


def haversine_distance_m(lat1: float, lon1: float, lat2: float, lon2: float) -> float:
    """Calculates spherical Haversine distance in meters between two coordinates."""
    if lat1 == lat2 and lon1 == lon2:
        return 0.0
    if math.isnan(lat1) or math.isnan(lon1) or math.isnan(lat2) or math.isnan(lon2):
        return float("nan")
    if math.isinf(lat1) or math.isinf(lon1) or math.isinf(lat2) or math.isinf(lon2):
        return float("nan")

    phi1 = math.radians(lat1)
    phi2 = math.radians(lat2)
    delta_phi = math.radians(lat2 - lat1)
    delta_lambda = math.radians(lon2 - lon1)

    sin_half_dphi = math.sin(delta_phi / 2.0)
    sin_half_dlambda = math.sin(delta_lambda / 2.0)

    a = (sin_half_dphi * sin_half_dphi +
         math.cos(phi1) * math.cos(phi2) * (sin_half_dlambda * sin_half_dlambda))
    clamped_a = max(0.0, min(1.0, a))
    c = 2.0 * math.atan2(math.sqrt(clamped_a), math.sqrt(1.0 - clamped_a))
    return EARTH_RADIUS_M * c


def destination_coordinate(lat1: float, lon1: float, bearing_deg: float, distance_m: float) -> Tuple[float, float]:
    """Generates synthetic coordinates at an exact distance and bearing from an origin."""
    if distance_m == 0.0:
        return (lat1, lon1)

    delta = distance_m / EARTH_RADIUS_M
    theta = math.radians(bearing_deg)
    phi1 = math.radians(lat1)
    lambda1 = math.radians(lon1)

    sin_phi1 = math.sin(phi1)
    cos_phi1 = math.cos(phi1)
    sin_delta = math.sin(delta)
    cos_delta = math.cos(delta)

    phi2 = math.asin(sin_phi1 * cos_delta + cos_phi1 * sin_delta * math.cos(theta))
    y = math.sin(theta) * sin_delta * cos_phi1
    x = cos_delta - sin_phi1 * math.sin(phi2)
    lambda2 = lambda1 + math.atan2(y, x)

    lat2_deg = math.degrees(phi2)
    lon2_deg = ((math.degrees(lambda2) + 540.0) % 360.0) - 180.0
    return (lat2_deg, lon2_deg)


@dataclass
class StationMatch:
    station: MetroStation
    distance_m: float

    @property
    def distance_meters(self) -> float:
        return self.distance_m


class StationProximityDetector:
    def __init__(self, stations: Optional[List[MetroStation]] = None, default_radius_m: float = 50.0):
        self.stations = stations if stations is not None else ALL_STATIONS
        self.default_radius_m = default_radius_m

    def detect_station(self, lat: Optional[float], lon: Optional[float]) -> Optional[StationMatch]:
        """
        Identifies the nearest metro station within 50m geofence radius.
        Disambiguates with deterministic ordering:
        1. Distance ascending
        2. Operational status descending
        3. Station ID ascending
        """
        if lat is None or lon is None:
            return None
        if math.isnan(lat) or math.isnan(lon) or math.isinf(lat) or math.isinf(lon):
            return None
        if not (-90.0 <= lat <= 90.0) or not (-180.0 <= lon <= 180.0):
            return None

        matches = []
        for station in self.stations:
            eff_radius = station.radius_m if station.radius_m > 0 else self.default_radius_m
            dist = haversine_distance_m(lat, lon, station.latitude, station.longitude)
            if dist <= eff_radius:
                matches.append(StationMatch(station, dist))

        if not matches:
            return None

        # Sort deterministically: distance asc, is_operational desc, id asc
        matches.sort(key=lambda m: (m.distance_m, not m.station.is_operational, m.station.id))
        return matches[0]

    def find_all_matching_stations(self, lat: Optional[float], lon: Optional[float], threshold_m: Optional[float] = None) -> List[StationMatch]:
        """Returns all matching stations within radius sorted deterministically."""
        if lat is None or lon is None:
            return []
        if math.isnan(lat) or math.isnan(lon) or math.isinf(lat) or math.isinf(lon):
            return []
        if not (-90.0 <= lat <= 90.0) or not (-180.0 <= lon <= 180.0):
            return []

        limit = threshold_m if threshold_m is not None else self.default_radius_m
        matches = []
        for station in self.stations:
            eff_radius = limit if limit > 0 else station.radius_m
            dist = haversine_distance_m(lat, lon, station.latitude, station.longitude)
            if dist <= eff_radius:
                matches.append(StationMatch(station, dist))

        matches.sort(key=lambda m: (m.distance_m, not m.station.is_operational, m.station.id))
        return matches
