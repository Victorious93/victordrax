# Self-check

**More → Self-check**, or **Settings → Open self-check**.

Self-check looks at this phone only. Each row is **Pass**, **Warn**, **Fail**, or **Optional**, with a short hint when something needs a fix. **Run again** repeats the checks. **Copy report** and **Share** export Markdown.

When Lite Mode (No-Root) is active, the top of the report says **Lite mode ready**. Root, Shizuku, VictorSuite, the ANDRAX-NG core, the root module, and nmap are marked Optional for Full mode.

The report includes the device model and version numbers. It does not include engagement names, authorization documents, targets, or scan output.

## What it checks
- Android version and CPU ABI
- Privilege available right now: root (`su`), Shizuku, or none
- VictorSuite, its version, and whether `RUN_COMMAND` is granted
- ANDRAX-NG core marker at the install path, or a `*.tar.xz.cpt` file in Download
- BusyBox, Magisk BusyBox, and toybox already on the device (nothing is installed for you)
- Optional root module (`/data/adb/modules/victordrax/module.prop`)
- The run-output folder: shared storage so VictorSuite can write it, and whether this app can read it
- Notification permission and WorkManager, for schedules
- Whether nmap answers `which` and `nmap -V` through the privilege mode you configured

The nmap row uses a version flag only. It does not scan a host.

## Before a tool run
A green self-check is not permission to test a network. Create an engagement, record who authorized it, attach the document, set an end date, and keep the target in scope. See **Engagements & scope**.

The step-by-step checklist for the first rooted phone, including a place to write pass or fail, is `docs/device-test.md` in the VictorDrax repository.

ANDRAX is by Weidsom Nascimento / The Cracker Technology. ANDRAX-NG is by SNAKE Security. Authorized testing only.
