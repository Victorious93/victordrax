<div align="center">

<img src="docs/brand/victordrax_logo_v3_dragon_1024.png" width="200" alt="VictorDrax logo"/>

# VictorDrax

**Set up and drive ANDRAX-NG on Android, with authorization and scope built in.**

<p>
  <a href="https://github.com/Victorious93/victordrax/actions/workflows/android.yml"><img src="https://img.shields.io/github/actions/workflow/status/Victorious93/victordrax/android.yml?branch=main&style=flat-square&labelColor=0B0F1A&logo=githubactions&logoColor=00E5FF&label=CI" alt="CI"/></a>
  <img src="https://img.shields.io/badge/license-Apache--2.0-FF2BD6?style=flat-square&labelColor=0B0F1A" alt="License"/>
  <img src="https://img.shields.io/badge/platform-Android-00E5FF?style=flat-square&labelColor=0B0F1A" alt="Platform"/>
  <a href="https://victorious-framework.pages.dev"><img src="https://img.shields.io/badge/Victorious-Framework-FF2BD6?style=flat-square&labelColor=0B0F1A" alt="Victorious Framework"/></a>
</p>

<p><a href="https://victorious-framework.pages.dev">Victorious Framework</a></p>

</div>

---

An Android app (Kotlin + Jetpack Compose) for setting up and driving the **ANDRAX-NG** penetration-testing environment from [SNAKE Security](https://github.com/snakesec): engagements with recorded authorization, scope-checked tool launches, scan import, findings and reports. Package id: `com.victorious.victordrax`, version 0.2.0.

> ⚠️ **Authorized testing only.** Use this only on systems you own or have written permission to test. The app makes you accept this notice on first launch and keeps it visible in About. All offensive actions are tied to an engagement with a recorded authorization (who, date, document, end date) and a scope; nothing runs against targets outside that scope, and nothing runs after the authorization end date.

## Features

- **Lite Mode (No-Root):** on an unrooted phone with no su, no Shizuku, and no ANDRAX-NG core, Auto enters Lite mode. Settings can force Auto, Full, or Lite. Lite tools are badged **Lite (No-Root)**; ANDRAX-NG tools are badged **Needs Root / Core**. The catalog has a Lite-ready filter. Built-in tools: TCP connect port scanner, HTTP/HTTPS header and TLS inspector, and DNS lookup. Nmap XML import, findings, offline CVE lookup, the explain-only AI helper, the audit log, and Markdown/PDF reports also work without root. Every Lite launch still needs an authorized, in-scope engagement with an end date that has not passed, and every launch or refusal is written to the audit log.
- **Status and install:** shows root (`su`) detection, CPU architecture and free storage, and installs an official ANDRAX-NG Portable `*.tar.xz.cpt` from Download via VictorSuite (BusyBox is detected, not bundled). See [docs/install-core.md](docs/install-core.md). *Fully automatic download of ANDRAX-NG is **Planned**.*
- **Self-check:** More → Self-check (also Settings) runs read-only device checks and copies a Markdown report. In Lite mode the summary says **Lite mode ready**, and root, Shizuku, the root module, and the ANDRAX-NG core are marked Optional (for Full mode). The first rooted-phone checklist is [docs/device-test.md](docs/device-test.md).
- **Engagements and scope:** authorization on record (who, date, signed document, and an end date), scope validation for hostnames, IPv4, IPv6 and CIDR, and an argv-safe command launcher. A hostname is resolved again when a tool or workflow run starts; if an address is outside the IP/CIDR scope, the app warns and asks you to confirm. Imported scan hosts outside scope are flagged and are not saved as findings unless you confirm. Runs stop, and schedules pause, after the end date. Each engagement keeps an append-only, hash-chained audit log of authorization, scope, gate decisions and findings. Open it from the engagement screen to verify the chain and copy or export the log. Secrets and passwords are not written to the log.
- **Kali Top 10 tool screens:** forms for Nmap, sqlmap, THC Hydra, John the Ripper, Aircrack-ng and OWASP ZAP; a Metasploit resource builder; launch-only Burp Suite, Maltego and Wireshark in the VNC desktop. See [docs/top10-tools.md](docs/top10-tools.md).
- **Scan viewer and network discovery:** import nmap XML (`-oX`, XXE-hardened), grepable (`-oG`), JSON or CSV; sortable, filterable tables and host cards with one-tap "create finding". Hosts outside the engagement scope are marked, and saving one as a finding asks you to confirm.
- **Workflows:** playbooks with `{variables}` stored in Room; a run needs an authorized engagement whose end date has not passed, and an in-scope target. Built in: Nmap service scan, passive host recon (whois/dig), top-ports TCP sweep.
- **Scan scheduler:** WorkManager with a scope and authorization guard (including the engagement end date) and notifications. A run after the end date is skipped and the schedule is paused.
- **Findings and reports:** status, tags, evidence and a CVSS 3.1 calculator; executive summary; branded PDF and Markdown export. Reports include the engagement window, authorizer, scope, findings grouped by severity with linked run output, and an audit-trail integrity section (entry count, Verified or Tampered, head SHA-256).
- **Offline CVE lookup:** a bundled catalog of well-known service CVEs and defensive remediation steps. Matching works from a CVE ID or from a product/version string on a finding or Nmap row. Lookup is fully offline. You can import an extra local JSON pack (schema-checked, 1 MiB cap).
- **Explain-only AI helper:** drafts a plain-language finding explanation, a remediation order, and an executive summary. The default backend is an offline assistant. An optional local OpenAI-compatible endpoint is off by default; any API key is encrypted on the device. The helper never runs tools and never changes scope or authorization.
- **BeEF-XSS control panel** and a **MITM proxy console** (`mitmdump` through VictorSuite, with flow import and filters), framed for your own authorized test traffic. BeEF start, connect, module launch and the hook poll each re-check authorization when they run. A module is refused unless every reported browser IP, domain and page host is inside scope. The saved BeEF password is encrypted on the device. When the authorization window ends, polling stops and the panel offers to stop BeEF.
- **afos-ng packages:** browse the bundled catalog and run `afos` install/update inside the ANDRAX-NG chroot via VictorSuite (needs a rooted device with the environment installed).
- **Encrypted backup and restore:** AES-256-GCM with a PBKDF2-HMAC-SHA256 key (210k iterations); merge or replace; a wrong passphrase changes nothing.
- **VNC desktop launcher**, Glance home-screen widgets, and a Shizuku wireless-debugging pairing helper.
- **In-app manual:** More → Manual / Help, a searchable Markdown manual with deep links.

## Run output capture

Tool and workflow runs are recorded in the `tool_runs` table against an engagement. Because VictorSuite
sessions are interactive, the launched command is wrapped so VictorSuite **tees stdout+stderr into a
per-run log file** (under the shared folder in Settings → *Run output capture*, default
`/sdcard/VictorDrax/runs`) and appends an exit sentinel. From **Findings → tool runs**, *Read output*
imports the log directly (where storage access allows) or *Import .log* pulls it in via the Storage
Access Framework; the run then shows its captured output and exit code, and a finding spawned from the
run carries the real output as evidence. Non-interactive `Privilege.exec` runs are captured directly.
The capture folder must be reachable by both apps on a real device.

## Payload & listener builder

More → **Payload & listener builder**. For **authorized testing only**, tied to an authorized
engagement. Build an `msfvenom` payload (pick payload type, an in-scope **target**, LHOST/LPORT, output format, optional stock
encoder + iterations, output folder and filename) and the matching `exploit/multi/handler` listener,
then hand each to VictorSuite. The target is the system under test and must pass the engagement scope
check; LHOST is your listener address and is not a substitute for that target. The builder only *generates* a payload and *starts a listener* for the
operator's own test — it has **no** auto-deploy, spreading, persistence or evasion features. Every
value is validated (payload/format allow-lists, target scope, LHOST, LPORT 1–65535, encoder/iterations, filename,
absolute output path) and the launcher single-quote escapes each argv token. Build and listener both
reload the engagement and require the full authorization record (who, date, signed document, and an
end date still ahead) immediately before anything is sent to VictorSuite. The declared target is
stored on the tool run. The payload build is recorded as a tool run and its output captured (see *Run output capture*).

A payload file already written, and a handler already started, stay in place after the authorization
window ends. The handler keeps accepting callbacks until you quit `msfconsole`. Delete the payload
file in VictorSuite and quit `msfconsole` yourself. Opening a tool from its detail page uses the same
full authorization record. An incomplete record cannot be overridden, and an expired window stays blocked.

## Screenshots

Rendered headlessly with Robolectric (not on a device). Shots of the main screens are in [`docs/screenshots/`](docs/screenshots/).

<p align="center">
  <img src="docs/screenshots/01_dashboard.png" width="150" alt="Dashboard"/>
  <img src="docs/screenshots/02_tools.png" width="150" alt="Tools"/>
  <img src="docs/screenshots/05_engagements.png" width="150" alt="Engagements"/>
  <img src="docs/screenshots/07_report_builder.png" width="150" alt="Report builder"/>
  <img src="docs/screenshots/09_scan_table.png" width="150" alt="Scan table"/>
</p>

## Install

No release is published yet. Download the debug APK from the latest [Android CI run](https://github.com/Victorious93/victordrax/actions/workflows/android.yml) (`victordrax-debug-apk` artifact). minSdk 26. Lite Mode (No-Root) runs on a stock phone. ANDRAX-NG chroot install and the VNC desktop need **uid 0**: Magisk `su`, or Shizuku via [Sui](https://github.com/RikkaApps/Sui).

## Build from source

JDK 17 and the Android SDK (API 34).

```bash
git clone https://github.com/Victorious93/victordrax.git
cd victordrax
./gradlew testDebugUnitTest assembleDebug
```

The APK lands in `app/build/outputs/apk/debug/`. `keystore/debug.keystore` is a **debug-only** key (passwords `android`/`android`) committed so debug builds share one signature. It is not secret and must never sign a release. No release keys or secrets are in this repository.

## Privilege modes and permissions

**Operating mode** (Settings) is Auto, Full, or Lite. Auto enters **Lite Mode (No-Root)** unless an elevated backend (`su` or Shizuku) and the ANDRAX-NG core are both present. **Privilege mode** is separate: Auto prefers root, then [Shizuku](https://shizuku.rikka.app/) (an elevated-shell backend, not bundled; install it separately and grant permission in Settings), then unprivileged. Declared permissions: `INTERNET`, `ACCESS_NETWORK_STATE`, `POST_NOTIFICATIONS`, `FOREGROUND_SERVICE` (data sync), `com.termux.permission.RUN_COMMAND` and `moe.shizuku.manager.permission.API_V23`.

## Terminal: VictorSuite

VictorDrax has no built-in terminal. "Open terminal" and every tool launch open a session in [VictorSuite](https://github.com/Victorious93/VictorSuite) through its Termux-compatible `RUN_COMMAND` intent, entering the ANDRAX-NG chroot when installed. If VictorSuite has not allowed external apps, VictorDrax opens VictorSuite and copies the command to the clipboard instead. See [docs/victorsuite-integration.md](docs/victorsuite-integration.md).

## Optional root module

A small, optional universal flashable module for Magisk, KernelSU and APatch mounts the chroot at boot. The app works the same without it. See [docs/root-module.md](docs/root-module.md).

## Credits

ANDRAX by Weidsom Nascimento / The Cracker Technology. ANDRAX-NG and afos-ng (Apache-2.0) by SNAKE Security. Not affiliated with SNAKE Security. Upstream files are linked, not copied: see [NOTICE](NOTICE) and [THIRD_PARTY.md](THIRD_PARTY.md).

---

## Victorious fleet

VictorDrax is part of the [Victorious Framework](https://victorious-framework.pages.dev), a family of Android and PC tools by Victorious. **Every app works standalone; fleet integrations are optional** and never required.

Related: [VictorSuite](https://github.com/Victorious93/VictorSuite) (terminal and Linux environment), [droidcommand-AI](https://github.com/Victorious93/droidcommand-AI) (fleet controller), [victorious-fleet](https://github.com/Victorious93/victorious-fleet) (index of all fleet apps). The full roster lives in [victorious-fleet](https://github.com/Victorious93/victorious-fleet), and live status is in [fleet-manifest](https://github.com/Victorious93/fleet-manifest).

## Contributing

Issues and pull requests are welcome. Keep changes focused, match the existing code style, never commit secrets or release keys, and keep any fleet integration optional so the app still works on its own. Open a PR against the default branch and wait for CI to pass.

## License

Our code is released under the **Apache License 2.0** (the same as afos-ng); see [LICENSE](LICENSE). Upstream attributions are in [NOTICE](NOTICE) and [THIRD_PARTY.md](THIRD_PARTY.md).

## Security checks

`.github/workflows/security-scan.yml` scans for committed secrets (gitleaks, full git history) and known-vulnerable dependencies (osv-scanner, plus direct Gradle dependencies) on every pull request, on pushes to `main` and weekly. It is report-only: findings show as warnings and in the run summary, with secret values redacted, and never block a merge.
