# A55Opti

Selective, measurement-driven Android ART (`speed-profile`) optimizer and inspector built for Samsung Galaxy A55 (One UI). Designed as a transparent, low-overhead alternative to blind bulk recompilation — with zero root, zero Knox tampering, zero `INTERNET` permission, and zero background services.

<p align="center">
  <img src="docs/screenshots/optimize.png" alt="A55Opti Optimize Screen" width="31%" />
  &nbsp;&nbsp;
  <img src="docs/screenshots/apps-split.png" alt="A55Opti Apps Split Verify Filter" width="31%" />
  &nbsp;&nbsp;
  <img src="docs/screenshots/measure.png" alt="A55Opti Measure and Hardware Health" width="31%" />
</p>

## Highlights

- **Offline-first & minimal footprint:** No `INTERNET` permission, `allowBackup="false"`, no `WorkManager`, no RAM cleaner, no fake booster routines (`2.4 MB` R8 release APK).
- **Separate scan and optimization controls.** Launching the app starts a read-only scan. Permission changes during a scan trigger a refresh after it finishes. Incomplete ART dumps are rejected. Scan Apps runs independently of Optimize, which requires eligible targets. A count of zero means no eligible targets were found.
- **Two access modes:**
  - **Normal mode:** Inventories installed packages, shared UID groups, dynamic protections, and rolling 14-day foreground usage (`PACKAGE_USAGE_STATS`). Unavailable ART metrics appear as `--`.
  - **Optional Shizuku mode:** Uses a strictly allowlisted AIDL `UserService` (`IReadOnlyShellService.aidl`) to read `dexopt` status, `thermalservice`, live SystemUI `gfxinfo`, hardware health telemetry, and Auto Blocker state (`rampart_main_switch_enabled`), and to run controlled selective `cmd package compile -m speed-profile <pkg>`, optional `cmd package bg-dexopt-job`, or user-confirmed `svc power reboot`.
- **Hard safety guards:** Excludes Knox/security packages, core UIDs (`< 10000`), shared-UID groups, non-launcher background system/Samsung modules, GMS/GSF, SystemUI, Launcher, Auto Blocker, system telephony/IMS, disabled apps, `VM_SAFE_MODE`, debuggable builds, games, active IMEs, accessibility services, and active stores/installers. Normal widget-bearing apps and standalone launcher-visible updated system/Samsung apps (such as Chrome, YouTube, Gallery, Camera) are immediately eligible after updates when in `verify` state. Skips the next command when either thermal reading is unavailable, at thermal status `>= 4` or battery temperature `>= 40.0 C`, and tracks version-aware cooldowns (`versionCode` + `lastUpdateTimeMs`). Each selected package is checked again before compilation. A successful command only counts as a verified change when the primary ART filter transitions from `verify` to `speed-profile`. This does not measure runtime improvements. The optional Android maintenance job is off by default and uses Android’s own package selection.
- **Hardware-driven Reboot Advisor:** Never relies on arbitrary uptime days alone. Evaluates live `zRAM` saturation, available RAM, Linux kernel memory PSI (`/proc/pressure/memory`), `system_server` / `com.android.systemui` PSS and swap pressure, SystemUI `gfxinfo` jank, and post-`bg-dexopt-job` state before recommending a reboot.
- **Auto Blocker & post-reboot handoff:** Displays current Auto Blocker state (via Shizuku), jumps straight to Samsung's Auto Blocker screen (`com.samsung.android.rampart/.ui.MainSettingActivity`), and optionally returns there after optimization — or posts a single one-shot notification (plus an in-app banner) after a confirmed reboot so you can re-enable Auto Blocker in one tap.
- **Unthemed original app icons:** Loads icons directly from each app's own APK resources (`getResourcesForApplication`) and renders `AdaptiveIconDrawable` layers directly so custom Theme Park icon packs do not override app icons inside A55Opti.
- **Built-in filter guides & A-B-A import:** Each filter chip explains what it means right inside the app. External A-B-A JSON measurements remain available collapsed under **Measure**.
- **Bilingual UI (System Auto + Manual):** Automatically follows your device language (Turkish on Turkish devices, English everywhere else) and includes a compact `Auto | TR | EN` switcher in the top-right header of the **Measure** tab for instant live switching without restart.
- **OLED Karbon & Liquid Glass UI:** Jetpack Compose interface with edge-to-edge system bars, `dev.chrisbanes.haze:haze:1.6.10` + Android 13+ AGSL refraction floating bottom bar, 60-tick precision ring, and expandable per-app ART details.

## Permissions

| Permission | Purpose |
| :--- | :--- |
| `QUERY_ALL_PACKAGES` | Local inventory of installed packages and shared UID groups |
| `PACKAGE_USAGE_STATS` | Rolling 14-day foreground usage and launch counts |
| `WRITE_SECURE_SETTINGS` | Optional helper to enable wireless debugging when starting Shizuku |
| `RECEIVE_BOOT_COMPLETED` | Strictly dormant receiver: shows a one-shot Auto Blocker reminder only if you confirmed a reboot |
| `POST_NOTIFICATIONS` | Optional post-reboot Auto Blocker shortcut notification |
| Shizuku `API_V23` (optional) | Allowlisted ART inspection, hardware health, SystemUI `gfxinfo`, Auto Blocker read, selective compile, optional reboot |

No network permission is declared.

## Build & Test

Requires JDK 17 and Android SDK (`compileSdk 36`, `minSdk 29`).

```bash
# Run unit tests. Local data checks optionally use A55_SNAPSHOT_CSV or A55_FULL_DEXOPT with A55_PACKAGES.
./gradlew testDebugUnitTest --no-daemon

# Build R8-minified release APK
./gradlew assembleRelease --no-daemon
```

The release APK is written to `app/build/outputs/apk/release/app-release.apk`.

## License

Licensed under the [Apache License 2.0](LICENSE).
