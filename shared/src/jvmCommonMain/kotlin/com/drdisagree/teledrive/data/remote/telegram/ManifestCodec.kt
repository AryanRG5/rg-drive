package com.drdisagree.teledrive.data.remote.telegram

import com.drdisagree.teledrive.core.crypto.KeyRing
import com.drdisagree.teledrive.core.telegram.RgFileRouting
import kotlin.io.encoding.Base64
import com.drdisagree.teledrive.core.crypto.CryptoKeys
import com.drdisagree.teledrive.core.crypto.StreamCrypto
import com.drdisagree.teledrive.core.crypto.WrappedKeyRepository
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/**
 * Captions are "td1:" plus JSON, or "tde1:" plus base64 AES-GCM of it, so a leak reveals nothing
 * about encrypted files.
 */
class ManifestCodec(
    private val streamCrypto: StreamCrypto,
    private val wrappedKeyRepository: WrappedKeyRepository
) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
    }

    /**
     * [chatId]: o disco onde a legenda fica. Num disco com chave do TeleDrive 1.8 (restaurada de
     * «#drivekey») a legenda sai em «tdk1:» com essa chave, como no PC e no TeleDrive 1.8.
     */
    fun encode(manifest: RemoteFileManifest, encrypt: Boolean, chatId: Long? = null, keepManifest: Boolean = false): String {
        val fields = json.encodeToJsonElement(RemoteFileManifest.serializer(), manifest).jsonObject
        val payload = json.encodeToString(
            JsonObject.serializer(),
            ExtraFields.appendTo(fields, manifest.extra)
        )
        val driveKey = if (encrypt) KeyRing.teleDriveDiskKey(chatId) else null
        return if (driveKey != null) {
            PREFIX_DRIVE_KEY + Base64.encode(
                streamCrypto.encryptBytes(driveKey, payload.toByteArray(Charsets.UTF_8))
            )
        } else if (encrypt) {
            val key = wrappedKeyRepository.getOrCreate(CryptoKeys.CONTENT)
            PREFIX_ENCRYPTED + Base64.encode(
                streamCrypto.encryptBytes(key, payload.toByteArray(Charsets.UTF_8))
            )
        } else if (keepManifest) {
            // Sirf split parts: dobara jorne ke liye manifest zaroori hai.
            PREFIX_PLAIN + payload
        } else {
            // H Drive: saaf caption — category emoji, folder path, date. Koi code text nahi.
            val category = RgFileRouting.nameFor(manifest.name, manifest.mimeType)
            val folder = manifest.folderPath.ifEmpty { category }
            val date = java.time.Instant.ofEpochMilli(manifest.createdAt)
                .atZone(java.time.ZoneId.of("Asia/Karachi"))
                .format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd"))
            RgFileRouting.emojiFor(category) + " " + category +
                " | 📁 Folder: " + folder + " | 📅 Date: " + date + " | #hdrive"
        }
    }

    fun decode(caption: String): RemoteFileManifest? = runCatching {
        when {
            caption.contains(PREFIX_PLAIN) -> parse(caption.substringAfter(PREFIX_PLAIN).trim())

            caption.startsWith(PREFIX_ENCRYPTED) || caption.startsWith(PREFIX_DRIVE_KEY) -> {
                // «tdk1:» (TeleDrive 1.8) é o mesmo selo com a chave própria do disco:
                // experimenta-se a TeleDrive primeiro e depois as outras chaves do chaveiro.
                val sealed = Base64.decode(caption.substringAfter(':'))
                val first = wrappedKeyRepository.get(CryptoKeys.CONTENT) ?: KeyRing.primary() ?: return null
                val plaintext = KeyRing.withKeys(first, null) { streamCrypto.decryptBytes(it, sealed) }
                parse(String(plaintext, Charsets.UTF_8))
            }

            else -> null
        }
    }.getOrNull()

    private fun parse(payload: String): RemoteFileManifest {
        val fields = json.parseToJsonElement(payload).jsonObject
        return json.decodeFromJsonElement(RemoteFileManifest.serializer(), fields).copy(
            extra = ExtraFields.unknownIn(fields, RemoteFileManifest.serializer().descriptor)
        )
    }

    fun isEncryptedManifest(caption: String): Boolean =
        caption.startsWith(PREFIX_ENCRYPTED) || caption.startsWith(PREFIX_DRIVE_KEY)

    /** Cifrada e nenhuma chave deste aparelho a abre (TeleDrive, Teldra do disco, antigas). */
    fun isLocked(caption: String): Boolean =
        isEncryptedManifest(caption) && decode(caption) == null

    companion object {
        private const val PREFIX_PLAIN = "td1:"
        private const val PREFIX_ENCRYPTED = "tde1:"
        /** TeleDrive 1.8: legenda selada com a chave própria do disco. */
        private const val PREFIX_DRIVE_KEY = "tdk1:"
    }
}
