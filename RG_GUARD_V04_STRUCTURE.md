# RG Guard v0.4.0 — Structure & Live Creation List
- [x] docs/FIRESTACK.md — firestack AAR feasibility evidence (JitPack AAR 14MB, MPL-2.0, unstable API, old intra API)
- [x] assets/blocklists/ads_trackers.txt — StevenBlack hosts (MIT), ~85k domains extracted
- [x] assets/blocklists/malware.txt — URLhaus hostfile domains
- [x] threat/BlocklistStore.kt — load assets, hash-set lookup, counts
- [x] ThreatIntel uses BlocklistStore when initialized
- [x] GuardVpnService initializes blocklists
- [x] Firewall screen shows blocklist counts
- [x] Tests, version 0.4.0/4, CI release guard-v0.4.0
