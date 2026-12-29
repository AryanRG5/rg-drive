package com.aryanrg.rgguard.logs

import android.content.Context
import com.aryanrg.rgguard.model.LogEvent
import org.json.JSONObject
import java.io.File

/**
 * Encrypted, append-only security event log in app-private storage.
 * Whole file is re-encrypted on each append (log is small; capped at
 * [MAX_EVENTS] newest events). No telemetry, no upload, ever.
 */
class EventLogStore(context: Context) {
    private val file = File(context.filesDir, "rg_guard_events.enc")

    @Synchronized
    fun append(type: String, message: String) {
        // Logging must never crash the app (Keystore/disk failures are
        // swallowed here; the security feature itself keeps working).
        try {
            val events = (readAll() + LogEvent(System.currentTimeMillis(), type, message))
                .takeLast(MAX_EVENTS)
            writeAll(events)
        } catch (_: Exception) {
        }
    }

    @Synchronized
    fun readAll(): List<LogEvent> {
        if (!file.exists() || file.length() == 0L) return emptyList()
        return try {
            val plain = CryptoStore.decrypt(file.readBytes()).decodeToString()
            plain.lineSequence().filter { it.isNotBlank() }.map { line ->
                val json = JSONObject(line)
                LogEvent(json.getLong("t"), json.getString("type"), json.getString("msg"))
            }.toList()
        } catch (e: Exception) {
            emptyList()
        }
    }

    @Synchronized
    fun clear() {
        if (file.exists()) file.delete()
    }

    private fun writeAll(events: List<LogEvent>) {
        val text = events.joinToString("\n") { event ->
            JSONObject()
                .put("t", event.timeMillis)
                .put("type", event.type)
                .put("msg", event.message)
                .toString()
        }
        file.writeBytes(CryptoStore.encrypt(text.encodeToByteArray()))
    }

    companion object {
        const val MAX_EVENTS = 500
    }
}
