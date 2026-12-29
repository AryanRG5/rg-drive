# RG Guard

Advanced Android security, privacy & network protection by **HOM Nexora Technology**.
Target device: Samsung Galaxy A16. **No root. No telemetry. User always in control.**

## v0.1.0 — Audit & Alert (this release)
- **App Scanner** — every installed app scored 0–100 with readable evidence
  (granted sensitive permissions, enabled accessibility services, active
  device admins, overlay/install rights, installer source, debuggable builds).
- **Privacy Audit** — which apps hold Camera / Microphone / Location /
  Contacts / SMS / Call Log / Files / Overlay permissions.
- **Device Security** — root indicators, developer options, USB debugging,
  screen lock, security-patch age, Android version, verified-boot state
  where Android exposes it.
- **Security Logs** — encrypted on-device (AES-256-GCM, Android Keystore).
- **Trust / Ignore** — trust any app; its warning is silenced, the app is
  never modified.
- **Modes** — Monitor Only (default), Balanced, Strict. No mode ever
  deletes, uninstalls, quarantines or disables an app.
- **Black / charcoal / red** premium cybersecurity UI, Jetpack Compose.

RG Guard v0.1 has **no INTERNET permission**: nothing can leave the phone.
Only `QUERY_ALL_PACKAGES`, needed to audit installed apps.

## What v0.1 is NOT
Not a firewall yet (Phase 2, VPNService DNS/per-app rules based on the
RethinkDNS research), not an antivirus that removes malware, and it cannot
detect every spyware technique — no non-root app can. See
`docs/LIMITATIONS.md`. Keep Play Protect and Verified Boot on.

## Install
Download `RG_Guard_0.1.0.apk` from Releases and install. Updates install
over the previous version (same package + signing key, higher versionCode).

## Build
```
./gradlew :app:assembleRelease
```
CI: push tag `guard-vX.Y.Z` — `.github/workflows/release.yml` builds a
signed release APK and publishes a GitHub Release. Signing key comes from
CI secrets only, never from the repo.

## Research & licence acknowledgements
Architecture informed by code-level audit of open-source projects
(see `docs/RESEARCH_NOTES.md`): RethinkDNS (Apache-2.0, celzero/rethink-app),
PCAPdroid (GPL-3.0), TrackerControl (GPL-3.0), App Manager (GPL-3.0-or-later),
Exodus Privacy (GPL-3.0), NetGuard (GPL-3.0), GrapheneOS Auditor (MIT).
**No GPL code is copied in v0.1** — all code here is original, Apache-2.0.
Hypatia was evaluated and rejected (archived/unmaintained since Nov 2024).

## v0.2.0
Firewall/DNS (local VPN, per-app rules, domain rules), network monitor, APK picker analysis, periodic scan notifications, local threat intel, encrypted vault. Monitor Only default; explicit user rules always enforced; Balanced blocks malware domains, Strict also tracker/ad domains. One VPN slot only; DoH/IPv6 can bypass DNS filtering.

## v0.3.0
Intel tab: WireGuard .conf import/validation/encrypted storage + endpoint status (one VPN slot — tunnel cannot run with the firewall, stated in-app), YARA-like local signature scan of picked files, local IP reputation check, LAN device discovery (ARP + port probe, own Wi-Fi only).


## Engine

Firewall/DNS engine: Firestack (celzero/firestack, MPL-2.0), built from pinned source in CI (Go + NDK + gomobile). See docs/FIRESTACK.md.
