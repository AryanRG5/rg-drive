package com.aryanrg.rgguard.device

import android.app.KeyguardManager
import android.content.Context
import android.os.Build
import android.provider.Settings
import com.aryanrg.rgguard.model.CheckStatus
import com.aryanrg.rgguard.model.DeviceCheck
import java.io.File
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Device-level posture checks using only public Android APIs.
 * Honest limits: a normal app cannot prove bootloader/verified-boot state
 * with certainty; where Android does not expose a fact, we say so (INFO)
 * instead of guessing.
 */
class DeviceSecurity(private val context: Context) {

    fun checks(): List<DeviceCheck> = listOf(
        ::rootCheck, ::developerOptionsCheck, ::usbDebuggingCheck,
        ::screenLockCheck, ::securityPatchCheck, ::androidVersionCheck,
        ::verifiedBootInfo
    ).map { check ->
        // One failing check reports INFO; it never crashes the scan.
        runCatching { check() }.getOrElse {
            DeviceCheck("Device check", "This check could not run on this device.", CheckStatus.INFO)
        }
    }

    private fun rootCheck(): DeviceCheck {
        val suPaths = listOf(
            "/system/bin/su", "/system/xbin/su", "/sbin/su", "/vendor/bin/su",
            "/data/local/xbin/su", "/data/local/bin/su", "/system/sd/xbin/su"
        )
        val suFound = suPaths.any { File(it).exists() }
        val testKeys = Build.TAGS?.contains("test-keys") == true
        return if (suFound || testKeys) {
            DeviceCheck(
                "Root indicators",
                "Possible root signs found (su binary: $suFound, test-keys build: $testKeys). " +
                    "Rooted devices bypass many Android protections.",
                CheckStatus.WARN
            )
        } else {
            DeviceCheck(
                "Root indicators",
                "No su binary or test-keys build detected. (Detection only — a hidden root can evade this.)",
                CheckStatus.PASS
            )
        }
    }

    private fun developerOptionsCheck(): DeviceCheck {
        val on = Settings.Global.getInt(
            context.contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0
        ) == 1
        return DeviceCheck(
            "Developer options",
            if (on) "Developer options are ON. Turn them off if you are not developing."
            else "Developer options are off.",
            if (on) CheckStatus.WARN else CheckStatus.PASS
        )
    }

    private fun usbDebuggingCheck(): DeviceCheck {
        val on = Settings.Global.getInt(context.contentResolver, Settings.Global.ADB_ENABLED, 0) == 1
        return DeviceCheck(
            "USB debugging (ADB)",
            if (on) "USB debugging is ON. Anyone with your unlocked phone + cable could access data."
            else "USB debugging is off.",
            if (on) CheckStatus.WARN else CheckStatus.PASS
        )
    }

    private fun screenLockCheck(): DeviceCheck {
        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        val secure = km.isDeviceSecure
        return DeviceCheck(
            "Screen lock",
            if (secure) "A PIN/pattern/password/biometric lock is set."
            else "No secure screen lock. Set a PIN or fingerprint in Settings.",
            if (secure) CheckStatus.PASS else CheckStatus.WARN
        )
    }

    private fun securityPatchCheck(): DeviceCheck {
        val patch = Build.VERSION.SECURITY_PATCH ?: return DeviceCheck(
            "Security patch", "Patch level not reported by this device.", CheckStatus.INFO
        )
        val ageDays = try {
            ChronoUnit.DAYS.between(LocalDate.parse(patch), LocalDate.now())
        } catch (e: Exception) {
            -1L
        }
        return when {
            ageDays < 0 -> DeviceCheck("Security patch", "Patch level: $patch", CheckStatus.INFO)
            ageDays <= 120 -> DeviceCheck(
                "Security patch", "Patch level $patch (${ageDays} days old) — reasonably current.",
                CheckStatus.PASS
            )
            else -> DeviceCheck(
                "Security patch",
                "Patch level $patch is ${ageDays} days old. Check Settings > Software update.",
                CheckStatus.WARN
            )
        }
    }

    private fun androidVersionCheck(): DeviceCheck = DeviceCheck(
        "Android version",
        "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) on ${Build.MANUFACTURER} ${Build.MODEL}.",
        CheckStatus.INFO
    )

    private fun verifiedBootInfo(): DeviceCheck {
        val state = try {
            val clazz = Class.forName("android.os.SystemProperties")
            val get = clazz.getMethod("get", String::class.java, String::class.java)
            get.invoke(null, "ro.boot.verifiedbootstate", "") as String
        } catch (e: Exception) {
            ""
        }
        return if (state.isNotBlank()) {
            DeviceCheck(
                "Verified Boot",
                "Boot state reported by system: $state " +
                    if (state == "green") "(locked, verified)." else "(not green — bootloader may be unlocked).",
                if (state == "green") CheckStatus.PASS else CheckStatus.WARN
            )
        } else {
            DeviceCheck(
                "Verified Boot",
                "Android does not expose verified-boot state to normal apps on this device. " +
                    "Keep Play Protect on and do not unlock the bootloader.",
                CheckStatus.INFO
            )
        }
    }
}
