# 0.12.0

- Show differences between comparable scans, usage evidence and separate timings. Include persistence in total scan time.
- Offer a separately confirmed before/after observation for install profiles. Never use that observation to infer causality or block a build. High-variance null results also require a retest.
- Count completed foreground intervals from the exact app update time. Split at local midnight and merge overlapping activities. Ignore ambiguous daily totals instead of adding them to event time. Database v5 preserves historical reports and settings, with a separate per-build usage cache.
- Record on-device measurement windows before starting the test. Exclude the target during warm-ups, retries, failures and cancellations. After process death, the first scan closes the uncertain interval. Existing measurements without a start timestamp cannot be precisely subtracted.
- Only offer A-B-A for eligible verify builds. Observe the original A1 state without forcing a compile. Leave installation profiles intact during measurement selection.

# 0.11.0

- Save a local ART baseline on a full scan. Compare Android, One UI, security, firmware and available module versions on future scans.
- Offer maintenance only for observed regressions to verify on unchanged app builds with at least one minute of foreground usage. Major changes use 30 days, other changes use 14 days. Normal scan rules remain unchanged outside maintenance.
- Review the affected and ordinary packages together, cancel or skip the update. No background compilation. One pending review expires after seven days. Older references expire after 45 days.

# 0.10.0

- Include games in selective scans. Keep safety checks and support a long-play route. Show the matching usage route or unmet conditions per package.
- Allow frequent, regular or intensive use. Default to 5 minutes with 10 visits or 3 days, 30 minutes with 2 visits, or 60 minutes for games. Double time thresholds for install profiles. Existing 3/1/1 defaults migrate automatically. Custom values have a floor of one.
- Count foreground visits instead of individual activity resumes. Database v4 keeps historical snapshots and separates the new counts from legacy data. Visit history is rebuilt from the events still available to Android.

# 0.9.0

- Put scanning and selective compilation first. Remove the redundant maintenance mode and global job from the shell service. Keep settings and language in one place. Opening Auto Blocker settings after a run is opt-in.
- Separate decision and ART selectors. Candidates appear first in the breakdown. Temporary waits show time remaining and no-gain exclusions explain when an update can change the decision. The package list supports intersecting filters and UID search. A split status no longer overrides protection, cooldown or unknown results. The app preserves a previous report after failure without authorizing a stale write.
- Show measured results first and treat noisy gains as inconclusive. Scope SystemUI data to the actual frame snapshot.
- Filter the usage event query on Android 15 and newer, including Android 17. No extra privileges are requested.

# 0.8.5

Use the [Shizuku destroy transaction](https://github.com/RikkaApps/Shizuku-API/blob/master/demo/src/main/aidl/rikka/shizuku/demo/IUserService.aidl) so unbinding terminates the shell worker after each session.

# 0.8.4

Allow one second after force-stop. Discard WARM or HOT restarts and retry up to twice per phase. Only 33 COLD starts qualify, including warmups.

# 0.8.3

Resolve the target launcher before force-stop and use its explicit component for every cold start. An unresolved launcher stops the test before compilation.

# 0.8.2

The charging guard now checks both the connected power source and charging or full status in the battery broadcast. A-B-A errors appear beside the test controls.

# 0.8.1

When daily foreground time is missing or zero, completed same-day resume/pause intervals fill the gap. Existing positive totals are never added twice.

# 0.8.0

## 1 · Candidate selection
Use per-build foreground days, configurable usage thresholds and install-reason-aware profile refresh. No automatic seven-day exemption. Self is excluded. Expand an app for its reason. Refresh requests can change ART state without improving launch time.

## 2 · Scan and signing safeguards
Missing individual ART records stay unknown. A failed protection query stops work. Compile requires a fresh scan and checks the live UID, version and update time. Only a literal Job finished. line confirms background completion.

Set A55_RELEASE_STORE_FILE (absolute path outside Git), A55_RELEASE_STORE_PASSWORD, A55_RELEASE_KEY_ALIAS and A55_RELEASE_KEY_PASSWORD via environment or private ~/.gradle/gradle.properties. Keep the key backed up. Previously debug-signed installs cannot be upgraded in place with a different key.

## 3 · Power and memory
Maintenance follows the same eligibility rules. The global Android job and automatic reboot prompt are removed from the workflow. Settings defaults to charging only. Thermal status 3+, battery at 40 °C or missing temperature stops compilation. During a long command a guard checks every second. Terminating the client cannot guarantee cancellation of work already delegated to ART. A55Opti switches wireless debugging back off after a scan or optimization if it enabled it in this process.

Restart advice requires sustained memory PSI (some ≥5% or full ≥2%, both 10 and 60 seconds) and SystemUI jank (≥1000 frames, ≥12% janky or p99 ≥150 ms). These are provisional thresholds. Frame history can predate pressure. Swap use is informational.

## 4 · On-device A-B-A
1. Enable Usage Access and authorize Shizuku. Plug in, unlock and scan under Optimize. Test **before** optimizing.
2. Under Measure → A-B-A → Choose app select an eligible launcher app, save open work and confirm. Leave the device idle. Each of the 33 accepted launches force-stops the target. Screen timeout is temporarily extended and checked on restoration. The service attempts to return to A55Opti even after failure.
3. Each phase forces `pm compile -m <filter> -f <package>` and checks primary base APK state before and after sampling. A1 and A2 use verify. B uses speed-profile. A completed test **leaves verify**, even for a previously compiled app. Interruption may leave the last filter. If the service dies, check your display timeout manually.
4. Each phase discards one warmup and records ten COLD launches from `am start -W`. Results under Measure show per-package TotalTime medians and interquartile ranges (IQR) in milliseconds. These measure launch time, not full content loading. JSON imports must include the warmup.
5. B must beat the faster control by ≥8% and ≥50 ms and exceed the largest phase IQR. Over 25% control drift or a qualifying gain lost in noise calls for a retest. A valid speed-profile run below threshold excludes that build until updated. After a gain, rescan and use Optimize to apply the profile. Android may decline profile compilation. A filter change alone establishes no benefit.
