# H Drive 3.17.11 — Apple Bento Home UI Plan

Source style (from parent description of X post; X page itself could not be fetched): light Apple bento, pale mint background, white cards, soft shadows, deep teal-green accent, pill toolbar, large circular progress ring, draggable-like rows, easing/spring animations, liquid-glass card.

## Live creation list
- [x] 1. Read Home/dashboard code (HomeScreen, RgDashboard, banner, ring, categories, quick sections, motion)
- [x] 2. `HDriveBentoTheme.kt` — separate file: mint/teal palette, card shape/shadow tokens
- [x] 3. `HDriveLiquidGlassCard.kt` — separate file: liquid-glass card surface
- [x] 4. `HDrivePillToolbar.kt` — separate file: pill toolbar (search/settings actions kept)
- [x] 5. Restyle storage banner: white bento card, large ring, teal accents, data unchanged
- [x] 6. Restyle categories + quick access + recent rows: white cards, soft shadow, spring press, staggered reveal
- [x] 7. Home background pale mint (light) / deep teal-charcoal (dark), bottom nav unchanged functionally
- [x] 8. English + H Drive everywhere check, no duplicate sections
- [ ] 9. Version 3.17.11 / versionCode 33, build via CI test release, verify APK size/link
- [ ] 10. Prototype preview image (mockup from code, labelled, incl. bottom nav)

Rules: functionality/data/logic unchanged; separate code file per section; read code before editing.
