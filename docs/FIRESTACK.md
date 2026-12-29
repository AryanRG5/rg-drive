# RethinkDNS Firestack integration — feasibility (checked 2026-12-30)

Evidence:
- celzero/firestack: MPL-2.0, Go userspace TCP/UDP firewall/DNS/WireGuard
  engine for RethinkDNS. Upstream README: "The APIs aren't stable and hence
  left undocumented" — integration reference is Rethink's GoVpnAdapter.
- No Maven Central release (search: 0 results), no GitHub releases/tags.
  JitPack AARs exist per-commit; downloaded commit 1947dac188 AAR:
  14 MB, libgojni.so 9.2 MB (arm64) / 8 MB (armv7) / 10 MB (x86_64).
  Its Java API is the old intra/doh/dnscrypt surface only — no modern
  settings/blocklist/firewall-rule interfaces.
- Building current firestack from source needs Go >= 1.26, NDK 28+,
  gomobile + runtime patches (make intra).

Decision: replacing RG Guard's working, tested Kotlin VPN engine with an
unstable, undocumented native engine that cannot be phone-tested here would
risk breaking the user's internet. Not bundled as dead weight either
(that would be a fake feature). Instead v0.4 ships the real data layer
Rethink-style filtering needs: ~85,523-domain on-device blocklist
(StevenBlack/hosts, MIT) enforced by the existing engine by mode.
Firestack adoption path: build AAR in CI from pinned commit, implement
GoVpnAdapter-equivalent, A/B test on device, then swap engine.
