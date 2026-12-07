"""
Unit test suite for Ahmedabad Metro Station Proximity Detector (Python parity).
Tests Haversine distance, boundary conditions (<=50m vs >50m),
interchange resolution, and corridor transitions across all 54 stations.
"""

import os
import sys
import math
import json
import unittest

# Ensure app/src/main/python is on sys.path
sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), "../../main/python")))

from metro_stations import ALL_STATIONS, MetroLine, find_by_id, find_by_name, get_stations_by_line
from station_detector import (
    haversine_distance_m,
    destination_coordinate,
    StationProximityDetector,
    StationMatch
)
from csv_export import export_markers_csv
from replay import ReplayResult, replay_log


class TestStationDetector(unittest.TestCase):

    def setUp(self):
        self.detector = StationProximityDetector(ALL_STATIONS)

    # =========================================================================
    # Tier 1: Dataset Completeness & Exact Center Matches across All 54 Stations
    # =========================================================================

    def test_complete_dataset_inventory_and_counts(self):
        self.assertEqual(len(ALL_STATIONS), 54, "Total station count must be 54")

        red_line = get_stations_by_line(MetroLine.NORTH_SOUTH)
        self.assertEqual(len(red_line), 15, "Red Line must have 15 stations")

        blue_line = get_stations_by_line(MetroLine.EAST_WEST)
        self.assertEqual(len(blue_line), 18, "Blue Line must have 18 stations (including Old High Court)")

        yellow_line = get_stations_by_line(MetroLine.PHASE_2_MAIN)
        self.assertEqual(len(yellow_line), 21, "Yellow Line must have 21 stations (including Motera Stadium)")

        violet_line = get_stations_by_line(MetroLine.PHASE_2_BRANCH)
        self.assertEqual(len(violet_line), 3, "Violet Line must have 3 stations (including GNLU)")

    def test_every_station_center_match(self):
        for station in ALL_STATIONS:
            match = self.detector.detect_station(station.latitude, station.longitude)
            self.assertIsNotNone(match, f"Station {station.name} ({station.id}) must be detected at center")
            self.assertEqual(match.station.id, station.id)
            self.assertAlmostEqual(match.distance_m, 0.0, delta=1e-4)
            self.assertTrue(match.distance_m <= 50.0)

    def test_non_interchange_stations_have_minimum_separation(self):
        min_required_separation_m = 250.0
        stations = ALL_STATIONS

        for i in range(len(stations)):
            for j in range(i + 1, len(stations)):
                s1 = stations[i]
                s2 = stations[j]

                # Guard for distinct platforms of the same interchange hub
                if s1.is_interchange and s2.is_interchange and s1.name == s2.name:
                    continue

                dist = haversine_distance_m(s1.latitude, s1.longitude, s2.latitude, s2.longitude)
                self.assertGreaterEqual(
                    dist,
                    min_required_separation_m,
                    f"Stations '{s1.name}' ({s1.id}) and '{s2.name}' ({s2.id}) are only {dist:.2f}m apart; expected >= {min_required_separation_m}m"
                )

    # =========================================================================
    # Tier 2: Boundary Value Analysis (<= 50.0m Inside, > 50.0m Outside)
    # =========================================================================

    def test_inside_boundary_synthetic_offsets(self):
        test_stations = [
            find_by_id("ns-apmc"),
            find_by_id("ew-thaltej-gam"),
            find_by_id("ew-vastral-gam"),
            find_by_id("p2-mahatma-mandir"),
            find_by_id("p2b-gift-city")
        ]
        bearings = [0.0, 90.0, 180.0, 270.0]
        inside_distances = [5.0, 15.0, 25.0, 35.0, 45.0, 49.0, 49.9]

        for st in test_stations:
            for b in bearings:
                for d in inside_distances:
                    lat, lon = destination_coordinate(st.latitude, st.longitude, b, d)
                    match = self.detector.detect_station(lat, lon)
                    self.assertIsNotNone(match, f"{d}m from {st.name} bearing {b} must match")
                    self.assertEqual(match.station.id, st.id)
                    self.assertAlmostEqual(match.distance_m, d, delta=0.1)
                    self.assertTrue(match.distance_m <= 50.0)

    def test_outside_boundary_synthetic_offsets(self):
        test_stations = [
            find_by_id("ns-apmc"),
            find_by_id("ns-sabarmati"),
            find_by_id("ew-kalupur-rly"),
            find_by_id("p2-akshardham"),
            find_by_id("p2b-gift-city")
        ]
        bearings = [0.0, 90.0, 180.0, 270.0]
        outside_distances = [50.1, 51.0, 55.0, 75.0, 100.0, 500.0]

        for st in test_stations:
            for b in bearings:
                for d in outside_distances:
                    lat, lon = destination_coordinate(st.latitude, st.longitude, b, d)
                    match = self.detector.detect_station(lat, lon)
                    self.assertIsNone(match, f"{d}m from {st.name} bearing {b} must NOT match")

    def test_exact_boundary_threshold_49_99_vs_50_00_vs_50_01(self):
        motera = find_by_id("int-motera-stadium")

        # 49.99m -> inside
        lat_in, lon_in = destination_coordinate(motera.latitude, motera.longitude, 45.0, 49.99)
        m_in = self.detector.detect_station(lat_in, lon_in)
        self.assertIsNotNone(m_in)
        self.assertEqual(m_in.station.id, "int-motera-stadium")

        # 50.00m -> inside (inclusive)
        lat_bound, lon_bound = destination_coordinate(motera.latitude, motera.longitude, 45.0, 50.0)
        m_bound = self.detector.detect_station(lat_bound, lon_bound)
        self.assertIsNotNone(m_bound)
        self.assertEqual(m_bound.station.id, "int-motera-stadium")

        # 50.01m -> outside
        lat_out, lon_out = destination_coordinate(motera.latitude, motera.longitude, 45.0, 50.01)
        m_out = self.detector.detect_station(lat_out, lon_out)
        self.assertIsNone(m_out)

    # =========================================================================
    # Tier 3: Multi-Station Disambiguation & Interchanges
    # =========================================================================

    def test_interchange_stations(self):
        ohc = find_by_id("int-old-high-court")
        m_ohc = self.detector.detect_station(ohc.latitude, ohc.longitude)
        self.assertIsNotNone(m_ohc)
        self.assertEqual(m_ohc.station.id, "int-old-high-court")
        self.assertTrue(m_ohc.station.is_interchange)

        motera = find_by_id("int-motera-stadium")
        m_motera = self.detector.detect_station(motera.latitude, motera.longitude)
        self.assertIsNotNone(m_motera)
        self.assertEqual(m_motera.station.id, "int-motera-stadium")
        self.assertTrue(m_motera.station.is_interchange)

        gnlu = find_by_id("int-gnlu")
        m_gnlu = self.detector.detect_station(gnlu.latitude, gnlu.longitude)
        self.assertIsNotNone(m_gnlu)
        self.assertEqual(m_gnlu.station.id, "int-gnlu")
        self.assertTrue(m_gnlu.station.is_interchange)

    # =========================================================================
    # Tier 4: Real-World Corridor Transitions
    # =========================================================================

    def test_corridor_transition_sabarmati_to_aec(self):
        sabarmati = find_by_id("ns-sabarmati")
        aec = find_by_id("ns-aec")

        total_dist = haversine_distance_m(sabarmati.latitude, sabarmati.longitude, aec.latitude, aec.longitude)
        self.assertTrue(total_dist > 500.0)

        steps = 20
        sabarmati_count = 0
        aec_count = 0
        mid_count = 0

        for i in range(steps + 1):
            fraction = i / steps
            cur_dist = fraction * total_dist
            cur_lat = sabarmati.latitude + fraction * (aec.latitude - sabarmati.latitude)
            cur_lon = sabarmati.longitude + fraction * (aec.longitude - sabarmati.longitude)

            match = self.detector.detect_station(cur_lat, cur_lon)
            if cur_dist <= 50.0:
                self.assertIsNotNone(match)
                self.assertEqual(match.station.id, "ns-sabarmati")
                sabarmati_count += 1
            elif total_dist - cur_dist <= 50.0:
                self.assertIsNotNone(match)
                self.assertEqual(match.station.id, "ns-aec")
                aec_count += 1
            else:
                self.assertIsNone(match)
                mid_count += 1

        self.assertTrue(sabarmati_count > 0)
        self.assertTrue(aec_count > 0)
        self.assertTrue(mid_count > 0)

    # =========================================================================
    # Tier 5: Adversarial Hardening & Degenerate Coordinates
    # =========================================================================

    def test_degenerate_and_out_of_bounds_coordinates(self):
        self.assertIsNone(self.detector.detect_station(None, 72.53725))
        self.assertIsNone(self.detector.detect_station(22.99773, None))
        self.assertIsNone(self.detector.detect_station(None, None))

        self.assertIsNone(self.detector.detect_station(float("nan"), 72.53725))
        self.assertIsNone(self.detector.detect_station(22.99773, float("nan")))
        self.assertIsNone(self.detector.detect_station(float("nan"), float("nan")))

        self.assertIsNone(self.detector.detect_station(float("inf"), 72.53725))
        self.assertIsNone(self.detector.detect_station(22.99773, float("-inf")))

        self.assertIsNone(self.detector.detect_station(95.0, 72.0))
        self.assertIsNone(self.detector.detect_station(-95.0, 72.0))
        self.assertIsNone(self.detector.detect_station(23.0, 195.0))
        self.assertIsNone(self.detector.detect_station(23.0, -195.0))

        # Far global locations
        self.assertIsNone(self.detector.detect_station(51.5074, -0.1278))   # London
        self.assertIsNone(self.detector.detect_station(40.7128, -74.0060))  # New York
        self.assertIsNone(self.detector.detect_station(0.0, 0.0))           # Null Island

    # =========================================================================
    # Tier 6: Serialization, Event Contracts & CSV Export
    # =========================================================================

    def test_location_snapshot_serialization_with_station(self):
        # Case A: Location snapshot inside geofence (APMC station)
        snapshot_in = {
            "lat": 22.99780,
            "lon": 72.53730,
            "source_epoch_ms": 1700000001000,
            "source_elapsed_realtime_ns": 5000000000,
            "age_ms": 45,
            "provider": "gps",
            "accuracy_m": 3.5,
            "speed_mps": 0.5,
            "speed_accuracy_mps": 0.2,
            "mock": False,
            "freshness": "FRESH",
            "detected_station": "APMC",
            "station_distance_m": 9.85
        }

        # JSON serialization round-trip
        json_str_in = json.dumps(snapshot_in)
        deserialized_in = json.loads(json_str_in)

        self.assertEqual(deserialized_in["detected_station"], "APMC")
        self.assertAlmostEqual(deserialized_in["station_distance_m"], 9.85, delta=1e-4)
        self.assertEqual(deserialized_in["lat"], 22.99780)
        self.assertEqual(deserialized_in["freshness"], "FRESH")
        self.assertFalse(deserialized_in["mock"])

        # Case B: Location snapshot outside geofence (cruise / null station)
        snapshot_out = {
            "lat": 23.08000,
            "lon": 72.59000,
            "source_epoch_ms": 1700000005000,
            "source_elapsed_realtime_ns": 9000000000,
            "age_ms": 50,
            "provider": "gps",
            "accuracy_m": 4.0,
            "speed_mps": 12.5,
            "speed_accuracy_mps": 0.5,
            "mock": False,
            "freshness": "FRESH",
            "detected_station": None,
            "station_distance_m": None
        }

        json_str_out = json.dumps(snapshot_out)
        deserialized_out = json.loads(json_str_out)

        self.assertIsNone(deserialized_out["detected_station"])
        self.assertIsNone(deserialized_out["station_distance_m"])
        self.assertEqual(deserialized_out["provider"], "gps")

    def test_markers_csv_export_includes_detected_station(self):
        jsonl_lines = [
            '{"schema_version": 2, "session_id": "sess-py-01", "seq": 1, "event_id": "e1", "event_type": "session_started", "payload": {"mode": "LOCATION"}}',
            '{"schema_version": 2, "session_id": "sess-py-01", "seq": 2, "event_id": "e2", "event_type": "manual_marker", "payload": {"observation_epoch_ms": 1700000001000, "observation_elapsed_realtime_ns": 5000000000, "elapsed_ns": 1000000000, "location": {"lat": 22.99773, "lon": 72.53725, "accuracy_m": 4.0, "age_ms": 50, "freshness": "FRESH", "detected_station": "APMC", "station_distance_m": 0.0}, "detected_station": "APMC", "station_distance_m": 0.0}}',
            '{"schema_version": 2, "session_id": "sess-py-01", "seq": 3, "event_id": "e3", "event_type": "manual_marker", "payload": {"observation_epoch_ms": 1700000005000, "observation_elapsed_realtime_ns": 9000000000, "elapsed_ns": 5000000000, "location": {"lat": 23.05000, "lon": 72.55000, "accuracy_m": 5.0, "age_ms": 60, "freshness": "FRESH", "detected_station": null, "station_distance_m": null}}}',
            '{"schema_version": 2, "session_id": "sess-py-01", "seq": 4, "event_id": "e4", "event_type": "possible_stop", "payload":{"onset_epoch_ms": 1700000010000, "onset_elapsed_realtime_ns": 14000000000, "onset_elapsed_ns": 10000000000, "anchor_lat": 23.08564, "anchor_lon": 72.59228, "confidence": "CORROBORATED", "stop_id": "stop-001", "detected_station": "Sabarmati"}}',
            '{"schema_version": 2, "session_id": "sess-py-01", "seq": 5, "event_id": "e5", "event_type": "review_change", "payload": {"target_event_id": "e2", "review_state": "ACCEPTED", "classification": "STATION", "station_label": "APMC"}}'
        ]

        replay_res = replay_log(jsonl_lines)
        self.assertTrue(replay_res.is_trusted)
        self.assertEqual(len(replay_res.markers), 3)

        csv_output = export_markers_csv(replay_res)
        self.assertIn("\r\n", csv_output)

        rows = [r for r in csv_output.split("\r\n") if r.strip()]
        self.assertEqual(len(rows), 4, "Must have header + 3 marker rows")

        # Header has 23 columns ending with detected_station
        headers = rows[0].split(",")
        self.assertEqual(len(headers), 23)
        self.assertEqual(headers[22], "detected_station")

        # Row 1 (e2): manual_marker inside APMC
        row1 = rows[1].split(",")
        self.assertEqual(len(row1), 23)
        self.assertEqual(row1[0], "e2")
        self.assertEqual(row1[2], "MANUAL")
        self.assertEqual(row1[16], "ACCEPTED")
        self.assertEqual(row1[17], "STATION")
        self.assertEqual(row1[18], "APMC")
        self.assertEqual(row1[22], "APMC")

        # Row 2 (e3): manual_marker in transit (outside station)
        row2 = rows[2].split(",")
        self.assertEqual(len(row2), 23)
        self.assertEqual(row2[0], "e3")
        self.assertEqual(row2[22], "")

        # Row 3 (e4): possible_stop at Sabarmati
        row3 = rows[3].split(",")
        self.assertEqual(len(row3), 23)
        self.assertEqual(row3[0], "e4")
        self.assertEqual(row3[2], "POSSIBLE_STOP")
        self.assertEqual(row3[22], "Sabarmati")


if __name__ == "__main__":
    unittest.main()
