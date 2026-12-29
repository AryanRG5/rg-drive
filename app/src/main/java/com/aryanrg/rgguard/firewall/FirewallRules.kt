package com.aryanrg.rgguard.firewall

import android.content.Context
import com.aryanrg.rgguard.threat.ThreatIntel

/**
 * User firewall rules. Nothing is blocked by default: an app is blocked
 * only if the user explicitly turns its internet off here, and a domain
 * only if the user adds it or Balanced/Strict mode blocks a listed
 * threat/tracker domain. Rules never delete or modify apps.
 */
class FirewallRules(context: Context) {
    private val prefs = context.getSharedPreferences("rg_guard_firewall", Context.MODE_PRIVATE)

    fun blockedApps(): Set<String> =
        prefs.getStringSet(KEY_BLOCKED_APPS, emptySet())?.toSet().orEmpty()

    fun setAppBlocked(pkg: String, blocked: Boolean) {
        val cur = blockedApps().toMutableSet()
        if (blocked) cur += pkg else cur -= pkg
        prefs.edit().putStringSet(KEY_BLOCKED_APPS, cur).apply()
    }

    fun customBlockedDomains(): Set<String> =
        prefs.getStringSet(KEY_BLOCKED_DOMAINS, emptySet())?.toSet().orEmpty()

    fun customAllowedDomains(): Set<String> =
        prefs.getStringSet(KEY_ALLOWED_DOMAINS, emptySet())?.toSet().orEmpty()

    fun addBlockedDomain(domain: String) {
        val d = ThreatIntel.normalize(domain)
        if (d.isBlank() || '.' !in d) return
        prefs.edit()
            .putStringSet(KEY_BLOCKED_DOMAINS, customBlockedDomains() + d)
            .putStringSet(KEY_ALLOWED_DOMAINS, customAllowedDomains() - d)
            .apply()
    }

    fun addAllowedDomain(domain: String) {
        val d = ThreatIntel.normalize(domain)
        if (d.isBlank() || '.' !in d) return
        prefs.edit()
            .putStringSet(KEY_ALLOWED_DOMAINS, customAllowedDomains() + d)
            .putStringSet(KEY_BLOCKED_DOMAINS, customBlockedDomains() - d)
            .apply()
    }

    fun removeDomain(domain: String) {
        val d = ThreatIntel.normalize(domain)
        prefs.edit()
            .putStringSet(KEY_BLOCKED_DOMAINS, customBlockedDomains() - d)
            .putStringSet(KEY_ALLOWED_DOMAINS, customAllowedDomains() - d)
            .apply()
    }

    fun isDomainAllowed(domain: String): Boolean {
        var d = ThreatIntel.normalize(domain)
        val allowed = customAllowedDomains()
        while (true) {
            if (d in allowed) return true
            val i = d.indexOf('.'); if (i < 0) return false
            d = d.substring(i + 1)
        }
    }

    companion object {
        private const val KEY_BLOCKED_APPS = "blocked_apps"
        private const val KEY_BLOCKED_DOMAINS = "blocked_domains"
        private const val KEY_ALLOWED_DOMAINS = "allowed_domains"
    }
}
