package com.drdisagree.teledrive.core.transfer

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UploadIntegrityGuardTest {

    private fun tempFile(bytes: ByteArray, modifiedAt: Long): File =
        File.createTempFile("hdrive-guard", ".mp4").apply {
            writeBytes(bytes)
            setLastModified(modifiedAt)
            deleteOnExit()
        }

    @Test
    fun `unchanged file passes`() {
        val file = tempFile(ByteArray(100), 1_000_000L)
        val snapshot = UploadIntegrityGuard.snapshot(file)
        assertFalse(UploadIntegrityGuard.changedDuringUpload(snapshot, file))
    }

    @Test
    fun `file growing during upload is caught`() {
        val file = tempFile(ByteArray(100), 1_000_000L)
        val snapshot = UploadIntegrityGuard.snapshot(file)
        file.appendBytes(ByteArray(50))
        assertTrue(UploadIntegrityGuard.changedDuringUpload(snapshot, file))
    }

    @Test
    fun `recently modified file is still being written`() {
        val now = System.currentTimeMillis()
        assertTrue(UploadIntegrityGuard.stillBeingWritten(tempFile(ByteArray(1), now), now))
        assertFalse(
            UploadIntegrityGuard.stillBeingWritten(
                tempFile(ByteArray(1), now - UploadIntegrityGuard.SETTLE_MS - 1), now
            )
        )
    }

    @Test
    fun `short split part is incomplete`() {
        val scratch = tempFile(ByteArray(90), 1_000_000L)
        assertFalse(UploadIntegrityGuard.partIsComplete(scratch, 100, encrypted = false))
        assertTrue(UploadIntegrityGuard.partIsComplete(scratch, 90, encrypted = false))
    }
}
