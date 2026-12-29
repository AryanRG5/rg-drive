# H Drive Test 3.17.6 — Plan / Live List

Orders (29 Dec 2026), 3.17.5 ke baad:
1. About: Source Code/GitHub link remove, sirf update options (3.17.5 me ho gaya, is build me bhi rahega)
2. Home rearrange exact: banner (Nexora logo banner se remove, app bar logo rahe),
   backup progress, categories 3-column, Recent, Quick Access 2-column, bottom nav.
   Quick Access sirf: Downloads, Favorites, Upload queue, Google Drive, Trash.
   Offline -> Downloads me merge, Transfer history -> Upload queue se reachable.
   Search/Settings cards aur purani bottom list remove.
   Connected app bar ke neeche scroll par clipped fix, small screens, no logic change.
3. App name har visible jagah H Drive (launcher, title, About, banner), package same.
4. Captions/tags me #teledrive ki jagah #hdrive.
5. App ke notes/captions/error messages sirf English, Roman Urdu strings replace.

## Live list
- [x] Home order + quick access + banner logo remove + Connected clip fix
- [x] H Drive rename visible (strings, launcher label, banner/About/title)
- [x] #hdrive captions/tags (purane #teledrive markers parhne me compatible)
- [x] Roman Urdu user-visible strings -> English
- [x] Version 3.17.6 / versionCode 28
- [ ] Push + tag test-v3.17.6, CI release, link/size verify
- [ ] Report (phone test user karega)

## Notes
- Package com.aryanrg.rgdrive.test same, Test app par update hoga.
- Internal package/class names nahi badle (logic/data mehfooz).
- Purane Telegram markers (#teledrive-*) reading me rakhe taake purana data mile;
  naye likhne me #hdrive-* hoga.

## Logo2 (3.17.7)
- [ ] Approved logo2 as H Drive logo: app bar, About, launcher icons
- [ ] Version 3.17.7 / versionCode 29, tag test-v3.17.7

## No duplicates (3.17.8)
- Connected sirf banner pill me (app bar subtitle remove)
- App name sirf app bar me (banner title remove)
- Drive switch sirf banner Change se (app bar avatar remove)
- Backed-up/pending counts sirf backup card me (banner stats se remove)
- Skeleton naye Home order jaisa, purani collection rows nahi
