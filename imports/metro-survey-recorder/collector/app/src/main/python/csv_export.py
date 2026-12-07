"""
Derived CSV exporter for Metro Survey Recorder.
Converts replayed markers and reviews into RFC-4180 compliant CSV.
"""

import io
import csv
from typing import Dict, List, Any
from replay import ReplayResult


def format_elapsed_hhmmss(elapsed_ns: int) -> str:
    total_seconds = max(0, elapsed_ns // 1_000_000_000)
    hours = total_seconds // 3600
    minutes = (total_seconds % 3600) // 60
    seconds = total_seconds % 60
    return f"{hours:02d}:{minutes:02d}:{seconds:02d}"


def export_markers_csv(replay_result: ReplayResult) -> str:
    """
    Generate stable UTF-8 RFC 4180 CSV representing all markers
    with their latest review classifications.
    """
    output = io.StringIO()
    writer = csv.writer(output, quoting=csv.QUOTE_MINIMAL, lineterminator="\r\n")

    headers = [
        "marker_event_id",
        "seq",
        "source",
        "observation_epoch_ms",
        "observation_elapsed_realtime_ns",
        "elapsed_ns",
        "elapsed_formatted",
        "latitude",
        "longitude",
        "location_provider",
        "accuracy_m",
        "age_ms",
        "freshness",
        "missing_reason",
        "confidence",
        "stop_id",
        "review_state",
        "classification",
        "station_label",
        "event_definition",
        "notes",
        "linked_marker_event_id",
        "detected_station"
    ]
    writer.writerow(headers)

    for marker in replay_result.markers:
        event_id = marker.get("event_id", "")
        seq = marker.get("seq", 0)
        event_type = marker.get("event_type", "")
        payload = marker.get("payload", {})

        # Resolve latest review if present
        reviews = replay_result.reviews.get(event_id, [])
        latest_review = reviews[-1] if reviews else {}

        review_state = latest_review.get("review_state", "UNREVIEWED")
        classification = latest_review.get("classification", "UNCLASSIFIED")
        station_label = latest_review.get("station_label", "")
        event_definition = latest_review.get("event_definition", "")
        notes = latest_review.get("notes", "")
        linked_marker_event_id = latest_review.get("linked_marker_event_id", "")

        if event_type == "manual_marker":
            source = "MANUAL"
            obs_epoch_ms = payload.get("observation_epoch_ms", 0)
            obs_realtime_ns = payload.get("observation_elapsed_realtime_ns", 0)
            elapsed_ns = payload.get("elapsed_ns", 0)
            loc = payload.get("location") or {}
            missing_reason = payload.get("missing_location_reason", "")
            confidence = ""
            stop_id = ""

            lat = f"{loc['lat']:.9f}" if loc.get("lat") is not None else ""
            lon = f"{loc['lon']:.9f}" if loc.get("lon") is not None else ""
            provider = loc.get("provider", "")
            accuracy_m = f"{loc['accuracy_m']:.2f}" if loc.get("accuracy_m") is not None else ""
            age_ms = str(loc.get("age_ms", "")) if loc.get("age_ms") is not None else ""
            freshness = loc.get("freshness", "")
            detected_station = payload.get("detected_station") or loc.get("detected_station") or ""

        elif event_type == "possible_stop":
            source = "POSSIBLE_STOP"
            obs_epoch_ms = payload.get("onset_epoch_ms", 0)
            obs_realtime_ns = payload.get("onset_elapsed_realtime_ns", 0)
            elapsed_ns = payload.get("onset_elapsed_ns", 0)
            missing_reason = ""
            confidence = payload.get("confidence", "")
            stop_id = payload.get("stop_id", "")

            lat = f"{payload['anchor_lat']:.9f}" if payload.get("anchor_lat") is not None else ""
            lon = f"{payload['anchor_lon']:.9f}" if payload.get("anchor_lon") is not None else ""
            provider = "detector"
            accuracy_m = "<=30.0"
            age_ms = "0"
            freshness = "FRESH"
            detected_station = payload.get("detected_station") or ""
        else:
            continue

        row = [
            event_id,
            str(seq),
            source,
            str(obs_epoch_ms),
            str(obs_realtime_ns),
            str(elapsed_ns),
            format_elapsed_hhmmss(elapsed_ns),
            lat,
            lon,
            provider,
            accuracy_m,
            age_ms,
            freshness,
            missing_reason,
            confidence,
            stop_id,
            review_state,
            classification,
            station_label,
            event_definition,
            notes,
            linked_marker_event_id,
            detected_station
        ]
        writer.writerow(row)

    return output.getvalue()
