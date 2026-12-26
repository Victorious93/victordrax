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
- [x] Accept IPv6 addresses and IPv6 CIDR in scope. Entries are validated and stored in compressed form, and the
      in-scope test covers both address families.
- [x] Re-check a hostname when a tool or workflow run starts, not only on the scope screen. Resolve it (IPv4 and
      IPv6) and, if an address is outside the engagement's IP/CIDR entries, warn and require confirmation. A
      scheduled run that resolves to a new outside address is held and the operator is told, rather than started.
- [x] Flag hosts in an imported scan (including Nmap) that are outside the engagement scope, show them in the
      import UI, and require confirmation before saving one as a finding.
- [x] Keep a tamper-evident, append-only audit log per engagement (hash chain, verifier, Audit Log screen)
      and include that trail in the Markdown and PDF engagement report.
- [x] Offline CVE and remediation lookup, with finding/Nmap matching and an optional local JSON pack import.
- [x] Explain-only AI triage and writing helper (offline assistant by default; optional local endpoint).
- [x] Lite Mode (No-Root): Auto / Full / Lite operating mode, catalog badges and Lite-ready filter, built-in TCP connect scanner, HTTP/TLS inspector, and DNS lookup, with the same authorization, scope, end-date, and audit-log gates. Self-check reports Lite mode ready and marks the Full-mode stack Optional.

## D3 — Planned features

- [x] Portable core install from a local official `*.tar.xz.cpt` in Download (see [docs/install-core.md](docs/install-core.md)). The app does not download or redistribute the core.
- [ ] Fully automatic, checksum-verified download and setup of ANDRAX-NG (README: Planned).

## D4 — Release

- [ ] Release signing from CI secrets, a first GitHub Release of the APK and module zip. Needs the owner's say-so.

---
*Victorious Framework*
