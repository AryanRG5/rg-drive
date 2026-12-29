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

## Additions (same build)
- [x] 7. HOM logo main jaghon par: `RgBrandLogo.kt` alag component;
      home top bar me RG Drive title ke saath (corner), banner me pehle
      se hai, About me bara logo
- [x] 8. Touch + scroll animations: `RgMotion.kt` alag file
      (press scale spring + scroll-down reveal), settings rows aur
      home list items par; dashboard tiles par pehle se hai
- [x] 9. Auto update check fix: Android me repositories khaali list thi
      (check kabhi hota hi nahi tha) — ab GitHub AryanRG5/rg-drive
      releases se, Test app ko test-v* aur normal app ko v* release,
      notify + download dialog pehle se hai; sirf public GitHub API
      read, koi personal data nahi bheja jata
- [x] 10. Backup timer fix: code parha — gate logic theek thi lekin
      timer setting badalne par transfer queue dobara kick nahi hoti thi
      (off karne par bhi purana resume delay chalta rehta), aur window
      khulne par sirf queued transfers chalte thay, naya scan nahi hota
      tha. Fix: timer change par rekick, resume worker window par scan
      + kick, app start par window resume schedule.
