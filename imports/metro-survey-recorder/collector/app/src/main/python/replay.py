"""
JSONL log replay engine and integrity validator for Metro Survey Recorder.
Validates schema-2 append-only logs, sequence numbers, and constructs session state.
"""

import json
from typing import Dict, List, Optional, Tuple, Any


class ReplayResult:
    def __init__(self):
        self.session_id: Optional[str] = None
        self.session_started: Optional[Dict[str, Any]] = None
        self.session_ended: Optional[Dict[str, Any]] = None
        self.events: List[Dict[str, Any]] = []
        self.markers: List[Dict[str, Any]] = []
        self.reviews: Dict[str, List[Dict[str, Any]]] = {}  # target_event_id -> review_changes
        self.is_interrupted: bool = False
        self.is_trusted: bool = True
        self.cutoff_seq: int = 0
        self.total_lines_read: int = 0
        self.valid_lines_count: int = 0
        self.ignored_bytes: int = 0
        self.corruption_reason: Optional[str] = None

    def to_report(self) -> Dict[str, Any]:
        return {
            "session_id": self.session_id,
            "is_trusted": self.is_trusted,
            "is_interrupted": self.is_interrupted,
            "cutoff_seq": self.cutoff_seq,
            "total_lines_read": self.total_lines_read,
            "valid_lines_count": self.valid_lines_count,
            "ignored_bytes": self.ignored_bytes,
            "corruption_reason": self.corruption_reason,
            "marker_count": len(self.markers)
        }


def replay_log(content_or_lines: Any) -> ReplayResult:
    """
    Replay a string or list of lines of JSONL events.
    Enforces monotonic seq, schema 2, session UUID matching.
    Stops at first corruption or invalid format, reporting prefix.
    """
    if isinstance(content_or_lines, str):
        lines = content_or_lines.splitlines()
    else:
        lines = content_or_lines

    result = ReplayResult()
    expected_seq = 1
    seen_event_ids = set()

    for idx, raw_line in enumerate(lines):
        line = raw_line.strip()
        if not line:
            continue
        result.total_lines_read += 1

        try:
            event = json.loads(line)
        except Exception as e:
            result.is_trusted = False
            result.corruption_reason = f"JSON parse error at line {idx + 1}: {str(e)}"
            result.ignored_bytes += len(raw_line.encode("utf-8"))
            break

        # Validate schema version
        if event.get("schema_version") != 2:
            result.is_trusted = False
            result.corruption_reason = f"Unsupported schema version: {event.get('schema_version')} at line {idx + 1}"
            break

        # Session UUID continuity
        sess_id = event.get("session_id")
        if not sess_id:
            result.is_trusted = False
            result.corruption_reason = f"Missing session_id at line {idx + 1}"
            break
        if result.session_id is None:
            result.session_id = sess_id
        elif result.session_id != sess_id:
            result.is_trusted = False
            result.corruption_reason = f"Mismatched session_id {sess_id} at line {idx + 1}"
            break

        # Sequence check
        seq = event.get("seq")
        if seq != expected_seq:
            result.is_trusted = False
            result.corruption_reason = f"Sequence break: expected {expected_seq}, found {seq} at line {idx + 1}"
            break

        # Event ID uniqueness
        event_id = event.get("event_id")
        if not event_id or event_id in seen_event_ids:
            result.is_trusted = False
            result.corruption_reason = f"Duplicate or missing event_id {event_id} at line {idx + 1}"
            break
        seen_event_ids.add(event_id)

        # Process valid event
        event_type = event.get("event_type")
        payload = event.get("payload", {})

        if event_type == "session_started":
            result.session_started = event
        elif event_type == "manual_marker":
            result.markers.append(event)
        elif event_type == "possible_stop":
            result.markers.append(event)
        elif event_type == "review_change":
            target_id = payload.get("target_event_id")
            if target_id:
                if target_id not in result.reviews:
                    result.reviews[target_id] = []
                result.reviews[target_id].append(payload)
        elif event_type == "session_ended":
            result.session_ended = event
        elif event_type == "recovery_observed":
            result.is_interrupted = True

        result.events.append(event)
        result.valid_lines_count += 1
        result.cutoff_seq = seq
        expected_seq += 1

    # Check if session ended gracefully
    if result.session_started is not None and result.session_ended is None:
        result.is_interrupted = True

    return result
