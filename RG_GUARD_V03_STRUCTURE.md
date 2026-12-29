# RG Guard v0.3.0 — Structure & Live Creation List

- [x] `wireguard/WireGuardConfig.kt` — .conf parser/validator (keys, endpoint, AllowedIPs, DNS), encrypted storage, status
- [x] `scanner/SignatureScanner.kt` — YARA-like local rules (string/hex patterns, conditions), file byte scan with offsets
- [x] `threat/IpReputation.kt` — local IP classification/reputation (private/reserved/known-DNS/public), no cloud
- [x] `network/LanDiscovery.kt` — local subnet device discovery (ARP table + TCP probe), no root
- [x] `ui/screens/IntelScreen.kt` — WireGuard import/status, signature scan picker, IP check, LAN scan UI
- [x] `MainActivity.kt` — Intel tab wiring + file pickers
- [x] Tests: WireGuard parser, signature rules, IP reputation
- [x] Version 0.3.0 / versionCode 3, docs, release notes
- [x] CI build + GitHub release guard-v0.3.0, download verify

Honest scope: WireGuard config is imported, validated and stored encrypted with
endpoint status. Android allows ONE VPN slot, already used by the RG Guard
firewall, so the WireGuard tunnel itself is not run simultaneously; the app
says this plainly instead of faking a tunnel. Signature scan is YARA-like
local rules, not the YARA engine. IP reputation is local-only classification,
not a cloud threat feed.
