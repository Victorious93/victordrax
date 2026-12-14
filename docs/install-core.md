# ANDRAX-NG Portable core install

Authorized testing only. Use VictorDrax on a device you own or have written permission to set up.
After the core is installed, every tool launch still needs an authorized, in-scope engagement.

VictorDrax does not download, mirror, or redistribute the ANDRAX-NG core. You obtain the official
package yourself from SNAKE Security.

Official documents:

- Install and update: <https://andraxsnakesecurity.github.io/andrax-documentation/install-and-update>
- SNAKE Security: <https://snakesecurity.org/>

## Portable zip layout

SNAKE's portable package is a zip named like `ANDRAX-Portablev*.zip`. Unzip it on a computer or on the phone.
The official install document describes this layout:

| Piece | Role |
|---|---|
| `andrax-ng.apk` (name may vary) | SNAKE's own Android manager. Not shipped in this repo. |
| `*.tar.xz.cpt` | The core archive. This is the large file VictorDrax unpacks. |
| `install-raspberry.sh` | For ARM64 boards, from the same package. Not used by the Android flow. |

Copy the `*.tar.xz.cpt` into the phone's **Download** folder on internal storage
(`/storage/emulated/0/Download` or `/sdcard/Download`). Leave the name ending in `.tar.xz.cpt`.
Use letters, digits, `.`, `_`, and `-` only.

`andrax-base-files` (<https://github.com/snakesec/andrax-base-files>) is AFOS configuration.
It is not the portable core. This repo links it and does not copy it.

## In the app

**More → Install environment.**

1. Read the authorized-use notice.
2. Set **Settings → Privilege mode** so the active backend can chroot (root `su`, or Shizuku via Sui).
   ADB Shizuku (uid 2000) cannot install the chroot.
3. Confirm VictorSuite is installed and has allowed external apps. See
   [victorsuite-integration.md](victorsuite-integration.md).
4. **Scan Download** or **Choose core file**. The screen lists `*.tar.xz.cpt` hits.
   If none is found, unpack stays disabled and the screen says the core file is missing.
5. **Unpack core in VictorSuite.** The session runs on the host (it does not chroot into a core that
   is not there yet) and extracts into the install path from Settings (default `/data/local/andrax`).
6. Stay in that VictorSuite session. Extraction can take up to about an hour. The session prints
   each file as `tar` extracts it. Leaving early can leave a partial tree.
7. Come back and tap **Check install**. A successful extract writes
   `<install path>/.victorious_installed`.

If VictorSuite has not granted `RUN_COMMAND`, VictorDrax opens VictorSuite and copies the unpack
script to the clipboard, same as other launches.

The **Alternate: URL rootfs** section is a separate path for an https archive and SHA-256 you paste
yourself. It is not the official portable `.cpt` flow, and no download mirror is built in.
Fully automatic download of ANDRAX-NG is still not implemented.

## BusyBox, Magisk BusyBox, and toybox

VictorDrax does **not** vendor a BusyBox binary, does **not** add a BusyBox repository, and does
**not** bake BusyBox into the optional root module. Mounts the module already performs stay as they are.

**Install environment** and **Settings → Toolbox** report what is already on the device:

| Check | Meaning |
|---|---|
| VictorSuite tar/xz | Preferred unpack tools. They live in VictorSuite's private prefix, so this app often cannot see them. The unpack session checks `/data/data/com.termux/files/usr/bin/tar` and puts that directory on `PATH` so `tar -J` can find `xz`. |
| BusyBox | First hit among Magisk's built-in binary (`/data/adb/magisk/busybox`), an osm0sis-style module path (`busybox-ndk`), and `/system/xbin/busybox` or `/system/bin/busybox`. |
| toybox | Usually `/system/bin/toybox`. Shown for status only. It is not used to unpack, because toybox tar on Android does not extract xz. |
| system tar | Reported if `/system/bin/tar` exists. The unpack script does not prefer it over VictorSuite or BusyBox. |

The unpack script tries VictorSuite `tar -xJvpf` first. If that binary is missing, it tries each
BusyBox candidate as `busybox tar -xJvpf`. If none of those exist, the session exits and tells you
to install VictorSuite's packages or the optional Magisk module. The install marker is written only
after `tar` returns success.

Optional fallback, if neither VictorSuite's tar nor a BusyBox binary is available: install
[osm0sis MagiskBusyBox](https://github.com/osm0sis/android-busybox-ndk) yourself from that project.
This repository only links the page.

## What a real device still has to prove

Unit tests cover path checks, Download selection, toolbox classification, and the unpack script.
They do not extract a real `*.tar.xz.cpt`. On a device you still need VictorSuite, uid 0, and a
core file you downloaded from SNAKE Security. The first-phone checklist is [device-test.md](device-test.md).
