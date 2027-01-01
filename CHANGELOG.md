# 0.8.0

## 1 · Candidate selection
Use per-build foreground days, configurable usage thresholds and install-reason-aware profile refresh. No automatic seven-day exemption. Self is excluded. Expand an app for its reason. Refresh requests can change ART state without improving launch time.

## 2 · Scan and signing safeguards
Missing individual ART records stay unknown. A failed protection query stops work. Compile requires a fresh scan and checks the live UID, version and update time. Only a literal Job finished. line confirms background completion.

Set A55_RELEASE_STORE_FILE (absolute path outside Git), A55_RELEASE_STORE_PASSWORD, A55_RELEASE_KEY_ALIAS and A55_RELEASE_KEY_PASSWORD via environment or private ~/.gradle/gradle.properties. Keep the key backed up. Previously debug-signed installs cannot be upgraded in place with a different key.

## 3 · Power and memory
Maintenance follows the same eligibility rules. The global Android job and automatic reboot prompt are removed from the workflow. Settings defaults to charging only. Thermal status 3+, battery at 40 °C or missing temperature stops compilation. During a long command a guard checks every second. Terminating the client cannot guarantee cancellation of work already delegated to ART. A55Opti switches wireless debugging back off after a scan or optimization if it enabled it in this process.

Restart advice requires sustained memory PSI (some ≥5% or full ≥2%, both 10 and 60 seconds) and SystemUI jank (≥1000 frames, ≥12% janky or p99 ≥150 ms). These are provisional thresholds. Frame history can predate pressure. Swap use is informational.
