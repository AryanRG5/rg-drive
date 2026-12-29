package com.aryanrg.rgguard.scanner

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import java.io.File
import java.security.MessageDigest

data class ApkReport(
    val fileName: String,
    val packageName: String,
    val label: String,
    val versionName: String,
    val sizeBytes: Long,
    val sha256: String,
    val signerSha256: String?,
    val score: Int,
    val reasons: List<String>,
    val requestedPermissions: List<String>,
    val alreadyInstalled: Boolean,
    val installedVersionName: String?,
    val sameSignerAsInstalled: Boolean?
)

/**
 * Static analysis of an APK file the user picks. Read-only: the file is
 * copied to private cache, parsed with PackageManager, hashed, and
 * scored with the same evidence rules as installed apps. RG Guard never
 * installs, deletes or modifies the picked file. A modified APK is not
 * called malware; capabilities and signer facts are shown for judgement.
 */
object ApkAnalyzer {

    fun analyze(context: Context, uri: Uri): ApkReport {
        val cacheFile = File(context.cacheDir, "picked_${System.currentTimeMillis()}.apk")
        var size = 0L
        val digest = MessageDigest.getInstance("SHA-256")
        context.contentResolver.openInputStream(uri)?.use { input ->
            cacheFile.outputStream().use { output ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    output.write(buf, 0, n)
                    digest.update(buf, 0, n)
                    size += n
                }
            }
        } ?: throw IllegalArgumentException("Could not open the selected file")
        val sha256 = digest.digest().joinToString("") { "%02x".format(it) }

        try {
            val pm = context.packageManager
            val flags = PackageManager.GET_PERMISSIONS or
                if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES
                else PackageManager.GET_SIGNATURES
            val info: PackageInfo = if (Build.VERSION.SDK_INT >= 33) {
                pm.getPackageArchiveInfo(cacheFile.absolutePath, PackageManager.PackageInfoFlags.of(flags.toLong()))
            } else {
                @Suppress("DEPRECATION") pm.getPackageArchiveInfo(cacheFile.absolutePath, flags)
            } ?: throw IllegalArgumentException("Not a readable Android APK file")

            val appInfo = info.applicationInfo
            if (appInfo != null) {
                appInfo.sourceDir = cacheFile.absolutePath
                appInfo.publicSourceDir = cacheFile.absolutePath
            }
            val label = appInfo?.let { pm.getApplicationLabel(it).toString() } ?: info.packageName
            val requested = info.requestedPermissions?.toSet().orEmpty()
            val debuggable = appInfo != null &&
                (appInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0

            // Archive analysis: nothing is granted yet, so score declared
            // capabilities only (requested sensitive permissions + flags).
            val result = RiskScorer.score(
                RiskScorer.Signals(
                    grantedPermissions = emptySet(),
                    requestedPermissions = requested,
                    hasEnabledAccessibility = false,
                    isActiveDeviceAdmin = false,
                    installer = null,
                    isSystemApp = false,
                    isDebuggable = debuggable
                )
            )
            val reasons = result.reasons.toMutableList()
            if ("android.permission.BIND_ACCESSIBILITY_SERVICE" in requested) {
                reasons += "Declares an accessibility service (review before installing)"
            }
            if ("android.permission.BIND_DEVICE_ADMIN" in requested) {
                reasons += "Declares a device-admin receiver (review before installing)"
            }

            val signer = signerHash(info)
            var installedVersion: String? = null
            var sameSigner: Boolean? = null
            try {
                val installed = if (Build.VERSION.SDK_INT >= 33) {
                    pm.getPackageInfo(info.packageName, PackageManager.PackageInfoFlags.of(flags.toLong()))
                } else {
                    @Suppress("DEPRECATION") pm.getPackageInfo(info.packageName, flags)
                }
                installedVersion = installed.versionName
                val installedSigner = signerHash(installed)
                sameSigner = signer != null && installedSigner != null && signer == installedSigner
                if (sameSigner == false) {
                    reasons += "Signer differs from the installed app with this package name (modified/re-signed build)"
                }
            } catch (e: PackageManager.NameNotFoundException) {
                // not installed
            }

            return ApkReport(
                fileName = cacheFile.name,
                packageName = info.packageName,
                label = label,
                versionName = info.versionName ?: "?",
                sizeBytes = size,
                sha256 = sha256,
                signerSha256 = signer,
                score = result.score,
                reasons = reasons,
                requestedPermissions = requested.sorted(),
                alreadyInstalled = installedVersion != null,
                installedVersionName = installedVersion,
                sameSignerAsInstalled = sameSigner
            )
        } finally {
            cacheFile.delete()
        }
    }

    private fun signerHash(info: PackageInfo): String? = try {
        val certs: List<ByteArray> = if (Build.VERSION.SDK_INT >= 28) {
            val signing = info.signingInfo
            when {
                signing == null -> emptyList()
                signing.hasMultipleSigners() -> signing.apkContentsSigners.map { it.toByteArray() }
                else -> signing.signingCertificateHistory.map { it.toByteArray() }
            }
        } else {
            @Suppress("DEPRECATION")
            info.signatures?.map { it.toByteArray() }.orEmpty()
        }
        certs.firstOrNull()?.let { bytes ->
            MessageDigest.getInstance("SHA-256").digest(bytes)
                .joinToString("") { "%02x".format(it) }
        }
    } catch (e: Exception) {
        null
    }
}
