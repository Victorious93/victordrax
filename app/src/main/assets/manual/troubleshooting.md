# Troubleshooting & FAQ

## The terminal doesn't open
Install **VictorSuite** — VictorDrax hands all commands to it. Without it, nothing runs.

## Shizuku says "not granted"
Open **Settings → Shizuku**, start the service (wireless debugging on non-rooted devices), then **Request permission**. See **Shizuku & wireless debugging**.

## "chroot needs uid 0"
Plain ADB-level Shizuku runs as uid 2000 and cannot chroot. Use `su` (rooted device) or Shizuku backed by **Sui** (uid 0). See **Privilege modes**.

## A tool refuses to run
The target is probably out of scope, or the engagement is not authorized. Check **Engagements & scope**.

## Tool output is empty in a finding
Expected — VictorSuite sessions are interactive and do not send stdout back, so runs record only the command.

## rish not found
Export `rish` and `rish_shizuku.dex` into VictorSuite's `bin`, and point `rish` at the `com.termux` package.

## Self-check shows Warn or Fail
Open **More → Self-check** (also **Settings → Open self-check**). Each row has a short fix. **Copy report** puts a Markdown summary on the clipboard. That summary has the device model and versions. It does not include engagement names, authorization documents, or scan output. The written checklist is `docs/device-test.md` in the repository.

## Reset the legal notice
**Settings → Legal → Reset acceptance** re-shows it on next launch.
