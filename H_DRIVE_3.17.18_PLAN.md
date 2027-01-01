# H Drive 3.17.18 — Bugs fix + Auto Bug Fixer

## User order (1 Jan 2027)
"Bugs fixer or baqi cheze thk kro" + code samne dikhaya karo.
Bugs: 1 file not backed up clear nahi hoti, file konsi hai show nahi
hoti, kabhi double video upload, kabhi corrupt video.

## Root causes (code parh kar, previous report)
1. Home count = total - backedUp, Clear query sirf NONE/FAILED +
   localPath NOT NULL + no live transfer. UPLOADING/QUEUED phansi row,
   localPath null row count me aati, clear nahi hoti. Clear pehle
   delete, phir syncFileStates — pehli tap sirf state NONE karti.
   Exclusion chatId/path-form mismatch se file scan me wapis.
   Home par file ka naam/path dikhane ka koi rasta nahi.
2. Duplicate: retry blind (Telegram le chuka, confirmation nahi mili),
   badli file par purani copy delete nahi (backup), 512MB+ hash nahi
   to identical guard band, delete fail chup chaap.
3. Corrupt: plain upload live file se, settle sirf 4s, verify sirf
   pehla 1MB, UNVERIFIED bhi backed-up maan liya jata.

## Live creation list
- [x] 1. Unified clearable definition (FileDao + HomeAggregates):
      messageId NULL, trashed NULL, no live QUEUED/RUNNING/PAUSED
      transfer — state/localPath ki qaid khatam. Count, list aur
      delete ek hi predicate.
- [x] 2. Home par not-backed-up files ki list (naam, path, state)
      Clear confirm dialog me; button count = clearable count.
- [x] 3. clearNotBackedUp: pehle repair/sync, phir remember+delete,
      phir sync — ek tap me front clean.
- [x] 4. Exclusion path normalize (/sdcard -> /storage/emulated/0,
      lowercase) store + scan dono taraf; chat mismatch par bhi
      stopped file scan me skip (enabled FILE_PATH sab chats se
      sirf stopped-check ke liye).
- [x] 5. Auto Bug Fixer system (alag file BugAutoFixer.kt):
      app start / recover par chale — phansi QUEUED/UPLOADING state
      repair, backed-up state repair, phantom rows (no message, no
      local path, no live transfer) delete, orphan backup records
      delete, RUNNING orphan requeue. Report counts log me.
      Phone files / Telegram copies kabhi auto delete nahi.
- [x] 6. Duplicate guard mazboot: har size par hash up front
      (512MB limit khatam), badli file par purani Telegram copy
      verified nayi copy ke baad delete (backup par bhi), split
      parts content badalne par discard, Started temporaryMessageId
      save + retry se pehle Telegram par mojood copy check/adopt,
      delete 3 dafa retry.
- [x] 7. Corrupt guard mazboot: plain upload staging copy se
      (copy ke doran source badle to fail/retry), settle 4s -> 15s
      do snapshot check, verify head + tail (plain), UNVERIFIED
      backed-up nahi mana jayega — remote delete retry + transfer
      retry.
- [x] 8. Tests: clearable stuck states (UPLOADING/QUEUED no transfer,
      localPath null, PAUSED stays), auto fixer phantom/repair,
      path normalize, integrity settle/tail logic jahan unit ho sake.
- [ ] 9. Version 3.17.18 / versionCode 40, CI tag test-v3.17.18,
      download verify size/package/version/signing, Test ke upar
      install, normal app untouched.
- [ ] 10. Code report file: har file ka change + diff summary user
      ko dikhane ke liye.

## Honest limits
- Purani duplicate/corrupt copies Telegram par pehle se hain, auto
  delete nahi hongi (user control) — nayi banne se rukengi.
- Staging copy ke liye phone par file jitni khali jagah chahiye;
  jagah kam ho to upload fail/retry hoga, corrupt nahi jayega.
- Hash har bari file par pehle niklega: bari video par upload shuru
  honay me thoda waqt lagega, duplicate rokne ke liye zaroori hai.
- Phone test user ka: 1 file clear, list me naam, duplicate/corrupt
  dobara na banna.
