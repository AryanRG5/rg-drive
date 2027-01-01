package com.drdisagree.teledrive.core.transfer

import java.io.File

/**
 * H Drive: a video that is still being recorded or downloaded must never be
 * accepted as backed up. Uploading it mid-write lands a partial, corrupt copy
 * on Telegram, and the retry then adds a second copy next to it.
 *
 * The guard snapshots size + modified time before the upload and compares
 * after it. Any change means the uploaded bytes are not the final file.
 */
object UploadIntegrityGuard {

    data class Snapshot(val sizeBytes: Long, val modifiedAt: Long)

    fun snapshot(file: File): Snapshot = Snapshot(file.length(), file.lastModified())

    /** True when the file changed while it was uploading. */
    fun changedDuringUpload(before: Snapshot, file: File): Boolean =
        snapshot(file) != before

    /**
     * True when the file was touched so recently that it may still be written
     * (camera recording, screen recording, an app download finishing).
     */
    fun stillBeingWritten(file: File, nowMs: Long = System.currentTimeMillis()): Boolean {
        val modifiedAt = file.lastModified()
        return modifiedAt > 0 && nowMs - modifiedAt in 0 until SETTLE_MS
    }

    /** A split scratch part is only sent when it holds every expected byte. */
    fun partIsComplete(scratch: File, expectedPlainSize: Long, encrypted: Boolean): Boolean =
        if (encrypted) scratch.length() > expectedPlainSize else scratch.length() == expectedPlainSize

    const val SETTLE_MS = 15_000L
}
