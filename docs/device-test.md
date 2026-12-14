# Device test — roadmap D1

Authorized testing only. Use a phone you own, and one target you own or have written permission to test
(your own router, or a virtual machine on your own network). Do not point a scan at a neighbor, a
public host, or anything outside the engagement.

Self-check is read-only. It does not scan a network and it does not change the device. The engagement
steps below are the one scan for this test.

VictorDrax does not ship the ANDRAX-NG core. Download the official Portable package from
[SNAKE Security](https://snakesecurity.org/) only. See [install-core.md](install-core.md).

ANDRAX is by Weidsom Nascimento / The Cracker Technology. ANDRAX-NG is by SNAKE Security.
This app is Apache-2.0 and is not affiliated with SNAKE Security.

## What you need

- A phone you own, rooted with Magisk, KernelSU, or APatch (`arm64` or `x64`).
- The **debug** APK from the `victordrax-debug-apk` artifact of the Android CI run. There is no release build.
- The root-module zip from the `victordrax-root-module` artifact. See [root-module.md](root-module.md).
- [VictorSuite](https://github.com/Victorious93/VictorSuite/releases) installed.
- The `*.tar.xz.cpt` core file from the official Portable zip, copied to the phone **Download** folder
  if the core is not installed yet.
- A target address you are allowed to test. Put only that address in scope.

## Install

1. Install the debug APK: `adb install -r victordrax-debug.apk`.
2. Flash `victordrax-root-module-*.zip` in Magisk, KernelSU, or APatch, then reboot.
   If `victordrax-chroot` is missing afterwards, the helper is still at
   `/data/adb/modules/victordrax/system/bin/`. See [root-module.md](root-module.md).
3. In VictorSuite, run:
   `mkdir -p ~/.termux && echo "allow-external-apps = true" >> ~/.termux/termux.properties`
   Then force-stop VictorSuite and open it again.
4. In VictorDrax, open **Terminal** and tap **Grant RUN_COMMAND permission**.
5. **Settings → Privilege mode → Auto (prefer root, then Shizuku).**
6. If the core is not installed yet: **More → Install environment**. Scan Download, unpack in VictorSuite,
   stay in that session until it finishes, then tap **Check install**.

## Self-check

Open **More → Self-check** (or **Settings → Open self-check**). Tap **Run again** after you change
privilege mode or finish the install. Then **Copy report** or **Share**.

On a phone that is ready for the engagement below, expect:

| Row | Ready result |
| --- | --- |
| Android version and ABI | Pass (`arm64-v8a` or `x86_64`) |
| Privilege | Pass — root (`su`), or Shizuku uid 0 |
| VictorSuite | Pass — installed, `RUN_COMMAND` granted |
| ANDRAX-NG core | Pass — marker at the install path |
| BusyBox and toybox | Pass if BusyBox or Magisk BusyBox is present. Warn is acceptable when VictorSuite's tar is what you unpacked with. Note which. |
| Root module | Pass after the reboot |
| Run output storage | Pass when this app can read the folder. Warn is acceptable when the folder does not exist yet, as long as the detail says the path is on shared storage. |
| Schedules | Pass, or Warn when notifications are off |
| nmap | Pass — a version from `nmap -V`, not a scan |

The storage row checks both apps: the folder must be on shared storage (so VictorSuite can write a log)
and this app must be able to read it. Tool sessions that enter the ANDRAX-NG chroot do not tee into that
folder. If you need a log from a chroot session, copy it out and use **Findings → Import .log**.

## One engagement

Use only the target from the list above.

1. **Engage → New**. Name the engagement. Set **Client** to yourself or the owner who authorized the test.
2. **Scope:** one line, the target address (the router or the VM). Save.
3. **Authorized by**, **Set date**, **Set end date**, **Attach document** (the written permission).
   Tap **Authorize**. The end date is stored only by Authorize.
4. Tap **Set active**.
5. **More → Network discovery**. Enter the same target. Pick **Quick top-ports** or **Service/version**.
   Tap **Launch nmap (-oX)**. VictorSuite runs the scan. When it finishes, the XML is at
   `/data/data/com.termux/files/home/victordrax-discovery.xml` inside VictorSuite.
6. Copy that XML back into **Import results** (**Parse paste** or **Import file**).
7. On the host card, tap **Create finding** and save it.
8. Open the engagement → **Findings manager** and confirm the finding is listed.
9. **Report: preview / export / share**. Save or share the Markdown report.
10. Optional capture check: **Findings** → a tool run → **Read output**, or **Import .log** if direct read fails.
    Write down which one worked.

Alternate scan path: **Tools → Nmap**, same in-scope target, **Run in VictorSuite**. To file it on the
engagement, export nmap XML or grepable output and use **Scan results → Import file**.

## Record the result

| Step | Pass / Fail | Notes |
| --- | --- | --- |
| Debug APK installed | | |
| Root module flashed and rebooted | | |
| VictorSuite + RUN_COMMAND | | |
| ANDRAX-NG core installed | | |
| Self-check (paste or attach the report) | | |
| Engagement authorized, with an end date | | |
| Scope is only the target you own | | |
| Nmap scan launched | | |
| Results imported | | |
| Finding saved | | |
| Report exported | | |
| Run-output read or Import .log | | |

## If something fails

Send:

- The self-check Markdown (**Copy report**). It already lists device model and versions.
- The step number from the table above, and the text on the screen (the row hint, or the red error).
- Whether the row was Pass, Warn, or Fail.

Do not send the authorization document, client names, credentials, or the scan output from the target.
Do not send photos of the target network.

A Fail on **Privilege**, **VictorSuite**, **ANDRAX-NG core**, or **nmap** blocks the engagement steps.
A Warn on **BusyBox** or **Schedules** does not, if the note says why. A Warn on **Root module** means
the module is not installed; flash it and run Self-check again before you call that step done.
