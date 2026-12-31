# A55Opti

Selective, measurement-driven Android ART (`speed-profile`) optimizer and inspector built for Samsung Galaxy A55 (One UI). Designed as a transparent, low-overhead alternative to blind bulk recompilation — with zero root, zero Knox tampering, zero `INTERNET` permission, and zero background services.

## Highlights

- **Offline-first & minimal footprint:** No `INTERNET` permission, `allowBackup="false"`, no `WorkManager`, no RAM cleaner, no fake booster routines.
- **Two access modes:**
  - **Normal mode:** Inventories installed packages, shared UID groups, dynamic protections, and rolling 14-day foreground usage (`PACKAGE_USAGE_STATS`). Honestly reports `0` candidates when ART status cannot be read.
  - **Optional Shizuku mode:** Uses a strictly allowlisted AIDL `UserService` (`IReadOnlyShellService.aidl`) to read `dexopt` status, `thermalservice`, live SystemUI `gfxinfo`, and Auto Blocker state (`rampart_main_switch_enabled`), and to run controlled selective `cmd package compile -m speed-profile <pkg>` or optional `cmd package bg-dexopt-job`.
- **Hard safety guards:** Excludes system/core/shared-UID packages, disabled apps, `VM_SAFE_MODE`, debuggable builds, games, IMEs, accessibility services, widgets, launchers, active stores/installers, carrier/telephony modules, Samsung modules, and health/CGM apps. Stops automatically at thermal status `>= 4` or battery temperature `>= 40.0 C`, and tracks version-aware cooldowns (`versionCode` + `lastUpdateTimeMs`).
- **Auto Blocker flow:** Displays current Auto Blocker state (via Shizuku), jumps straight to Samsung's Auto Blocker screen (`com.samsung.android.rampart/.ui.MainSettingActivity`), and optionally returns there right after optimization finishes.
- **Unthemed original app icons:** Loads icons directly from each app's own APK resources (`getResourcesForApplication`) and renders `AdaptiveIconDrawable` layers directly so custom Theme Park icon packs do not override app icons inside A55Opti.
- **OLED Karbon & Liquid Glass UI:** Jetpack Compose interface with edge-to-edge system bars, `dev.chrisbanes.haze:haze:1.6.10` + Android 13+ AGSL refraction floating bottom bar, 60-tick precision ring, and expandable per-app ART details.
- **Built-in SystemUI `gfxinfo` & A-B-A evaluation:** Shows live frame percentiles (`P50`/`P90`/`P95`/`P99`) and jank counters, and imports external A-B-A JSON measurements to reject noisy or non-reproducible claims.

## Permissions

| Permission | Purpose |
| :--- | :--- |
| `QUERY_ALL_PACKAGES` | Local inventory of installed packages and shared UID groups |
| `PACKAGE_USAGE_STATS` | Rolling 14-day foreground usage and launch counts |
| `WRITE_SECURE_SETTINGS` | Optional helper to enable wireless debugging when starting Shizuku |
| Shizuku `API_V23` (optional) | Allowlisted ART inspection, SystemUI `gfxinfo`, Auto Blocker read, selective `speed-profile` compile |

No network permission is declared.

## Build & Test

Requires JDK 17 and Android SDK (`compileSdk 36`, `minSdk 29`).

```bash
# Run unit tests (21 tests; optional snapshot test runs only if A55_SNAPSHOT_CSV is set)
./gradlew testDebugUnitTest --no-daemon

# Build R8-minified release APK
./gradlew assembleRelease --no-daemon
```

The release APK is written to `app/build/outputs/apk/release/app-release.apk`.

## License

Licensed under the [Apache License 2.0](LICENSE).
