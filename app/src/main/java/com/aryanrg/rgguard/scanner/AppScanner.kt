package com.aryanrg.rgguard.scanner

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import android.view.accessibility.AccessibilityManager
import com.aryanrg.rgguard.model.AppRisk

/**
 * Reads installed packages and builds evidence-based risk entries.
 * Read-only: this class never modifies, disables or removes anything.
 */
class AppScanner(private val context: Context) {

    fun scan(): List<AppRisk> {
        val pm = context.packageManager
        val accessibilityPackages = enabledAccessibilityPackages()
        val adminPackages = activeDeviceAdminPackages()

        val flags = PackageManager.GET_PERMISSIONS
        val packages: List<PackageInfo> = try {
            if (Build.VERSION.SDK_INT >= 33) {
                pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(flags.toLong()))
            } else {
                @Suppress("DEPRECATION") pm.getInstalledPackages(flags)
            }
        } catch (_: Exception) {
            // PackageManager failure must not crash the app on open.
            emptyList()
        }

        return packages.mapNotNull { info ->
          try {
            val appInfo = info.applicationInfo ?: return@mapNotNull null
            val pkg = info.packageName
            if (pkg == context.packageName) return@mapNotNull null

            val requested = info.requestedPermissions?.toSet().orEmpty()
            val granted = grantedPermissions(info)
            val installer = installerOf(pm, pkg)
            val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            val debuggable = (appInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
            val hasAccessibility = pkg in accessibilityPackages
            val isAdmin = pkg in adminPackages

            val result = RiskScorer.score(
                RiskScorer.Signals(
                    grantedPermissions = granted,
                    requestedPermissions = requested,
                    hasEnabledAccessibility = hasAccessibility,
                    isActiveDeviceAdmin = isAdmin,
                    installer = installer,
                    isSystemApp = isSystem,
                    isDebuggable = debuggable
                )
            )

            AppRisk(
                packageName = pkg,
                label = runCatching { pm.getApplicationLabel(appInfo).toString() }.getOrDefault(pkg),
                versionName = info.versionName ?: "?",
                isSystemApp = isSystem,
                installer = installer,
                score = result.score,
                reasons = result.reasons,
                grantedDangerous = granted.filter { it in RiskScorer.permissionWeights }
                    .map { it.substringAfterLast('.') }.sorted(),
                hasAccessibility = hasAccessibility,
                isDeviceAdmin = isAdmin,
                firstInstallTime = info.firstInstallTime,
                lastUpdateTime = info.lastUpdateTime
            )
          } catch (_: Exception) {
            null // one bad package must not kill the whole scan
          }
        }.sortedWith(compareByDescending<AppRisk> { it.score }.thenBy { it.label.lowercase() })
    }

    private fun grantedPermissions(info: PackageInfo): Set<String> {
        val requested = info.requestedPermissions ?: return emptySet()
        val flags = info.requestedPermissionsFlags ?: return emptySet()
        val granted = mutableSetOf<String>()
        for (i in requested.indices) {
            if (i < flags.size &&
                (flags[i] and PackageInfo.REQUESTED_PERMISSION_GRANTED) != 0
            ) granted += requested[i]
        }
        return granted
    }

    private fun installerOf(pm: PackageManager, pkg: String): String? = try {
        if (Build.VERSION.SDK_INT >= 30) {
            pm.getInstallSourceInfo(pkg).installingPackageName
        } else {
            @Suppress("DEPRECATION") pm.getInstallerPackageName(pkg)
        }
    } catch (e: Exception) {
        null
    }

    private fun enabledAccessibilityPackages(): Set<String> = try {
        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
        am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            .map { it.resolveInfo.serviceInfo.packageName }.toSet()
    } catch (e: Exception) {
        emptySet()
    }

    private fun activeDeviceAdminPackages(): Set<String> = try {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        dpm.activeAdmins?.map { it.packageName }?.toSet().orEmpty()
    } catch (e: Exception) {
        emptySet()
    }
}
