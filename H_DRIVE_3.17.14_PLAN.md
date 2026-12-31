# H Drive 3.17.14 — Install failure fix rebuild

User report (31 Dec 2026): H Drive Test 3.17.13 shows "App not installed"
on his Galaxy A16 (screenshot, Downloads, 86.63 MB).

## Checks done before rebuilding
- Package: 3.17.12 and 3.17.13 both `com.aryanrg.rgdrive.test`, label
  "H Drive", arm64-v8a only, manifest strings identical except versionName.
- Signing certificate: identical in 3.17.8/3.17.10/3.17.11/3.17.12/3.17.13
  (SHA-256 6288f81fdb537a31fa3e0326a5088c444dad12a63a295137882e7d2cd434fbd5,
  CN=RG Drive). No signing mismatch.
- APK v2 signature content digest recomputed and matches stored digest for
  both 3.17.12 and 3.17.13; zip CRC test passes. The published APK is valid.
- Conclusion: the copy downloaded on the phone was most likely truncated or
  corrupted during download (weak Wi-Fi), which Android reports only as
  "App not installed". Exact size of 3.17.13: 86,631,548 bytes.

## Live creation list
- [ ] 1. Version bump 3.17.14 / versionCode 36 (fresh download, installs
      over Test 3.17.12 and 3.17.13, normal app untouched).
- [ ] 2. CI guard: release workflow verifies the built APK signing
      certificate fingerprint with apksigner and fails the release if it
      ever differs from the permanent RG Drive certificate.
- [ ] 3. Build via CI tag test-v3.17.14, download the published APK, verify
      exact size, package, versionName/versionCode, certificate fingerprint
      and v2 digest against 3.17.12.
- [ ] 4. Tell the user: delete the old downloaded 3.17.13 file, download
      3.17.14, do not uninstall the installed app.

Honest limit: phone install confirmation is the user's. If 3.17.14 also
fails with exact byte size matching, next step is his install error detail
(Settings > Apps > H Drive version screenshot).
