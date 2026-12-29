# RG Guard v0.2.0 — Complete Modules Structure
Package com.aryanrg.rgguard, versionCode 2. Monitor Only default. No auto delete/uninstall/block of apps; firewall blocks only user rules + (Balanced/Strict) threat/tracker domains. Modified apps never auto-labelled malware.
## Live creation list
- [x] threat/ThreatIntel.kt — local tracker/ad/malware domain lists + custom rules store
- [x] firewall/FirewallRules.kt — per-app internet rules + domain rules persistence
- [x] firewall/ConnectionLog.kt — capped connection log store
- [x] firewall/PacketCodec.kt — IPv4/TCP/UDP/DNS parse + build + checksums (unit tested)
- [x] firewall/GuardVpnService.kt — local VPN, UDP/DNS + TCP forwarding, per-app UID lookup, mode enforcement
- [x] scanner/ApkAnalyzer.kt — APK picker static analysis, SHA-256, signature, risk evidence
- [x] work/PeriodicScanWorker.kt — WorkManager periodic scan + mode-based notifications
- [x] vault/VaultStore.kt — AES-256-GCM encrypted file vault (Keystore)
- [x] ui screens Firewall/Network/Vault + Scanner APK + Settings periodic/notifications
- [x] MainActivity 8 tabs, VPN consent flow, notification permission
- [x] Manifest permissions/services, WorkManager dep, version 0.2.0
- [x] Unit tests packet/DNS/threat
- [x] Docs/README/structure update, push branch, tag guard-v0.2.0, verify CI/release/size
## Honest limits
One Android VPN slot: enabling firewall replaces any other VPN. DNS-over-HTTPS inside apps can bypass DNS filtering (logged where visible). No-root cannot force-remove malware or revoke permissions. TCP/UDP IPv4 forwarding; IPv6 traffic is not routed into VPN (apps may use IPv6 directly — stated in app).
