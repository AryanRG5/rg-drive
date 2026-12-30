# RG Wallpaper Switcher 2.4

**RG Wallpaper Switcher** by HOM Nexora Technology — switch your phone wallpaper instantly between Family, Private and Professional modes, directly from the Quick Settings panel.

## What's new in 2.4

- **HD Enhance system:** tap any picture and press the big **HD Enhance** button — the image is cleared and converted to Full High Resolution on the phone itself: 2x upscale (up to 3840px on the longest side, at least ~2560px), colour/contrast enhancement and sharpening, saved at JPEG quality 97. The screen shows the exact conversion, for example 1080×1920 → 2160×3840, and a toast confirms the new resolution. Newly added wallpapers are HD-enhanced automatically. This is classic on-device enhancement, not AI super-resolution: small or soft pictures become much clearer at wallpaper size, but detail that was never in the original photo cannot be invented.
- **Adjustment screen you can actually find:** tapping a picture now opens a full-screen **Adjustment / Crop** screen (the old small dialog is gone) with a large preview, the picture's current resolution, the HD Enhance button, and Zoom / Left-Right / Up-Down sliders with live preview, Reset, Apply and Delete. Every picture tile carries an **HD • Adjust** badge, and the home screen tells you to tap a picture to open it.

## What's new in 2.3

- **HD wallpapers:** added pictures are kept at up to 3840px with high JPEG quality, and applied at the phone's full desired wallpaper size, so Home and Lock stay sharp.
- **Adjustment / Crop:** tap any picture to adjust it before applying — **Zoom**, **Left / Right** and **Up / Down** sliders with a live preview and a Reset option. The adjustment is saved per mode, per screen and per picture, and is honoured every time that mode is switched on. Zooming decodes at higher resolution, so a zoomed crop stays HD instead of becoming blurry.

## What's new in 2.2

- **New wallpapers add reliably:** pictures are normalized to JPEG when you add them, so HEIF photos, transparent PNGs and animated WebP/GIF images no longer fail to import. A toast now confirms how many wallpapers were added.
- **Wallpaper updates actually change:** the same image handling fixes applying a new picture after the first one was set. The app also clears Android's cached wallpaper bitmap before setting a new one, which stops Samsung One UI from keeping the old picture.
- **Added picture applies straight away:** the newest added wallpaper is selected automatically and applied immediately when its mode is active. Tapping a picture and pressing apply now always applies it, even if that mode was not the active one.
- **No re-lock after the gallery:** returning from the photo picker no longer locks the app, however long you spent choosing pictures.
- **Auto cache clear:** the app cache is cleared automatically on start, after adding wallpapers and after applying one. Your saved wallpapers are never touched.
- **PIN code lock:** set an optional 4–6 digit PIN in the app and unlock with the PIN pad or your fingerprint. Only a salted hash of the PIN is stored; the PIN itself is never saved. Change or remove it any time after entering the current PIN.

## Download

- **APK:** `RG_Wallpaper_Switcher_2.4.apk` (attached to this release)
- **Version:** 2.4 (versionCode 6)
- **Package:** `com.rg.wallpaperswitcher`

## Requirements

- Android 12 or newer (minSdk 31)
- A screen lock (fingerprint or PIN) set on the phone, for the app lock
- Allow **Install unknown apps** for your browser or file manager to install the APK

## How to use

1. Open the app and unlock it with your fingerprint, phone PIN, or your app PIN code if you set one.
2. Choose a mode tab: **Family**, **Private** or **Professional**.
3. Tap the **Home** card, add pictures, and tap one to set it as that mode's Home picture.
4. Tap the **Lock** card, add pictures, and tap one to set it as that mode's Lock picture.
5. Tap any picture to open **Adjustment / Crop**: press **HD Enhance** to convert it to Full High Resolution, adjust Zoom / Left-Right / Up-Down, then apply.
6. Optional: tap **PIN lagao** to set a 4–6 digit app PIN code.
7. Repeat for the other modes, then tap **Add PRIVATE tile** and **Add PUBLIC tile**, or add them from Quick Panel edit mode.
8. Tap **PRIVATE** for Private mode; tap **PUBLIC** to switch between Family and Professional. Both screens change together, each to its own picture.

## Updating

2.4 installs over 2.0, 2.1, 2.2 and 2.3 normally (same permanent signing key) — do not uninstall, your wallpapers and settings stay. Version 1.0 was signed with a temporary debug key, so if you are still on 1.0, uninstall it first, then install this version and re-add your wallpapers.

## Known limits

- The app lock uses your phone's fingerprint/PIN or the optional app PIN — anyone who knows the phone PIN can still open the app with the fingerprint option.
- Samsung **Dynamic Lock screen**, if turned on, can override the lock-screen wallpaper. Turn it off in phone Settings if the Lock picture does not change.
- Uninstalling the app deletes its private wallpaper copies.

## Source code

https://github.com/AryanRG5/rg-drive/tree/rg-wallpaper
