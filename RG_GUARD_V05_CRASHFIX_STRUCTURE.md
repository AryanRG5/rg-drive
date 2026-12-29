# RG Guard v0.5.0 — Crash Fix + Premium UI (Live List)

User report 2026-12-30: app tap karte hi wapis aa jata hai (crash on open, v0.4.0).

## Root-cause analysis (code read first)
- [x] `MainActivity.onCreate` — BlocklistStore.init (85k lines) main thread par; PeriodicScanWorker.schedule bina guard (WorkManager init fail = crash).
- [x] `GuardApp` LaunchedEffect -> `runScan()` IO coroutine me BINA try/catch: AppScanner / DeviceSecurity / EventLogStore.append me koi bhi exception = uncaught = app band. Ye sab se bara suspect hai.
- [x] `EventLogStore.append/writeAll` — CryptoStore.encrypt (Android Keystore) exception uncaught. Samsung Keystore key kharab/alias conflict par pehle scan par hi crash.
- [x] `AppScanner.scan` — getInstalledPackages / per-package label bina per-item guard.
- [x] Release build R8 minify+shrink ON tha, device par kabhi test nahi hua — runtime stripping bhi suspect.

## Fix (har section alag file)
- [x] `crash/CrashGuard.kt` (nayi) — uncaught crash ko app-private crash.txt me likh kar purane handler ko deta hai (swallow nahi karta); agli dafa diagnosis mumkin.
- [x] `MainActivity.kt` — CrashGuard install; blocklist background thread; WorkManager schedule runCatching; remember initializers runCatching defaults; refresh*/runScan try-catch-finally + scan error state Dashboard par.
- [x] `logs/EventLogStore.kt` — append/writeAll kabhi throw nahi karega.
- [x] `logs/CryptoStore.kt` — key entry fail ho to alias delete karke ek dafa regenerate retry.
- [x] `scanner/AppScanner.kt` — package list fail = empty; har package alag try/catch; label fallback.
- [x] `device/DeviceSecurity.kt` — har check alag runCatching, fail = INFO.
- [x] `work/PeriodicScanWorker.kt` — schedule() runCatching.
- [x] `app/build.gradle.kts` — R8 minify/shrink OFF (reliability; size barhega, crash risk kam).
- [x] Premium UI (pehle se code me): Theme/GuardMotion/Components/Dashboard/MainActivity nav — v0.5.0 versionCode 5.
- [x] CI unit tests + release guard-v0.5.0 publish + download verify (exact bytes).

Honest limit: phone par open hona Galaxy A16 par hi confirm hoga. Agar phir crash ho to crash.txt / screenshot se exact wajah milegi — is build me scan error screen par bhi dikhega, app band nahi hoga.
