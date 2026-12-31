# H Drive 3.17.15 — Clear not backed up visible on front

User report (31 Dec 2026): Home/front shows "5 files not backed up" but
Upload queue only shows Finished — no Clear button to clean the front.

## Root cause (code read)
- Home count = totalFiles - backedUpCount (FileDao aggregates), which
  includes local-only file rows (backupState NONE/FAILED, messageId NULL)
  that have NO transfer row at all.
- Queue "Clear not backed up" button only rendered when
  state.failed.isNotEmpty() (FAILED transfers), and menu item disabled
  otherwise. With only Finished transfers, button is invisible.
- clearNotBackedUp() only deleted FAILED/CANCELLED transfers and file
  rows tied to them; local-only NONE/FAILED rows stayed, so front never
  cleaned. Cancelled backups also were not remembered as stopped by
  clear (filter only included FAILED).

## Live creation list
- [x] 1. FileDao: notBackedUpLocalFiles() + deleteNotBackedUpLocalFiles()
      (localPath set, messageId NULL, not trashed, backupState NONE/FAILED,
      no QUEUED/RUNNING/PAUSED transfer). Phone files never deleted.
- [x] 2. StoppedBackupFiles: remember local-only files as FILE_PATH
      exclusions; clear also remembers CANCELLED backups. Re-backup only
      via Settings > Exclusions permission.
- [x] 3. TransferRepositoryImpl.clearNotBackedUp clears transfers +
      local-only rows together.
- [x] 4. Home BackupCard: visible "Clear not backed up (N)" button on the
      front whenever not-backed-up count > 0, with confirm dialog.
- [x] 5. Upload queue: Clear button at very top, always visible (even
      only Finished), menu item always enabled. No duplicate button.
- [x] 6. Test: local-only NONE row cleared, active/backed-up kept.
- [x] 7. Version 3.17.15 / versionCode 37, CI tag test-v3.17.15,
      download verify size/package/version/signing, installs over Test
      3.17.14, normal app untouched.

Honest limit: phone confirmation is the user's (tap Clear on Home,
front count goes clean, files stay on phone).
