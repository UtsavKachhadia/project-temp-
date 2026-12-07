package in.metroroute.recorder.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.widget.Toast
import java.util.Locale

object ClipboardHelper {

    fun formatCoordinates(lat: Double, lon: Double): String {
        return String.format(Locale.US, "%.9f, %.9f", lat, lon)
    }

    fun copyCoordinates(context: Context, lat: Double?, lon: Double?, label: String = "Metro Coordinate"): Boolean {
        if (lat == null || lon == null) {
            Toast.makeText(context, "No coordinates available to copy", Toast.LENGTH_SHORT).show()
            return false
        }

        if (lat !in -90.0..90.0 || lon !in -180.0..180.0 || lat.isNaN() || lon.isNaN()) {
            Toast.makeText(context, "Invalid coordinates cannot be copied", Toast.LENGTH_SHORT).show()
            return false
        }

        val formatted = formatCoordinates(lat, lon)
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText(label, formatted)
        clipboard.setPrimaryClip(clip)

        // Android 13+ (API 33+) provides a native system overlay on clipboard copy.
        // For Android 11 & 12 (API 30-32), provide an explicit in-app Toast confirmation.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            Toast.makeText(context, "Copied: $formatted", Toast.LENGTH_SHORT).show()
        }
        return true
    }
}
