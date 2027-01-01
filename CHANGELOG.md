# 0.8.0

## 1 · Candidate selection
Use per-build foreground days, configurable usage thresholds and install-reason-aware profile refresh. No automatic seven-day exemption. Self is excluded. Expand an app for its reason. Refresh requests can change ART state without improving launch time.

## 2 · Scan and signing safeguards
Missing individual ART records stay unknown. A failed protection query stops work. Compile requires a fresh scan and checks the live UID, version and update time. Only a literal Job finished. line confirms background completion.

Set A55_RELEASE_STORE_FILE (absolute path outside Git), A55_RELEASE_STORE_PASSWORD, A55_RELEASE_KEY_ALIAS and A55_RELEASE_KEY_PASSWORD via environment or private ~/.gradle/gradle.properties. Keep the key backed up. Previously debug-signed installs cannot be upgraded in place with a different key.
