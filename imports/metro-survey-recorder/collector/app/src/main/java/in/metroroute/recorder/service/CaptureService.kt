package in.metroroute.recorder.service

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Binder
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import in.metroroute.recorder.MainActivity
import in.metroroute.recorder.R
import in.metroroute.recorder.data.EventEnvelope
import in.metroroute.recorder.data.EventStorage
import in.metroroute.recorder.data.Freshness
import in.metroroute.recorder.data.LocationSnapshot
import in.metroroute.recorder.data.StationMatch
import in.metroroute.recorder.detector.DetectorEvent
import in.metroroute.recorder.detector.PossibleStopDetector
import in.metroroute.recorder.detector.StationProximityDetector
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.TimeZone
import java.util.UUID

class CaptureService : Service(), LocationListener {

    private val binder = LocalBinder()
    private val serviceScope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    private lateinit var locationManager: LocationManager
    private lateinit var storage: EventStorage

    var activeSessionId: String? = null
        private set
    private var startElapsedNs: Long = 0
    private var currentSeq: Long = 1

    private var detector: PossibleStopDetector? = null
    private val stationDetector = StationProximityDetector()

    @Volatile
    var latestSnapshot: LocationSnapshot? = null
        private set

    private val _currentStationMatch = MutableStateFlow<StationMatch?>(null)
    val currentStationMatch: StateFlow<StationMatch?> = _currentStationMatch

    private val _serviceEvents = MutableSharedFlow<String>(extraBufferCapacity = 64)
    val serviceEvents: SharedFlow<String> = _serviceEvents

    inner class LocalBinder : Binder() {
        fun getService(): CaptureService = this@CaptureService
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onCreate() {
        super.onCreate()
        locationManager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        storage = EventStorage(this)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        val sessionId = intent?.getStringExtra(EXTRA_SESSION_ID)

        if (action == ACTION_STOP) {
            // Reject stale stop action from prior session
            if (sessionId != null && sessionId == activeSessionId) {
                stopCapture()
            }
            return START_NOT_STICKY
        }

        if (action == ACTION_START && sessionId != null) {
            if (activeSessionId == null) {
                activeSessionId = sessionId
                startElapsedNs = intent.getLongExtra(EXTRA_START_ELAPSED_NS, SystemClock.elapsedRealtimeNanos())
                detector = PossibleStopDetector(startElapsedNs)
                startForeground(NOTIFICATION_ID, buildNotification())
                startLocationUpdates()
            }
        }

        return START_NOT_STICKY
    }

    @SuppressLint("MissingPermission")
    private fun startLocationUpdates() {
        try {
            if (locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                locationManager.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER,
                    2000L,
                    0f,
                    this
                )
            }
        } catch (_: SecurityException) {
            // Handled via permission state
        }
    }

    override fun onLocationChanged(location: Location) {
        val sessId = activeSessionId ?: return
        val det = detector ?: return

        val fixElapsedNs = location.elapsedRealtimeNanos
        val currentElapsedNs = SystemClock.elapsedRealtimeNanos()
        val ageMs = (currentElapsedNs - fixElapsedNs) / 1_000_000L
        val freshness = if (ageMs in 0..5000) Freshness.FRESH else Freshness.STALE

        val isMock = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            location.isMock
        } else {
            @Suppress("DEPRECATION")
            location.isFromMockProvider
        }

        val match = stationDetector.detectStation(location.latitude, location.longitude)
        _currentStationMatch.value = match

        val snapshot = LocationSnapshot(
            lat = location.latitude,
            lon = location.longitude,
            sourceEpochMs = location.time,
            sourceElapsedRealtimeNs = fixElapsedNs,
            ageMs = ageMs,
            provider = location.provider,
            accuracyM = if (location.hasAccuracy()) location.accuracy else null,
            speedMps = if (location.hasSpeed()) location.speed else null,
            speedAccuracyMps = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && location.hasSpeedAccuracy()) location.speedAccuracyMetersPerSecond else null,
            mock = isMock,
            freshness = freshness,
            detectedStation = match?.station?.name,
            stationDistanceM = match?.distanceMeters
        )

        latestSnapshot = snapshot

        val eventId = UUID.randomUUID().toString()
        val detectorEvt = det.processFix(eventId, snapshot)

        serviceScope.launch(Dispatchers.IO) {
            // 1. Log location sample
            val samplePayload = snapshot.toJsonObject().apply {
                if (match != null) {
                    put("station_line", match.station.primaryLine.displayName)
                    put("station_id", match.station.id)
                }
            }
            val sampleEnvelope = EventEnvelope(
                sessionId = sessId,
                eventId = eventId,
                seq = ++currentSeq,
                eventType = "location_sample",
                recordEpochMs = System.currentTimeMillis(),
                recordElapsedRealtimeNs = SystemClock.elapsedRealtimeNanos(),
                deviceTimezoneId = TimeZone.getDefault().id,
                deviceUtcOffsetSeconds = TimeZone.getDefault().rawOffset / 1000,
                payload = samplePayload
            )
            storage.appendEvent(sessId, sampleEnvelope)

            // 2. Log detector event if triggered
            if (detectorEvt is DetectorEvent.PossibleStop) {
                val stopStation = stationDetector.detectStation(detectorEvt.anchorLat, detectorEvt.anchorLon)
                val payload = JSONObject().apply {
                    put("stop_id", detectorEvt.stopId)
                    put("onset_epoch_ms", detectorEvt.onsetEpochMs)
                    put("onset_elapsed_realtime_ns", detectorEvt.onsetElapsedRealtimeNs)
                    put("onset_elapsed_ns", detectorEvt.onsetElapsedNs)
                    put("confirmation_epoch_ms", detectorEvt.confirmationEpochMs)
                    put("confirmation_elapsed_realtime_ns", detectorEvt.confirmationElapsedRealtimeNs)
                    put("anchor_lat", detectorEvt.anchorLat)
                    put("anchor_lon", detectorEvt.anchorLon)
                    put("confidence", detectorEvt.confidence)
                    put("candidate_event_ids", JSONArray(detectorEvt.candidateEventIds))
                    put("detector_version", detectorEvt.detectorVersion)
                    put("detected_station", stopStation?.station?.name ?: JSONObject.NULL)
                    put("station_distance_m", stopStation?.distanceMeters ?: JSONObject.NULL)
                    if (stopStation != null) {
                        put("station_line", stopStation.station.primaryLine.displayName)
                        put("station_id", stopStation.station.id)
                    }
                }
                val stopEnvelope = EventEnvelope(
                    sessionId = sessId,
                    eventId = UUID.randomUUID().toString(),
                    seq = ++currentSeq,
                    eventType = "possible_stop",
                    recordEpochMs = System.currentTimeMillis(),
                    recordElapsedRealtimeNs = SystemClock.elapsedRealtimeNanos(),
                    deviceTimezoneId = TimeZone.getDefault().id,
                    deviceUtcOffsetSeconds = TimeZone.getDefault().rawOffset / 1000,
                    payload = payload
                )
                storage.appendEvent(sessId, stopEnvelope)
                _serviceEvents.emit("POSSIBLE_STOP")
            } else if (detectorEvt is DetectorEvent.StopRearmed) {
                val payload = JSONObject().apply {
                    put("stop_id", detectorEvt.stopId)
                    put("rearm_epoch_ms", detectorEvt.rearmEpochMs)
                    put("rearm_elapsed_realtime_ns", detectorEvt.rearmElapsedRealtimeNs)
                    put("rearm_evidence", JSONObject().apply {
                        put("speed_mps", detectorEvt.speedMps?.toDouble() ?: JSONObject.NULL)
                        put("distance_from_anchor_m", detectorEvt.distanceFromAnchorM)
                    })
                }
                val rearmEnvelope = EventEnvelope(
                    sessionId = sessId,
                    eventId = UUID.randomUUID().toString(),
                    seq = ++currentSeq,
                    eventType = "stop_rearmed",
                    recordEpochMs = System.currentTimeMillis(),
                    recordElapsedRealtimeNs = SystemClock.elapsedRealtimeNanos(),
                    deviceTimezoneId = TimeZone.getDefault().id,
                    deviceUtcOffsetSeconds = TimeZone.getDefault().rawOffset / 1000,
                    payload = payload
                )
                storage.appendEvent(sessId, rearmEnvelope)
                _serviceEvents.emit("STOP_REARMED")
            }
        }
    }

    override fun onProviderDisabled(provider: String) {}
    override fun onProviderEnabled(provider: String) {}
    @Deprecated("Deprecated in Java")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}

    fun stopCapture() {
        locationManager.removeUpdates(this)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
        activeSessionId = null
        _currentStationMatch.value = null
    }

    override fun onDestroy() {
        super.onDestroy()
        locationManager.removeUpdates(this)
        serviceScope.cancel()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Metro Survey Capture",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Ongoing location capture for physical metro survey"
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java)
        val openPending = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val stopIntent = Intent(this, CaptureService::class.java).apply {
            action = ACTION_STOP
            putExtra(EXTRA_SESSION_ID, activeSessionId)
        }
        val stopPending = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.notification_recording_title))
            .setContentText(getString(R.string.notification_recording_text))
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentIntent(openPending)
            .addAction(android.R.drawable.ic_media_pause, getString(R.string.action_stop), stopPending)
            .setOngoing(true)
            .build()
    }

    companion object {
        const val CHANNEL_ID = "metro_survey_channel"
        const val NOTIFICATION_ID = 1001

        const val ACTION_START = "in.metroroute.recorder.action.START"
        const val ACTION_STOP = "in.metroroute.recorder.action.STOP"

        const val EXTRA_SESSION_ID = "extra_session_id"
        const val EXTRA_START_ELAPSED_NS = "extra_start_elapsed_ns"
    }
}
