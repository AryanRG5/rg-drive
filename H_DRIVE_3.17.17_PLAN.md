# H Drive 3.17.17 — Tap animation on every button

## User order (31 Dec 2026)
"Sab buttons par tap animation effect lagao" — every button gets a
tap/press animation. Includes the 3.17.16 instant-detection fix.

## Code read first
- `RgMotion.kt` already has `rgClickable`/`rgTouchFeedback` (spring
  press scale) but only ~9 call sites use it.
- Material buttons across UI: 59 IconButton, 50 TextButton, 29 Button,
  24 OutlinedButton, 4 FilledTonalButton, 3 FAB, 1 ExtendedFAB,
  1 FilledTonalIconButton, 5 FilterChip, 1 Tab (175 total, 40 files),
  plus 23 `.clickable(` chains. None had press-scale animation.

## Live creation list
- [x] 1. `RgMotion.kt`: new `Modifier.rgTapAnimation()` — pointer
      press detection that does not consume the tap, spring scale
      down on press (0.94) and bouncy spring back on release,
      works on any button without interactionSource plumbing.
- [x] 2. Apply to every Material button/chip/tab call site in ui
      (modifier argument added or chained), imports fixed per file.
- [x] 3. Apply to every `.clickable(` chain (rows/cards/tiles).
- [x] 4. Verify: count transformed sites, no duplicates, CI compile.
- [x] 5. Version 3.17.17 / versionCode 39, CI tag test-v3.17.17,
      download verify size/package/version/signing, installs over
      Test 3.17.15/3.17.16, normal app untouched.

## Honest limits
Animation feel (scale depth/spring) only confirmable on the user's
phone. Disabled buttons still show press scale via pointer detection
even though they do not click — checked in code review; if it looks
wrong on phone, follow-up can gate it.
