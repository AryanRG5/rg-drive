package com.aryanrg.rgguard.crash

import android.content.Context
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter

/**
 * Last-resort crash recorder. If anything still crashes, the stack trace
 * is written to app-private storage (crash.txt) so the exact cause can be
 * read on the next launch instead of guessing. It never swallows the
 * crash: after recording, the previous system handler runs as normal.
 * Nothing is uploaded anywhere.
 */
object CrashGuard {

    @Volatile private var installed = false

    fun install(context: Context) {
        if (installed) return
        installed = true
        val appContext = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                val trace = StringWriter().also { error.printStackTrace(PrintWriter(it)) }
                File(appContext.filesDir, "crash.txt").writeText(
                    "time=${System.currentTimeMillis()} thread=${thread.name}\n$trace"
                )
            } catch (_: Exception) {
                // Recording must never mask the original crash.
            }
            previous?.uncaughtException(thread, error)
        }
    }

    /** Last recorded crash trace, or null if the app never crashed. */
    fun lastCrash(context: Context): String? = try {
        File(context.filesDir, "crash.txt").takeIf { it.exists() }?.readText()
    } catch (_: Exception) {
        null
    }
}
