package com.aryanrg.rgguard.privacy

import com.aryanrg.rgguard.model.AppRisk
import com.aryanrg.rgguard.model.PrivacyGroup

/**
 * Groups audited apps by sensitive capability so the user sees, at a glance,
 * exactly which apps can use camera / microphone / location / contacts / SMS.
 * Based on granted permissions from the scan (no extra data collection).
 */
object PrivacyAudit {

    private data class GroupDef(
        val title: String,
        val description: String,
        val permissionSuffixes: Set<String>
    )

    private val groups = listOf(
        GroupDef("Camera", "Apps that can use the camera", setOf("CAMERA")),
        GroupDef("Microphone", "Apps that can record audio", setOf("RECORD_AUDIO")),
        GroupDef(
            "Location", "Apps that can access location",
            setOf("ACCESS_FINE_LOCATION", "ACCESS_BACKGROUND_LOCATION")
        ),
        GroupDef("Contacts", "Apps that can read or modify contacts", setOf("READ_CONTACTS", "WRITE_CONTACTS")),
        GroupDef(
            "SMS", "Apps that can read, receive or send SMS",
            setOf("READ_SMS", "RECEIVE_SMS", "SEND_SMS")
        ),
        GroupDef("Call Log & Phone", "Apps that can read call history or phone state",
            setOf("READ_CALL_LOG", "READ_PHONE_STATE", "CALL_PHONE")),
        GroupDef(
            "Files & Media", "Apps with broad file/photo/video access",
            setOf("MANAGE_EXTERNAL_STORAGE", "READ_MEDIA_IMAGES", "READ_MEDIA_VIDEO")
        ),
        GroupDef(
            "Overlay & Install", "Apps that can draw over others or install apps",
            setOf("SYSTEM_ALERT_WINDOW", "REQUEST_INSTALL_PACKAGES")
        )
    )

    fun audit(apps: List<AppRisk>): List<PrivacyGroup> = groups.map { def ->
        PrivacyGroup(
            title = def.title,
            description = def.description,
            apps = apps.filter { app -> app.grantedDangerous.any { it in def.permissionSuffixes } }
        )
    }
}
