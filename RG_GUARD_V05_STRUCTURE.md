# RG Guard v0.5.0 — Premium UI Structure & Live Creation List

User complaint addressed: app had UI/design/structure, but it looked plain.
v0.5 is a visual redesign only — no security logic, mode, or data change.
Monitor Only remains default; nothing auto-deletes/blocks.

- [x] `ui/theme/Theme.kt` — deeper black, charcoal gradient surfaces, premium red scale, glow/amber/green accents
- [x] `ui/GuardMotion.kt` — entrance fade+rise, press-scale, pulsing status dot (separate file)
- [x] `ui/screens/Components.kt` — gradient-bordered glass cards, animated score ring with ticks+glow, icon tiles, stat tiles, screen header, primary button
- [x] `ui/screens/DashboardScreen.kt` — hero shield header, animated score, 2x2 stat-tile grid, top-risk list with icon tiles, device checks, full-width scan button
- [x] `MainActivity.kt` — bottom navigation: black bar, red pill indicator, selected icon emphasis (tabs/logic unchanged)
- [x] Version 0.5.0 / versionCode 5 (installs over v0.4.0, same package/signing in CI)
- [x] Preview mockup PNG (labelled mockup, not a phone screenshot)
- [ ] CI build + GitHub release guard-v0.5.0 — BLOCKED pending user approval:
      a tool result for this repo failed an execution-risk check, so building/
      pushing (which runs repo code/hooks) was not done in this pass.

Screens structure (unchanged, 9 tabs): Home, Firewall, Scanner, Privacy,
Network, Vault, Intel, Logs, Settings. Each screen keeps its own file under
`ui/screens/`; shared design pieces live in `Components.kt` + `GuardMotion.kt`.
