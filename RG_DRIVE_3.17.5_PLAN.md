# RG Drive Test 3.17.5 — Plan / Live List

User order (29 Dec 2026): About me Source Code kyu diya hai, esi cheezein app me nahi deni,
GitHub link bas update ke liye ho.

## Code parha (pehle)
- `ui/.../settings/AboutSection.kt` — About screen: logo/name/version/tagline,
  Updates section (Check for updates, Auto check, Auto download), phir Project section:
  Source Code -> AppLinks.REPOSITORY (GitHub), Join Telegram Group, Donate -> AppLinks.DONATE (GitHub).
- `shared/.../core/update/AppLinks.kt` — REPOSITORY/RELEASES/ISSUES/DONATE GitHub URLs,
  TELEGRAM_GROUP.
- Update check andar se GitHub releases API use karta hai (`UpdateChecker.kt`) — wo rehne
  dena hai, sirf dikhai dene wala link hatana hai.

## Live list
- [x] About se poora Project section remove (Source Code, Join Telegram Group, Donate)
- [x] About me sirf Updates options: Check for updates, Auto check, Auto download
- [x] Unused imports saaf (Code/Coffee/Group icons, donate/source strings, AppLinks import)
- [x] Version 3.17.5 / versionCode 27 (Test app par update, purani RG Drive untouched)
- [ ] Push + tag test-v3.17.5, CI build/release
- [ ] Download link verify, exact size
- [ ] Report: phone par About check user karega (build pass != phone proof)

## Note
- AppLinks.kt file rehne di hai kyun ke update system andar se slug use karta hai;
  app UI me ab koi GitHub/Source Code link nahi dikhega.
- Licence attribution: upstream Apache 2.0 hai, repo me LICENSE/NOTICE maujood hai,
  app ke andar source link lazmi nahi.
