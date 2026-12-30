package com.rg.wallpaperswitcher

import android.content.Context
import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Optional 4-6 digit PIN lock, as an alternative to fingerprint/device PIN.
 * Only a salted SHA-256 hash is stored (private SharedPreferences); the PIN
 * itself is never saved or logged.
 */
object PinLock {
    private const val PREFS = "rg_pin"
    private const val KEY_SALT = "salt"
    private const val KEY_HASH = "hash"

    private fun prefs(c: Context) =
        c.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isSet(c: Context): Boolean = prefs(c).getString(KEY_HASH, null) != null

    fun isValidFormat(pin: String): Boolean = pin.length in 4..6 && pin.all { it.isDigit() }

    fun set(c: Context, pin: String): Boolean {
        if (!isValidFormat(pin)) return false
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        prefs(c).edit()
            .putString(KEY_SALT, Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString(KEY_HASH, Base64.encodeToString(hash(salt, pin), Base64.NO_WRAP))
            .apply()
        return true
    }

    fun verify(c: Context, pin: String): Boolean {
        val p = prefs(c)
        val saltB64 = p.getString(KEY_SALT, null) ?: return false
        val hashB64 = p.getString(KEY_HASH, null) ?: return false
        val salt = runCatching { Base64.decode(saltB64, Base64.NO_WRAP) }.getOrNull() ?: return false
        val expected = runCatching { Base64.decode(hashB64, Base64.NO_WRAP) }.getOrNull() ?: return false
        return MessageDigest.isEqual(expected, hash(salt, pin))
    }

    fun remove(c: Context) {
        prefs(c).edit().remove(KEY_SALT).remove(KEY_HASH).apply()
    }

    private fun hash(salt: ByteArray, pin: String): ByteArray =
        MessageDigest.getInstance("SHA-256").apply {
            update(salt)
            update(pin.toByteArray(Charsets.UTF_8))
        }.digest()
}
