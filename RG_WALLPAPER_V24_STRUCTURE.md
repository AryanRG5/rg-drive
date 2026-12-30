# RG Wallpaper Switcher v2.4 — Structure / Live List

User reports (v2.3): adjustment nazar nahi aaya ("adjustment kidhr hai"), HD system
kidhar hai jo image ko clear karke Full High Resolution me convert kare.

## Root cause (code read first)
- Adjustment sirf ek chhote AlertDialog me tha, picture tap karne par — user ko mila hi nahi.
- "HD" sirf import par 3840px cap + JPEG 96 tha: chhoti/blurry picture ko upscale,
  sharpen ya clear karne ka koi system tha hi nahi.

## Live creation list
- [x] `HdEnhancer.kt` (new file) — asal HD convert: 2x upscale (max 3840px longest side),
      colour/contrast enhance, unsharp-mask sharpening, JPEG 97 save; resolution read
- [x] `AdjustmentUi.kt` (new file) — full-screen Adjustment screen: bara preview,
      resolution badge, bara "HD Enhance" button (progress ke saath), Zoom/Left-Right/
      Up-Down sliders, Reset, Lagao, Delete, Back
- [x] `MainActivity.kt` — picture tap = full-screen Adjustment (dialog khatam),
      grid ke upar wazeh hint; enhance ke baad preview/tick refresh + toast nayi resolution
- [x] `PremiumUi.kt` — har tile par "HD • Adjust" badge taake feature dikhe
- [x] `Wallpapers.kt` — nayi add hone wali picture auto HD enhance ho jaye
- [x] Version 2.4 / versionCode 6, workflow + RELEASE_NOTES.md (detailed English)
- [x] CI build, release wallpaper-v2.4, APK verified, download link checked
