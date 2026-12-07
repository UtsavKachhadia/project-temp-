package in.metroroute.recorder.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

class EventStorage(private val context: Context) {

    private val sessionsDir: File
        get() = File(context.noBackupFilesDir, "sessions").apply {
            if (!exists()) mkdirs()
        }

    fun getSessionDir(sessionId: String): File {
        return File(sessionsDir, sessionId).apply {
            if (!exists()) mkdirs()
        }
    }

    fun getSessionLogFile(sessionId: String): File {
        return File(getSessionDir(sessionId), "events.jsonl")
    }

    fun listSessions(): List<File> {
        val files = sessionsDir.listFiles() ?: return emptyList()
        return files.filter { it.isDirectory }.sortedByDescending { it.lastModified() }
    }

    @Synchronized
    suspend fun appendEvent(sessionId: String, envelope: EventEnvelope): Result<Long> = withContext(Dispatchers.IO) {
        val logFile = getSessionLogFile(sessionId)
        try {
            val line = envelope.toJsonString() + "\n"
            val bytes = line.toByteArray(Charsets.UTF_8)

            FileOutputStream(logFile, true).use { fos ->
                fos.write(bytes)
                fos.flush()
                // Force sync to non-volatile storage
                fos.fd.sync()
            }
            Result.success(envelope.seq)
        } catch (e: IOException) {
            Result.failure(e)
        }
    }

    suspend fun readSessionLog(sessionId: String): String = withContext(Dispatchers.IO) {
        val file = getSessionLogFile(sessionId)
        if (!file.exists()) "" else file.readText(Charsets.UTF_8)
    }
}
