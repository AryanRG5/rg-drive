package com.aryanrg.rgguard.scanner

import android.content.Context
import android.net.Uri

data class SignatureRule(
    val id: String,
    val title: String,
    val severity: Int, // 1 low .. 5 critical
    val description: String,
    val strings: List<String>,
    val requireAll: Boolean = false
)

data class SignatureMatch(
    val ruleId: String,
    val title: String,
    val severity: Int,
    val description: String,
    val matchedStrings: List<String>,
    val firstOffset: Long
)

data class SignatureReport(
    val fileName: String,
    val sizeBytes: Long,
    val scannedBytes: Long,
    val matches: List<SignatureMatch>,
    val verdict: String
)

/**
 * YARA-like local signature scanning: curated string rules with
 * any/all conditions, matched against file bytes on-device.
 * This is NOT the YARA engine and not a malware database; a match is
 * evidence to review, never proof of malware, and nothing is deleted.
 */
object SignatureScanner {

    val rules: List<SignatureRule> = listOf(
        SignatureRule("dex_payload", "Embedded DEX payload", 3,
            "Contains Android DEX bytecode markers (normal in APKs, suspicious in documents/images)",
            listOf("dex\n035", "dex\n037", "dex\n038", "dex\n039")),
        SignatureRule("accessibility_abuse", "Accessibility service strings", 4,
            "References accessibility APIs often abused by spyware/banking trojans",
            listOf("AccessibilityService", "BIND_ACCESSIBILITY_SERVICE", "performGlobalAction")),
        SignatureRule("sms_intercept", "SMS interception strings", 4,
            "References SMS receive/read APIs",
            listOf("SMS_RECEIVED", "Telephony.Sms", "content://sms")),
        SignatureRule("device_admin", "Device-admin strings", 3,
            "References device-admin APIs that can lock/wipe or resist uninstall",
            listOf("DeviceAdminReceiver", "BIND_DEVICE_ADMIN", "lockNow")),
        SignatureRule("overlay_attack", "Overlay attack strings", 4,
            "References draw-over-other-apps APIs used in credential phishing overlays",
            listOf("SYSTEM_ALERT_WINDOW", "TYPE_APPLICATION_OVERLAY")),
        SignatureRule("root_exploit", "Root / privilege strings", 4,
            "References su binaries or root frameworks",
            listOf("/system/xbin/su", "/system/bin/su", "Superuser.apk", "magisk", "eu.chainfire.supersu")),
        SignatureRule("shell_exec", "Shell execution strings", 3,
            "References runtime shell execution",
            listOf("Runtime.exec", "/system/bin/sh", "ProcessBuilder")),
        SignatureRule("crypto_miner", "Crypto-miner strings", 4,
            "References known mining pools/protocols",
            listOf("stratum+tcp", "coinhive", "cryptonight", "xmrig")),
        SignatureRule("frida_hooking", "Hooking framework strings", 3,
            "References Frida/Xposed hooking (also used by legitimate mods — review, do not assume malware)",
            listOf("frida-agent", "de.robv.android.xposed", "XposedBridge")),
        SignatureRule("dynamic_code", "Dynamic code loading", 3,
            "Loads code at runtime (DexClassLoader), hiding behaviour from static review",
            listOf("DexClassLoader", "PathClassLoader", "loadDex")),
        SignatureRule("keylogging", "Keylogging indicators", 5,
            "Accessibility + text-change monitoring combination",
            listOf("onAccessibilityEvent", "TYPE_VIEW_TEXT_CHANGED"), requireAll = true),
        SignatureRule("screen_capture", "Screen capture strings", 4,
            "References MediaProjection screen recording",
            listOf("MediaProjectionManager", "createVirtualDisplay")),
        SignatureRule("elf_binary", "Embedded native ELF binary", 2,
            "Contains ELF executable header (normal for .so in APKs, suspicious elsewhere)",
            listOf("\u007FELF")),
        SignatureRule("packed_high_entropy_hint", "Packer strings", 3,
            "References known packers/protectors",
            listOf("libjiagu", "libsecexe", "DexHelper", "bangcle"))
    )

    private const val MAX_SCAN_BYTES = 64L * 1024 * 1024

    fun scanBytes(fileName: String, bytes: ByteArray): SignatureReport {
        // Latin-1 keeps a 1:1 byte-to-char mapping so offsets stay true.
        val text = String(bytes, Charsets.ISO_8859_1)
        val matches = mutableListOf<SignatureMatch>()
        for (rule in rules) {
            val found = rule.strings.filter { text.contains(it) }
            val hit = if (rule.requireAll) found.size == rule.strings.size else found.isNotEmpty()
            if (hit) {
                val offset = found.minOf { text.indexOf(it).toLong() }
                matches += SignatureMatch(rule.id, rule.title, rule.severity, rule.description, found, offset)
            }
        }
        val sorted = matches.sortedByDescending { it.severity }
        val verdict = when {
            sorted.any { it.severity >= 5 } -> "CRITICAL indicators — review carefully before installing/opening"
            sorted.any { it.severity >= 4 } -> "HIGH indicators — review the evidence below"
            sorted.isNotEmpty() -> "Some indicators found — often legitimate, review context"
            else -> "No signature indicators found (not a guarantee of safety)"
        }
        return SignatureReport(fileName, bytes.size.toLong(), bytes.size.toLong(), sorted, verdict)
    }

    fun scanUri(context: Context, uri: Uri, fileName: String): SignatureReport {
        val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(64 * 1024)
            var total = 0L
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                total += n
                if (total > MAX_SCAN_BYTES) break
                out.write(buf, 0, n)
            }
            out.toByteArray()
        } ?: throw IllegalArgumentException("Could not open the selected file")
        return scanBytes(fileName, bytes)
    }
}
