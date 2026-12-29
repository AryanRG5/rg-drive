# RG Drive 3.17.4 — Backup Start Date/Time Plan

User ki baat: backup sirf chuni hui date/time se aage ki files ka ho
(masalan 26 Feb 2025 se), us se pehle ki files nahi — chahe saare
folders select kar lo. Manual upload par asar nahi.

## Live creation list
- [x] 0. Code parha: backup scan `BackupRepositoryImpl.runBackup`
      (auto/scheduled/manual-backup sab yahi se), manual upload alag
      rasta hai (`FileRepositoryImpl`), Smart Filter ka store/settings
      pattern dekha
- [x] 1. `BackupStartDateFilter.kt` (alag file, pure logic + test)
      - file ki modified date/time < start date/time => skip
      - barabar ya baad wali => backup
      - date maloom na ho (0) => skip nahi (data loss se bachao)
- [x] 2. `BackupStartDateStore.kt` (alag file, DataStore)
      - on/off, start date/time (epoch ms), skipped counter
        (total + last scan)
- [x] 3. `BackupStartDateSettingsSection.kt` (alag UI file)
      - Settings > Backup me section, date picker phir time picker,
        clear/off, skipped count dikhana
- [x] 4. Join: `BackupRepositoryImpl` scan me date check sab se pehle
      (folder selection se farq nahi parta), skipped count record,
      session ke skippedFiles me shamil; manual upload untouched
- [x] 5. Version 3.17.4 / versionCode 26, unit test likha (local Java nahi, CI build se verify)
- [ ] 6. GitHub test release publish, link + exact size verify

## Notes
- Sirf backup scan par lagega; haath se pick ki hui file (manual
  upload) hamesha upload hogi.
- Purani files delete nahi hongi, sirf backup se skip hongi.
- Pehle se backup shuda files par asar nahi.
