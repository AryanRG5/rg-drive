package com.aryanrg.rgguard.model

/** Risk band derived from the 0-100 score. Evidence-based, never a malware verdict. */
enum class RiskLevel { LOW, MEDIUM, HIGH, CRITICAL }

fun riskLevel(score: Int): RiskLevel = when {
    score >= 70 -> RiskLevel.CRITICAL
    score >= 45 -> RiskLevel.HIGH
    score >= 20 -> RiskLevel.MEDIUM
    else -> RiskLevel.LOW
}

/** One audited installed app with the evidence behind its score. */
data class AppRisk(
    val packageName: String,
    val label: String,
    val versionName: String,
    val isSystemApp: Boolean,
    val installer: String?,
    val score: Int,
    val reasons: List<String>,
    val grantedDangerous: List<String>,
    val hasAccessibility: Boolean,
    val isDeviceAdmin: Boolean,
    val firstInstallTime: Long,
    val lastUpdateTime: Long
) {
    val level: RiskLevel get() = riskLevel(score)
}

/** Apps holding one sensitive permission group. */
data class PrivacyGroup(
    val title: String,
    val description: String,
    val apps: List<AppRisk>
)

enum class CheckStatus { PASS, WARN, INFO }

data class DeviceCheck(
    val title: String,
    val detail: String,
    val status: CheckStatus
)

data class LogEvent(
    val timeMillis: Long,
    val type: String,
    val message: String
)

/**
 * User control is absolute: no mode ever deletes/uninstalls/disables an app.
 * Modes only change how loudly RG Guard alerts.
 */
enum class ProtectionMode(val title: String, val description: String) {
    MONITOR("Monitor Only", "Scan and show evidence. No alerts, no blocking. Default."),
    BALANCED("Balanced Protection", "Alert on new high-risk apps, accessibility and device-admin changes."),
    STRICT("Strict Protection", "Alert on every new app and every sensitive permission change.")
}

data class ScanResult(
    val apps: List<AppRisk>,
    val privacyGroups: List<PrivacyGroup>,
    val deviceChecks: List<DeviceCheck>,
    val scannedAtMillis: Long
) {
    val highRiskCount: Int get() = apps.count { it.score >= 45 }
    val accessibilityCount: Int get() = apps.count { it.hasAccessibility }
    val deviceAdminCount: Int get() = apps.count { it.isDeviceAdmin }
    /** 100 = clean. Penalised by high-risk apps and device warnings. */
    val securityScore: Int
        get() {
            var score = 100
            score -= apps.count { it.score >= 70 } * 8
            score -= apps.count { it.score in 45..69 } * 4
            score -= deviceChecks.count { it.status == CheckStatus.WARN } * 5
            return score.coerceIn(0, 100)
        }
}
