# RG Drive Test 3.17.2 — New Drive Forum Fix Plan

Problem: User tapped New drive, app ended on channel "TeleDrive Drive" (chatId -1006057637364), error channel not forum. Categories cannot be created.

## Live list
- [x] Inspect New drive creation + drive adoption/search-by-title code
- [x] Verify TDLib CreateNewSupergroupChat arg order/polarity from bundled TDLib source
- [x] Remove channel adoption on New drive; force create new forum supergroup
- [x] Ensure exactly 6 topics created (Photos/Videos/Audio/Documents/Archives/Other Files), no General fallback
- [x] Surface real Telegram error if creation fails
- [x] Bump 3.17.2 / versionCode 24, build Test variant via CI, publish GitHub release test-v3.17.2
- [x] Verify download link + exact size; phone test remains user's

Root cause: bundled TDLib 1.8.56 CreateNewSupergroupChat(title,isForum,isChannel,...) verified from AAR class + official docs; creation args were correct. Channel system remained in discovery/listing/stored-drive handling: legacy titled channel could be listed/selected/stored and then forum gate errored. Fix removes channel drives entirely (list/adopt/select/stored), stored channel falls through to forum discovery/create, refresh forgets legacy channel locally (Telegram files untouched), onboarding no longer advances on switch failure, desktop channel checks flipped to group.
