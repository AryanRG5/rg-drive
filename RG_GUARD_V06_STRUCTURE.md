# RG Guard v0.6.0 — Firestack integration structure

User order: no library skipped. Firestack (celzero/firestack, MPL-2.0,
RethinkDNS engine) is built from pinned commit
516b7947b07128348a995d73e86f1777e43e6621 in CI (Go + NDK + gomobile,
upstream `make-aar`) and integrated as the actual VPN/DNS/firewall
engine. Not bundled unused, not a fake feature.

## Live creation list
- [x] docs/FIRESTACK.md — pinned commit, licence, build, adapter notes
- [x] firewall/FirestackBridge.kt — Bridge+Console adapter: flow/DNS
      decisions from user rules + mode, connection/DNS logging,
      socket protect/bind callbacks
- [x] firewall/GuardVpnService.kt — TUN builder (dual-stack, fake DNS)
      + Intra.connect/disconnect, foreground notification, start/stop
- [x] app/build.gradle.kts — firestack AAR dependency, v0.6.0/code 6
- [x] .github/workflows/release.yml — CI: checkout pinned firestack,
      install NDK, build AAR (cached by commit), verify libgojni.so
      inside, unit tests, signed release APK
- [x] README.md — engine + licence attribution update
- [x] Push branch, CI build green, tag guard-v0.6.0, verify release
      asset size + APK contains libgojni.so (arm64)

## Decisions preserved
- Monitor Only default; explicit user rules always enforced.
- Balanced blocks malware domains; Strict also tracker/ad + 85k list.
- Never delete/uninstall/disable/block an app for being modified.
- One Android VPN slot; enabling replaces other VPNs while on.
