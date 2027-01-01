# A55Opti

Selective, measurement-driven Android ART (`speed-profile`) optimizer and inspector built for Samsung Galaxy A55 (One UI). Designed as a transparent, low-overhead alternative to blind bulk recompilation — with zero root, zero Knox tampering, zero `INTERNET` permission, and no scheduled background work.

## 0.12.0 · Scan changes and evidence

Open **Optimize → Candidate changes** after two comparable scans to review additions, removals and changes in the ART state of eligible apps. Each line shows the previous decision and filter alongside the current reason. The section stays hidden if eligibility is unchanged. The **Apps** details distinguish recorded sessions, partial observations, daily fallback and missing time. **Measure** reports package/usage and Shizuku durations in parallel, plus analysis and storage time. The total includes persistence in this version, so older scan durations are not directly comparable.

## Post-update maintenance

The first successful Shizuku scan with usage access records a local baseline. Launch the app and scan again after an update. No boot job runs and nothing compiles automatically. A normal reboot or an individual app update alone cannot trigger maintenance.

| Detected change | Foreground usage window |
| --- | --- |
| Android API level, One UI version or ART module version | 30 days |
| Security patch, other firmware build, system module metadata or active APEX versions | 14 days |

The app compares the full build fingerprint, security patch, optional Samsung version property, ART version, Google module metadata and visible active APEX versions. When signals overlap the first matching row wins. Module changes can arrive via Google Play or firmware, so the UI describes the observed change without assuming a delivery channel. A missing optional value alone does not establish a change. Scans without access do not replace the reference. Baselines over 45 days old are renewed without offering maintenance.

Only the same package, UID, version, install time and update time qualify. Its primary APK must have changed from speed-profile, speed or everything to verify. Command-line verify resets are excluded. This is a comparison of two observations, not evidence that an update caused the change. At least one minute of recorded foreground use after the exact app update time is required. Android may retain fewer days of usage than requested. Standard protection, measurement exclusions, thermal and charging checks still apply.

On **Optimize → Review maintenance**, check the list of affected and regular candidates before confirming. **Cancel** leaves the review available. **Skip this update** removes the relaxed rule and rescans. Normal candidates can still qualify. The review expires after seven days, clears on completion and only retains unresolved eligible packages after a partial run. A new system change requires new evidence. No extra permission or permanent service is used.

## Reading a scan

Use **Optimize → Scan apps** to read current package states. A scan only reads system data and refreshes the local report. When targets are available, **Optimize** becomes the primary action. A failed scan preserves the previous list for inspection and disables compilation until a fresh scan succeeds.

Open a result row or go to **Apps**. Combine **Decision** with **ART** to see, for example, protected apps with a primary `verify` APK. Search by name, package or UID. Split verification is independent of the base APK. The install profile filter is a subset of `speed-profile`. Missing records and unsupported states never count as verified improvements.

Open **Settings** using the wrench for eligibility, charging, language and the optional Auto Blocker shortcut. The shortcut opens Samsung settings. The app does not change Knox or Auto Blocker settings.

<p>
  <img src="docs/screenshots/preview-090-scan.png" width="30%" alt="Selective optimization with two sample candidates">
  <img src="docs/screenshots/preview-090-apps.png" width="30%" alt="Protected packages filtered by verify status">
  <img src="docs/screenshots/preview-0100-settings.png" width="30%" alt="Settings dialog on a narrow display">
</p>

Android 17 test renders with sample packages. The settings preview uses a 320 dp display with text scaled to 130%.

### Usage rules

Meet **one** row within the post-update window. Minutes are cumulative. These are experimental defaults and provide no guarantee of a speedup.

| Usage | verify | speed-profile with install or install-dm |
| --- | --- | --- |
| Frequent | 10 visits and 5 min | 10 visits and 10 min |
| Regular | 3 days and 5 min | 3 days and 10 min |
| Intensive | 2 visits and 30 min | 2 visits and 60 min |
| Games only | 60 min | 120 min |

Games can qualify through any row. All existing safety checks, including disabled packages and shared UIDs, still apply. Already profiled packages with other reasons such as `bg-dexopt` stay excluded. A missing visit count cannot satisfy a visit threshold. Foreground minutes and distinct days can still qualify.

The configured minutes are a floor across all rows. The install profile multiplier applies after this floor. Days and visits adjust the regular and frequent rows respectively. Existing 3 days / 1 minute / 1 launch defaults migrate automatically. Custom settings carry over with a minimum of one per field. Lower custom values can widen eligibility. Review settings and rescan before compiling.

## Highlights

- **Offline-first & minimal footprint:** No `INTERNET` permission, `allowBackup="false"`, no `WorkManager`, no RAM cleaner, no fake booster routines (R8 release builds).
- **Separate scan and optimization controls.** Launching the app starts a read-only scan. Permission changes during a scan trigger a refresh after it finishes. A timed-out or entirely unusable ART dump blocks the scan. Missing individual records remain unknown. Scan Apps runs independently of Optimize, which requires eligible targets. A count of zero means no eligible targets were found.
- **Two access modes:**
  - **Normal mode:** Inventories installed packages, shared UID groups, dynamic protections, and rolling 14-day foreground usage (`PACKAGE_USAGE_STATS`). Unavailable ART metrics appear as `--`.
  - **Optional Shizuku mode:** Uses a strictly allowlisted AIDL `UserService` (`IReadOnlyShellService.aidl`) to read `dexopt` status, `thermalservice`, live SystemUI `gfxinfo`, hardware health telemetry, and Auto Blocker state (`rampart_main_switch_enabled`), and to run controlled selective `cmd package compile -m speed-profile <pkg>` or user-confirmed `svc power reboot`.
- **Eligibility.** Games now follow the standard checks and can also qualify through a single long session. Use the wrench to set total minutes, active days and foreground visits (defaults 5/3/10). A55Opti counts distinct days with positive foreground time within 14 days, from the exact installation or update time. Foreground visits count entries from another package or after screen-off. They are approximate and do not measure cold starts. Older raw activity counts are excluded. A new install alone never qualifies. The optimizer excludes itself. Expand a row under Apps for the ART filter, reason and decision.
- **Two compilation paths.** Eligible `verify` packages use `speed-profile`. Eligible `speed-profile` packages with `install` or `install-dm` request a forced profile refresh. Android chooses the actual profiles and may fall back to verification. A reason is evidence of how ART was invoked, not proof of which profile was used or a speed gain.
- **Auto Blocker & post-reboot handoff:** Displays current Auto Blocker state (via Shizuku), jumps straight to Samsung's Auto Blocker screen (`com.samsung.android.rampart/.ui.MainSettingActivity`), and optionally returns there after optimization — or posts a single one-shot notification (plus an in-app banner) after a confirmed reboot so you can re-enable Auto Blocker in one tap.
- **Unthemed original app icons:** Loads icons directly from each app's own APK resources (`getResourcesForApplication`) and renders `AdaptiveIconDrawable` layers directly so custom Theme Park icon packs do not override app icons inside A55Opti.
- **Measurement.** The A-B-A test and saved per-package results appear first. The SystemUI card reports a snapshot of all recorded frames. It cannot attribute a stall specifically to Quick Panel.
- **Android 17 / One UI 9.** On API 35 and above, a [filtered UsageEventsQuery](https://developer.android.com/reference/android/app/usage/UsageEventsQuery.Builder) limits the fetched event types. Older devices use the compatible event stream. Android controls [ART profile selection](https://source.android.com/docs/core/runtime/configure/art-service).
- **OLED Karbon & Liquid Glass UI:** Jetpack Compose interface with edge-to-edge system bars, `dev.chrisbanes.haze:haze:1.6.10` + Android 13+ AGSL refraction floating bottom bar, 60-tick precision ring, and expandable per-app ART details.

## Permissions

| Permission | Purpose |
| :--- | :--- |
| `QUERY_ALL_PACKAGES` | Local inventory of installed packages and shared UID groups |
| `PACKAGE_USAGE_STATS` | Rolling 14-day foreground usage and launch counts |
| `WRITE_SECURE_SETTINGS` | Optional helper to enable wireless debugging when starting Shizuku |
| `RECEIVE_BOOT_COMPLETED` | Strictly dormant receiver: shows a one-shot Auto Blocker reminder only if you confirmed a reboot |
| `POST_NOTIFICATIONS` | Optional post-reboot Auto Blocker shortcut notification |
| Shizuku `API_V23` (optional) | Allowlisted ART inspection, hardware health, SystemUI `gfxinfo`, Auto Blocker read, selective compile, confirmed A-B-A launches and temporary timeout adjustment, optional reboot |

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

## Scan and signing safeguards
Missing individual ART records stay unknown. A failed protection query stops work. Compile requires a fresh scan and checks the live UID, version and update time.

Set A55_RELEASE_STORE_FILE (absolute path outside Git), A55_RELEASE_STORE_PASSWORD, A55_RELEASE_KEY_ALIAS and A55_RELEASE_KEY_PASSWORD via environment or private ~/.gradle/gradle.properties. Keep the key backed up. Previously debug-signed installs cannot be upgraded in place with a different key.

## Power and memory
Only the selective compile command is available. The global maintenance job and automatic reboot prompt have been removed. Settings defaults to charging only. Thermal status 3+, battery at 40 °C or missing temperature stops compilation. During a long command a guard checks every second. Terminating the client cannot guarantee cancellation of work already delegated to ART. A55Opti switches wireless debugging back off after a scan or optimization if it enabled it in this process.

Restart advice requires sustained memory PSI (some ≥5% or full ≥2%, both 10 and 60 seconds) and SystemUI jank (≥1000 frames, ≥12% janky or p99 ≥150 ms). These are provisional thresholds. Frame history can predate pressure. Swap use is informational.

## Usage accuracy in 0.12.0

Completed activity intervals are combined per package and split at local midnight. The update timestamp clips an ongoing interval without creating a new visit. A daily total is a fallback only when the entire bucket fits one local day and the current build, has no test overlap and no event time was counted for that day. Android may discard older events. A partial history gives a lower bound, and a lack of observations does not prove zero usage.

The v5 event cache is separate from pre-upgrade daily totals, keyed by package, UID, version, install/update time and time zone. Previous reports and measurements remain available. On-device test windows are recorded before the first force-stop. After an interruption without a recorded end, the next scan conservatively excludes the target until that scan. Older test records without precise boundaries are not subtracted by guessing.

## Install profile observation

The cold launch picker offers an explicitly confirmed before/after test for eligible installation profiles. It records the original speed-profile first, then requests a forced refresh and verifies a cmdline result. Each phase uses a warmup and ten cold launches, with at most two retries. Save your work before testing. The original profile cannot be restored. The result is descriptive only and never changes cooldowns or counts as proof of benefit. No verify reset is performed in this mode.

## On-device A-B-A
1. Enable Usage Access and authorize Shizuku. Plug in, unlock and scan under Optimize. Test **before** optimizing.
2. Under Measure → Cold launch test → Choose app select an eligible verify launcher app, save open work and confirm. Leave the device idle. Each of the 33 accepted launches force-stops the target. Screen timeout is temporarily extended and checked on restoration. The service attempts to return to A55Opti even after failure.
3. A1 verifies the existing primary APK filter without recompiling. B forces speed-profile and A2 forces verify. Each phase checks its filter before and after sampling. A completed test **leaves verify**. Interruptions may leave the last filter. If the service dies, check your display timeout manually. A-B-A never resets an existing installation profile to create an artificial baseline.
4. Each phase discards one warmup and records ten COLD launches from `am start -W`. Results under Measure show per-package TotalTime medians and interquartile ranges (IQR) in milliseconds. These measure launch time, not full content loading. JSON imports must include the warmup.
5. B must beat the faster control by ≥8% and ≥50 ms and exceed the largest phase IQR. Over 25% control drift, a qualifying gain lost in noise, or a subthreshold result whose IQR reaches the required gain calls for a retest. A valid speed-profile run below threshold excludes that build until updated. After a gain, rescan and use Optimize to apply the profile. Android may decline profile compilation. A filter change alone establishes no benefit.

## 0.8.1 · Usage timing
When daily foreground time is missing or zero, completed same-day resume/pause intervals fill the gap. Existing positive totals are never added twice.

## 0.8.2 · Charging check
The charging guard now checks both the connected power source and charging or full status in the battery broadcast. A-B-A errors appear beside the test controls.

## 0.8.3 · Cold launches
Resolve the target launcher before force-stop and use its explicit component for every cold start. An unresolved launcher stops the test before compilation.

## 0.8.4 · Verified cold launches
Allow one second after force-stop. Discard WARM or HOT restarts and retry up to twice per phase. Only 33 COLD starts qualify, including warmups.

## 0.8.5 · Worker cleanup
Use the [Shizuku destroy transaction](https://github.com/RikkaApps/Shizuku-API/blob/master/demo/src/main/aidl/rikka/shizuku/demo/IUserService.aidl) so unbinding terminates the shell worker after each session.

## License

Licensed under the [Apache License 2.0](LICENSE).
