# Firestack integration (v0.6.0)

RG Guard's firewall/DNS engine is **Firestack** — the userspace
TCP/UDP firewall, DNS resolver and WireGuard client from
[RethinkDNS](https://github.com/celzero/rethink-app), source at
https://github.com/celzero/firestack, licensed **MPL-2.0**.

## How it is built (no library skipped)
- Pinned commit: `516b7947b07128348a995d73e86f1777e43e6621`
- CI (`.github/workflows/release.yml`) checks out that exact source,
  installs Android NDK 28.2.13676358, and runs upstream `./make-aar`,
  which downloads Go 1.27.4 (sha256-verified by upstream script),
  installs gomobile, applies upstream runtime patches and produces
  `firestack.aar` (`libgojni.so` for arm64-v8a, armeabi-v7a, x86, x86_64).
- The AAR is cached in CI keyed by the pinned commit + NDK version.
- CI fails the build if `jni/arm64-v8a/libgojni.so` is missing from
  the AAR or from the final APK. The library is the actual engine,
  not bundled dead weight.

## How RG Guard uses it
- `firewall/GuardVpnService.kt` builds a dual-stack TUN
  (10.111.222.1/24 + fd66:f83a:c650::1/120, fake DNS .3/::3, MTU 1500)
  and calls `Intra.connect(fd, mtu, mtu, ifaddrs, fakedns,
  Intra.newBuiltinDefaultDNS(), bridge)`. Stop calls
  `tunnel.disconnect()` and closes the TUN.
- `firewall/FirestackBridge.kt` implements firestack's `Bridge` +
  `Console`: `flow()` decides Exit/Block per connection,
  `onQuery()` returns `BlockAll` DNS opts for blocked domains,
  `protect()/bind4()/bind6()` exempt engine sockets from the TUN,
  flow/DNS decisions are written to the on-device connection log.
- Decisions come from RG Guard rules only: explicit user rules in
  every mode; Balanced also blocks malware domains; Strict also
  blocks tracker/ad domains incl. the 85,523-domain blocklist.
  Monitor Only is the default. Apps are never deleted, disabled or
  blocked merely for being modified.

## Licence
Firestack is MPL-2.0. Its source is available at the URL above at
the pinned commit; RG Guard's own code remains Apache-2.0.
