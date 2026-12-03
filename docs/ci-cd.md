# CI/CD & Release Pipeline

This repository uses GitHub Actions workflows under `.github/workflows/` configured in compliance with [AGENTS.md](../AGENTS.md).

## Workflows

### 1. Continuous Integration ([ci.yml](../.github/workflows/ci.yml))
- **Triggers:** Pull requests targeting `main` and pushes to `main`.
- **Least-Privilege Permissions:** Default workflow permission is `contents: read`; the `dependency-review` job adds `pull-requests: read` only for PR checks.
- **Jobs:**
  - `verify`: Installs JDK 17 and Android SDK `platforms;android-36`, caches Gradle state via `gradle/actions/setup-gradle`, and runs:
    1. `./gradlew formatCheck` (tab/trailing-whitespace formatting gate)
    2. `./gradlew lintDebug` (Android Lint)
    3. `./gradlew compileDebugKotlin compileReleaseKotlin compileDebugUnitTestKotlin` (Kotlin typecheck)
    4. `./gradlew testDebugUnitTest` (JVM, Room, WorkManager, and Robolectric Compose UI tests)
    5. `./gradlew assembleRelease` (minified R8 release APK)
    6. Offline manifest gate confirming `android.permission.INTERNET` is absent from the merged release manifest.
  - `dependency-review`: Runs `actions/dependency-review-action` on pull requests (`fail-on-severity: high`).
  - `vulnerability-scan`: Runs `aquasecurity/trivy-action` against the workspace (`severity: HIGH,CRITICAL`, `exit-code: 1`).

### 2. Tag-Triggered Release ([release.yml](../.github/workflows/release.yml))
- **Trigger:** Runs strictly when a SemVer tag matching `v*.*.*` is pushed (`git push origin vX.Y.Z` after explicit user authorization).
- **Permissions:** Top-level `contents: read`, scoped `contents: write` exclusively on the `publish-release` job.
- **Steps:** Re-runs format, lint, Kotlin typechecks, unit/UI tests, and Trivy security scanning before building the R8 APK, verifying zero `INTERNET` permission, generating `SHA256SUMS.txt`, and publishing release artifacts + [CHANGELOG.md](../CHANGELOG.md) via `softprops/action-gh-release`.

## Third-Party Action Pinning

Every third-party action in both workflows is pinned to a verified full 40-character commit SHA (never mutable major tags like `@v4` alone).

## Secrets Management

`sorto` requires zero network secrets or API keys at runtime. For signed release builds on CI, store credentials in **GitHub Repository Secrets** only (never committed to git):

- `SORTO_KEYSTORE_BASE64`: Base64-encoded `.jks` keystore file
- `SORTO_KEYSTORE_PASSWORD`: Keystore password
- `SORTO_KEY_ALIAS`: Signing key alias
- `SORTO_KEY_PASSWORD`: Signing key password

If `SORTO_KEYSTORE_BASE64` is unset, `assembleRelease` emits `app-release-unsigned.apk`.

## Local Parity Commands (Windows PowerShell)

```powershell
.\gradlew.bat formatCheck lintDebug compileDebugKotlin compileReleaseKotlin testDebugUnitTest assembleRelease
python .agents\scripts\checklist.py . --skip-runtime
```
