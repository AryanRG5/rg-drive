# RG Wallpaper Switcher v2.1 — Structure / Live List

User order (30 Dec 2026): "ye sirf ek wallpaper lga raha home and lock pr, me alag alag lgana chhta hu, switch bi thk hai"
= one wallpaper is applied to Home and Lock; he wants different wallpapers on Home and Lock; the switch itself is fine.

## Root cause (code read first)
- v2.0: one selected file per mode (`sel_<MODE>`) and one Target (Home/Lock/Both flags).
- `Wallpapers.apply()` sets that single bitmap with `FLAG_SYSTEM or FLAG_LOCK` for Both.
- So Home and Lock can never differ. Fix = separate Home selection + Lock selection per mode, applied separately.

## Live creation list
- [x] Read all v2.0 code (MainActivity, ModeManager, Tiles, Wallpapers, manifest, Gradle, workflow)
- [x] `Wallpapers.kt` — Surface enum (HOME/LOCK), separate storage dirs per mode+surface, legacy migration (copy v2.0 collection to both Home and Lock once, marker-guarded), apply home+lock separately
- [x] `ModeManager.kt` — per mode+surface selection keys, legacy selection carried to both, switch checks both files exist before applying, no partial apply on missing file
- [x] `MainActivity.kt` — Home/Lock surface selector per mode tab, add/select/delete per surface, Home+Lock selected summary, remove old Target chips (switch always sets both, each its own picture)
- [x] Tiles unchanged in behaviour (PRIVATE / PUBLIC switch applies both surfaces of the mode)
- [x] Version 2.1 / versionCode 3, same package + permanent signing key (installs over 2.0, data kept)
- [x] README + RELEASE_NOTES updated (English, H Drive style), workflow asset/tag wallpaper-v2.1
- [ ] Push branch rg-wallpaper, CI build, verify release asset name + exact size + APK package/version
- [ ] Phone test by user (different Home vs Lock picture per mode, tiles) — cannot be confirmed here

## Already present (kept)
- Family/Private/Professional modes, PRIVATE + PUBLIC tiles in sync, biometric lock, screenshot block, private storage copies, one switch at a time, downsampling, reboot persistence.

## Still left / limits
- Samsung Dynamic Lock screen can still override Lock wallpaper (phone setting, stated in release notes).
- Phone confirmation pending after delivery.

## Premium UI (added 30 Dec 2026, user order "UI bhi bana do app ka premium")
- [x] `PremiumUi.kt` — separate UI section file: black/gold gradient background, header, mode switch cards, Home/Lock phone-preview cards, wallpaper tiles with selected ring/badge, premium locked screen
- [x] `MainActivity.kt` — use premium components, logic/switch behaviour unchanged, no duplicate sections
- [ ] Preview mockup from code (labelled mockup, not phone screenshot)
