"""
Adversarial Trajectory, Transition, Interchange & Event Logging Test Suite (Python Parity).
Adversarially verifies:
- Trajectory 1: Red Line transit from Sabarmati to AEC station.
- Trajectory 2: Blue Line transit from Thaltej Gam to Thaltej.
- Trajectory 3: Phase 2 Yellow Line to GIFT Branch transfer at GNLU -> PDPU -> GIFT City.
- Interchange multi-platform determinism at Old High Court, Motera Stadium, and GNLU.
- Event logging station name tagging in location_sample, manual_marker, and CSV export.
"""

import os
import sys
import unittest
import math

# Ensure app/src/main/python is on sys.path
sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), "../../main/python")))

from metro_stations import ALL_STATIONS, MetroLine, MetroStation, find_by_id, find_by_name
from station_detector import (
    haversine_distance_m,
    destination_coordinate,
    StationProximityDetector,
    StationMatch
)
from csv_export import export_markers_csv
from replay import ReplayResult


class TestAdversarialTrajectories(unittest.TestCase):

    def setUp(self):
        self.detector = StationProximityDetector(ALL_STATIONS)

    # =========================================================================
    # 1. Trajectory 1: Red Line Transit (Sabarmati to AEC)
    # =========================================================================

    def test_trajectory1_sabarmati_to_aec_complete_transit(self):
        sabarmati = find_by_id("ns-sabarmati")
        aec = find_by_id("ns-aec")
        self.assertIsNotNone(sabarmati)
        self.assertIsNotNone(aec)

        # Step 1: Approach from 200m North of Sabarmati
        north_bearings = [0.0, 355.0]
        for b in north_bearings:
            # 200m approach -> outside
            lat200, lon200 = destination_coordinate(sabarmati.latitude, sabarmati.longitude, b, 200.0)
            self.assertIsNone(self.detector.detect_station(lat200, lon200))

            # 100m approach -> outside
            lat100, lon100 = destination_coordinate(sabarmati.latitude, sabarmati.longitude, b, 100.0)
            self.assertIsNone(self.detector.detect_station(lat100, lon100))

            # 50.1m approach -> outside
            lat50_1, lon50_1 = destination_coordinate(sabarmati.latitude, sabarmati.longitude, b, 50.1)
            self.assertIsNone(self.detector.detect_station(lat50_1, lon50_1))

            # 50.0m approach -> clean entry trigger
            lat50_0, lon50_0 = destination_coordinate(sabarmati.latitude, sabarmati.longitude, b, 50.0)
            m50_0 = self.detector.detect_station(lat50_0, lon50_0)
            self.assertIsNotNone(m50_0, "50.0m crossing must trigger detection")
            self.assertEqual(m50_0.station.id, "ns-sabarmati")
            self.assertAlmostEqual(m50_0.distance_m, 50.0, delta=0.01)

            # 49.9m approach -> inside
            lat49_9, lon49_9 = destination_coordinate(sabarmati.latitude, sabarmati.longitude, b, 49.9)
            m49_9 = self.detector.detect_station(lat49_9, lon49_9)
            self.assertIsNotNone(m49_9)
            self.assertEqual(m49_9.station.id, "ns-sabarmati")

            # 25m approach -> inside
            lat25, lon25 = destination_coordinate(sabarmati.latitude, sabarmati.longitude, b, 25.0)
            m25 = self.detector.detect_station(lat25, lon25)
            self.assertIsNotNone(m25)
            self.assertEqual(m25.station.id, "ns-sabarmati")

        # Step 2: Station Center (0m)
        m_center = self.detector.detect_station(sabarmati.latitude, sabarmati.longitude)
        self.assertIsNotNone(m_center)
        self.assertEqual(m_center.station.id, "ns-sabarmati")
        self.assertAlmostEqual(m_center.distance_m, 0.0, delta=1e-4)

        # Step 3: Exit South towards AEC (bearing ~175.35 deg)
        exit_bearing = 175.35
        lat_exit25, lon_exit25 = destination_coordinate(sabarmati.latitude, sabarmati.longitude, exit_bearing, 25.0)
        self.assertEqual(self.detector.detect_station(lat_exit25, lon_exit25).station.id, "ns-sabarmati")

        lat_exit50_0, lon_exit50_0 = destination_coordinate(sabarmati.latitude, sabarmati.longitude, exit_bearing, 50.0)
        self.assertEqual(self.detector.detect_station(lat_exit50_0, lon_exit50_0).station.id, "ns-sabarmati")

        # Step 4: Exiting 50m -> clean clear at 50.1m
        lat_exit50_1, lon_exit50_1 = destination_coordinate(sabarmati.latitude, sabarmati.longitude, exit_bearing, 50.1)
        self.assertIsNone(self.detector.detect_station(lat_exit50_1, lon_exit50_1), "50.1m exit must clear cleanly")

        # Step 5: Inter-station cruise gap between Sabarmati and AEC
        gap_offsets = [100.0, 200.0, 350.0, 500.0, 700.0, 900.0, 1000.0]
        for offset in gap_offsets:
            gap_lat, gap_lon = destination_coordinate(sabarmati.latitude, sabarmati.longitude, exit_bearing, offset)
            self.assertIsNone(self.detector.detect_station(gap_lat, gap_lon), f"Inter-station at {offset}m must be null")

        # Step 6: Approaching AEC from North
        lat_aec50_1, lon_aec50_1 = destination_coordinate(aec.latitude, aec.longitude, 355.35, 50.1)
        self.assertIsNone(self.detector.detect_station(lat_aec50_1, lon_aec50_1))

        lat_aec50_0, lon_aec50_0 = destination_coordinate(aec.latitude, aec.longitude, 355.35, 50.0)
        m_aec50_0 = self.detector.detect_station(lat_aec50_0, lon_aec50_0)
        self.assertIsNotNone(m_aec50_0, "50.0m north of AEC must trigger entry")
        self.assertEqual(m_aec50_0.station.id, "ns-aec")

        m_aec_center = self.detector.detect_station(aec.latitude, aec.longitude)
        self.assertIsNotNone(m_aec_center)
        self.assertEqual(m_aec_center.station.id, "ns-aec")
        self.assertAlmostEqual(m_aec_center.distance_m, 0.0, delta=1e-4)

        # Clean exit South of AEC
        lat_aec_exit50_1, lon_aec_exit50_1 = destination_coordinate(aec.latitude, aec.longitude, 175.0, 50.1)
        self.assertIsNone(self.detector.detect_station(lat_aec_exit50_1, lon_aec_exit50_1))

    # =========================================================================
    # 2. Trajectory 2: Blue Line Transit (Thaltej Gam to Thaltej)
    # =========================================================================

    def test_trajectory2_thaltej_gam_to_thaltej_complete_transit(self):
        gam = find_by_id("ew-thaltej-gam")
        thaltej = find_by_id("ew-thaltej")
        self.assertIsNotNone(gam)
        self.assertIsNotNone(thaltej)

        # Step 1: Approach from 200m West
        west_b = 270.0
        lat200, lon200 = destination_coordinate(gam.latitude, gam.longitude, west_b, 200.0)
        self.assertIsNone(self.detector.detect_station(lat200, lon200))

        lat100, lon100 = destination_coordinate(gam.latitude, gam.longitude, west_b, 100.0)
        self.assertIsNone(self.detector.detect_station(lat100, lon100))

        lat50_1, lon50_1 = destination_coordinate(gam.latitude, gam.longitude, west_b, 50.1)
        self.assertIsNone(self.detector.detect_station(lat50_1, lon50_1))

        # Step 2: Clean entry at 50.0m
        lat50_0, lon50_0 = destination_coordinate(gam.latitude, gam.longitude, west_b, 50.0)
        m50_0 = self.detector.detect_station(lat50_0, lon50_0)
        self.assertIsNotNone(m50_0)
        self.assertEqual(m50_0.station.id, "ew-thaltej-gam")

        # Step 3: Center of Thaltej Gam
        m_center = self.detector.detect_station(gam.latitude, gam.longitude)
        self.assertEqual(m_center.station.id, "ew-thaltej-gam")
        self.assertAlmostEqual(m_center.distance_m, 0.0, delta=1e-4)

        # Step 4: Departure East towards Thaltej (bearing ~94.9 deg)
        east_b = 94.9
        lat_exit50_0, lon_exit50_0 = destination_coordinate(gam.latitude, gam.longitude, east_b, 50.0)
        self.assertEqual(self.detector.detect_station(lat_exit50_0, lon_exit50_0).station.id, "ew-thaltej-gam")

        lat_exit50_1, lon_exit50_1 = destination_coordinate(gam.latitude, gam.longitude, east_b, 50.1)
        self.assertIsNone(self.detector.detect_station(lat_exit50_1, lon_exit50_1), "Clean exit clear at 50.1m")

        # Step 5: Inter-station cruise gap (~863m)
        for d in [100.0, 200.0, 350.0, 500.0, 650.0, 750.0]:
            lat_gap, lon_gap = destination_coordinate(gam.latitude, gam.longitude, east_b, d)
            self.assertIsNone(self.detector.detect_station(lat_gap, lon_gap), f"Gap at {d}m must be null")

        # Step 6: Arrival at Thaltej
        lat_th50_1, lon_th50_1 = destination_coordinate(thaltej.latitude, thaltej.longitude, 274.9, 50.1)
        self.assertIsNone(self.detector.detect_station(lat_th50_1, lon_th50_1))

        lat_th50_0, lon_th50_0 = destination_coordinate(thaltej.latitude, thaltej.longitude, 274.9, 50.0)
        m_th50_0 = self.detector.detect_station(lat_th50_0, lon_th50_0)
        self.assertIsNotNone(m_th50_0)
        self.assertEqual(m_th50_0.station.id, "ew-thaltej")

        m_th_center = self.detector.detect_station(thaltej.latitude, thaltej.longitude)
        self.assertEqual(m_th_center.station.id, "ew-thaltej")
        self.assertAlmostEqual(m_th_center.distance_m, 0.0, delta=1e-4)

        # Clean exit East of Thaltej
        lat_th_exit50_1, lon_th_exit50_1 = destination_coordinate(thaltej.latitude, thaltej.longitude, east_b, 50.1)
        self.assertIsNone(self.detector.detect_station(lat_th_exit50_1, lon_th_exit50_1))

    # =========================================================================
    # 3. Trajectory 3: Phase 2 Yellow Line to GIFT Branch Transfer at GNLU -> PDPU -> GIFT City
    # =========================================================================

    def test_trajectory3_phase2_transfer_gnlu_to_pdpu_to_gift_city(self):
        gnlu = find_by_id("int-gnlu")
        pdpu = find_by_id("p2b-pdpu")
        gift_city = find_by_id("p2b-gift-city")
        self.assertIsNotNone(gnlu)
        self.assertIsNotNone(pdpu)
        self.assertIsNotNone(gift_city)

        # Step 1: Approach GNLU from South (Main Yellow Line)
        lat_s200, lon_s200 = destination_coordinate(gnlu.latitude, gnlu.longitude, 180.0, 200.0)
        self.assertIsNone(self.detector.detect_station(lat_s200, lon_s200))

        lat_s50_1, lon_s50_1 = destination_coordinate(gnlu.latitude, gnlu.longitude, 180.0, 50.1)
        self.assertIsNone(self.detector.detect_station(lat_s50_1, lon_s50_1))

        lat_s50_0, lon_s50_0 = destination_coordinate(gnlu.latitude, gnlu.longitude, 180.0, 50.0)
        m_gnlu50_0 = self.detector.detect_station(lat_s50_0, lon_s50_0)
        self.assertIsNotNone(m_gnlu50_0)
        self.assertEqual(m_gnlu50_0.station.id, "int-gnlu")

        # Step 2: Dwell & Platform Transfer at GNLU
        m_gnlu_center = self.detector.detect_station(gnlu.latitude, gnlu.longitude)
        self.assertEqual(m_gnlu_center.station.id, "int-gnlu")
        self.assertTrue(m_gnlu_center.station.is_interchange)
        self.assertIn(MetroLine.PHASE_2_MAIN, m_gnlu_center.station.lines)
        self.assertIn(MetroLine.PHASE_2_BRANCH, m_gnlu_center.station.lines)

        # Step 3: Exit GNLU East onto GIFT City Branch (bearing ~87.7 deg)
        east_b = 87.7
        lat_gnlu_exit50_1, lon_gnlu_exit50_1 = destination_coordinate(gnlu.latitude, gnlu.longitude, east_b, 50.1)
        self.assertIsNone(self.detector.detect_station(lat_gnlu_exit50_1, lon_gnlu_exit50_1))

        # Step 4: Inter-station cruise between GNLU and PDPU (~1413m)
        for gap in [150.0, 300.0, 600.0, 900.0, 1200.0]:
            gap_lat, gap_lon = destination_coordinate(gnlu.latitude, gnlu.longitude, east_b, gap)
            self.assertIsNone(self.detector.detect_station(gap_lat, gap_lon))

        # Step 5: Arrival at PDPU
        lat_pdpu50_1, lon_pdpu50_1 = destination_coordinate(pdpu.latitude, pdpu.longitude, 267.7, 50.1)
        self.assertIsNone(self.detector.detect_station(lat_pdpu50_1, lon_pdpu50_1))

        lat_pdpu50_0, lon_pdpu50_0 = destination_coordinate(pdpu.latitude, pdpu.longitude, 267.7, 50.0)
        m_pdpu50_0 = self.detector.detect_station(lat_pdpu50_0, lon_pdpu50_0)
        self.assertIsNotNone(m_pdpu50_0)
        self.assertEqual(m_pdpu50_0.station.id, "p2b-pdpu")

        m_pdpu_center = self.detector.detect_station(pdpu.latitude, pdpu.longitude)
        self.assertEqual(m_pdpu_center.station.id, "p2b-pdpu")

        # Step 6: Departure East from PDPU towards GIFT City (bearing ~94.0 deg)
        pdpu_gift_b = 94.0
        lat_pdpu_exit50_1, lon_pdpu_exit50_1 = destination_coordinate(pdpu.latitude, pdpu.longitude, pdpu_gift_b, 50.1)
        self.assertIsNone(self.detector.detect_station(lat_pdpu_exit50_1, lon_pdpu_exit50_1))

        for gap in [200.0, 500.0, 1000.0, 1500.0, 2000.0, 2300.0]:
            gap_lat, gap_lon = destination_coordinate(pdpu.latitude, pdpu.longitude, pdpu_gift_b, gap)
            self.assertIsNone(self.detector.detect_station(gap_lat, gap_lon))

        # Step 7: Arrival at GIFT City terminus
        lat_gift50_1, lon_gift50_1 = destination_coordinate(gift_city.latitude, gift_city.longitude, 274.0, 50.1)
        self.assertIsNone(self.detector.detect_station(lat_gift50_1, lon_gift50_1))

        lat_gift50_0, lon_gift50_0 = destination_coordinate(gift_city.latitude, gift_city.longitude, 274.0, 50.0)
        m_gift50_0 = self.detector.detect_station(lat_gift50_0, lon_gift50_0)
        self.assertIsNotNone(m_gift50_0)
        self.assertEqual(m_gift50_0.station.id, "p2b-gift-city")

        m_gift_center = self.detector.detect_station(gift_city.latitude, gift_city.longitude)
        self.assertEqual(m_gift_center.station.id, "p2b-gift-city")
        self.assertAlmostEqual(m_gift_center.distance_m, 0.0, delta=1e-4)

    # =========================================================================
    # 4. Interchange Multi-Platform Resolution & Deterministic Tie-Breaking
    # =========================================================================

    def test_interchange_multi_platform_determinism_old_high_court(self):
        # Platform A: Red Line, Platform B: Blue Line
        plat_red = MetroStation("int-ohc-red", "Old High Court Red", MetroLine.NORTH_SOUTH, [MetroLine.NORTH_SOUTH], 23.03733, 72.56700, 50.0)
        plat_blue = MetroStation("int-ohc-blue", "Old High Court Blue", MetroLine.EAST_WEST, [MetroLine.EAST_WEST], 23.03733, 72.56724, 50.0)

        det = StationProximityDetector([plat_red, plat_blue])

        # Point closer to Red platform (7m from Red, 17m from Blue)
        for _ in range(100):
            m = det.detect_station(23.03733, 72.56707)
            self.assertIsNotNone(m)
            self.assertEqual(m.station.id, "int-ohc-red")

        # Point closer to Blue platform (7m from Blue, 17m from Red)
        for _ in range(100):
            m = det.detect_station(23.03733, 72.56717)
            self.assertIsNotNone(m)
            self.assertEqual(m.station.id, "int-ohc-blue")

        # Equidistant midpoint
        first_mid = det.detect_station(23.03733, 72.56712).station.id
        for _ in range(100):
            m = det.detect_station(23.03733, 72.56712)
            self.assertEqual(m.station.id, first_mid, "Midpoint resolution must be 100% deterministic (no jitter)")

    def test_interchange_multi_platform_determinism_motera_stadium(self):
        plat_red = MetroStation("motera-p1-red", "Motera Red", MetroLine.NORTH_SOUTH, [MetroLine.NORTH_SOUTH], 23.09650, 72.60071, 50.0)
        plat_yellow = MetroStation("motera-p2-yellow", "Motera Yellow", MetroLine.PHASE_2_MAIN, [MetroLine.PHASE_2_MAIN], 23.09670, 72.60071, 50.0)

        det = StationProximityDetector([plat_red, plat_yellow])
        self.assertEqual(det.detect_station(23.09652, 72.60071).station.id, "motera-p1-red")
        self.assertEqual(det.detect_station(23.09668, 72.60071).station.id, "motera-p2-yellow")

    def test_interchange_multi_platform_determinism_gnlu(self):
        plat_yellow = MetroStation("gnlu-p1-yellow", "GNLU Yellow", MetroLine.PHASE_2_MAIN, [MetroLine.PHASE_2_MAIN], 23.15440, 72.64730, 50.0)
        plat_violet = MetroStation("gnlu-p2-violet", "GNLU Violet", MetroLine.PHASE_2_BRANCH, [MetroLine.PHASE_2_BRANCH], 23.15440, 72.64750, 50.0)

        det = StationProximityDetector([plat_yellow, plat_violet])
        self.assertEqual(det.detect_station(23.15440, 72.64732).station.id, "gnlu-p1-yellow")
        self.assertEqual(det.detect_station(23.15440, 72.64748).station.id, "gnlu-p2-violet")

    # =========================================================================
    # 5. Event Logging Contract Verification
    # =========================================================================

    def test_event_logging_location_sample_and_manual_marker_contracts(self):
        apmc = find_by_id("ns-apmc")

        # Fix inside 50m of APMC (15m offset)
        lat_in, lon_in = destination_coordinate(apmc.latitude, apmc.longitude, 0.0, 15.0)
        m_in = self.detector.detect_station(lat_in, lon_in)
        self.assertIsNotNone(m_in)

        # Simulated location_sample payload inside 50m
        sample_in = {
            "lat": lat_in,
            "lon": lon_in,
            "detected_station": m_in.station.name,
            "station_distance_m": m_in.distance_m,
            "station_line": m_in.station.primary_line.display_name,
            "station_id": m_in.station.id
        }
        self.assertEqual(sample_in["detected_station"], "APMC")
        self.assertAlmostEqual(sample_in["station_distance_m"], 15.0, delta=0.2)

        # Fix outside 50m of APMC (75m offset)
        lat_out, lon_out = destination_coordinate(apmc.latitude, apmc.longitude, 0.0, 75.0)
        m_out = self.detector.detect_station(lat_out, lon_out)
        self.assertIsNone(m_out)

        # Simulated location_sample payload outside 50m
        sample_out = {
            "lat": lat_out,
            "lon": lon_out,
            "detected_station": None,
            "station_distance_m": None
        }
        self.assertIsNone(sample_out["detected_station"])
        self.assertIsNone(sample_out["station_distance_m"])

        # Simulated manual_marker payload inside 50m
        marker_in = {
            "event_type": "manual_marker",
            "event_id": "m-001",
            "seq": 1,
            "payload": {
                "observation_epoch_ms": 1000,
                "observation_elapsed_realtime_ns": 2000,
                "elapsed_ns": 1000,
                "location": {
                    "lat": lat_in,
                    "lon": lon_in,
                    "detected_station": m_in.station.name,
                    "station_distance_m": m_in.distance_m
                },
                "detected_station": m_in.station.name,
                "station_distance_m": m_in.distance_m
            }
        }

        # Simulated manual_marker payload outside 50m
        marker_out = {
            "event_type": "manual_marker",
            "event_id": "m-002",
            "seq": 2,
            "payload": {
                "observation_epoch_ms": 2000,
                "observation_elapsed_realtime_ns": 4000,
                "elapsed_ns": 2000,
                "location": {
                    "lat": lat_out,
                    "lon": lon_out,
                    "detected_station": None,
                    "station_distance_m": None
                },
                "missing_location_reason": None
            }
        }

        # Export to CSV via csv_export.py and verify column values
        replay_res = ReplayResult()
        replay_res.is_trusted = True
        replay_res.session_id = "test-sess-001"
        replay_res.markers = [marker_in, marker_out]
        replay_res.reviews = {}
        csv_text = export_markers_csv(replay_res)
        lines = [line.strip() for line in csv_text.splitlines() if line.strip()]

        # Header has 23 columns
        headers = lines[0].split(",")
        self.assertEqual(headers[-1], "detected_station")

        # Row 1 (inside 50m) must have APMC
        row1 = lines[1].split(",")
        self.assertEqual(row1[-1], "APMC")

        # Row 2 (outside 50m) must have empty string
        row2 = lines[2].split(",")
        self.assertEqual(row2[-1], "")


if __name__ == "__main__":
    unittest.main()
