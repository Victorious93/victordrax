# Roadmap — VictorDrax

Version 0.2.0 has the features listed in the README, with CI green. Nothing has been confirmed on a real rooted
phone with ANDRAX-NG installed.

## D1 — Prove it on a device

Checklist: [docs/device-test.md](docs/device-test.md). More → Self-check is the read-only first step.

- [ ] Install the debug APK and root module on a rooted test phone with ANDRAX-NG, and run one engagement end to
      end: authorize, scope, Nmap scan, import, finding, report. Record what works.
- [ ] Confirm run output capture works with the real storage permissions of both apps.

## D2 — Tighter authorization

- [x] Add an authorization **end date** to engagements. Today an engagement records who authorized it and when, but
      has no expiry, so a schedule keeps firing after the test window closes. Refuse runs and pause schedules after
      the end date.
- [x] Note in the UI that hostname scope entries are matched by name: a hostname in scope can resolve to an address
      outside the authorized range. Consider resolving and re-checking IPs before a scan.

## D3 — Planned features

- [x] Portable core install from a local official `*.tar.xz.cpt` in Download (see [docs/install-core.md](docs/install-core.md)). The app does not download or redistribute the core.
- [ ] Fully automatic, checksum-verified download and setup of ANDRAX-NG (README: Planned).

## D4 — Release

- [ ] Release signing from CI secrets, a first GitHub Release of the APK and module zip. Needs the owner's say-so.

---
*Victorious Framework*
