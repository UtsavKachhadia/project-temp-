"""
Pure deterministic possible-stop detector for Metro Survey Recorder.
Ahmedabad-Gandhinagar Metro survey data capture.
Zero external dependencies.
"""

import math
from typing import Dict, List, Optional, Tuple, Any

EARTH_RADIUS_M = 6371000.0


def haversine_distance_m(lat1: float, lon1: float, lat2: float, lon2: float) -> float:
    """Calculate the great-circle distance between two points on Earth in meters."""
    phi1 = math.radians(lat1)
    phi2 = math.radians(lat2)
    delta_phi = math.radians(lat2 - lat1)
    delta_lambda = math.radians(lon2 - lon1)

    a = (math.sin(delta_phi / 2.0) ** 2 +
         math.cos(phi1) * math.cos(phi2) * (math.sin(delta_lambda / 2.0) ** 2))
    c = 2.0 * math.atan2(math.sqrt(a), math.sqrt(1.0 - a))
    return EARTH_RADIUS_M * c


class DetectorConfig:
    def __init__(
        self,
        min_samples: int = 4,
        min_span_ns: int = 10_000_000_000,
        max_gap_ns: int = 5_000_000_000,
        max_accuracy_m: float = 30.0,
        max_distance_m: float = 25.0,
        max_speed_mps: float = 1.5,
        rearm_min_samples: int = 2,
        rearm_min_span_ns: int = 5_000_000_000,
        rearm_max_gap_ns: int = 5_000_000_000,
        rearm_min_speed_mps: float = 3.0,
        rearm_min_distance_m: float = 75.0,
        version: str = "1.0.0"
    ):
        self.min_samples = min_samples
        self.min_span_ns = min_span_ns
        self.max_gap_ns = max_gap_ns
        self.max_accuracy_m = max_accuracy_m
        self.max_distance_m = max_distance_m
        self.max_speed_mps = max_speed_mps
        self.rearm_min_samples = rearm_min_samples
        self.rearm_min_span_ns = rearm_min_span_ns
        self.rearm_max_gap_ns = rearm_max_gap_ns
        self.rearm_min_speed_mps = rearm_min_speed_mps
        self.rearm_min_distance_m = rearm_min_distance_m
        self.version = version

    def to_dict(self) -> Dict[str, Any]:
        return {
            "min_samples": self.min_samples,
            "min_span_ns": self.min_span_ns,
            "max_gap_ns": self.max_gap_ns,
            "max_accuracy_m": self.max_accuracy_m,
            "max_distance_m": self.max_distance_m,
            "max_speed_mps": self.max_speed_mps,
            "rearm_min_samples": self.rearm_min_samples,
            "rearm_min_span_ns": self.rearm_min_span_ns,
            "rearm_max_gap_ns": self.rearm_max_gap_ns,
            "rearm_min_speed_mps": self.rearm_min_speed_mps,
            "rearm_min_distance_m": self.rearm_min_distance_m,
            "version": self.version
        }


class PossibleStopDetector:
    """
    Pure stateful detector that processes sequential location fixes
    and emits possible stops and rearm events.
    """

    def __init__(self, start_elapsed_realtime_ns: int, config: Optional[DetectorConfig] = None):
        self.start_ns = start_elapsed_realtime_ns
        self.config = config or DetectorConfig()

        self.last_fix_ns: Optional[int] = None
        self.candidate_samples: List[Dict[str, Any]] = []

        self.is_latched: bool = False
        self.last_stop_anchor: Optional[Tuple[float, float]] = None
        self.last_stop_id: Optional[str] = None
        self.rearm_samples: List[Dict[str, Any]] = []

    def is_valid_fix(self, fix: Dict[str, Any]) -> bool:
        """Validate fix bounds, monotonicity, age, and accuracy."""
        lat = fix.get("lat")
        lon = fix.get("lon")
        if lat is None or lon is None:
            return False
        if not (-90.0 <= lat <= 90.0 and -180.0 <= lon <= 180.0):
            return False
        if math.isnan(lat) or math.isnan(lon) or math.isinf(lat) or math.isinf(lon):
            return False

        source_ns = fix.get("source_elapsed_realtime_ns", 0)
        if source_ns < self.start_ns:
            return False

        if self.last_fix_ns is not None and source_ns <= self.last_fix_ns:
            # Out-of-order or duplicate fix
            return False

        age_ms = fix.get("age_ms", 0)
        if age_ms < 0 or age_ms > 5000:
            return False

        acc = fix.get("accuracy_m")
        if acc is None or acc > self.config.max_accuracy_m:
            return False

        return True

    def process_fix(self, fix: Dict[str, Any], event_id: str) -> Optional[Dict[str, Any]]:
        """
        Ingest a location fix. Returns an event dictionary if a possible_stop
        or stop_rearmed is triggered, else None.
        """
        if not self.is_valid_fix(fix):
            return None

        source_ns = fix["source_elapsed_realtime_ns"]
        self.last_fix_ns = source_ns
        fix_entry = dict(fix)
        fix_entry["event_id"] = event_id

        if not self.is_latched:
            return self._handle_candidate_state(fix_entry)
        else:
            return self._handle_latched_state(fix_entry)

    def _handle_candidate_state(self, fix: Dict[str, Any]) -> Optional[Dict[str, Any]]:
        if not self.candidate_samples:
            # Start new candidate
            speed = fix.get("speed_mps")
            if speed is not None and speed > self.config.max_speed_mps:
                return None
            self.candidate_samples.append(fix)
            return None

        prev_fix = self.candidate_samples[-1]
        gap_ns = fix["source_elapsed_realtime_ns"] - prev_fix["source_elapsed_realtime_ns"]
        if gap_ns > self.config.max_gap_ns:
            # Gap exceeded, reset candidate
            self.candidate_samples = [fix]
            return None

        # Check distance from anchor (first sample)
        anchor = self.candidate_samples[0]
        dist = haversine_distance_m(anchor["lat"], anchor["lon"], fix["lat"], fix["lon"])
        if dist > self.config.max_distance_m:
            # Traveled too far, reset
            self.candidate_samples = [fix]
            return None

        speed = fix.get("speed_mps")
        if speed is not None and speed > self.config.max_speed_mps:
            # Moving too fast for stationary stop
            self.candidate_samples = []
            return None

        self.candidate_samples.append(fix)

        span_ns = fix["source_elapsed_realtime_ns"] - anchor["source_elapsed_realtime_ns"]
        if (len(self.candidate_samples) >= self.config.min_samples and
                span_ns >= self.config.min_span_ns):
            # Confirmed possible stop!
            import uuid
            stop_id = str(uuid.uuid4())
            self.is_latched = True
            self.last_stop_id = stop_id
            self.last_stop_anchor = (anchor["lat"], anchor["lon"])
            self.rearm_samples = []

            # Determine confidence
            has_speed_all = all(s.get("speed_mps") is not None for s in self.candidate_samples)
            confidence = "CORROBORATED" if has_speed_all else "LIMITED"

            event = {
                "event_type": "possible_stop",
                "stop_id": stop_id,
                "onset_epoch_ms": anchor.get("source_epoch_ms", 0),
                "onset_elapsed_realtime_ns": anchor["source_elapsed_realtime_ns"],
                "onset_elapsed_ns": anchor["source_elapsed_realtime_ns"] - self.start_ns,
                "confirmation_epoch_ms": fix.get("source_epoch_ms", 0),
                "confirmation_elapsed_realtime_ns": fix["source_elapsed_realtime_ns"],
                "anchor_lat": anchor["lat"],
                "anchor_lon": anchor["lon"],
                "confidence": confidence,
                "candidate_event_ids": [s["event_id"] for s in self.candidate_samples],
                "detector_version": self.config.version
            }
            self.candidate_samples = []
            return event

        return None

    def _handle_latched_state(self, fix: Dict[str, Any]) -> Optional[Dict[str, Any]]:
        if not self.rearm_samples:
            # Check initial movement evidence
            if self._has_movement_evidence(fix):
                self.rearm_samples.append(fix)
            return None

        prev_fix = self.rearm_samples[-1]
        gap_ns = fix["source_elapsed_realtime_ns"] - prev_fix["source_elapsed_realtime_ns"]
        if gap_ns > self.config.rearm_max_gap_ns:
            # Gap exceeded, reset rearm samples
            self.rearm_samples = [fix] if self._has_movement_evidence(fix) else []
            return None

        if not self._has_movement_evidence(fix):
            # Not showing movement, reset rearm chain
            self.rearm_samples = []
            return None

        self.rearm_samples.append(fix)
        span_ns = fix["source_elapsed_realtime_ns"] - self.rearm_samples[0]["source_elapsed_realtime_ns"]

        if (len(self.rearm_samples) >= self.config.rearm_min_samples and
                span_ns >= self.config.rearm_min_span_ns):
            # Rearm confirmed!
            anchor_lat, anchor_lon = self.last_stop_anchor
            dist = haversine_distance_m(anchor_lat, anchor_lon, fix["lat"], fix["lon"])
            rearm_event = {
                "event_type": "stop_rearmed",
                "stop_id": self.last_stop_id,
                "rearm_epoch_ms": fix.get("source_epoch_ms", 0),
                "rearm_elapsed_realtime_ns": fix["source_elapsed_realtime_ns"],
                "rearm_evidence": {
                    "speed_mps": fix.get("speed_mps"),
                    "distance_from_anchor_m": dist
                }
            }
            self.is_latched = False
            self.rearm_samples = []
            self.candidate_samples = []
            return rearm_event

        return None

    def _has_movement_evidence(self, fix: Dict[str, Any]) -> bool:
        speed = fix.get("speed_mps")
        if speed is not None and speed >= self.config.rearm_min_speed_mps:
            return True
        if self.last_stop_anchor:
            dist = haversine_distance_m(self.last_stop_anchor[0], self.last_stop_anchor[1],
                                        fix["lat"], fix["lon"])
            if dist > self.config.rearm_min_distance_m:
                return True
        return False
