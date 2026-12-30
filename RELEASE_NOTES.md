# RG Wallpaper Switcher 2.1

**RG Wallpaper Switcher** by HOM Nexora Technology — switch your phone wallpaper instantly between Family, Private and Professional modes, directly from the Quick Settings panel.

## What's new in 2.1

- **Separate Home and Lock wallpapers:** every mode now keeps its own **Home** wallpaper and its own **Lock** wallpaper. Set a different picture on each screen — switching a mode applies the Home picture to the Home screen and the Lock picture to the Lock screen.
- **Home / Lock selector in the app:** pick **Home wallpaper** or **Lock wallpaper**, add pictures to that screen's collection, and tap a picture to set it on that screen. The selected Home and Lock pictures are shown side by side so you can see both at a glance.
- **Your 2.0 wallpapers are kept:** updating from 2.0 copies your existing collection into both Home and Lock once, so nothing is lost. After that, Home and Lock can be changed independently.
- The old Home / Lock / Both target choice is removed — a switch always sets both screens, each with its own picture. The PRIVATE and PUBLIC tiles work exactly as before.

## Download

- **APK:** `RG_Wallpaper_Switcher_2.1.apk` (attached to this release)
- **Version:** 2.1 (versionCode 3)
- **Package:** `com.rg.wallpaperswitcher`

## Requirements

- Android 12 or newer (minSdk 31)
- A screen lock (fingerprint or PIN) set on the phone, for the app lock
- Allow **Install unknown apps** for your browser or file manager to install the APK

## How to use

1. Open the app and unlock it with your fingerprint or PIN.
2. Choose a mode tab: **Family**, **Private** or **Professional**.
3. Tap **Home wallpaper**, add pictures, and tap one to set it as that mode's Home picture.
4. Tap **Lock wallpaper**, add pictures, and tap one to set it as that mode's Lock picture.
5. Repeat for the other modes, then tap **Add PRIVATE tile** and **Add PUBLIC tile**, or add them from Quick Panel edit mode.
6. Tap **PRIVATE** for Private mode; tap **PUBLIC** to switch between Family and Professional. Both screens change together, each to its own picture.

## Updating

2.1 installs over 2.0 normally (same permanent signing key) — do not uninstall, your wallpapers and settings stay. Version 1.0 was signed with a temporary debug key, so if you are still on 1.0, uninstall it first, then install this version and re-add your wallpapers.

## Known limits

- The app lock uses your phone's fingerprint/PIN — anyone who knows the phone PIN can open the app.
- Samsung **Dynamic Lock screen**, if turned on, can override the lock-screen wallpaper. Turn it off in phone Settings if the Lock picture does not change.
- Uninstalling the app deletes its private wallpaper copies.

## Source code

https://github.com/AryanRG5/rg-drive/tree/rg-wallpaper
