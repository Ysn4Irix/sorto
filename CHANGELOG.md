# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

## [1.0.0] - 2026-12-03

### Added
- Hybrid WhatsApp and WhatsApp Business storage scanner (`DirectFileStorageEngine` for `MANAGE_EXTERNAL_STORAGE` and `SafStorageEngine` for SAF/MediaStore) covering scoped `Android/media/<pkg>` and legacy `/WhatsApp` paths.
- Structural classification across `Images`, `Video`, `Documents`, `Audio`, `Voice Notes`, `GIFs`, `Stickers`, `.Statuses`, and `Sent/` folders with three-stage SHA-256 duplicate detection (`DuplicateHasher`).
- Non-destructive `RuleEngine` (`Category / YYYY-MM`, optional `Sent/` isolation, copy-only `.Statuses` archive, `.trash` duplicate staging) backed by Room operation journaling (`SortoDatabase`) and one-tap Undo (`OperationExecutor`).
- Material You Expressive UI built in Jetpack Compose using [DESIGN.md](DESIGN.md) light/dark tokens, Android 12+ wallpaper dynamic colors, MaterialKolor `4.1.1` Teal/Ochre fallback, adaptive phone dock / tablet rail navigation, `SortoWavyProgressIndicator`, and Telephoto pinch-to-zoom preview.
- Optional battery-constrained weekly `WorkManager` scheduler (`ScheduledRuleWorker`) with opt-in local completion notifications.
- JVM, Room, WorkManager, and Robolectric Compose UI test suites, plus GitHub Actions CI/CD workflows (including manual `workflow_dispatch` SemVer tag creation) and `docs/ci-cd.md`.

### Changed
- Bumped release version to `1.0.0` (`versionCode = 2`) in `app/build.gradle.kts`.
- Bound Diff preview checkboxes in `OrganizeScreen` directly to batch selection state (`selectedIds`).
- Guarded `SortoViewModel` single-trash, undo, and empty-trash coroutines against unhandled storage exceptions and sanitized user-facing error paths.

## [0.1.0] - 2026-12-03

### Added
- Initial project baseline and Gradle wrapper (`app/build.gradle.kts`, `versionCode = 1`, `versionName = "0.1.0"`).

[unreleased]: https://github.com/Ysn4Irix/sorto/compare/v1.0.0...HEAD
[1.0.0]: https://github.com/Ysn4Irix/sorto/compare/v0.1.0...v1.0.0
[0.1.0]: https://github.com/Ysn4Irix/sorto/releases/tag/v0.1.0
