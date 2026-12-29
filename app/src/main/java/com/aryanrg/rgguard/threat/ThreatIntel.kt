package com.aryanrg.rgguard.threat

enum class ThreatCategory { MALWARE, TRACKER, AD, CUSTOM }

/**
 * Local threat intelligence: curated on-device domain lists, no cloud
 * lookup, no telemetry. Lists are intentionally conservative (well-known
 * tracker/ad endpoints + known malicious-pattern hosts). A match is
 * evidence to review, not proof an app is malware.
 */
object ThreatIntel {
    val malwareDomains = setOf(
        "malware.testing.google.test","testsafebrowsing.appspot.com",
        "coin-miner.com","coinhive.com","authedmine.com","crypto-loot.com",
        "minero.cc","webminepool.com","monerominer.rocks","jsecoin.com",
        "miner.pr0gramm.com","ppoi.org","2giga.link","adbtc.top"
    )
    val trackerDomains = setOf(
        "graph.facebook.com","connect.facebook.net","analytics.facebook.com",
        "app-measurement.com","firebase-settings.crashlytics.com",
        "crashlyticsreports-pa.googleapis.com","ssl.google-analytics.com",
        "www.google-analytics.com","analytics.google.com","stats.g.doubleclick.net",
        "adservice.google.com","pagead2.googlesyndication.com",
        "api.amplitude.com","api2.amplitude.com","api.mixpanel.com",
        "decide.mixpanel.com","api.segment.io","cdn.segment.com",
        "api.branch.io","app.link","firebaselogging.googleapis.com",
        "settings.crashlytics.com","e.crashlytics.com","reports.crashlytics.com",
        "sentry.io","browser.sentry-cdn.com","api.sentry.io",
        "in.appcenter.ms","mobile.events.data.microsoft.com",
        "telemetry.microsoft.com","vortex.data.microsoft.com",
        "collector.github.com","api.scientiamobile.com","data.flurry.com",
        "sdk.api.duolingo.com","tracking.intl.miui.com","api.ad.xiaomi.com",
        "data.mistat.xiaomi.com","tracking.rus.miui.com","adv.sec.intl.miui.com",
        "api-global.popin.cc","trk.klaviyo.com","a.klaviyo.com",
        "static.hotjar.com","script.hotjar.com","vars.hotjar.com",
        "cdn.mxpnl.com","heapanalytics.com","cdn.heapanalytics.com",
        "api.iterable.com","api.onesignal.com","onesignal.com",
        "pushwoosh.com","api.pushwoosh.com","app.adjust.com","s.adjust.com",
        "app.appsflyer.com","events.appsflyer.com","sdk.appsflyer.com",
        "api2.branch.io","bnc.lt","app.adjust.net.in","an.facebook.com"
    )
    val adDomains = setOf(
        "doubleclick.net","googlesyndication.com","googleadservices.com",
        "adnxs.com","adsrvr.org","advertising.com","amazon-adsystem.com",
        "ads.amazon.com","aax.amazon-adsystem.com","moatads.com",
        "ads.yahoo.com","adtech.de","adsystem.com","taboola.com",
        "outbrain.com","criteo.com","criteo.net","bidswitch.net",
        "pubmatic.com","rubiconproject.com","openx.net","smartadserver.com",
        "adform.net","adroll.com","quantserve.com","scorecardresearch.com",
        "zedo.com","yieldmanager.com","serving-sys.com","flashtalking.com",
        "adcolony.com","applovin.com","unityads.unity3d.com","vungle.com",
        "chartboost.com","inmobi.com","mopub.com","startappservice.com",
        "ads.inmobi.com","d.applovin.com","ads.unityads.unity3d.com",
        "ad.doubleclick.net","pagead2.googlesyndication.com","tpc.googlesyndication.com"
    )

    fun normalize(domain: String): String =
        domain.trim().lowercase().removeSuffix(".").removePrefix("www.")

    private fun matches(domain: String, set: Set<String>): Boolean {
        var d = normalize(domain)
        while (true) {
            if (d in set) return true
            val i = d.indexOf('.')
            if (i < 0) return false
            d = d.substring(i + 1)
        }
    }

    fun categorize(domain: String, customBlocked: Set<String>): ThreatCategory? = when {
        matches(domain, customBlocked) -> ThreatCategory.CUSTOM
        matches(domain, malwareDomains) -> ThreatCategory.MALWARE
        matches(domain, trackerDomains) -> ThreatCategory.TRACKER
        matches(domain, adDomains) -> ThreatCategory.AD
        BlocklistStore.contains(domain) -> ThreatCategory.TRACKER
        else -> null
    }

    val totalListed: Int get() = malwareDomains.size + trackerDomains.size + adDomains.size + BlocklistStore.loadedCount
}
