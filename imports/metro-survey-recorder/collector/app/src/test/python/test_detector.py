"""
Unit tests for Metro Survey Recorder detector, replay, and CSV export.
Covers AC01 through AC18 requirements.
"""

import unittest
import json
from detector import PossibleStopDetector, DetectorConfig, haversine_distance_m
from replay import replay_log
from csv_export import export_markers_csv


class TestDetector(unittest.TestCase):

    def setUp(self):
        self.start_ns = 1_000_000_000
        self.config = DetectorConfig()
        self.detector = PossibleStopDetector(self.start_ns, self.config)
        self.base_lat = 23.0976500
        self.base_lon = 72.5987600

    def test_haversine_accuracy(self):
        # Distance between Motera and Sabarmati (~2.5 km)
        dist = haversine_distance_m(23.0976, 72.5987, 23.0760, 72.5850)
        self.assertTrue(2400 < dist < 2800)

    def test_invalid_fix_rejected(self):
        # Lat out of range
        fix_bad_lat = {
            "lat": 95.0, "lon": 72.5, "source_elapsed_realtime_ns": 2_000_000_000,
            "age_ms": 100, "accuracy_m": 5.0
        }
        self.assertFalse(self.detector.is_valid_fix(fix_bad_lat))

        # Stale fix (> 5000 ms)
        fix_stale = {
            "lat": 23.0, "lon": 72.5, "source_elapsed_realtime_ns": 2_000_000_000,
            "age_ms": 5500, "accuracy_m": 5.0
        }
        self.assertFalse(self.detector.is_valid_fix(fix_stale))

        # Poor accuracy (> 30 m)
        fix_poor = {
            "lat": 23.0, "lon": 72.5, "source_elapsed_realtime_ns": 2_000_000_000,
            "age_ms": 100, "accuracy_m": 35.0
        }
        self.assertFalse(self.detector.is_valid_fix(fix_poor))

        # Pre-session fix (< start_ns)
        fix_pre = {
            "lat": 23.0, "lon": 72.5, "source_elapsed_realtime_ns": 500_000_000,
            "age_ms": 100, "accuracy_m": 5.0
        }
        self.assertFalse(self.detector.is_valid_fix(fix_pre))

    def test_possible_stop_onset_and_confirmation(self):
        # 4 samples spanning 10 seconds within 25m and speed <= 1.5 m/s
        fixes = [
            {"lat": self.base_lat, "lon": self.base_lon, "source_elapsed_realtime_ns": 2_000_000_000, "speed_mps": 0.1, "accuracy_m": 5.0, "age_ms": 100, "source_epoch_ms": 1000},
            {"lat": self.base_lat + 0.00001, "lon": self.base_lon, "source_elapsed_realtime_ns": 5_000_000_000, "speed_mps": 0.2, "accuracy_m": 6.0, "age_ms": 100, "source_epoch_ms": 4000},
            {"lat": self.base_lat, "lon": self.base_lon + 0.00001, "source_elapsed_realtime_ns": 8_000_000_000, "speed_mps": 0.0, "accuracy_m": 5.0, "age_ms": 100, "source_epoch_ms": 7000},
            {"lat": self.base_lat, "lon": self.base_lon, "source_elapsed_realtime_ns": 12_500_000_000, "speed_mps": 0.1, "accuracy_m": 4.0, "age_ms": 100, "source_epoch_ms": 11500},
        ]

        event = None
        for i, f in enumerate(fixes):
            res = self.detector.process_fix(f, f"evt-{i}")
            if res:
                event = res

        self.assertIsNotNone(event)
        self.assertEqual(event["event_type"], "possible_stop")
        self.assertEqual(event["confidence"], "CORROBORATED")
        self.assertEqual(len(event["candidate_event_ids"]), 4)
        self.assertTrue(self.detector.is_latched)

    def test_candidate_reset_on_excessive_gap(self):
        # Sample 1 at 2s, Sample 2 at 8s (> 5s gap)
        f1 = {"lat": self.base_lat, "lon": self.base_lon, "source_elapsed_realtime_ns": 2_000_000_000, "accuracy_m": 5.0, "age_ms": 100}
        f2 = {"lat": self.base_lat, "lon": self.base_lon, "source_elapsed_realtime_ns": 8_000_000_000, "accuracy_m": 5.0, "age_ms": 100}

        self.assertIsNone(self.detector.process_fix(f1, "e1"))
        self.assertIsNone(self.detector.process_fix(f2, "e2"))
        # Candidate reset: only f2 is now in candidate_samples
        self.assertEqual(len(self.detector.candidate_samples), 1)
        self.assertEqual(self.detector.candidate_samples[0]["event_id"], "e2")

    def test_latch_and_rearm_cycle(self):
        # Trigger stop first
        for i in range(4):
            f = {
                "lat": self.base_lat, "lon": self.base_lon,
                "source_elapsed_realtime_ns": (2 + i * 3) * 1_000_000_000,
                "speed_mps": 0.1, "accuracy_m": 5.0, "age_ms": 100, "source_epoch_ms": 1000 + i * 3000
            }
            self.detector.process_fix(f, f"stop-{i}")

        self.assertTrue(self.detector.is_latched)

        # Feed stationary fix during latch: must NOT trigger new stop
        f_stationary = {
            "lat": self.base_lat, "lon": self.base_lon,
            "source_elapsed_realtime_ns": 15_000_000_000,
            "speed_mps": 0.0, "accuracy_m": 5.0, "age_ms": 100
        }
        self.assertIsNone(self.detector.process_fix(f_stationary, "s-stat"))

        # Feed movement fixes for rearm: speed >= 3.0 m/s
        f_move1 = {
            "lat": self.base_lat + 0.0005, "lon": self.base_lon,
            "source_elapsed_realtime_ns": 20_000_000_000,
            "speed_mps": 8.0, "accuracy_m": 5.0, "age_ms": 100, "source_epoch_ms": 20000
        }
        f_move2 = {
            "lat": self.base_lat + 0.0010, "lon": self.base_lon,
            "source_elapsed_realtime_ns": 26_000_000_000,
            "speed_mps": 10.0, "accuracy_m": 5.0, "age_ms": 100, "source_epoch_ms": 26000
        }

        self.assertIsNone(self.detector.process_fix(f_move1, "m1"))
        rearm_evt = self.detector.process_fix(f_move2, "m2")

        self.assertIsNotNone(rearm_evt)
        self.assertEqual(rearm_evt["event_type"], "stop_rearmed")
        self.assertFalse(self.detector.is_latched)


class TestReplayAndCsv(unittest.TestCase):

    def test_log_replay_and_prefix_integrity(self):
        log_data = (
            '{"schema_version": 2, "session_id": "sess-1", "seq": 1, "event_id": "e1", "event_type": "session_started", "payload": {}}\n'
            '{"schema_version": 2, "session_id": "sess-1", "seq": 2, "event_id": "e2", "event_type": "manual_marker", "payload": {"observation_epoch_ms": 1000, "observation_elapsed_realtime_ns": 2000, "elapsed_ns": 1000, "location": {"lat": 23.012345678, "lon": 72.543210987, "accuracy_m": 8.0, "age_ms": 200, "freshness": "FRESH"}}}\n'
            '{"schema_version": 2, "session_id": "sess-1", "seq": 3, "event_id": "e3", "event_type": "review_change", "payload": {"target_event_id": "e2", "review_state": "ACCEPTED", "classification": "STATION", "station_label": "Sabarmati"}}\n'
            'CORRUPT_JSON_TAIL_GARBAGE\n'
        )

        res = replay_log(log_data)
        self.assertFalse(res.is_trusted)
        self.assertEqual(res.valid_lines_count, 3)
        self.assertEqual(res.cutoff_seq, 3)
        self.assertEqual(len(res.markers), 1)

        # Export CSV from valid prefix
        csv_str = export_markers_csv(res)
        self.assertIn("Sabarmati", csv_str)
        self.assertIn("23.012345678", csv_str)
        self.assertIn("ACCEPTED", csv_str)
        self.assertIn("STATION", csv_str)


if __name__ == "__main__":
    unittest.main()
