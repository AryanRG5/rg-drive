# Research Notes (summary — full report: RG_Shield_Research_Report)

Method: GitHub API + cloning and reading the top 12 repos (manifests,
services, dependencies, native code, tests, licences) on 30 Dec 2026.
Popularity was never treated as safety.

| Project | Licence | Verdict |
|---|---|---|
| RethinkDNS (celzero/rethink-app) | Apache-2.0 | Best firewall/DNS reference; legally reusable with attribution; Go firestack engine — pin + verify before reuse |
| PCAPdroid | GPL-3.0 | Network-monitor reference; copyleft |
| TrackerControl | GPL-3.0 | Tracker-attribution model; NetGuard engine |
| App Manager | GPL-3.0-or-later | Audit model reference; full power needs root/ADB (60+ privileged permissions) |
| Exodus Privacy | GPL-3.0 | Minimal-permission Kotlin example; tracker DB terms separate |
| NetGuard | GPL-3.0 | Simplest proven per-app firewall engine |
| AdAway | GPL-3.0 | VPN-DNS pattern reference |
| Shelter | GPL-3.0 | Work-profile isolation reference |
| GrapheneOS Auditor | MIT | Boot-integrity/attestation reference |
| DroidFS | AGPL-3.0 | Vault design reference only (strict copyleft) |
| Hypatia | AGPL-3.0, **archived Nov 2024** | Rejected: stale signature DB; Bloom-filter design noted |
| Seedvault | Mixed | Needs system privilege; not reusable as normal app |

Decision for RG Guard: original Apache-2.0 code in v0.1 (no GPL copying),
RethinkDNS architecture as Phase-2 firewall reference. One Android VPN
slot exists — firewall will conflict with any other VPN; user will be told.
