package com.drdisagree.teledrive.core.security

import com.drdisagree.teledrive.core.crypto.CredentialCipher
import com.drdisagree.teledrive.core.files.AppStoragePaths
import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppPinStoreTest {

    private val root: File = Files.createTempDirectory("app-pin-test").toFile()

    private val paths = object : AppStoragePaths {
        override val filesDir: File = root
        override val cacheDir: File = root
        override val externalCacheDir: File? = null
        override val externalStorageRoot: File? = null
    }

    /** Reversing cipher: enough to prove the record on disk is not plain text. */
    private val cipher = object : CredentialCipher {
        override fun encrypt(plaintext: ByteArray): ByteArray = plaintext.reversedArray()
        override fun decrypt(ciphertext: ByteArray): ByteArray = ciphertext.reversedArray()
    }

    @Test
    fun `set verify change and clear`() {
        val store = AppPinStore(paths, cipher)
        assertFalse(store.isSet)
        assertEquals(
            AppPinStore.VerifyResult.NotSet,
            store.verify("1234".toCharArray())
        )

        assertTrue(store.setPin("1234".toCharArray()))
        assertTrue(store.isSet)
        assertEquals(4, store.state.value.length)
        assertEquals(AppPinStore.VerifyResult.Success, store.verify("1234".toCharArray()))
        assertEquals(AppPinStore.VerifyResult.Wrong, store.verify("9999".toCharArray()))

        // Stored record must not contain the PIN in plain text.
        val onDisk = File(root, "security/app-pin.bin").readBytes().decodeToString()
        assertFalse(onDisk.contains("1234"))

        assertTrue(store.setPin("654321".toCharArray()))
        assertEquals(6, store.state.value.length)
        assertEquals(AppPinStore.VerifyResult.Success, store.verify("654321".toCharArray()))

        store.clear()
        assertFalse(store.isSet)
    }

    @Test
    fun `invalid pins are refused`() {
        val store = AppPinStore(paths, cipher)
        assertFalse(store.setPin("123".toCharArray()))
        assertFalse(store.setPin("12345".toCharArray()))
        assertFalse(store.setPin("12a4".toCharArray()))
        assertFalse(store.isSet)
    }
}
