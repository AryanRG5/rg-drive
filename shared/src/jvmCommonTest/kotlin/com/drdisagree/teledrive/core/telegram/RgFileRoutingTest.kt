package com.drdisagree.teledrive.core.telegram

import org.junit.Assert.assertEquals
import org.junit.Test

class RgFileRoutingTest {

    @Test
    fun `exactly six topics in order`() {
        assertEquals(
            listOf("Photos", "Videos", "Audio", "Documents", "Archives", "Other Files"),
            RgFileRouting.TOPICS
        )
    }

    @Test
    fun `media documents and archives route by extension and mime`() {
        assertEquals("Photos", RgFileRouting.nameFor("a.HEIC", "application/octet-stream"))
        assertEquals("Photos", RgFileRouting.nameFor("noext", "image/png"))
        assertEquals("Videos", RgFileRouting.nameFor("a.mkv", "application/octet-stream"))
        assertEquals("Videos", RgFileRouting.nameFor("clip", "video/mp4"))
        assertEquals("Audio", RgFileRouting.nameFor("a.flac", "application/octet-stream"))
        assertEquals("Audio", RgFileRouting.nameFor("song", "audio/mpeg"))
        assertEquals("Documents", RgFileRouting.nameFor("a.docx", "application/zip"))
        assertEquals("Documents", RgFileRouting.nameFor("sheet", "application/vnd.ms-excel"))
        assertEquals("Documents", RgFileRouting.nameFor("notes.md", "text/markdown"))
        assertEquals("Archives", RgFileRouting.nameFor("backup.tar.gz", "application/gzip"))
        assertEquals("Archives", RgFileRouting.nameFor("backup", "application/x-7z-compressed"))
    }

    @Test
    fun `apk exe web and unknown go to other files`() {
        assertEquals("Other Files", RgFileRouting.nameFor("app.apk", "application/zip"))
        assertEquals("Other Files", RgFileRouting.nameFor("setup.exe", "application/octet-stream"))
        assertEquals("Other Files", RgFileRouting.nameFor("index.html", "text/html"))
        assertEquals("Other Files", RgFileRouting.nameFor("main.ts", "text/typescript"))
        assertEquals("Other Files", RgFileRouting.nameFor("data.json", "application/json"))
        assertEquals("Other Files", RgFileRouting.nameFor("mystery.xyz123", "application/octet-stream"))
        assertEquals("Other Files", RgFileRouting.nameFor("noext", ""))
    }

    @Test
    fun `ambiguous containers use specific mime`() {
        assertEquals("Videos", RgFileRouting.nameFor("a.ogg", "video/ogg"))
        assertEquals("Audio", RgFileRouting.nameFor("a.ogg", "audio/ogg"))
        assertEquals("Videos", RgFileRouting.nameFor("a.ts", "video/mp2t"))
    }

    @Test
    fun `legacy topics fold into other files`() {
        assertEquals("Other Files", RgFileRouting.canonicalTopicName("APK/EXE"))
        assertEquals("Other Files", RgFileRouting.canonicalTopicName("Web Files"))
        assertEquals("Other Files", RgFileRouting.canonicalTopicName("Others"))
        assertEquals("Photos", RgFileRouting.canonicalTopicName(" photos "))
    }
}
