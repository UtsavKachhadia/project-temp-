package in.metroroute.recorder.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import in.metroroute.recorder.R
import in.metroroute.recorder.databinding.ItemRecordBinding
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class RecordAdapter(
    private val onRecordClicked: (JSONObject) -> Unit,
    private val onCopyClicked: (Double?, Double?) -> Unit
) : RecyclerView.Adapter<RecordAdapter.RecordViewHolder>() {

    private val records = mutableListOf<JSONObject>()
    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.US)

    fun submitList(newRecords: List<JSONObject>) {
        records.clear()
        records.addAll(newRecords)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecordViewHolder {
        val binding = ItemRecordBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return RecordViewHolder(binding)
    }

    override fun onBindViewHolder(holder: RecordViewHolder, position: Int) {
        holder.bind(records[position])
    }

    override fun getItemCount(): Int = records.size

    inner class RecordViewHolder(private val binding: ItemRecordBinding) : RecyclerView.ViewHolder(binding.root) {

        fun bind(record: JSONObject) {
            val eventType = record.optString("event_type")
            val payload = record.optJSONObject("payload") ?: JSONObject()

            val isPossibleStop = eventType == "possible_stop"
            binding.tvSourceBadge.text = if (isPossibleStop) "POSSIBLE STOP" else "MANUAL"
            binding.tvSourceBadge.setBackgroundColor(
                if (isPossibleStop) 0xFF006064.toInt() else 0xFF00838F.toInt()
            )

            val obsEpochMs = if (isPossibleStop) payload.optLong("onset_epoch_ms") else payload.optLong("observation_epoch_ms")
            val elapsedNs = if (isPossibleStop) payload.optLong("onset_elapsed_ns") else payload.optLong("elapsed_ns")

            val totalSec = maxOf(0L, elapsedNs / 1_000_000_000L)
            val h = totalSec / 3600
            val m = (totalSec % 3600) / 60
            val s = totalSec % 60
            binding.tvElapsedTime.text = String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
            binding.tvLocalTime.text = timeFormat.format(Date(obsEpochMs))

            val loc = payload.optJSONObject("location")
            val lat: Double?
            val lon: Double?
            if (isPossibleStop) {
                lat = if (payload.isNull("anchor_lat")) null else payload.optDouble("anchor_lat")
                lon = if (payload.isNull("anchor_lon")) null else payload.optDouble("anchor_lon")
            } else {
                lat = if (loc != null && !loc.isNull("lat")) loc.optDouble("lat") else null
                lon = if (loc != null && !loc.isNull("lon")) loc.optDouble("lon") else null
            }

            if (lat != null && lon != null) {
                // 6 decimals display rounding for row
                binding.tvCoordinates.text = String.format(Locale.US, "%.6f, %.6f", lat, lon)
                binding.btnCopyCoords.isEnabled = true
            } else {
                val reason = payload.optString("missing_location_reason", "No location fix")
                binding.tvCoordinates.text = "Coords: $reason"
                binding.btnCopyCoords.isEnabled = false
            }

            val detectedStation = when {
                !payload.isNull("detected_station") && payload.optString("detected_station").isNotEmpty() -> payload.optString("detected_station")
                loc != null && !loc.isNull("detected_station") && loc.optString("detected_station").isNotEmpty() -> loc.optString("detected_station")
                else -> null
            }

            if (!detectedStation.isNullOrEmpty()) {
                binding.tvStationBadge.visibility = View.VISIBLE
                val dist = if (!payload.isNull("station_distance_m")) {
                    payload.optDouble("station_distance_m")
                } else if (loc != null && !loc.isNull("station_distance_m")) {
                    loc.optDouble("station_distance_m")
                } else null
                val distText = if (dist != null && !dist.isNaN()) " (${dist.toInt()}m)" else ""
                binding.tvStationBadge.text = "📍 $detectedStation$distText"
            } else {
                binding.tvStationBadge.visibility = View.GONE
            }

            binding.btnCopyCoords.setOnClickListener {
                onCopyClicked(lat, lon)
            }

            itemView.setOnClickListener {
                onRecordClicked(record)
            }
        }
    }
}
