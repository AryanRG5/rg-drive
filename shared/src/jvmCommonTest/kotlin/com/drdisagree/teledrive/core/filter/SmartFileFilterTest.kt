package com.drdisagree.teledrive.core.filter

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartFileFilterTest {

    private val root: File = Files.createTempDirectory("smart-filter-test").toFile()

    private fun file(path: String, bytes: ByteArray = byteArrayOf(1, 2, 3, 4)): File {
        val target = File(root, path)
        target.parentFile?.mkdirs()
        target.writeBytes(bytes)
        return target
    }

    private fun decision(
        path: String,
        bytes: ByteArray = byteArrayOf(1, 2, 3, 4),
        config: SmartFileFilter.Config = SmartFileFilter.Config()
    ) = SmartFileFilter.evaluate(file(path, bytes), config = config)

    private fun assertExcluded(
        path: String,
        reason: SmartFileFilter.Reason,
        bytes: ByteArray = byteArrayOf(1, 2, 3, 4),
        config: SmartFileFilter.Config = SmartFileFilter.Config()
    ) {
        val result = decision(path, bytes, config)
        assertTrue("$path should be excluded, was $result", result is SmartFileFilter.Decision.Exclude)
        assertEquals(reason, (result as SmartFileFilter.Decision.Exclude).reason)
    }

    private fun assertAllowed(
        path: String,
        bytes: ByteArray = byteArrayOf(1, 2, 3, 4),
        config: SmartFileFilter.Config = SmartFileFilter.Config()
    ): SmartFileFilter.Decision.Allow {
        val result = decision(path, bytes, config)
        assertTrue("$path should be allowed, was $result", result is SmartFileFilter.Decision.Allow)
        return result as SmartFileFilter.Decision.Allow
    }

    @Test
    fun `junk names and extensions are excluded`() {
        assertExcluded("Download/movie.mp4.crdownload", SmartFileFilter.Reason.TEMP)
        assertExcluded("Download/file.tmp", SmartFileFilter.Reason.TEMP)
        assertExcluded("Download/file.temp", SmartFileFilter.Reason.TEMP)
        assertExcluded("Download/file.cache", SmartFileFilter.Reason.TEMP)
        assertExcluded("Pictures/.nomedia", SmartFileFilter.Reason.SYSTEM)
        assertExcluded("Pictures/Thumbs.db", SmartFileFilter.Reason.SYSTEM)
        assertExcluded("Pictures/.DS_Store", SmartFileFilter.Reason.SYSTEM)
        assertExcluded("DCIM/.thumbnails/123.jpg", SmartFileFilter.Reason.THUMBNAIL)
        assertExcluded("app/cache/data.bin", SmartFileFilter.Reason.CACHE)
        assertExcluded("app/.cache/data.bin", SmartFileFilter.Reason.CACHE)
        assertExcluded("logs/app.log", SmartFileFilter.Reason.LOG)
        assertExcluded("empty.txt", SmartFileFilter.Reason.ZERO_BYTE, ByteArray(0))
    }

    @Test
    fun `whatsapp and telegram cache excluded but media preserved`() {
        val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())
        assertAllowed("WhatsApp/Media/WhatsApp Images/IMG-1.jpg", jpeg)
        assertAllowed("WhatsApp/Media/WhatsApp Documents/report.pdf", "%PDF-1.7".toByteArray())
        assertAllowed("Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Video/v.mp4",
            byteArrayOf(0, 0, 0, 24) + "ftypisom".toByteArray())
        assertExcluded("WhatsApp/Media/.thumbnails/thumb.jpg", SmartFileFilter.Reason.THUMBNAIL, jpeg)
        assertExcluded("Android/data/com.whatsapp/cache/blob.bin", SmartFileFilter.Reason.APP_CACHE)
        assertExcluded("GBWhatsApp/Media/.cache/x.bin", SmartFileFilter.Reason.APP_CACHE)
        assertExcluded("Telegram/.cache/photo.jpg", SmartFileFilter.Reason.APP_CACHE, jpeg)
        assertExcluded("WhatsApp/Databases/msgstore.db.crypt14", SmartFileFilter.Reason.APP_CACHE)
        assertAllowed("Telegram/Telegram Images/photo.jpg", jpeg)
    }

    @Test
    fun `real files with uncommon extensions are preserved`() {
        assertAllowed("Books/novel.epub", byteArrayOf(0x50, 0x4B, 0x03, 0x04))
        assertAllowed("Work/design.psd")
        assertAllowed("Work/notes", "hello".toByteArray())
    }

    @Test
    fun `fake pdf routes to other or is rejected per setting`() {
        val fake = "not a pdf".toByteArray()
        val allowed = assertAllowed("Documents/fake.pdf", fake)
        assertEquals("application/octet-stream", allowed.effectiveMime)
        assertEquals("fake.pdf.bin", allowed.routingName)
        assertTrue(allowed.mimeCorrected)

        assertExcluded(
            "Documents/fake2.pdf",
            SmartFileFilter.Reason.TYPE_MISMATCH,
            fake,
            SmartFileFilter.Config(
                mismatchAction = SmartFileFilter.MismatchAction.REJECT
            )
        )
        // A real PDF keeps its type.
        val real = assertAllowed("Documents/real.pdf", "%PDF-1.7 rest".toByteArray())
        assertEquals("application/pdf", real.effectiveMime)
    }

    @Test
    fun `custom blacklist and whitelist`() {
        val config = SmartFileFilter.Config(
            customBlacklist = setOf(".xyz", "Screenshots"),
            customWhitelist = setOf("keep.xyz")
        )
        assertExcluded("a/file.xyz", SmartFileFilter.Reason.BLACKLIST, config = config)
        assertExcluded("Pictures/Screenshots/s.png", SmartFileFilter.Reason.BLACKLIST,
            byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A), config)
        assertAllowed("a/keep.xyz", config = config)
    }

    @Test
    fun `disabled filter allows everything`() {
        assertAllowed(
            "cache/file.tmp",
            config = SmartFileFilter.Config(enabled = false)
        )
    }
}
