# sorto: Lightweight Android WhatsApp Directory Organizer

## Overview

**sorto** is a lightweight, 100% offline Android application built with Kotlin and Jetpack Compose to identify, audit, and systematically organize files inside WhatsApp and WhatsApp Business storage directories.

### Confirmed Decisions (Intake)
1. **Tech Stack & Target Platform:** Native Android using Kotlin, Jetpack Compose, and Material 3 (`minSdk = 29` / Android 10, `targetSdk = 35` / Android 15).
2. **Storage Access Model:** Hybrid storage engine combining Play-compliant Storage Access Framework (`ACTION_OPEN_DOCUMENT_TREE`) + `MediaStore` with an optional `MANAGE_EXTERNAL_STORAGE` fast path when granted by the user.
3. **Identification & Organization Rules (Default):**
   - Lightweight metadata and structural classification across `WhatsApp Images`, `WhatsApp Video`, `WhatsApp Documents`, `WhatsApp Audio`, `WhatsApp Voice Notes`, `WhatsApp Animated Gifs`, `WhatsApp Stickers`, `.Statuses`, and `Sent/` subfolders.
   - Non-ML detection of duplicates (size + partial hash + full SHA-256), oversized/old media, and orphaned thumbnails.
   - Rule-based organization presets (e.g., `Category / YYYY-MM` into clean user folders or organized subfolders) executed via manual scan with a dry-run diff preview, plus optional opt-in `WorkManager` periodic rules in a later phase.
4. **Safety, Scope & Privacy (Default):**
   - Supports both standard WhatsApp (`com.whatsapp`) and WhatsApp Business (`com.whatsapp.w4b`), covering Android 11+ scoped path (`Android/media/<pkg>/...`) and legacy Android 10 root paths (`/WhatsApp`).
   - 100% offline with zero `INTERNET` permission and zero telemetry.
   - Local Room operation journal recording every move/rename so users can execute one-tap Undo, plus explicit confirmation and reversible Trash staging before permanent deletion.
5. **Visual Direction (Concept 2 Approved, `DESIGN.md` Drafted):**
   - **Concept 2: Material You Expressive** was approved from [design-concepts.md](file:///c:/Users/lenovo/Desktop/Projects/antigravity/sorto/docs/design-concepts.md).
   - [DESIGN.md](file:///c:/Users/lenovo/Desktop/Projects/antigravity/sorto/DESIGN.md) has been authored at the project root using `design-spec` (Android 12+ dynamic color with Teal `#0B6B63` / Ochre `#8F4E00` MaterialKolor `SPEC_2025` fallback, dials `ENERGY 2 / RHYTHM 2 / MOTION 2`). Confirm [DESIGN.md](file:///c:/Users/lenovo/Desktop/Projects/antigravity/sorto/DESIGN.md) before UI screen implementation begins.

---

## Project Type

**MOBILE** (Native Android: Kotlin + Jetpack Compose). Assigned primary specialist: `@mobile-developer` with `@mobile-design`, `@design-spec`, and `@clean-code`.

---

## Success Criteria

- **Binary & Runtime Footprint:** Release APK under 8 MB (R8/shrinkResources enabled, no heavy ML/network SDKs); cold start under 700 ms on mid-range Android devices; smooth 60fps scrolling on directories with 10,000+ media entries.
- **Zero Unintended Data Loss:** 100% of file move operations are journaled in Room with verifiable source/destination URIs/paths and reversible via one-tap Undo; delete operations require explicit confirmation and default to reversible staging where storage permissions allow.
- **Hybrid Storage Reliability:** Automatic fallback between `DirectFileStorageEngine` (`MANAGE_EXTERNAL_STORAGE`) and `SafStorageEngine` (`DocumentFile` + `MediaStore`), covering both `com.whatsapp` and `com.whatsapp.w4b` without crashes on missing or restricted directories.
- **Privacy Guarantee:** App manifest declares zero `INTERNET` permission (`ACCESS_NETWORK_STATE` is merged strictly from WorkManager for job constraint evaluation; no network calls exist).
- **Accessibility & UI Craft:** All screens conform strictly to `DESIGN.md` tokens, `antislop` rules (`during` mode), minimum `48dp x 48dp` touch targets with `8dp+` spacing, WCAG AA contrast (`>= 4.5:1` text, `>= 3:1` non-text), TalkBack semantics, and 200% font scale support.

---

## Tech Stack

| Layer | Choice | Rationale |
|---|---|---|
| **Language** | Kotlin 2.4+ | Null-safe, concise coroutines/Flow concurrency for background file I/O |
| **UI Toolkit** | Jetpack Compose + Material 3 (BOM `2026.03.00`) | Adaptive `FloatingPillNavigationDock`, `SortoNavigationRail`, `SortoWavyProgressIndicator`, expressive shapes and color schemes |
| **Color Engine** | MaterialKolor (`com.materialkolor:material-kolor:4.1.1`) | Generates consistent `PaletteStyle.Expressive` fallback schemes on Android 10-11 alongside Android 12+ dynamic colors |
| **Media Viewer** | Coil 3 (`3.5.0`) + Telephoto (`me.saket.telephoto:zoomable-image-coil3:0.19.0`) | Local-only async thumbnails plus hardware-accelerated `ZoomableAsyncImage` pinch-to-zoom media inspection |
| **Navigation** | Navigation Compose (type-safe routes) | Predictive back support (Android 14+), clean tab state preservation |
| **DI** | Manual `AppContainer` (constructor DI) | Avoids annotation processor bloat/runtime overhead to keep APK lightweight |
| **Persistence** | Room (with KSP) + DataStore Preferences | Reliable SQLite transaction journal for Undo + lightweight user preferences |
| **Async & Scheduling** | Kotlin Coroutines + `WorkManager` | Bounded dispatcher I/O scanning and battery-safe optional background runs |
| **Storage APIs** | SAF (`DocumentFile`), `MediaStore`, `java.io.File` / NIO | Hybrid coverage across Android 10-15 scoped and full-storage environments |
| **Build & Quality** | Gradle Kotlin DSL + `libs.versions.toml` + R8 | Reproducible dependency management and aggressive code/resource shrinking |

---

## Proposed File Structure

```text
sorto/
├── AGENTS.md
├── DESIGN.md                              # Created after concept selection (Source of Truth)
├── README.md
├── docs/
│   ├── design-concepts.md                 # 5 design directions for review
│   └── plans/
│       └── sorto-android-app.md           # This plan
├── gradle/
│   └── libs.versions.toml
├── build.gradle.kts
├── settings.gradle.kts
└── app/
    ├── build.gradle.kts
    └── src/
        ├── main/
        │   ├── AndroidManifest.xml        # Zero INTERNET permission
        │   ├── java/com/sorto/app/
        │   │   ├── SortoApplication.kt
        │   │   ├── di/
        │   │   │   └── AppContainer.kt
        │   │   ├── core/
        │   │   │   ├── model/             # MediaCategory, WhatsAppAccount, ScanEntry, MovePlan
        │   │   │   ├── storage/           # StorageEngine, SafStorageEngine, DirectStorageEngine, DirectoryLocator
        │   │   │   ├── scanner/           # DirectoryScanner, CategoryClassifier, DuplicateHasher, RuleEngine
        │   │   │   ├── data/              # Room DB, OperationJournalDao, RulePresetDao, SettingsStore
        │   │   │   └── undo/              # OperationExecutor, UndoManager
        │   │   ├── worker/                # ScheduledRuleWorker (WorkManager)
        │   │   └── ui/
        │   │       ├── theme/             # Tokens mapped 1:1 from DESIGN.md
        │   │       ├── components/        # Reusable accessible cards, gauges, dry-run diff rows
        │   │       ├── onboarding/        # Permission & directory locator flow
        │   │       ├── dashboard/         # Scan home & storage breakdown
        │   │       ├── review/            # Dry-run preview, batch select, triage/move queue
        │   │       ├── rules/             # Rule presets & custom folder mapping
        │   │       └── history/           # Operation journal & one-tap Undo
        │   └── res/
        └── test/                          # Unit tests (classifier, duplicate hash, rule planner, undo)
        └── androidTest/                   # Compose UI & Room migration tests
```

---

## Task Breakdown

### Phase 1: Design Lock (Hard Gate Before UI)

- [x] **T1: Confirm `DESIGN.md` (Material You Expressive)**
  - **Agent / Skills:** `@project-planner` + `@design-spec` + `@mobile-design` + `@antislop`
  - **Priority:** P0 (Gate before UI implementation)
  - **Dependencies:** Concept 2 approved (completed); user confirms drafted [DESIGN.md](file:///c:/Users/lenovo/Desktop/Projects/antigravity/sorto/DESIGN.md)
  - **INPUT:** Approved Concept 2 direction (`Material You Expressive`)
  - **OUTPUT:** Confirmed [DESIGN.md](file:///c:/Users/lenovo/Desktop/Projects/antigravity/sorto/DESIGN.md) at project root (`ENERGY 2 / RHYTHM 2 / MOTION 2`, WCAG AA verified light/dark tokens, Material 3 Expressive component specs)
  - **VERIFY:** `DESIGN.md` passes structural check (`colors`, `typography`, `rounded`, `spacing`, `components`), zero purple/violet defaults, zero decorative badges

### Phase 2: Project Scaffold & Storage Foundation

- [x] **T2: Initialize Android Gradle Project & `AGENTS.md` Profile**
  - **Agent / Skills:** `@mobile-developer` + `@clean-code`
  - **Priority:** P0
  - **Dependencies:** None (can start once plan is approved)
  - **INPUT:** Confirmed Kotlin + Compose + `minSdk 29` / `targetSdk 35` decisions
  - **OUTPUT:** `settings.gradle.kts`, `build.gradle.kts`, `gradle/libs.versions.toml`, `app/build.gradle.kts` (R8 enabled for release), `AndroidManifest.xml` (no `INTERNET` permission), `SortoApplication.kt`, `AppContainer.kt`, updated Project Profile in `AGENTS.md`
  - **VERIFY:** `./gradlew assembleDebug` succeeds cleanly with zero `INTERNET` permission in merged manifest

- [x] **T3: Implement Hybrid Storage Engine (`SAF` + `Direct File`)**
  - **Agent / Skills:** `@mobile-developer` + `@clean-code`
  - **Priority:** P0
  - **Dependencies:** T2
  - **INPUT:** Android storage constraints (`Android/media/com.whatsapp/WhatsApp`, `Android/media/com.whatsapp.w4b/WhatsApp Business`, legacy `/WhatsApp`)
  - **OUTPUT:** `StorageEngine` interface, `WhatsAppDirectoryLocator`, `DirectFileStorageEngine` (`MANAGE_EXTERNAL_STORAGE`), `SafStorageEngine` (`DocumentFile` + `MediaStore` + persistable URI grants), `HybridStorageCoordinator`
  - **VERIFY:** Unit tests verify path resolution for standard, Business, and legacy paths, plus safe fallback when `MANAGE_EXTERNAL_STORAGE` is revoked

### Phase 3: Scanning, Classification, Rules & Undo Core

- [x] **T4: Build Directory Scanner, Classifier & Duplicate Detector**
  - **Agent / Skills:** `@mobile-developer` + `@clean-code`
  - **Priority:** P0
  - **Dependencies:** T3
  - **INPUT:** `StorageEngine` stream of files
  - **OUTPUT:** `DirectoryScanner` (streaming Flow with progress & cancellation), `CategoryClassifier` (Images, Video, Docs, Audio, Voice Notes, GIFs, Stickers, `.Statuses`, `Sent/` flag), `DuplicateHasher` (size grouping -> 16KB head/tail partial hash -> full SHA-256)
  - **VERIFY:** Unit tests with synthetic WhatsApp directory trees verify classification accuracy, duplicate grouping with zero false positives, and cancellation cleanup

- [x] **T5: Build Room Index, Rule Engine & Reversible Operation Journal**
  - **Agent / Skills:** `@mobile-developer` + `@clean-code`
  - **Priority:** P0
  - **Dependencies:** T4
  - **INPUT:** Classified `ScanEntry` records and organization rules (`Category / YYYY-MM`, archive `Sent/`, duplicate review)
  - **OUTPUT:** Room database (`ScanCacheEntity`, `RulePresetEntity`, `OperationJournalEntity`), `MovePlanner` (generates collision-safe dry-run `MovePlan`), `OperationExecutor` (copy + size/hash verify + delete source for cross-tree SAF, atomic rename where supported), `UndoManager`
  - **VERIFY:** Unit & instrumented tests verify collision renaming (`file (1).jpg`), interrupted move recovery, and full Undo restoration back to original WhatsApp paths

### Phase 4: Theme, Navigation & UI Implementation

- [x] **T6: Implement `DESIGN.md` Theme & Floating Adaptive Shell**
  - **Agent / Skills:** `@mobile-developer` + `@mobile-design` + `@antislop` + `@antislop-ui` + `@antislop-human`
  - **Priority:** P1
  - **Dependencies:** T1, T2
  - **INPUT:** Confirmed `DESIGN.md`
  - **OUTPUT:** `ui/theme/` (`Color.kt`, `Type.kt`, `Shape.kt`, `Theme.kt` with Android 12+ `dynamicColorScheme` + MaterialKolor `#0B6B63`/`#8F4E00` fallback + `MaterialExpressiveTheme`), `SortoNavHost` with predictive back, detached bottom floating pill toolbar + squircle FAB on phones and `NavigationRail` + `ListDetailPaneScaffold` on tablets
  - **VERIFY:** Preview renders in Light & Dark modes at `1.0x` and `2.0x` font scale with zero text clipping, `>= 48dp` targets, and no toolbar occlusion over scrollable lists

- [x] **T7: Implement Onboarding & Hybrid Storage Permission Flow**
  - **Agent / Skills:** `@mobile-developer` + `@mobile-design` + `@antislop-copywriting` + `@antislop-human`
  - **Priority:** P1
  - **Dependencies:** T3, T6
  - **INPUT:** `WhatsAppDirectoryLocator` detection state
  - **OUTPUT:** Onboarding / Grant Access screen supporting one-tap folder picking via `ACTION_OPEN_DOCUMENT_TREE` (with deep-link hints to `Android/media/com.whatsapp`) plus optional All Files Access toggle, with clear empty/error states if WhatsApp is not installed
  - **VERIFY:** UI tests cover granted, denied, permanently denied, and missing-directory recovery flows

- [x] **T8: Implement Core Screens (Bento Overview, Media Grid & Diff Queue, Rules, Undo Journal)**
  - **Agent / Skills:** `@mobile-developer` + `@mobile-design` + `@antislop` + `@antislop-ui` + `@antislop-layoutmobile`
  - **Priority:** P1
  - **Dependencies:** T5, T6, T7
  - **INPUT:** `DirectoryScanner`, `MovePlanner`, `UndoManager`
  - **OUTPUT:**
    - **Overview (`Home`) Screen:** Hero storage card (`28dp` radius) with `LinearWavyProgressIndicator`, asymmetric 2-column Bento mosaic (`2x2` visual photo collage tile + Ochre `Duplicates` alert tile + `Voice Notes` tile), account scope switcher, explicit empty/scanning/error states
    - **Organize (`Grid`) Screen:** Interactive `FilterChip` bar (`All`, `Images`, `Video`, `Docs`, `Voice`) above a 3-column media grid with `48dp` selection targets, **Telephoto** `ZoomableImage` bottom sheet preview, dry-run `From -> To` diff bar, and confirmation dialog for destructive deletes
    - **Rules Screen:** Built-in presets (`By Category & Month`, `Isolate Sent Media`, `Archive .Statuses`, `Flag Duplicates`) + custom destination folder picker
    - **Journal (`Log`) Screen:** Chronological Room batches with item counts, byte totals, Trash staging counter, and one-tap Undo
  - **VERIFY:** Compose UI tests verify empty/scanning/error states, filter chips, Telephoto preview sheet, dry-run diff before execution, and Undo updating UI state

### Phase 5: Optional Background Rules & Hardening

- [x] **T9: Implement Optional Opt-In `WorkManager` Scheduler**
  - **Agent / Skills:** `@mobile-developer` + `@clean-code`
  - **Priority:** P2
  - **Dependencies:** T5, T8
  - **INPUT:** User-enabled scheduled rule preferences in DataStore
  - **OUTPUT:** `ScheduledRuleWorker` constrained to battery-not-low + optional charging/idle, posting non-intrusive local summary notification (Android 13+ `POST_NOTIFICATIONS` requested only when user enables scheduled runs)
  - **VERIFY:** `WorkManagerTestInitHelper` tests verify constraints, idempotency, and safe skip when folder permissions are missing

---

## Phase X: Final Verification

- [x] **X1: Automated Build, Lint & Tests**
  - `./gradlew testDebugUnitTest`
  - `./gradlew lintDebug`
  - `./gradlew assembleDebug` and `./gradlew assembleRelease` (verify release APK size < 8 MB)
  - Verify merged `AndroidManifest.xml` contains no `INTERNET` permission
- [ ] **X2: Android UX, Accessibility & Runtime Verification** (0 physical devices / 0 AVDs attached on host; Robolectric Compose UI + 200% font scale tests verified locally)
  - `python .agents/skills/mobile-design/scripts/mobile_audit.py .`
  - Emulator / device verification via `adb` (`android` CLI): launch app, grant SAF / All Files Access, run scan, inspect dry-run diff, move batch, trigger Undo, verify files restored
  - Verify Dark & Light modes, 200% font scaling, TalkBack traversal, `>= 48dp` touch targets, and predictive back gesture
- [x] **X3: `antislop` Delivery Gate & Documentation Sync**
  - Record element-by-element click-through verification evidence (R-35) across all interactive controls and themes
  - Verify `DESIGN.md` token compliance and zero `antislop` violations
  - Run `python .agents/scripts/checklist.py .` if requested or before release
  - Update `README.md` and `AGENTS.md` Project Profile with exact Gradle commands and directory map
