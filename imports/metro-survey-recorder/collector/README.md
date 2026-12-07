# Metro Survey Recorder (`in.metroroute.recorder`)

Metro Survey Recorder is a specialized Android application designed for surveyors conducting physical field surveys on the Ahmedabad–Gandhinagar Metro network.

## Key Features
- **Zero Cloud / Offline First:** Works on a clean install in Airplane mode with no internet permission.
- **Precision Monotonic Clocks:** Preserves `SystemClock.elapsedRealtimeNanos()` to ensure durations are immune to timezone or wall-clock shifts.
- **Deterministic Possible-Stop Detector:** Embedded pure detector running locally with Chaquopy Python and mirror Kotlin implementations.
- **Schema-2 Append-Only JSONL Log:** Synchronously flushes records with `fsync` to guarantee data integrity.
- **System File Picker ZIP Export:** Exports byte-preserved logs, derived RFC-4180 CSV tables, metadata README, and recovery reports.

## Project Structure
```
collector/
├── app/
│   ├── build.gradle.kts
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   ├── java/in/metroroute/recorder/
│       │   │   ├── MainActivity.kt
│       │   │   ├── data/
│       │   │   │   ├── Models.kt
│       │   │   │   ├── EventStorage.kt
│       │   │   │   ├── ReplayEngine.kt
│       │   │   │   └── ZipExporter.kt
│       │   │   ├── detector/
│       │   │   │   └── PossibleStopDetector.kt
│       │   │   ├── service/
│       │   │   │   └── CaptureService.kt
│       │   │   └── ui/
│       │   │       ├── ClipboardHelper.kt
│       │   │       └── RecordAdapter.kt
│       │   └── python/
│       │       ├── detector.py
│       │       ├── replay.py
│       │       └── csv_export.py
│       └── test/python/
│           └── test_detector.py
├── build.gradle.kts
├── settings.gradle.kts
└── gradle.properties
```
