# Honest Limitations (detection vs prevention)

| Capability | v0.1 | Why |
|---|---|---|
| App risk scoring + evidence | ✅ Detect | PackageManager public APIs |
| Accessibility / device-admin listing | ✅ Detect | AccessibilityManager / DevicePolicyManager |
| Permission audit | ✅ Detect | Granted-permission flags |
| Root indication | ⚠ Detect (best effort) | Hidden root can evade su/test-keys checks |
| Verified-boot state | ⚠ Where exposed | Not a public API on all devices |
| Block app network traffic | ❌ Phase 2 | Needs VPNService firewall |
| Remove/quarantine malware | ❌ By design + platform | User-control rule; non-root apps cannot force-remove |
| Revoke other apps' permissions | ❌ Platform | Needs root/ADB/system privilege |
| See inside other apps / TLS content | ❌ Platform | Sandbox; RG Guard will not do silent TLS interception |
| Detect every spyware technique | ❌ Impossible non-root | Zero-days, kernel exploits, hidden accessibility abuse need OS/Play Protect |

RG Guard never claims complete protection. It makes risk visible with
evidence and leaves every destructive decision to the user.

## v0.2 firewall limits
IPv4 + plain DNS only. DNS-over-HTTPS/TLS inside apps and IPv6 can bypass DNS filtering. Enabling the firewall replaces any other VPN. Per-app attribution uses Android connection-owner UID (Android 10+); unknown owners are logged as Unknown app and never auto-blocked.

## v0.3 intel limits
WireGuard tunnel is not run simultaneously with the firewall (single Android VPN slot); config import/status only. Signature scan is YARA-like local rules, not the YARA engine or a malware database. IP reputation is local classification, no cloud feed. LAN discovery can miss devices that block probes.
