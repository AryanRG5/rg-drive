# RG Wallpaper Switcher v2.2 — Structure / Live List

User reports (Samsung Galaxy A16, v2.1): (1) wallpaper set once, later updates do not change it; (2) new wallpaper does not add in the app; (3) add auto cache clear; (4) add PIN code lock.

## Root causes found in code (read before fixing)
- `Wallpapers.import()` validated each picked image with `decode(file, 64, 64)`, which uses ImageDecoder `setTargetSize` + `setCrop`. For alpha/transparent PNGs, animated WebP/GIF and some HEIF files that decode can fail even though the image is fine — the import then deletes the copied file, so the new wallpaper never appears.
- `Wallpapers.decode()` used the same crop path for the full wallpaper, so applying such an image failed the same way: first (opaque JPEG) wallpaper set fine, later updates silently did not change.
- After import the new picture was not selected or applied, and tapping "lagao" in a mode that was not the active mode only saved the selection without applying — looks like "update nahi ho raha".
- Returning from the gallery after 60 seconds re-locked the app, hiding the just-added pictures behind the lock screen.
- `setBitmap(..., allowBackup = false)` and no `forgetLoadedWallpaper()` — Samsung One UI can keep serving the cached wallpaper bitmap.

## Live creation list
- [x] `Wallpapers.kt` — normalize imports to JPEG (HEIF/PNG-alpha/GIF/WebP safe), bounds-only validation, manual centre-crop decode with alpha flattening, `allowBackup = true`, `forgetLoadedWallpaper()` + one retry, desired wallpaper size
- [x] `CacheCleaner.kt` (new file) — auto clear app cache/code-cache/external cache on start, after import and after apply; never touches saved wallpapers in filesDir
- [x] `PinLock.kt` (new file) — 4–6 digit PIN, salted SHA-256 hash only, set/change/remove, constant-time verify
- [x] `PinUi.kt` (new file) — PIN pad on lock screen + set/change/remove PIN section, fingerprint stays as alternative
- [x] `MainActivity.kt` — picker never re-locks, imported picture auto-selected + applied when its mode is active, "lagao" always applies, success/failure toasts with counts, PIN wiring
- [x] Version 2.2 / versionCode 4, same package + permanent signing key (installs over 2.1, data kept)
- [x] Workflow + RELEASE_NOTES.md updated to 2.2 (detailed English, H Drive style)
- [x] CI build, release wallpaper-v2.2, APK verified (package/version/size/signature), download link checked

## v2.3 — HD + adjustment/crop (user order)
- [ ] HD: import normalize up to 3840px, JPEG quality 96; apply at full desired wallpaper size, never upscale-blur
- [ ] `CropStore.kt` (new file) — per mode/surface/picture zoom + X/Y offset saved
- [ ] `Wallpapers.decode/apply` — crop adjustment honoured in preview and on Home/Lock
- [ ] Preview dialog — Zoom / Left-Right / Up-Down sliders, live preview, Reset, Lagao saves adjustment
- [ ] Version 2.3 / versionCode 5, workflow + release notes, CI build + verified release
