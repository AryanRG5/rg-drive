# RG Wallpaper Switcher

## APK banana
1. Android Studio (latest) > Open > ye folder. Gradle sync hone do (pehli baar internet chahiye).
2. Agar SDK 35 maange to install kar do.
3. Build > Build Bundle(s) / APK(s) > Build APK(s).
4. APK: app/build/outputs/apk/debug/app-debug.apk
5. Phone par copy karke install karo ("Install unknown apps" allow karna parega).

## Use
1. Family aur Private dono mein wallpapers add karo, target "Both" rakho.
2. Quick Panel > edit (pencil/+) > PRIVATE aur PUBLIC dono add karo.

## Test checklist
Home/Lock/Both, tile toggle, locked phone par tile, reboot ke baad mode, bari photo.

## Limits
- App lock phone ke fingerprint/PIN se hai. Jise phone ka PIN pata hai wo app khol sakta hai.
- App ke andar screenshots block hain.
- Target sirf Home ya Lock ho to dusri screen ka purana wallpaper waisa hi rehta hai.
- Samsung "Dynamic Lock screen" on ho to lock wallpaper override ho sakta hai.
- Uninstall karne par app ki copies delete ho jati hain.

## v2 test (phone par)
1. Purani app ke upar install karo (same computer/debug key), uninstall mat karo. Images aur settings check karo.
2. PRIVATE tile: Private lage. PUBLIC: Family > Professional > Family.
3. PRIVATE ke baad PUBLIC: Family aaye. Dono tiles ke labels sync hon.
4. Jaldi jaldi taps, khali collection, locked phone, reboot, Home/Lock/Both.

## v2.1
- Har mode ka Home wallpaper aur Lock wallpaper alag alag hai. App mein "Home wallpaper" / "Lock wallpaper" chun kar us screen ki pictures add/select karo.
- Switch (mode button ya tile) dono screens par un ki apni picture lagata hai.
- 2.0 se update par purani collection ek dafa Home aur Lock dono mein copy ho jati hai, kuch delete nahi hota.
