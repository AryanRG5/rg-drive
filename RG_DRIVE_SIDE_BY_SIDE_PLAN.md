# RG Drive Side-by-Side (Test) Variant — Structure

Goal: naya 3.17.0 purani installed RG Drive ke saath alag install ho, usay update/overwrite na kare. Purani app ka ~10 GB backup, login, API key/proxy/number settings bilkul mehfooz.

## Live creation list
- [x] 1. Inspect: applicationId `com.aryanrg.rgdrive`, version 3.17.0 / code 22, label `@string/app_name`, CI release workflow tag `v*`
- [x] 2. Gradle properties: `rgApplicationId` + `rgAppLabel` override (default purana hi rahe)
- [x] 3. Manifest label placeholder (launcher par "RG Drive Test")
- [x] 4. Separate CI workflow: tag `test-v*`, build `-PrgApplicationId=com.aryanrg.rgdrive.test -PrgAppLabel="RG Drive Test"`, same signing key, GitHub release asset `RG_Drive_Test_3.17.0.apk`
- [x] 5. Commit + push main + tag, CI build watch
- [x] 6. Verify release asset: exact byte size, download link live, APK package/label inspect
- [x] 7. Report: data/settings alag, login/API dobara lagana hoga

## Notes
- Different applicationId = Android ke liye bilkul alag app: alag data, alag settings, alag login.
- Same code 3.17.0, same signing key, versionCode 22 (alag package me versionCode ka purani se muqabla nahi hota).
- Normal release flow (`v*` tag, purana package) unchanged.
