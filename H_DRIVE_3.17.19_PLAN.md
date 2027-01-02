# H Drive 3.17.19 — Upload end ke baad dobara start na ho

## User order (2 Jan 2027)
"Ek file end hoti hai phir se upload start ho jati hai" -> "Bhai is ko fix kro"
Code samne isi chat me dikhana hai.

## Root cause (code parh kar confirm karna hai)
Upload Completed ke baad verify hota hai. `check != VERIFIED`
(DAMAGED ya UNVERIFIED dono) par remote copy delete +
TransferOutcome.Failed, drainer retry karta hai, poori file zero se
dobara upload. UNVERIFIED aksar sirf weak net / document ya range
fetch timeout (90s) se hota hai — file asal me theek ho sakti hai,
phir bhi poori file dobara jati hai.

## Required behaviour
1. DAMAGED (size mismatch, head/tail bytes mismatch, source changed
   during upload) par hi remote copy delete + re-upload retry.
2. UNVERIFIED par remote copy delete NA ho, poori file dobara upload
   NA ho. Sirf verification dobara try ho. Pending-verification
   record app restart ke baad bhi bache (remote chat/message id,
   file id, expected size/hash). Retry par pehle existing Telegram
   copy verify/adopt ho. VERIFIED -> BACKED_UP + backup record +
   superseded old copy delete (existing rules). Baad me DAMAGED ->
   tab delete + re-upload.
3. Split-parts path par bhi yahi rule: UNVERIFIED parts
   discard/re-upload na hon, sirf verify retry; DAMAGED par
   discard + retry.
4. Encrypted path consistent.
5. Existing pending-message adoption reuse, duplicate na bane.
   Manual upload + backup dono cover.
6. Queue/UI me English status "Verifying" /
   "Verification pending — will retry", naya duplicate section nahi.
   English only, H Drive har jagha.
7. Bugs Auto Fixer / app open par pending verification resume.
   Phone files ya Telegram copies auto-delete kabhi nahi.

## Live creation list
- [x] 1. Relevant saara code parhna: TransferExecutor,
      UploadVerifier, TransferQueueDrainer, TransferDao, FileDao,
      TransferEntity, FileEntity, BackupState, PartUploader
      (split), pending-message adoption, BugAutoFixer, UI status.
- [x] 2. Pending verification design (alag code file): record +
      store jo restart survive kare, bina destructive migration.
- [x] 3. TransferExecutor plain path: DAMAGED vs UNVERIFIED alag.
- [x] 4. Split-parts path: DAMAGED vs UNVERIFIED alag.
- [x] 5. Encrypted path consistent.
- [x] 6. Retry/adoption: pending copy pehle verify, upload nahi;
      manual + backup dono.
- [x] 7. UI status English me (Verifying / Verification pending).
- [x] 8. BugAutoFixer/app-open resume hook.
- [ ] 9. Tests: UNVERIFIED no delete/no re-upload sirf verify
      retry; baad me VERIFIED -> backed up; DAMAGED delete+retry;
      split UNVERIFIED; pending record restart survive.
- [ ] 10. Version 3.17.19 / versionCode 41, CI tag test-v3.17.19,
      asset H_Drive_Test_3.17.19.apk, release notes English/H Drive
      detailed, APK download verify (exact size, package, version,
      signing cert previous jaisa), local copy your_files me.
      Test ke upar install, normal app untouched.
- [ ] 11. Code report file + report me actual code snippets
      paste-ready (user ko chat me dikhane ke liye).

## Honest limits
- Purani duplicate/corrupt copies Telegram par pehle se hain, auto
  delete nahi hongi (user control).
- Phone test user ka hoga; pakka claim nahi.
