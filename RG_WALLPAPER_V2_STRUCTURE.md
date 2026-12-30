# RG Wallpaper Switcher v2.0 — Structure

- [x] Read v2 ZIP code (MainActivity, Tiles, ModeManager, Wallpapers, manifest, Gradle)
- [x] Replace v1 sources with v2 sources (remove old SwitchTileService.kt)
- [x] Update CI workflow: release build, permanent signing key from repo secrets, publish wallpaper-v2.0
- [x] Detailed English release description (H Drive project style) in RELEASE_NOTES.md
- [ ] Push branch rg-wallpaper, CI build, verify release asset + exact size
- [ ] Phone test by user (tiles, biometric, modes) — cannot be confirmed here

## Signing note
v1.0 was CI debug-signed with an ephemeral runner key, so v2.0 cannot install over v1.0.
v2.0 uses the permanent RG signing key from GitHub secrets; future versions will install over v2.0.
One-time: uninstall v1.0 first (its in-app wallpaper copies are deleted), then install v2.0 and re-add wallpapers.
