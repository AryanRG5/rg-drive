H Drive 3.17.19 by HOM Nexora Technology.

Personal cloud storage powered by your own Telegram account, with a Google Drive inspired interface.

## What's new in 3.17.19

- Fixed: a file that finished uploading could start uploading again from zero. That happened when the uploaded copy could not be read back for verification on a weak network — the app deleted the copy and sent the whole file again.
- Now an unverified copy is kept on Telegram and only verified again later. The file is never uploaded a second time just because verification could not finish.
- Only a provably damaged copy (wrong size, wrong bytes, or the file changed during upload) is deleted and uploaded again.
- The same rule covers split files and encrypted files: recorded parts are kept and only verified again.
- The queue shows "Verifying" at 100%, and "Verification pending — will retry" while a copy waits. Opening the app resumes pending verification automatically.
- Manual upload and backup both use the same protection, so no duplicate copy is created.

## Download

Download `H_Drive_Test_3.17.19.apk` from this release and install it over the previous H Drive Test version. Do not uninstall the old Test app — your login, settings and data stay. This Test build installs beside the normal app and does not touch it.

## Requirements

- Android phone
- A Telegram account
- Your own Telegram API ID and API hash from my.telegram.org, entered only in the app and never shared with anyone

## Known limits

- Duplicate or corrupt copies already on Telegram from older versions are not deleted automatically; you can delete those yourself in the Telegram group.
- If the network stays weak, verification stays pending and finishes when the network allows; the file itself is already uploaded.
- Please confirm on your phone that a finished file no longer starts uploading again.
