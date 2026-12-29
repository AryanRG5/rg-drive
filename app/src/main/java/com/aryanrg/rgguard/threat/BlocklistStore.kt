package com.aryanrg.rgguard.threat

import android.content.Context

/**
 * Large on-device blocklists bundled as assets (no download, no telemetry).
 * Source: StevenBlack/hosts unified list (MIT licence), ~85,000 ad/tracker/
 * malware domains, extracted 2026-12-30. Loaded once into a hash set;
 * subdomain matching walks parent domains like ThreatIntel.
 */
object BlocklistStore {
    @Volatile private var domains: Set<String> = emptySet()
    @Volatile var loadedCount: Int = 0
        private set

    fun init(context: Context) {
        if (domains.isNotEmpty()) return
        synchronized(this) {
            if (domains.isNotEmpty()) return
            domains = try {
                context.assets.open("blocklists/ads_trackers.txt").bufferedReader().useLines { lines ->
                    lines.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toHashSet()
                }
            } catch (e: Exception) {
                emptySet()
            }
            loadedCount = domains.size
        }
    }

    fun contains(domain: String): Boolean {
        if (domains.isEmpty()) return false
        var d = ThreatIntel.normalize(domain)
        while (true) {
            if (d in domains) return true
            val i = d.indexOf('.')
            if (i < 0) return false
            d = d.substring(i + 1)
        }
    }
}
