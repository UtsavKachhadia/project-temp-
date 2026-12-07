package in.metroroute.recorder.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ZipExporter(private val context: Context) {

    private val storage = EventStorage(context)

    suspend fun exportSessionZip(sessionId: String, outputStream: OutputStream): Boolean = withContext(Dispatchers.IO) {
        val logFile = storage.getSessionLogFile(sessionId)
        if (!logFile.exists()) return@withContext false

        val lines = logFile.readLines(StandardCharsets.UTF_8)
        val replayEngine = ReplayEngine()
        val replayResult = replayEngine.replayLines(lines)

        ZipOutputStream(outputStream).use { zos ->
            // 1. Raw events.jsonl (byte-preserved)
            val jsonlEntry = ZipEntry("events.jsonl")
            zos.putNextEntry(jsonlEntry)
            FileInputStream(logFile).use { fis ->
                fis.copyTo(zos)
            }
            zos.closeEntry()

            // 2. README.txt
            val readmeEntry = ZipEntry("README.txt")
            zos.putNextEntry(readmeEntry)
            val readmeContent = generateReadme(sessionId, replayResult)
            zos.write(readmeContent.toByteArray(StandardCharsets.UTF_8))
            zos.closeEntry()

            // 3. recovery-report.json
            val reportEntry = ZipEntry("recovery-report.json")
            zos.putNextEntry(reportEntry)
            val reportJson = replayResult.toReportJson().toString(2)
            zos.write(reportJson.toByteArray(StandardCharsets.UTF_8))
            zos.closeEntry()

            // 4. markers.csv (only if valid trusted replay exists)
            if (replayResult.isTrusted && replayResult.markers.isNotEmpty()) {
                val csvEntry = ZipEntry("markers.csv")
                zos.putNextEntry(csvEntry)
                val csvContent = replayEngine.exportMarkersCsv(replayResult)
                zos.write(csvContent.toByteArray(StandardCharsets.UTF_8))
                zos.closeEntry()
            }
        }
        true
    }

    private fun generateReadme(sessionId: String, result: ReplayEngine.ReplayResult): String {
        return """
================================================================================
METRO SURVEY RECORDER — SESSION EXPORT ARCHIVE
================================================================================
Session ID: $sessionId
Cutoff Sequence: ${result.cutoffSeq}
Total Lines Processed: ${result.totalLinesRead}
Valid Lines Count: ${result.validLinesCount}
Trusted Status: ${if (result.isTrusted) "TRUSTED FULL REPLAY" else "RAW EVIDENCE ONLY (CORRUPTED OR INCOMPLETE)"}
Interrupted: ${result.isInterrupted}

DATA CONTRACT & UNITS:
- Clocks:
  * observation_epoch_ms: UTC wall-clock epoch in milliseconds
  * observation_elapsed_realtime_ns: Monotonic device hardware clock in nanoseconds
  * elapsed_ns: observation_elapsed_realtime_ns - start_elapsed_realtime_ns
- Coordinates: WGS84 decimal degrees (plain decimal notation, invariant '.')
- Freshness: FRESH (age <= 5000 ms), STALE (age > 5000 ms)
- Accuracy: accurate (<= 30.0 m), poor / unknown (> 30.0 m or null)
- Speed: meters per second (mps)

FILES IN THIS ARCHIVE:
1. events.jsonl         - Byte-preserved immutable raw event log stream (Schema-2).
2. markers.csv          - Derived tabular markers, stops, and surveyor review classifications.
3. recovery-report.json - Verification metrics, sequence cutoff, and integrity diagnostics.
4. README.txt           - This contract description and dataset metadata.
================================================================================
""".trimIndent()
    }
}
