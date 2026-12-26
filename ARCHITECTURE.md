# Architecture — VictorDrax

Single `:app` module (Kotlin, Compose, Room, WorkManager, Glance widgets) plus an optional shell root module in
`module/`. Packages under `app/src/main/java/com/victorious/victordrax/` (Shizuku AIDL in `app/src/main/aidl/`):

| Package | What |
|---|---|
| `data/` | `Scope` (IPv4/IPv6, CIDR, hostname), `ImportScope` (out-of-scope hosts in imported scans), `Validation` (argv allow-lists and escaping), `Root`, `Checksum`, `SettingsRepo` |
| `db/` | Room database: engagements, findings, tool runs, playbooks, audit log |
| `engage/` | Engagement screens and authorization record (who, date, signed document URI) |
| `privilege/` | `Privilege`, `PrivilegeMode`: Auto prefers root, then Shizuku, then unprivileged |
| `shizuku/` | `ShizukuGate`, `ShizukuShell`, `ShellUserService` (elevated shell through Shizuku) |
| `terminal/` | `TerminalLauncher`: sends commands to VictorSuite via `RUN_COMMAND`, clipboard fallback in the foreground |
| `tools/` | Top 10 tool forms and specs, `ToolCatalog`, payload and listener builder, output parsers |
| `scan/`, `network/` | Scan import (nmap XML/grepable, JSON, CSV), host tables and discovery |
| `workflow/` | Playbooks with `{variables}` |
| `schedule/` | `ScheduleWorker` (WorkManager): re-checks authorization and scope when it fires, then sends steps to VictorSuite |
| `capture/` | Run output capture: VictorSuite tees output to a per-run log that VictorDrax imports |
| `audit/` | Append-only engagement audit log, SHA-256 hash chain, verifier, Audit Log screen |
| `findings/`, `report/` | Findings, evidence, CVSS 3.1 calculator, PDF and Markdown reports |
| `cve/` | Offline CVE/advisory catalog, matcher, SAF import, lookup screen |
| `ai/` | Explain-only triage helper: offline assistant, optional local endpoint, encrypted API key |
| `lite/` | Lite Mode (No-Root): operating-mode detection, TCP connect scanner, HTTP/TLS inspector, DNS lookup, shared engagement gate |
| `beef/`, `mitm/` | BeEF-XSS control panel and `mitmdump` console (through VictorSuite) |
| `afos/` | afos-ng package catalog and install/update inside the chroot |
| `install/` | Portable core install (local `*.tar.xz.cpt` via VictorSuite tar/xz) and the URL rootfs worker. Automatic download is still planned |
| `desktop/` | VNC desktop launcher |
| `pairing/` | Shizuku wireless-debugging pairing helper |
| `backup/` | Encrypted backup and restore (AES-256-GCM, PBKDF2-HMAC-SHA256, 210k iterations) |
| `dash/`, `widget/`, `manual/`, `ui/` | Dashboard, home-screen widgets, in-app Markdown manual, theme and components |
| `diag/` | Read-only self-check: pass / warn / fail for this phone, and a Markdown report |

## Run path

```
Tool form / workflow / schedule / payload builder / BeEF
  -> Engagement.isAuthorized && Scope.inScope(target)      (refuses otherwise)
  -> hostname: resolve A and AAAA; an address outside IP/CIDR scope needs confirmation
  -> Validation (allow-lists, argv escaping)
  -> TerminalLauncher -> VictorSuite RUN_COMMAND -> ANDRAX-NG chroot (when installed)
  -> RunCapture: output teed to <capture folder>/<run>.log + exit sentinel -> imported into tool_runs
```

Lite tools (TCP connect, HTTP/TLS, DNS) run inside the app with no VictorSuite and no ANDRAX-NG core.
They still reload the engagement, require full authorization and an in-scope target, warn when a
hostname resolves outside IP/CIDR scope, and write every launch or refusal to the audit log.

The payload builder and the BeEF panel reload the engagement and call `Authorization.denial` at the
moment of the action. The payload builder requires an in-scope target (recorded on the tool run, not
placed on the command line). A BeEF module requires every non-blank browser identifier — IP, domain,
and the host of the page URI — to pass `Scope.inScope`. The BeEF password is encrypted with AES-GCM
under an Android Keystore key before it is written to DataStore.

In-app privileged work (installer, VNC, diagnostics) goes through `Privilege.exec`, which picks root or Shizuku.

## Exported components

- `MainActivity` (launcher).
- Two Glance widget receivers (`StatsWidgetReceiver`, `QuickLaunchWidgetReceiver`).
- The Shizuku provider, protected by `INTERACT_ACROSS_USERS_FULL`.

The WorkManager foreground service and the FileProvider are not exported.

## Root module (`module/`)

Optional Magisk / KernelSU / APatch module. At boot it bind-mounts the ANDRAX-NG chroot idempotently and installs
the `victordrax-chroot` and `victordrax-mounts` helpers. See [docs/root-module.md](docs/root-module.md).

---
*Victorious Framework*
