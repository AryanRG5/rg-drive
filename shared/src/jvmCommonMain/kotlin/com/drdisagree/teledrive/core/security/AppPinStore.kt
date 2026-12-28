package com.drdisagree.teledrive.core.security

import com.drdisagree.teledrive.core.crypto.CredentialCipher
import com.drdisagree.teledrive.core.crypto.PassphraseKdf
import com.drdisagree.teledrive.core.files.AppStoragePaths
import java.io.File
import java.security.MessageDigest
import java.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * RG Drive app PIN (4 or 6 digits), an alternative to fingerprint / device credential
 * on the lock screen.
 *
 * Only a salted PBKDF2-HmacSHA256 hash is kept (see [PassphraseKdf]); the record itself
 * is additionally encrypted with [CredentialCipher] (Android Keystore on the phone)
 * before it touches disk. The PIN is never logged and never stored in plain text.
 *
 * Recovery: there is no PIN recovery code. A forgotten PIN is reset by proving device
 * ownership (fingerprint / screen lock) on the lock screen, which clears the PIN.
 * If the device has no screen lock at all, that gate falls through (the same behaviour
 * the fingerprint app lock already had), so a PIN alone is not a substitute for a
 * device lock.
 */
class AppPinStore(
    storagePaths: AppStoragePaths,
    private val credentialCipher: CredentialCipher
) {

    data class PinState(val isSet: Boolean = false, val length: Int = 0)

    sealed interface VerifyResult {
        data object Success : VerifyResult
        data object Wrong : VerifyResult
        data object NotSet : VerifyResult

        /** Too many wrong tries; retry after [retryAfterMs]. */
        data class LockedOut(val retryAfterMs: Long) : VerifyResult

        /** The stored record could not be decrypted (e.g. Keystore key invalidated). */
        data object Unreadable : VerifyResult
    }

    @Serializable
    private data class PinRecord(
        val version: Int = 1,
        val length: Int,
        val saltB64: String,
        val hashB64: String,
        val iterations: Int,
        val failedAttempts: Int = 0,
        val lockedUntilMs: Long = 0
    )

    private val file = File(storagePaths.filesDir, "security/app-pin.bin")
    private val kdf = PassphraseKdf()
    private val json = Json { ignoreUnknownKeys = true }

    private val _state = MutableStateFlow(readState())
    val state: StateFlow<PinState> = _state.asStateFlow()

    val isSet: Boolean get() = _state.value.isSet

    /** Sets (or replaces) the PIN. Caller must have authorised a replace. */
    @Synchronized
    fun setPin(pin: CharArray): Boolean {
        if (!isValidPin(pin)) return false
        val salt = kdf.newSalt()
        val hash = kdf.deriveKey(pin, salt)
        val record = PinRecord(
            length = pin.size,
            saltB64 = Base64.getEncoder().encodeToString(salt),
            hashB64 = Base64.getEncoder().encodeToString(hash),
            iterations = PassphraseKdf.ITERATIONS
        )
        hash.fill(0)
        val ok = writeRecord(record)
        if (ok) _state.value = PinState(isSet = true, length = pin.size)
        return ok
    }

    @Synchronized
    fun verify(pin: CharArray): VerifyResult {
        if (!file.exists()) return VerifyResult.NotSet
        val record = readRecord() ?: return VerifyResult.Unreadable
        val now = System.currentTimeMillis()
        if (now < record.lockedUntilMs) {
            return VerifyResult.LockedOut(record.lockedUntilMs - now)
        }
        if (pin.size != record.length || !pin.all { it.isDigit() }) {
            return registerFailure(record, now)
        }
        val salt = runCatching { Base64.getDecoder().decode(record.saltB64) }.getOrNull()
            ?: return VerifyResult.Unreadable
        val expected = runCatching { Base64.getDecoder().decode(record.hashB64) }.getOrNull()
            ?: return VerifyResult.Unreadable
        val actual = kdf.deriveKey(pin, salt, record.iterations)
        val matches = MessageDigest.isEqual(expected, actual)
        actual.fill(0)
        expected.fill(0)
        return if (matches) {
            if (record.failedAttempts != 0 || record.lockedUntilMs != 0L) {
                writeRecord(record.copy(failedAttempts = 0, lockedUntilMs = 0))
            }
            VerifyResult.Success
        } else {
            registerFailure(record, now)
        }
    }

    /** Removes the PIN. Caller must have authorised this (current PIN or device owner). */
    @Synchronized
    fun clear() {
        runCatching { file.delete() }
        runCatching { File(file.path + ".tmp").delete() }
        _state.value = PinState()
    }

    private fun registerFailure(record: PinRecord, now: Long): VerifyResult {
        val failures = record.failedAttempts + 1
        val lockMs = when {
            failures < FREE_ATTEMPTS -> 0L
            else -> minOf(
                MAX_LOCK_MS,
                BASE_LOCK_MS shl minOf(failures - FREE_ATTEMPTS, 4)
            )
        }
        writeRecord(
            record.copy(
                failedAttempts = failures,
                lockedUntilMs = if (lockMs > 0) now + lockMs else 0
            )
        )
        return if (lockMs > 0) VerifyResult.LockedOut(lockMs) else VerifyResult.Wrong
    }

    private fun readState(): PinState {
        if (!file.exists()) return PinState()
        val record = readRecord()
        // A record that no longer decrypts still counts as "set": the lock screen then
        // offers fingerprint recovery instead of silently dropping the PIN.
        return PinState(isSet = true, length = record?.length ?: DEFAULT_LENGTH)
    }

    private fun readRecord(): PinRecord? = runCatching {
        val plain = credentialCipher.decrypt(file.readBytes())
        try {
            json.decodeFromString(PinRecord.serializer(), plain.decodeToString())
        } finally {
            plain.fill(0)
        }
    }.getOrNull()

    private fun writeRecord(record: PinRecord): Boolean = runCatching {
        file.parentFile?.mkdirs()
        val plain = json.encodeToString(PinRecord.serializer(), record).encodeToByteArray()
        val encrypted = try {
            credentialCipher.encrypt(plain)
        } finally {
            plain.fill(0)
        }
        val tmp = File(file.path + ".tmp")
        tmp.writeBytes(encrypted)
        if (!tmp.renameTo(file)) {
            file.delete()
            check(tmp.renameTo(file)) { "PIN record could not be saved" }
        }
        true
    }.getOrDefault(false)

    companion object {
        const val DEFAULT_LENGTH = 4
        private const val FREE_ATTEMPTS = 5
        private const val BASE_LOCK_MS = 30_000L
        private const val MAX_LOCK_MS = 5 * 60_000L

        fun isValidPin(pin: CharArray): Boolean =
            (pin.size == 4 || pin.size == 6) && pin.all { it.isDigit() }
    }
}
