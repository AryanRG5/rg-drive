# RG Drive

**Your Telegram group as a personal cloud drive. Free and open source.**

RG Drive turns a private Telegram group with topics into your own drive:
every category is a topic (Photos, Videos, Documents, Audio, APK/EXE,
Archives, Web Files, Others), and each uploaded file carries a clean
caption with its category, folder and date — no code text.

## What it does

- **Telegram group + topics as a drive**, with unlimited space and files over 2 GB.
- **Clean captions**: `🎬 Videos | 📁 Folder: DCIM/download | 📅 Date: 2026-12-22`.
- **Auto backup** of your main files only — cache, temp and system files are skipped.
- **Trash, favourites, duplicate detection, fingerprint lock, share.**
- **Music and video players**, gallery, Chromecast cast.
- **Google Drive** support with your own credential.
- **Light, Drive-style interface** with file-type colours.
- Your drives in other apps through Android's file picker.

## Download

Download the latest **RG Drive APK** from this repository's
[Releases](../../releases/latest) and open it on your phone. Android asks
you to allow installing apps from your browser or file manager the first
time. Requires Android 8.0 or newer.

## First sign-in

RG Drive needs your own Telegram API credentials, which are free:

1. Open [my.telegram.org](https://my.telegram.org) and sign in.
2. Create an app under **API development tools** to get an `api_id` and `api_hash`.
3. Enter them in RG Drive and sign in with your phone number.

## Building

```bash
./gradlew :android:assembleReview -PsplitAbis=false -Pabi=arm64-v8a
```

## Licence

Apache License 2.0, see [LICENSE](LICENSE) and [NOTICE](NOTICE).
