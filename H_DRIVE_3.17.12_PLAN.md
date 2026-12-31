# H Drive 3.17.12 — Stop one backup file, others keep syncing

User order (31 Dec 2026): if he does not want a backup, stop that one only;
sync must not stop, the rest continue. Cancelled files must not back up again
without his permission.

## Root cause found in code
- Home backup card Pause/Cancel act on the whole backup session
  (`BackupRepositoryImpl.pauseBackup/cancelBackup`), so stopping from Home
  stops everything. Per-file pause/cancel exists only in Upload queue.
- Cancelling a backup file deletes its file record
  (`FileDao.deleteCancelledBackupEntries`) and no backup record exists yet,
  so the next auto-backup scan sees the file on disk as new and queues it
  again. Cancelled files come back without permission.

## Live creation list
- [x] 1. `StoppedBackupFiles.kt` (separate file): remembering a stopped
      backup file as a FILE_PATH exclusion (existing exclusions table, no DB
      migration), deduped, batch-safe. Removing/disabling it in
      Settings > Exclusions is the user's permission to back up again.
- [x] 2. Individual cancel in Upload queue remembers that one file;
      queue/sync keeps running for the rest (drainer already claims next).
- [x] 3. Cancel all (queue) and Cancel backup (Home) remember every
      cancelled backup file, so none returns on the next scan.
- [x] 4. Folder pause/remove does NOT remember files: the folder switch is
      the permission control, unpausing resumes that folder.
- [x] 5. Trash cancel does NOT remember files (restore must work).
- [x] 6. Backup scan checks stopped files in O(1) via a path set, so many
      stopped files do not slow the scan.
- [x] 7. Home backup card gets a visible "Stop one file" button opening the
      Upload queue; cancel dialog text says cancelled files stay stopped
      until allowed in Settings > Exclusions. English only.
- [x] 8. Tests for stopped-file remembering + scan skipping.
- [x] 9. Version 3.17.12 / versionCode 34, Test build via CI
      (com.aryanrg.rgdrive.test, installs over Test 3.17.11, normal app
      untouched), verify APK size/link.

Rules: read code before editing; separate file per section; English/H Drive
everywhere; no duplicate sections; phone confirmation is the user's.

## Added orders (31 Dec 2026)
- Sync stop separate, backup stop separate, every function separate.
- Auto cache clear.

## Live list (added)
- [x] 10. `syncStopped` preference + SyncRepository stop/resume: stopping
      sync aborts the running sync safely (no pruning of unseen files),
      blocks auto sync/live changes until resumed, backup untouched.
- [x] 11. Separate Home sync card (`HDriveSyncControlCard.kt`): Stop sync /
      Resume sync, independent of backup Pause/Cancel/Stop-one-file.
- [x] 12. Auto cache clear: `autoCacheClearEnabled` preference (default on),
      Settings switch, daily worker + in-app loop clear temp cache and
      enforce the cache limit automatically; user files/backup data never
      touched, in-use staging never deleted.
