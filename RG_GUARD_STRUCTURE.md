# RG Guard — Complete Project Structure (v0.1 Audit & Alert)

**Package:** `com.aryanrg.rgguard` · **Version:** 0.1.0 (versionCode 1) · **Device:** Samsung Galaxy A16 · **Root:** never required
**Mode:** MONITOR ONLY by default. RG Guard never deletes, uninstalls, quarantines, disables or modifies any app. Modified/third-party apps are shown with evidence, never auto-labelled malware. User can Trust / Ignore any app.
**Phase 1 scope:** Audit & Alert only. No VPN/firewall yet (RethinkDNS research done — see `docs/RESEARCH_NOTES.md`; firewall is Phase 2 so the single Android VPN slot is not taken before the audit engine is proven on the phone).
**Privacy:** No INTERNET permission at all in v0.1. Nothing leaves the phone. Only permission: `QUERY_ALL_PACKAGES` (needed to audit installed apps; explained in-app).

## Live creation list
- [x] Root Gradle files (settings, build, properties, version catalog)
- [x] `app/build.gradle.kts` + manifest + resources + adaptive icon
- [x] `model/Models.kt` — data types
- [x] `scanner/RiskScorer.kt` — pure scoring logic (+ unit test)
- [x] `scanner/AppScanner.kt` — PackageManager audit
- [x] `privacy/PrivacyAudit.kt` — camera/mic/location/contacts/SMS audit
- [x] `device/DeviceSecurity.kt` — root/dev/USB/patch/lock checks
- [x] `logs/CryptoStore.kt` — AndroidKeyStore AES-256-GCM
- [x] `logs/EventLogStore.kt` — encrypted event log
- [x] `trust/TrustStore.kt` — trusted apps + protection mode
- [x] `ui/theme/Theme.kt` — black/charcoal/red theme
- [x] `ui/screens/*` — Dashboard, Scanner, Privacy, Device, Logs, Settings, Components
- [x] `MainActivity.kt` — navigation shell, scan orchestration
- [x] `.github/workflows/release.yml` — CI build + signed release
- [x] README + docs (architecture, limitations, licence notes)
- [x] Push, tag `guard-v0.1.0`, verify CI + release asset + exact size

## Every file and its purpose (no empty placeholders)

| File | Purpose |
|---|---|
| `settings.gradle.kts` | Repositories (google/mavenCentral) + includes `:app` |
| `build.gradle.kts` | Root plugin declarations (AGP, Kotlin Compose) |
| `gradle.properties` | JVM args, AndroidX, official Kotlin style |
| `gradle/libs.versions.toml` | Single source of dependency versions |
| `gradle/wrapper/*`, `gradlew(.bat)` | Pinned Gradle 9.7.0 wrapper |
| `app/build.gradle.kts` | SDK levels, signing from CI env, Compose, dependencies |
| `app/proguard-rules.pro` | Release shrink rules (keep model/enum names for log JSON) |
| `app/src/main/AndroidManifest.xml` | App label/icon, QUERY_ALL_PACKAGES only, MainActivity |
| `res/values/strings.xml` | App name |
| `res/values/themes.xml` | Black window theme, no action bar |
| `res/drawable/ic_launcher_foreground.xml` | Red shield vector |
| `res/drawable/ic_launcher_background.xml` | Black background vector |
| `res/mipmap-anydpi-v26/ic_launcher*.xml` | Adaptive icon (normal + round) |
| `model/Models.kt` | `AppRisk`, `RiskLevel`, `PrivacyGroup`, `DeviceCheck`, `LogEvent`, `ProtectionMode`, `ScanResult` |
| `scanner/RiskScorer.kt` | Pure, testable scoring: permission weights, accessibility/device-admin/overlay/installer/debuggable signals → 0–100 + reasons |
| `scanner/AppScanner.kt` | Reads installed packages, requested+granted permissions, installer source, enabled accessibility services, active device admins; builds `AppRisk` list |
| `privacy/PrivacyAudit.kt` | Groups apps by Camera/Microphone/Location/Contacts/SMS/Call-log/Files with granted counts |
| `device/DeviceSecurity.kt` | Root indicators (su paths, test-keys), developer options, USB debugging, security patch age, screen lock, verified-boot property, unknown-sources note |
| `logs/CryptoStore.kt` | AES-256-GCM via AndroidKeyStore; encrypt/decrypt byte arrays |
| `logs/EventLogStore.kt` | Append/read/clear encrypted JSON-lines event log in private storage |
| `trust/TrustStore.kt` | Persist trusted package set + protection mode (Monitor/Balanced/Strict) |
| `ui/theme/Theme.kt` | Deep black, charcoal surfaces, red accent, white type |
| `ui/screens/Components.kt` | Shared cards, risk chip, score ring, section title |
| `ui/screens/DashboardScreen.kt` | Security status, score, monitored/high-risk counts, privacy alerts, last scan, mode |
| `ui/screens/ScannerScreen.kt` | Searchable app list, risk score + evidence reasons, Trust/Ignore |
| `ui/screens/PrivacyScreen.kt` | Per-permission-group app lists |
| `ui/screens/DeviceScreen.kt` | Device checks with pass/warn + explanation |
| `ui/screens/LogsScreen.kt` | Encrypted-log viewer, share export, clear |
| `ui/screens/SettingsScreen.kt` | Mode picker, trusted apps, permissions explained, limitations |
| `MainActivity.kt` | Bottom navigation, background scan, state, log writes |
| `app/src/test/.../RiskScorerTest.kt` | Unit tests for scoring rules |
| `.github/workflows/release.yml` | Tag `guard-v*` → build signed release APK → GitHub Release |
| `README.md` | What it is/isn't, install, build, licence acknowledgements |
| `docs/ARCHITECTURE.md` | Module map, data flow, Phase 2 firewall plan |
| `docs/LIMITATIONS.md` | Honest Android limits (detection vs prevention) |
| `docs/RESEARCH_NOTES.md` | RethinkDNS/top-10 audit summary + licence verdicts |
| `LICENSE` | Apache-2.0 (own code; no GPL code copied in v0.1) |
| `.gitignore` | Build outputs, keystores, local.properties |

## Phase roadmap
1. **v0.1 Audit & Alert (this build)** — scanner, privacy, device, logs, trust, modes.
2. v0.2 — WorkManager periodic re-scan + notifications on new high-risk/accessibility/device-admin changes; APK file picker static analysis.
3. v0.3 — Firewall/DNS via VPNService (RethinkDNS Apache-2.0 architecture reference), per-app rules, connection log.
4. v0.4 — Encrypted vault (Keystore AES-GCM), threat-intel domain lists, export/import encrypted config.
