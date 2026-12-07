package in.metroroute.recorder

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.SystemClock
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import in.metroroute.recorder.data.CaptureMode
import in.metroroute.recorder.data.EventEnvelope
import in.metroroute.recorder.data.EventStorage
import in.metroroute.recorder.data.LocationSnapshot
import in.metroroute.recorder.data.ZipExporter
import in.metroroute.recorder.databinding.ActivityMainBinding
import in.metroroute.recorder.databinding.FragmentReadyBinding
import in.metroroute.recorder.databinding.FragmentRecordingBinding
import in.metroroute.recorder.databinding.FragmentReviewBinding
import in.metroroute.recorder.service.CaptureService
import in.metroroute.recorder.ui.ClipboardHelper
import in.metroroute.recorder.ui.RecordAdapter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var storage: EventStorage

    // Active session state
    private var activeSessionId: String? = null
    private var activeMode: CaptureMode = CaptureMode.MANUAL_ONLY
    private var startElapsedNs: Long = 0
    private var currentSeq: Long = 0
    private val recordsList = mutableListOf<JSONObject>()

    // Service binding for location mode
    private var captureService: CaptureService? = null
    private var isServiceBound = false

    private var timerJob: Job? = null

    // UI View Bindings
    private var readyBinding: FragmentReadyBinding? = null
    private var recordingBinding: FragmentRecordingBinding? = null
    private var reviewBinding: FragmentReviewBinding? = null

    private lateinit var recordAdapter: RecordAdapter
    private var exportingSessionId: String? = null

    private val createDocumentLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null && exportingSessionId != null) {
            lifecycleScope.launch {
                val success = contentResolver.openOutputStream(uri)?.use { os ->
                    ZipExporter(this@MainActivity).exportSessionZip(exportingSessionId!!, os)
                } ?: false
                if (success) {
                    Toast.makeText(this@MainActivity, "ZIP export completed successfully", Toast.LENGTH_LONG).show()
                } else {
                    Toast.makeText(this@MainActivity, "ZIP export failed or was incomplete", Toast.LENGTH_LONG).show()
                }
                exportingSessionId = null
            }
        }
    }

    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val fineGranted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true
        val coarseGranted = permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (fineGranted || coarseGranted) {
            startSessionInternal(CaptureMode.LOCATION, readyBinding?.etRideNote?.text?.toString())
        } else {
            Toast.makeText(this, "Location permission denied. You can still use Manual mode.", Toast.LENGTH_LONG).show()
        }
    }

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val binder = service as CaptureService.LocalBinder
            captureService = binder.getService()
            isServiceBound = true

            lifecycleScope.launch {
                captureService?.serviceEvents?.collect {
                    refreshRecordsFromStorage()
                }
            }

            lifecycleScope.launch {
                captureService?.currentStationMatch?.collect { match ->
                    updateStationBanner(match)
                }
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            captureService = null
            isServiceBound = false
        }
    }

    private fun updateStationBanner(match: in.metroroute.recorder.data.StationMatch?) {
        val binding = recordingBinding ?: return
        if (match != null) {
            binding.cardStationDetection.visibility = View.VISIBLE
            binding.cardStationDetection.setStrokeColor(0xFF00838F.toInt())
            binding.tvDetectedStationName.text = "📍 ${match.station.name} (${match.station.primaryLine.displayName})"
            binding.tvStationDistance.visibility = View.VISIBLE
            binding.tvStationDistance.text = String.format(Locale.US, "%.1f m from station center", match.distanceMeters)
        } else {
            binding.cardStationDetection.visibility = View.GONE
            binding.tvDetectedStationName.text = "No station in proximity (>50m)"
            binding.tvStationDistance.visibility = View.GONE
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        storage = EventStorage(this)
        recordAdapter = RecordAdapter(
            onRecordClicked = { record -> showReviewScreen(record) },
            onCopyClicked = { lat, lon -> ClipboardHelper.copyCoordinates(this, lat, lon) }
        )

        showReadyScreen()
    }

    private fun showReadyScreen() {
        binding.container.removeAllViews()
        readyBinding = FragmentReadyBinding.inflate(layoutInflater, binding.container, true)

        readyBinding?.btnStartManual?.setOnClickListener {
            val note = readyBinding?.etRideNote?.text?.toString()
            startSessionInternal(CaptureMode.MANUAL_ONLY, note)
        }

        readyBinding?.btnStartLocation?.setOnClickListener {
            val permissions = mutableListOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                permissions.add(Manifest.permission.POST_NOTIFICATIONS)
            }
            val notGranted = permissions.filter {
                ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
            }
            if (notGranted.isEmpty()) {
                val note = readyBinding?.etRideNote?.text?.toString()
                startSessionInternal(CaptureMode.LOCATION, note)
            } else {
                locationPermissionLauncher.launch(permissions.toTypedArray())
            }
        }

        readyBinding?.btnSavedSessions?.setOnClickListener {
            val sessions = storage.listSessions()
            if (sessions.isNotEmpty()) {
                val latest = sessions.first().name
                exportingSessionId = latest
                createDocumentLauncher.launch("metro_survey_$latest.zip")
            } else {
                Toast.makeText(this, "No saved sessions found yet", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun startSessionInternal(mode: CaptureMode, note: String?) {
        val sessionId = UUID.randomUUID().toString()
        activeSessionId = sessionId
        activeMode = mode
        startElapsedNs = SystemClock.elapsedRealtimeNanos()
        currentSeq = 1L
        recordsList.clear()

        lifecycleScope.launch(Dispatchers.IO) {
            val payload = JSONObject().apply {
                put("app_version", "0.3.0")
                put("detector_version", "1.0.0")
                put("mode", mode.name)
                put("ride_note", note ?: JSONObject.NULL)
                put("start_epoch_ms", System.currentTimeMillis())
                put("start_elapsed_realtime_ns", startElapsedNs)
            }
            val startEnvelope = EventEnvelope(
                sessionId = sessionId,
                eventId = UUID.randomUUID().toString(),
                seq = currentSeq,
                eventType = "session_started",
                recordEpochMs = System.currentTimeMillis(),
                recordElapsedRealtimeNs = startElapsedNs,
                deviceTimezoneId = TimeZone.getDefault().id,
                deviceUtcOffsetSeconds = TimeZone.getDefault().rawOffset / 1000,
                payload = payload
            )
            storage.appendEvent(sessionId, startEnvelope)

            withContext(Dispatchers.Main) {
                if (mode == CaptureMode.LOCATION) {
                    val serviceIntent = Intent(this@MainActivity, CaptureService::class.java).apply {
                        action = CaptureService.ACTION_START
                        putExtra(CaptureService.EXTRA_SESSION_ID, sessionId)
                        putExtra(CaptureService.EXTRA_START_ELAPSED_NS, startElapsedNs)
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        startForegroundService(serviceIntent)
                    } else {
                        startService(serviceIntent)
                    }
                    bindService(serviceIntent, serviceConnection, Context.BIND_AUTO_CREATE)
                }
                showRecordingScreen()
            }
        }
    }

    private fun showRecordingScreen() {
        binding.container.removeAllViews()
        recordingBinding = FragmentRecordingBinding.inflate(layoutInflater, binding.container, true)

        recordingBinding?.tvMode?.text = if (activeMode == CaptureMode.LOCATION) "MODE: LOCATION (GPS)" else "MODE: MANUAL ONLY"
        recordingBinding?.rvRecords?.layoutManager = LinearLayoutManager(this)
        recordingBinding?.rvRecords?.adapter = recordAdapter

        updateStationBanner(captureService?.currentStationMatch?.value)

        // MARK NOW instant touch-down snapshot
        recordingBinding?.btnMarkNow?.setOnClickListener {
            handleMarkNow()
        }

        recordingBinding?.btnEndSession?.setOnClickListener {
            endActiveSession()
        }

        startTimer()
    }

    private fun handleMarkNow() {
        val sessId = activeSessionId ?: return
        val markEpochMs = System.currentTimeMillis()
        val markElapsedNs = SystemClock.elapsedRealtimeNanos()
        val durationNs = markElapsedNs - startElapsedNs

        // Snapshot latest location from service if available
        val snapshot = captureService?.latestSnapshot
        val stationMatch = captureService?.currentStationMatch?.value

        lifecycleScope.launch(Dispatchers.IO) {
            val payload = JSONObject().apply {
                put("observation_epoch_ms", markEpochMs)
                put("observation_elapsed_realtime_ns", markElapsedNs)
                put("elapsed_ns", durationNs)
                if (snapshot != null) {
                    put("location", snapshot.toJsonObject())
                    put("missing_location_reason", JSONObject.NULL)
                } else {
                    put("location", JSONObject.NULL)
                    put("missing_location_reason", if (activeMode == CaptureMode.LOCATION) "no_fix" else "manual_only_mode")
                }
                if (stationMatch != null) {
                    put("detected_station", stationMatch.station.name)
                    put("station_line", stationMatch.station.primaryLine.displayName)
                    put("station_distance_m", stationMatch.distanceMeters)
                } else if (snapshot?.detectedStation != null) {
                    put("detected_station", snapshot.detectedStation)
                    put("station_distance_m", snapshot.stationDistanceM ?: JSONObject.NULL)
                }
            }

            val envelope = EventEnvelope(
                sessionId = sessId,
                eventId = UUID.randomUUID().toString(),
                seq = ++currentSeq,
                eventType = "manual_marker",
                recordEpochMs = markEpochMs,
                recordElapsedRealtimeNs = markElapsedNs,
                deviceTimezoneId = TimeZone.getDefault().id,
                deviceUtcOffsetSeconds = TimeZone.getDefault().rawOffset / 1000,
                payload = payload
            )

            storage.appendEvent(sessId, envelope)
            withContext(Dispatchers.Main) {
                refreshRecordsFromStorage()
            }
        }
    }

    private fun refreshRecordsFromStorage() {
        val sessId = activeSessionId ?: return
        lifecycleScope.launch(Dispatchers.IO) {
            val logText = storage.readSessionLog(sessId)
            val lines = logText.lines().filter { it.isNotBlank() }
            val markers = mutableListOf<JSONObject>()
            for (line in lines) {
                val json = try { JSONObject(line) } catch (_: Exception) { null } ?: continue
                val type = json.optString("event_type")
                if (type == "manual_marker" || type == "possible_stop") {
                    markers.add(json)
                }
            }
            withContext(Dispatchers.Main) {
                recordsList.clear()
                recordsList.addAll(markers.reversed())
                recordAdapter.submitList(recordsList)
                recordingBinding?.tvSavedCount?.text = "Saved: ${recordsList.size}  Pending: 0"
            }
        }
    }

    private fun startTimer() {
        timerJob?.cancel()
        timerJob = lifecycleScope.launch {
            while (isActive) {
                val elapsedNs = SystemClock.elapsedRealtimeNanos() - startElapsedNs
                val totalSec = maxOf(0L, elapsedNs / 1_000_000_000L)
                val h = totalSec / 3600
                val m = (totalSec % 3600) / 60
                val s = totalSec % 60
                recordingBinding?.tvTimer?.text = String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
                delay(200)
            }
        }
    }

    private fun endActiveSession() {
        val sessId = activeSessionId ?: return
        timerJob?.cancel()

        lifecycleScope.launch(Dispatchers.IO) {
            val endEnvelope = EventEnvelope(
                sessionId = sessId,
                eventId = UUID.randomUUID().toString(),
                seq = ++currentSeq,
                eventType = "session_ended",
                recordEpochMs = System.currentTimeMillis(),
                recordElapsedRealtimeNs = SystemClock.elapsedRealtimeNanos(),
                deviceTimezoneId = TimeZone.getDefault().id,
                deviceUtcOffsetSeconds = TimeZone.getDefault().rawOffset / 1000,
                payload = JSONObject().apply {
                    put("total_markers", recordsList.size)
                }
            )
            storage.appendEvent(sessId, endEnvelope)

            withContext(Dispatchers.Main) {
                if (isServiceBound) {
                    unbindService(serviceConnection)
                    isServiceBound = false
                }
                captureService?.stopCapture()
                captureService = null

                exportingSessionId = sessId
                createDocumentLauncher.launch("metro_survey_$sessId.zip")
                showReadyScreen()
            }
        }
    }

    private fun showReviewScreen(record: JSONObject) {
        val eventId = record.optString("event_id")
        val sessId = activeSessionId ?: record.optString("session_id")
        binding.container.removeAllViews()
        reviewBinding = FragmentReviewBinding.inflate(layoutInflater, binding.container, true)

        var selectedClassification = "UNCLASSIFIED"

        val payload = record.optJSONObject("payload") ?: JSONObject()
        val loc = payload.optJSONObject("location")
        val detectedStation = when {
            !payload.isNull("detected_station") && payload.optString("detected_station").isNotEmpty() -> payload.optString("detected_station")
            loc != null && !loc.isNull("detected_station") && loc.optString("detected_station").isNotEmpty() -> loc.optString("detected_station")
            else -> null
        }
        if (!detectedStation.isNullOrEmpty()) {
            reviewBinding?.etStationLabel?.setText(detectedStation)
            selectedClassification = "STATION"
        }

        reviewBinding?.btnClassifyStation?.setOnClickListener {
            selectedClassification = "STATION"
            Toast.makeText(this, "Classified as Station", Toast.LENGTH_SHORT).show()
        }

        reviewBinding?.btnClassifyTrackHalt?.setOnClickListener {
            selectedClassification = "TRACK_HALT"
            Toast.makeText(this, "Classified as Track Halt", Toast.LENGTH_SHORT).show()
        }

        reviewBinding?.btnSaveReview?.setOnClickListener {
            val stationLabel = reviewBinding?.etStationLabel?.text?.toString() ?: ""
            val note = reviewBinding?.etReviewNote?.text?.toString() ?: ""

            lifecycleScope.launch(Dispatchers.IO) {
                val payload = JSONObject().apply {
                    put("target_event_id", eventId)
                    put("review_state", "ACCEPTED")
                    put("classification", selectedClassification)
                    put("station_label", stationLabel)
                    put("notes", note)
                }
                val envelope = EventEnvelope(
                    sessionId = sessId,
                    eventId = UUID.randomUUID().toString(),
                    seq = ++currentSeq,
                    eventType = "review_change",
                    recordEpochMs = System.currentTimeMillis(),
                    recordElapsedRealtimeNs = SystemClock.elapsedRealtimeNanos(),
                    deviceTimezoneId = TimeZone.getDefault().id,
                    deviceUtcOffsetSeconds = TimeZone.getDefault().rawOffset / 1000,
                    payload = payload
                )
                storage.appendEvent(sessId, envelope)
                withContext(Dispatchers.Main) {
                    showRecordingScreen()
                    refreshRecordsFromStorage()
                }
            }
        }

        reviewBinding?.btnCancelReview?.setOnClickListener {
            showRecordingScreen()
        }
    }

    override fun onStop() {
        super.onStop()
        // AC09: Manual-only mode terminates safely when leaving foreground
        if (activeMode == CaptureMode.MANUAL_ONLY && activeSessionId != null && !isChangingConfigurations) {
            val sessId = activeSessionId!!
            lifecycleScope.launch(Dispatchers.IO) {
                val boundaryEnvelope = EventEnvelope(
                    sessionId = sessId,
                    eventId = UUID.randomUUID().toString(),
                    seq = ++currentSeq,
                    eventType = "ui_left_foreground",
                    recordEpochMs = System.currentTimeMillis(),
                    recordElapsedRealtimeNs = SystemClock.elapsedRealtimeNanos(),
                    deviceTimezoneId = TimeZone.getDefault().id,
                    deviceUtcOffsetSeconds = TimeZone.getDefault().rawOffset / 1000,
                    payload = JSONObject().apply {
                        put("reason", "manual_only_screen_left_foreground")
                    }
                )
                storage.appendEvent(sessId, boundaryEnvelope)
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        timerJob?.cancel()
        if (isServiceBound) {
            unbindService(serviceConnection)
            isServiceBound = false
        }
    }
}
