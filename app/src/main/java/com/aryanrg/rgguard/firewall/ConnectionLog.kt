package com.aryanrg.rgguard.firewall

import android.content.Context
import org.json.JSONObject
import java.io.File

data class ConnectionEntry(
    val timeMillis: Long,
    val appLabel: String,
    val packageName: String,
    val host: String,
    val protocol: String,
    val blocked: Boolean,
    val reason: String
)

/**
 * Capped on-device network connection log (newest [MAX] entries).
 * Stored only in app-private storage; user can clear it any time.
 * Writes are throttled by the VPN service; identical repeats within a
 * minute are collapsed by the caller.
 */
class ConnectionLog(context: Context) {
    private val file = File(context.filesDir, "rg_guard_connections.jsonl")

    @Synchronized
    fun append(entry: ConnectionEntry) {
        val all = (readAll() + entry).takeLast(MAX)
        file.writeText(all.joinToString("\n") { e ->
            JSONObject().put("t", e.timeMillis).put("app", e.appLabel)
                .put("pkg", e.packageName).put("host", e.host)
                .put("proto", e.protocol).put("blocked", e.blocked)
                .put("reason", e.reason).toString()
        })
    }

    @Synchronized
    fun readAll(): List<ConnectionEntry> {
        if (!file.exists()) return emptyList()
        return try {
            file.readLines().filter { it.isNotBlank() }.map { line ->
                val j = JSONObject(line)
                ConnectionEntry(
                    j.getLong("t"), j.optString("app"), j.optString("pkg"),
                    j.optString("host"), j.optString("proto"),
                    j.optBoolean("blocked"), j.optString("reason")
                )
            }
        } catch (e: Exception) { emptyList() }
    }

    @Synchronized
    fun clear() { if (file.exists()) file.delete() }

    companion object { const val MAX = 1000 }
}
