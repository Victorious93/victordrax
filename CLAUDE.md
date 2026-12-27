# CLAUDE.md — VictorDrax

Notes for AI coding agents working in this repository. Read [ARCHITECTURE.md](ARCHITECTURE.md) for the code map and
[ROADMAP.md](ROADMAP.md) for what to build next. The README covers features, privilege modes and the VictorSuite
link; [docs/](docs/) covers the Top 10 tools, the root module and the VictorSuite integration.

## What this app is

An Android app (Kotlin, Jetpack Compose, Room, WorkManager) for setting up and driving the ANDRAX-NG
penetration-testing environment from SNAKE Security. Package id `com.victorious.victordrax`, version 0.2.0,
`minSdk 26`. About 115 Kotlin files. The repo is **public**. Tool runs happen in VictorSuite through its
`RUN_COMMAND` intent; VictorDrax has no terminal of its own.

## Hard rules — authorized testing only

1. **No run without an authorized, in-scope engagement.** Every tool launch, workflow, scheduled scan and payload
   build must check `Engagement.isAuthorized` (who, date and a signed document) and `Scope.inScope` /
   `Scope.targetInScope` at the moment it runs, not only when it was set up. Never add a path that skips either.
2. **No offensive automation beyond the operator's own test.** The payload builder only builds a payload and starts
   a listener. Do not add auto-deploy, spreading, persistence, AV/EDR evasion, credential harvesting from
   third parties, or anything aimed at systems outside an engagement's scope.
3. **Commands are argv, not strings.** Build commands through the argv-safe launcher and the validators in
   `data/Validation.kt` (allow-lists, single-quote escaping per token). Never splice user text into a shell line.
4. **Parsers stay hardened.** The nmap XML import is XXE-hardened; keep external entities and DTDs off for every XML
   parser you add.
5. **Upstream tools are linked, not copied.** ANDRAX-NG and afos-ng are Apache-2.0 from SNAKE Security; keep
   [NOTICE](NOTICE) and [THIRD_PARTY.md](THIRD_PARTY.md) accurate and do not vendor their files.
6. `keystore/debug.keystore` is a committed **debug-only** key (`android`/`android`). It must never sign a release.
   No release keys or secrets in this public repo.
7. No releases, tags, module uploads or deploys without the owner's say-so.

## Build and test

```sh
./gradlew testDebugUnitTest assembleDebug        # JDK 17, Android SDK 34
bash module/tests/run-tests.sh                   # root-module script tests
sh module/build.sh module/build                  # build the root-module zip
```

CI (`.github/workflows/android.yml`) runs the unit tests (including a Robolectric screenshot smoke test), builds
the debug APK, and in a second job shellchecks, tests, builds and verifies the root-module zip is deterministic.
Pure logic (`Scope`, `Validation`, `Cvss`, parsers, `PrivilegeResolver`) has unit tests in `app/src/test/`; add
tests there for any new guard.

---
*Victorious Framework*

## Standing documentation rule

Whenever you add a feature, add new code, or merge a PR that changes behavior in this repo, you MUST:

1. Update this repo's README to mirror the change, so a reader knows what the project does now.
2. Record the change for the Fleet Guide handbook (the offline fleet to-do manual maintained by the Fleet Guide bot), so the handbook stays current.

Shared fleet standard: [victorious-fleet CLAUDE.md](https://github.com/Victorious93/victorious-fleet/blob/main/CLAUDE.md) and [fleet-manifest ROADMAP.md](https://github.com/Victorious93/fleet-manifest/blob/main/ROADMAP.md).
