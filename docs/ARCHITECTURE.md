# RG Guard Architecture

## v0.1 modules (single `:app` module, separate file per section)
```
model/Models.kt          data types + security-score aggregation
scanner/RiskScorer.kt    pure scoring (unit-tested)
scanner/AppScanner.kt    PackageManager / AccessibilityManager / DevicePolicyManager reads
privacy/PrivacyAudit.kt  permission-group aggregation
device/DeviceSecurity.kt posture checks (Settings.Global, Keyguard, Build, su paths)
logs/CryptoStore.kt      AndroidKeystore AES-256-GCM
logs/EventLogStore.kt    encrypted JSON-lines event log (max 500)
trust/TrustStore.kt      trusted packages + protection mode + last scan
ui/theme/Theme.kt        black/charcoal/red
ui/screens/*             Dashboard / Scanner / Privacy / Device / Logs / Settings
MainActivity.kt          bottom navigation + background scan orchestration
```

## Data flow
Scan (IO dispatcher) → `AppRisk` list → privacy groups + device checks →
`ScanResult` → UI state; scan summary + high-risk evidence appended to the
encrypted log. Trust/mode changes persist immediately and are logged.

## Security decisions
- No INTERNET permission in v0.1 (strongest possible no-exfiltration proof).
- `allowBackup=false`; logs encrypted with a Keystore key that cannot be exported.
- Read-only toward other apps: no delete/disable/quarantine APIs are used anywhere.
- Scoring shows evidence; sideloaded/modified alone scores only +6 (not malware).

## Phase 2 (firewall) plan
VPNService local tunnel (single Android VPN slot — user must be told it
replaces any other VPN), per-app allow/block, DNS filtering with curated
blocklists, connection log. Reference: RethinkDNS (Apache-2.0) architecture;
firestack engine evaluated separately before any reuse, version pinned.
Then: WorkManager periodic scans + change notifications, APK-picker static
analysis, encrypted vault, threat-intel domain lists.

## v0.2 modules
firewall/GuardVpnService (userspace TCP/UDP forwarding), PacketCodec, FirewallRules, ConnectionLog; threat/ThreatIntel local lists; scanner/ApkAnalyzer; work/PeriodicScanWorker; vault/VaultStore AES-256-GCM.
