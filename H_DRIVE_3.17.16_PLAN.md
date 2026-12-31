# H Drive 3.17.16 — Instant background detection fix

## User report (31 Dec 2026)
Downloaded videos were auto-detected before; now detection is slow and a
new video is only picked up after opening the app.

## Root causes found in code
1. `MediaTriggerScheduler` arms a JobScheduler content-trigger job
   (Images + Video only). Trigger jobs cannot be persisted
   (`setPersisted` + trigger URI throws), so the trigger dies on every
   reboot and is only re-armed when the app process starts or the
   hourly sweep runs. Downloads collection (where downloaded videos
   often land, incl. non-MediaStore-video types) was not watched.
2. `MediaSweepWorker` floor was every 60 minutes — with the trigger
   dead/deferred by Samsung battery management, that is the real
   detection delay. App open runs `catchUpBackup()` at once, which is
   why opening the app "fixes" it.
3. `MediaWatchWorker` dropped the scan silently when Telegram start
   failed (`Result.success()`), and when a backup session was already
   running `startBackup` returns BackupAlreadyRunning and nothing
   rescanned afterwards — a video downloaded during a long backup
   waited for the next trigger/sweep.
4. `MediaTriggerService.onStopJob` returned false (do not reschedule).
5. Backup scan evaluated candidates in folder-walk order and only
   enqueued after the whole tree was scanned, so with many files the
   newest download was queued last.

## Live creation list
- [x] 1. MediaTriggerScheduler: also watch Downloads + Audio
      collections (API-guarded), shorter update/max delay.
- [x] 2. MediaStoreWatcher (in-app): same collections.
- [x] 3. BootCompletedReceiver: explicitly re-arm trigger + enqueue
      one catch-up scan on boot (trigger jobs do not survive reboot).
- [x] 4. WorkMaintenanceScheduler: sweep 60 -> 15 minutes
      (WorkManager periodic minimum), re-arms trigger each run.
- [x] 5. MediaWatchWorker: retry on Telegram start failure; if a
      backup is already running, schedule a delayed follow-up scan
      so the new file is not missed. Backoff on the work request.
- [x] 6. MediaTriggerService: onStopJob reschedule = true.
- [x] 7. BackupRepositoryImpl: newest files first in scan order;
      reuse the record lookup instead of querying twice per file.
- [x] 8. Version 3.17.16 / versionCode 38, CI tag test-v3.17.16,
      download verify size/package/version/signing, installs over
      Test 3.17.15, normal app untouched.

## Honest limits
Android/Samsung can still defer background jobs (Doze, app standby,
battery optimisation). 15-minute sweep is the floor; the trigger is
the fast path. If the user force-stops the app, nothing runs until
it is opened again — Android rule, cannot be bypassed. Phone
confirmation (download a video with app closed, see it queue without
opening H Drive) is the user's test.
