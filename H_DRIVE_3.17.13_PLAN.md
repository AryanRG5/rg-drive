# H Drive 3.17.13 — Clear not-backed-up, duplicate + corrupt video fix

User order (31 Dec 2026): files that did not back up should be clearable so
the front is clean; sometimes one video uploads twice and one corrupt video
appears from nowhere.

## Root causes found in code
- Clear: "Clear finished" only deletes COMPLETED/CANCELLED rows and its menu
  item is enabled only when a completed row exists. FAILED (not backed up)
  rows can never be cleared, so the front stays dirty forever.
- Corrupt: single (non-split, non-encrypted) uploads were marked VERIFIED
  without any check (`UploadCheck.VERIFIED` unconditionally). A video still
  being recorded/downloaded uploads as a partial snapshot and lands corrupt.
  Split parts were built without checking the scratch part reached full size.
- Duplicate: (a) a retry after Telegram already accepted the file re-uploads
  because nothing checks "already backed up, unchanged" first; (b) the same
  video content at a second path uploads again — backup adoption only matched
  unlinked rows by name, never identical content already in the drive;
  (c) a damaged copy whose delete fails stays, then the retry adds a second.

## Live creation list
- [x] 1. `ClearNotBackedUpButton.kt` (separate UI file) + visible button in
      the failed section and menu: clears FAILED/CANCELLED upload/backup
      entries only. Phone files never deleted; stopped files stay stopped
      (exclusions kept, failed backups remembered before clearing) so they
      do not return on the next scan without permission.
- [x] 2. `UploadIntegrityGuard.kt` (separate file): source snapshot
      (size + modified time); a file that changes during upload, or is still
      being written, is not accepted as backed up.
- [x] 3. Every single upload is verified after sending (remote size + first
      bytes), plain ones too — not only encrypted/split. Damaged or changed
      source: remote copy deleted, upload fails and retries the final file.
- [x] 4. Split parts: scratch part must reach its full plain size before it
      is sent; short part = source changed, nothing corrupt is uploaded.
- [x] 5. Duplicate guard: already-backed-up unchanged file completes without
      uploading again; identical content (same size + SHA-256) already in
      the drive is adopted for backup instead of uploading a second copy.
- [x] 6. Tests for the integrity guard + clear-not-backed-up queries.
- [x] 7. Version 3.17.13 / versionCode 35, Test build via CI
      (com.aryanrg.rgdrive.test, installs over Test 3.17.12, normal app
      untouched), verify APK size/link. English/H Drive everywhere.

Honest limit: copies already duplicated/corrupt on Telegram from before are
not auto-deleted (user control); this stops new ones. Phone confirmation is
the user's.
