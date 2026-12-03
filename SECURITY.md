# Security & Privacy Policy

## Offline Architecture

`sorto` operates strictly on-device with zero cloud dependencies, telemetry, or analytics SDKs.

- **No Internet Access:** [AndroidManifest.xml](app/src/main/AndroidManifest.xml) omits `android.permission.INTERNET`. WorkManager merges `android.permission.ACCESS_NETWORK_STATE` solely for background work constraint evaluation; no sockets or HTTP clients exist in application code.
- **Data Minimization:** Media thumbnails, SHA-256 digests, and reversible move journals remain inside private app storage (`SortoDatabase` Room SQLite and `DataStore` Preferences) with `android:allowBackup="false"` and `android:fullBackupContent="false"`.
- **Safe Destructive Actions:** Detected duplicates and staged deletions are moved to `.trash` (with `.nomedia`) first and require an explicit confirmation dialog (`Empty Staged Trash` -> `Delete Forever`) before permanent removal.
- **No Hardcoded Secrets:** Release signing credentials must never be committed. Use GitHub Secrets in CI/CD or untracked local environment configuration as documented in [.env.example](.env.example).

## Reporting a Vulnerability

If you discover a security or data-safety defect (for example unintended file overwrite, path traversal, or permission bypass), do not disclose exploit details publicly before a fix is available. Open a private security advisory or contact the repository maintainer directly.
