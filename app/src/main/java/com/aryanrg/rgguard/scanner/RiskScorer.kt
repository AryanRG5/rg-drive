package com.aryanrg.rgguard.scanner

/**
 * Pure scoring logic (unit-tested, no Android dependencies).
 *
 * A high score means "look at this app", NOT "this app is malware".
 * Modified / third-party apps are never scored as malware just for being
 * modified; only concrete capabilities (permissions, accessibility,
 * device-admin, overlay, install rights) add points, each with a reason
 * the user can read and judge.
 */
object RiskScorer {

    /** Granted dangerous permission -> (points, human reason). */
    val permissionWeights: Map<String, Pair<Int, String>> = mapOf(
        "android.permission.READ_SMS" to (18 to "Can read SMS messages"),
        "android.permission.RECEIVE_SMS" to (14 to "Can receive/read incoming SMS"),
        "android.permission.SEND_SMS" to (12 to "Can send SMS"),
        "android.permission.READ_CALL_LOG" to (12 to "Can read call history"),
        "android.permission.RECORD_AUDIO" to (14 to "Can use the microphone"),
        "android.permission.CAMERA" to (10 to "Can use the camera"),
        "android.permission.ACCESS_FINE_LOCATION" to (12 to "Can access precise location"),
        "android.permission.ACCESS_BACKGROUND_LOCATION" to (16 to "Can access location in background"),
        "android.permission.READ_CONTACTS" to (10 to "Can read contacts"),
        "android.permission.WRITE_CONTACTS" to (8 to "Can modify contacts"),
        "android.permission.READ_PHONE_STATE" to (8 to "Can read phone state / identifiers"),
        "android.permission.CALL_PHONE" to (8 to "Can make phone calls"),
        "android.permission.MANAGE_EXTERNAL_STORAGE" to (16 to "Has all-files storage access"),
        "android.permission.READ_MEDIA_IMAGES" to (6 to "Can read photos"),
        "android.permission.READ_MEDIA_VIDEO" to (6 to "Can read videos"),
        "android.permission.BODY_SENSORS" to (8 to "Can read body sensors"),
        "android.permission.GET_ACCOUNTS" to (6 to "Can list accounts on device"),
        "android.permission.SYSTEM_ALERT_WINDOW" to (14 to "Can draw over other apps (overlay)"),
        "android.permission.REQUEST_INSTALL_PACKAGES" to (14 to "Can install other apps"),
        "android.permission.BIND_ACCESSIBILITY_SERVICE" to (10 to "Declares an accessibility service"),
        "android.permission.BIND_DEVICE_ADMIN" to (10 to "Declares a device-admin receiver"),
        "android.permission.QUERY_ALL_PACKAGES" to (4 to "Can see all installed apps")
    )

    data class Signals(
        val grantedPermissions: Set<String>,
        val requestedPermissions: Set<String>,
        val hasEnabledAccessibility: Boolean,
        val isActiveDeviceAdmin: Boolean,
        val installer: String?,
        val isSystemApp: Boolean,
        val isDebuggable: Boolean
    )

    data class Result(val score: Int, val reasons: List<String>)

    fun score(signals: Signals): Result {
        var points = 0
        val reasons = mutableListOf<String>()

        for ((permission, weight) in permissionWeights) {
            if (permission in signals.grantedPermissions) {
                points += weight.first
                reasons += weight.second
            }
        }
        // Requested-but-not-granted sensitive permissions count for much less:
        // capability is declared, but Android has not given it to the app.
        val requestedOnly = signals.requestedPermissions - signals.grantedPermissions
        val requestedSensitive = requestedOnly.count { it in permissionWeights }
        if (requestedSensitive > 0) {
            points += minOf(requestedSensitive * 2, 10)
            reasons += "Requests $requestedSensitive sensitive permission(s) not currently granted"
        }

        if (signals.hasEnabledAccessibility) {
            points += 25
            reasons += "Accessibility service is ENABLED (can read screen content and perform actions)"
        }
        if (signals.isActiveDeviceAdmin) {
            points += 20
            reasons += "Active Device Administrator (can enforce policies, resist uninstall)"
        }
        if (signals.isDebuggable) {
            points += 10
            reasons += "App is debuggable (debug build)"
        }
        // Unknown installer is a fact to show, not an accusation: sideloaded
        // and modified apps are common and often legitimate.
        if (!signals.isSystemApp && signals.installer.isNullOrBlank()) {
            points += 6
            reasons += "Installed outside an app store (installer unknown)"
        }
        // System apps ship with the phone; their baseline trust is higher.
        if (signals.isSystemApp) points = (points * 0.4).toInt()

        return Result(points.coerceIn(0, 100), reasons)
    }
}
