# Installer & rootfs

**More → Install environment** installs the ANDRAX-NG core into **Settings → Install path** (default `/data/local/andrax`).

Authorized testing only. Tool runs after install still need an authorized, in-scope engagement.

## Portable core
Download the ANDRAX-NG Portable zip only from SNAKE Security. See their install document: https://andraxsnakesecurity.github.io/andrax-documentation/install-and-update

Unzip `ANDRAX-Portablev*.zip`. It contains upstream `andrax-ng.apk` and a core file named `*.tar.xz.cpt`. This app does not redistribute either. Copy the `*.tar.xz.cpt` into the phone **Download** folder.

1. Set a privilege mode that can chroot (root, or Shizuku via Sui).
2. Install VictorSuite and allow external apps. See **Terminal (VictorSuite)**.
3. Scan Download or choose the core file. If the `.cpt` is missing, install stops with an error.
4. Tap **Unpack core in VictorSuite**. Stay in that session. Extraction can take up to about an hour.
5. Come back and tap **Check install**.

If VictorSuite has not allowed this app, it opens and the unpack script is copied to the clipboard.

`andrax-base-files` is AFOS configuration only, not the big core. The screen links it and does not copy it.

## BusyBox and toybox
Install and Settings show whether BusyBox, Magisk BusyBox, and toybox are already on the device. VictorDrax does not bundle BusyBox and does not add it to the root module.

Unpack uses VictorSuite's tar and xz. BusyBox is a fallback only when that tar is missing. toybox is status only; it is not used for xz. If neither VictorSuite tar nor BusyBox is available, install osm0sis MagiskBusyBox yourself: https://github.com/osm0sis/android-busybox-ndk

## Alternate URL rootfs
You can paste an https rootfs URL and its SHA-256. No mirror is built in. That path is separate from the portable `.cpt`.

## Install path
Change it in **Settings → Install path** before installing. Uninstall before changing it. Paths are validated.

Unpack and chroot need a real device with uid 0 and VictorSuite.

After install, open **More → Self-check**. It reports the core marker, BusyBox, and whether nmap answers `nmap -V`. The first-phone checklist, with a place to record pass or fail, is `docs/device-test.md` in the VictorDrax repository.
