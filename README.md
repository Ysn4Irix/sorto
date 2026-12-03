# sorto

Lightweight, 100% offline Android utility for identifying, deduplicating, and organizing WhatsApp (`com.whatsapp`) and WhatsApp Business (`com.whatsapp.w4b`) media directories.

## Key Capabilities

- **Zero Network Footprint:** Declares no `INTERNET` permission in [AndroidManifest.xml](app/src/main/AndroidManifest.xml). All scanning, SHA-256 hashing, Room journaling, and file moves happen strictly on-device.
- **Hybrid Storage Engine:** Uses Storage Access Framework (`ACTION_OPEN_DOCUMENT_TREE` + `DocumentFile`) with a `MediaStore` fallback for Play-compliant scoped access, alongside a `DirectFileStorageEngine` fast path when All Files Access (`MANAGE_EXTERNAL_STORAGE`) is granted. Supports Android 11+ scoped paths (`Android/media/com.whatsapp/WhatsApp`, `Android/media/com.whatsapp.w4b/WhatsApp Business`) and legacy `/WhatsApp` roots.
- **Classification & 3-Stage Deduplication:** Classifies `Images`, `Video`, `Documents`, `Audio`, `Voice Notes`, `GIFs`, `Stickers`, `.Statuses`, and outgoing `Sent/` folders while skipping `Databases`, `Backups`, `.Thumbs`, `.nomedia`, and `.pending-*` temporary files. Deduplicates via size grouping, 16 KB head/tail partial fingerprinting, and full SHA-256 verification.
- **Non-Destructive Organization & Undo:** Generates dry-run `From -> To` move plans (`Category / YYYY-MM`, optional `Sent/` isolation, copy-only `.Statuses` archival, and duplicate staging to `.trash`), journals every batch in Room, supports one-tap Batch Undo, and requires confirmation before emptying staged Trash.
- **Material You Expressive UI:** Built with Jetpack Compose, Android 12+ wallpaper dynamic colors, MaterialKolor Teal/Ochre fallback tokens defined in [DESIGN.md](DESIGN.md), adaptive phone floating pill dock vs tablet `NavigationRail`, and Telephoto pinch-to-zoom preview.

## Build & Verification Commands (Windows PowerShell)

```powershell
# Check formatting across Kotlin, XML, Gradle, YAML, and Markdown
.\gradlew.bat formatCheck

# Typecheck Kotlin debug, release, and test sources
.\gradlew.bat compileDebugKotlin compileReleaseKotlin compileDebugUnitTestKotlin

# Run JVM, Room, WorkManager, and Robolectric Compose UI unit tests
.\gradlew.bat testDebugUnitTest

# Run Android Lint checks
.\gradlew.bat lintDebug

# Build debug and minified R8 release APKs
.\gradlew.bat assembleDebug
.\gradlew.bat assembleRelease
```

## Architecture & Docs

- Design system tokens and visual specification: [DESIGN.md](DESIGN.md)
- Explored design concepts: [docs/design-concepts.md](docs/design-concepts.md)
- Implementation plan and verification status: [docs/plans/sorto-android-app.md](docs/plans/sorto-android-app.md)
- CI/CD workflows, SHA pinning, and release signing: [docs/ci-cd.md](docs/ci-cd.md)
- Changelog: [CHANGELOG.md](CHANGELOG.md)
- Security & offline privacy policy: [SECURITY.md](SECURITY.md)
- Environment variable template: [.env.example](.env.example)
- Project rules and build profile: [AGENTS.md](AGENTS.md)
