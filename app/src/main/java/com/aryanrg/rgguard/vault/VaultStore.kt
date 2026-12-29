package com.aryanrg.rgguard.vault

import android.content.Context
import android.net.Uri
import com.aryanrg.rgguard.logs.CryptoStore
import org.json.JSONObject
import java.io.File

data class VaultEntry(
    val id: String,
    val name: String,
    val sizeBytes: Long,
    val addedMillis: Long
)

/**
 * Encrypted file vault. Files the user picks are encrypted with
 * AES-256-GCM (Android Keystore key, same CryptoStore as the log) into
 * app-private storage. Originals are never deleted by RG Guard.
 * Export decrypts to a location the user chooses. Deleting a vault
 * copy happens only on explicit user action.
 */
class VaultStore(private val context: Context) {
    private val dir = File(context.filesDir, "vault").apply { mkdirs() }
    private val indexFile = File(dir, "index.json")

    @Synchronized
    fun entries(): List<VaultEntry> {
        if (!indexFile.exists()) return emptyList()
        return try {
            val arr = org.json.JSONArray(indexFile.readText())
            (0 until arr.length()).map { i ->
                val j = arr.getJSONObject(i)
                VaultEntry(j.getString("id"), j.getString("name"), j.getLong("size"), j.getLong("added"))
            }.sortedByDescending { it.addedMillis }
        } catch (e: Exception) { emptyList() }
    }

    private fun saveIndex(entries: List<VaultEntry>) {
        val arr = org.json.JSONArray()
        entries.forEach { e ->
            arr.put(
                JSONObject().put("id", e.id).put("name", e.name)
                    .put("size", e.sizeBytes).put("added", e.addedMillis)
            )
        }
        indexFile.writeText(arr.toString())
    }

    @Synchronized
    fun add(uri: Uri, displayName: String): VaultEntry {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalArgumentException("Could not open the selected file")
        require(bytes.size <= MAX_BYTES) { "File too large for vault (max 50 MB)" }
        val id = System.currentTimeMillis().toString(36) + "_" + bytes.size
        File(dir, "$id.enc").writeBytes(CryptoStore.encrypt(bytes))
        val entry = VaultEntry(id, displayName, bytes.size.toLong(), System.currentTimeMillis())
        saveIndex(entries() + entry)
        return entry
    }

    @Synchronized
    fun export(entry: VaultEntry, destination: Uri) {
        val encrypted = File(dir, "${entry.id}.enc").readBytes()
        val plain = CryptoStore.decrypt(encrypted)
        context.contentResolver.openOutputStream(destination)?.use { it.write(plain) }
            ?: throw IllegalArgumentException("Could not open export destination")
    }

    @Synchronized
    fun delete(entry: VaultEntry) {
        File(dir, "${entry.id}.enc").delete()
        saveIndex(entries().filter { it.id != entry.id })
    }

    companion object { const val MAX_BYTES = 50 * 1024 * 1024 }
}
