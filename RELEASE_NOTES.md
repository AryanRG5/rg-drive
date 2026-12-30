# RG Wallpaper Switcher 2.0

**RG Wallpaper Switcher** by HOM Nexora Technology — switch your phone wallpaper instantly between Family, Private and Professional modes, directly from the Quick Settings panel.

## What's new in 2.0

- **Three wallpaper modes:** Family, Private and Professional, each with its own wallpaper collection.
- **Two Quick Settings tiles:** a **PRIVATE** tile that switches straight to Private mode, and a **PUBLIC** tile that toggles between Family and Professional. Both tiles stay in sync and show the active mode.
- **Biometric app lock:** the app opens only with your fingerprint or phone PIN, and screenshots inside the app are blocked so private pictures stay private.
- **Home, Lock or Both:** choose exactly where each wallpaper is applied.
- **Private storage:** picked images are copied into the app's private storage; originals in your gallery are never changed or deleted.
- **Safe switching:** one switch at a time, large images are downsampled to keep memory low, and your mode, target and selected wallpaper are remembered after reboot.

## Download

- **APK:** `RG_Wallpaper_Switcher_2.0.apk` (attached to this release)
- **Version:** 2.0 (versionCode 2)
- **Package:** `com.rg.wallpaperswitcher`

## Requirements

- Android 12 or newer (minSdk 31)
- A screen lock (fingerprint or PIN) set on the phone, for the app lock
- Allow **Install unknown apps** for your browser or file manager to install the APK

## How to use

1. Open the app and unlock it with your fingerprint or PIN.
2. Add wallpapers to the Family, Private and Professional collections.
3. Choose the target: **Home**, **Lock** or **Both** (Both is recommended).
4. Tap **Add PRIVATE tile** and **Add PUBLIC tile**, or add them from Quick Panel edit mode.
5. Tap **PRIVATE** for Private mode; tap **PUBLIC** to switch between Family and Professional.

## Important — updating from 1.0

Version 1.0 was signed with a temporary debug key, so **2.0 cannot install over 1.0**. Uninstall 1.0 first (its in-app wallpaper copies will be deleted), then install 2.0 and re-add your wallpapers. From 2.0 onwards the app uses a permanent signing key, so future updates will install over the previous version normally.

## Known limits

- The app lock uses your phone's fingerprint/PIN — anyone who knows the phone PIN can open the app.
- If the target is only Home or only Lock, the other screen keeps its previous wallpaper.
- Samsung **Dynamic Lock screen**, if turned on, can override the lock-screen wallpaper.
- Uninstalling the app deletes its private wallpaper copies.

## Source code

https://github.com/AryanRG5/rg-drive/tree/rg-wallpaper
