# RG Drive Enhancement — Structure / Plan

Base: existing RG Drive (Teldra fork, package com.aryanrg.rgdrive, v3.16.1 code 21). No rebuild. Each section separate file(s), then combined. Build via GitHub Actions (no local Java/SDK), bump versionCode, install-over previous, same signing key.

## Sections
1. Dashboard UI — separate file(s) RgDashboard/RgCategoryGrid; storage banner circular GB actual data, group name/status/change, category grid 6, sections Downloads/Recent/Favorites/Queue/Search/Settings. Status: in progress.
2. Telegram Forum — separate file(s) RgForumTopics; ONE forum supergroup, CreateNewSupergroupChat isForum=true isChannel=false verified, guided manual setup on failure, persist group/topic IDs. Status: in progress.
3. Categories + Routing — DriveCategories 6 topics Photos/Videos/Audio/Documents/Archives/Other Files; MIME+ext routing, ensure topics before upload, no general fallback, duplicate detection preserved. Status: in progress.
4. Restrictions — no Telegram delete/trash/restore/missing warnings; local trash preserved. Status: verify.
5. PIN Security — separate file(s); 4/6 digit, salted hash, setup/confirm/unlock/change/disable, fingerprint alternative. Status: in progress.
6. Google Sign-In + Cloud Backup — separate file(s); reuse GDriveAuth, metadata backup/restore, progress/error/retry, credentials placeholder honest. Status: in progress.
7. Preserve Features — fingerprint, auto backup, background/resume, duplicates, share, themes, folder colours, PDF/Word, speed/ETA, cache exclude, whitelist/blacklist. Status: verify in build.
8. Database — safe migrations only, group/topic IDs, file-message mapping. Status: in progress.
9. Smart Junk/Cache Filter (Section 11) — separate file(s); junk/cache/zero-byte/logs exclusion configurable, MIME+ext+magic-byte+size validation, preserve real user files, Settings toggles/custom lists/counter, pre-upload pipeline, never delete phone files. Status: in progress.
10. Testing/Build — compile via CI, fix errors, APK exact size, phone-only items stated honestly (Telegram group creation, PIN/fingerprint, Google restore). Status: pending sections.

## Files (filled as sections complete)
- Dashboard: TBD
- Forum/Routing: TBD
- PIN/Filter/Google: TBD
