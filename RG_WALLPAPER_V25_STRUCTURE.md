# RG Wallpaper Switcher v2.5 — Structure / Live List

User report (v2.4, 2 dafa kaha): adjustment tool kaam nahi kar raha, pixels
phat rahe hain, wallpaper ki position set nahi ho rahi.

## Root causes (code parh kar)
- Preview frame 9:14 tha, phone screen ~9:19.5 — preview me jo position set
  hoti thi, asal wallpaper par wahi nahi aati thi.
- Apply `desiredMinimumWidth/Height` size par hota tha (aksar screen se double
  width) aur visibleCropHint null tha — Samsung us bitmap ko dobara crop/scale
  karta tha, position shift + pixels soft.
- Har nayi picture auto 2x upscale + tez sharpen hoti thi — fake pixels,
  pixel burst/blur. Asal detail invent nahi hoti.
- Decode poori image scale karke phir crop karta tha (extra interpolation),
  aur har slider move par preview dobara decode hota tha (lag, tool dead lagta).
- Adjustment sirf sliders se tha, drag/pinch gesture tha hi nahi.

## Live creation list
- [x] `CropMath.kt` (new) — ek hi crop math preview + apply dono ke liye:
      crop rect, max zoom (crop screen pixels se chota na ho), drag/pinch
      gesture ko offset/zoom me badalna. Pure logic, unit-tested.
- [x] `AdjustmentUi.kt` — phone-aspect frame, ungli se drag + pinch zoom,
      preview ek dafa decode, Canvas se exact crop rect draw (WYSIWYG),
      crop-quality badge, zoom cap, sliders secondary.
- [x] `Wallpapers.kt` — crop-first decode (scale sirf crop ke baad, sirf
      down), exact screen pixels par apply + visibleCropHint, import par
      auto-upscale band, JPEG quality 98.
- [x] `HdEnhancer.kt` — upscale band; sirf native resolution par halka
      clear/sharpen, pixels nahi phatenge.
- [x] `PremiumUi.kt` / `MainActivity.kt` — thumb double-crop band
      (FillBounds), Home/Lock preview saved crop ke saath.
- [x] Unit tests `CropMathTest` + CI me test run.
- [x] Version 2.5 / versionCode 7, workflow + RELEASE_NOTES.md (English).
- [x] CI build, release wallpaper-v2.5, APK download verify, exact size.
