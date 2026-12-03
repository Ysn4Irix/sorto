---
name: sorto
description: Material You Expressive design system for sorto, a lightweight offline Android app for identifying and organizing WhatsApp directories.
status: confirmed-concept-2-awaiting-final-signoff
dials:
  energy: 2
  rhythm: 2
  motion: 2
colors:
  background: "#F5FAF8"
  surface: "#EDF4F1"
  surface-container: "#E8F2EE"
  surface-container-high: "#E1ECE8"
  on-surface: "#141D1B"
  on-surface-variant: "#3E4A47"
  outline: "#677370"
  outline-variant: "#B9CFC8"
  primary: "#0B6B63"
  on-primary: "#FFFFFF"
  secondary-container: "#CBE9E3"
  on-secondary-container: "#072B27"
  tertiary: "#8F4E00"
  on-tertiary: "#FFFFFF"
  tertiary-container: "#FBEAD6"
  on-tertiary-container: "#5C3000"
  error: "#B3261E"
  on-error: "#FFFFFF"
  dark-background: "#0E1513"
  dark-surface: "#18211E"
  dark-surface-container: "#192420"
  dark-surface-container-high: "#23312C"
  dark-on-surface: "#DEE4E1"
  dark-on-surface-variant: "#B6C1BD"
  dark-outline: "#74827E"
  dark-outline-variant: "#2B3834"
  dark-primary: "#68D7CC"
  dark-on-primary: "#003732"
  dark-secondary-container: "#1F423D"
  dark-on-secondary-container: "#CBE9E3"
  dark-tertiary: "#F6BA75"
  dark-on-tertiary: "#472500"
  dark-tertiary-container: "#3D2710"
  dark-on-tertiary-container: "#F6BA75"
  dark-error: "#F2B8B5"
  dark-on-error: "#601410"
typography:
  headline-display:
    fontFamily: Roboto Flex
    fontSize: 32px
    fontWeight: 700
    lineHeight: 1.2
    letterSpacing: -0.02em
  headline-lg:
    fontFamily: Roboto Flex
    fontSize: 28px
    fontWeight: 600
    lineHeight: 1.25
    letterSpacing: -0.01em
  headline-md:
    fontFamily: Roboto Flex
    fontSize: 24px
    fontWeight: 600
    lineHeight: 1.3
  title-lg:
    fontFamily: Roboto Flex
    fontSize: 20px
    fontWeight: 600
    lineHeight: 1.3
  title-md:
    fontFamily: Roboto Flex
    fontSize: 16px
    fontWeight: 600
    lineHeight: 1.4
  body-lg:
    fontFamily: Roboto
    fontSize: 16px
    fontWeight: 400
    lineHeight: 1.5
  body-md:
    fontFamily: Roboto
    fontSize: 14px
    fontWeight: 400
    lineHeight: 1.45
  body-sm:
    fontFamily: Roboto
    fontSize: 12px
    fontWeight: 400
    lineHeight: 1.4
  label-lg:
    fontFamily: Roboto
    fontSize: 14px
    fontWeight: 500
    lineHeight: 1.4
  label-md:
    fontFamily: Roboto
    fontSize: 12px
    fontWeight: 500
    lineHeight: 1.35
  mono-stat:
    fontFamily: Roboto Mono
    fontSize: 13px
    fontWeight: 500
    lineHeight: 1.35
rounded:
  none: 0px
  sm: 8px
  md: 12px
  lg: 16px
  xl: 20px
  hero: 28px
  full: 9999px
spacing:
  xs: 4px
  sm: 8px
  md: 12px
  lg: 16px
  xl: 24px
  xxl: 32px
components:
  hero-bento-card:
    backgroundColor: "{colors.surface-container}"
    textColor: "{colors.on-surface}"
    rounded: "{rounded.hero}"
    padding: 16px
  bento-collage-tile:
    backgroundColor: "{colors.surface-container}"
    textColor: "{colors.on-surface}"
    rounded: "{rounded.xl}"
    padding: 12px
  bento-alert-tile:
    backgroundColor: "{colors.tertiary-container}"
    textColor: "{colors.on-tertiary-container}"
    rounded: "{rounded.xl}"
    padding: 12px
  floating-pill-toolbar:
    backgroundColor: "{colors.secondary-container}"
    textColor: "{colors.on-secondary-container}"
    rounded: "{rounded.full}"
    height: 56px
    padding: 8px
  expressive-fab:
    backgroundColor: "{colors.tertiary}"
    textColor: "{colors.on-tertiary}"
    rounded: "{rounded.lg}"
    size: 56px
  filter-chip-active:
    backgroundColor: "{colors.primary}"
    textColor: "{colors.on-primary}"
    rounded: "{rounded.full}"
    height: 36px
  button-primary:
    backgroundColor: "{colors.primary}"
    textColor: "{colors.on-primary}"
    typography: "{typography.label-lg}"
    rounded: "{rounded.lg}"
    height: 48px
    padding: 16px
---

# sorto

## Overview

**sorto** adopts **Concept 2: Material You Expressive** for a lightweight, 100% offline Android utility built with Kotlin and Jetpack Compose. The visual language pairs Android 12+ wallpaper-derived dynamic color (with a static Teal and Ochre fallback powered by MaterialKolor `SPEC_2025` on Android 10-11) with asymmetric tonal Bento containers, expressive wavy progress indicators, and a detached floating pill toolbar anchored in the thumb zone.

- **Audience:** Android smartphone users managing cluttered WhatsApp and WhatsApp Business storage directories who want clear visual grouping and reversible sorting without cloud dependencies.
- **Liveliness Dials:** `ENERGY 2` (balanced, friendly native utility), `RHYTHM 2` (expressive hero progress card + asymmetric 2-column Bento mosaic + clean rule/journal rows), `MOTION 2` (Material 3 Expressive spring transitions, shared container sizing, and predictive back support, disabled when system `ANIMATOR_DURATION_SCALE == 0`).
- **Compose Library Foundation:** `androidx.compose.material3` (`1.5+` Material 3 Expressive + Adaptive), `com.materialkolor:material-kolor` (seed fallback & `SPEC_2025`), `me.saket.telephoto:zoomable-image-coil` (pinch-to-zoom media preview), and R8-tree-shaken **Material Symbols Rounded** vector drawables.

## Colors

On Android 12+ (API 31+), `dynamicLightColorScheme` and `dynamicDarkColorScheme` take precedence when enabled by the device. On Android 10-11 (API 29-30) or devices without dynamic color, MaterialKolor generates a `PaletteStyle.Expressive` scheme anchored to Deep Teal (`#0B6B63`) and Warm Ochre (`#8F4E00`).

- **Light Palette (Static Fallback):**
  - **Background (`#F5FAF8`) & Surface Containers (`#EDF4F1` / `#E8F2EE` / `#E1ECE8`):** Cool mist-green neutrals separate elevated Bento blocks through subtle tonal shifts rather than heavy drop shadows.
  - **Text (`#141D1B` primary, `#3E4A47` secondary):** Exceeds WCAG AAA/AA (`> 14:1` and `8.4:1`) for reliable outdoor legibility.
  - **Primary (`#0B6B63` with `#FFFFFF` on-primary, `6.3:1`):** Reserved for primary CTAs, active toolbar pills, active filter chips, and organized-storage progress tracks.
  - **Tertiary / Ochre (`#8F4E00` with `#FFFFFF`, `6.4:1`; container `#FBEAD6` with `#5C3000`, `9.4:1`):** Highlights actionable cleanup clusters (exact SHA-256 duplicates, orphaned thumbnails) and the detached action FAB.
- **Dark Palette (Static Fallback):**
  - **Dark Ground (`#0E1513`) & Surface Containers (`#18211E` / `#192420` / `#23312C`):** Deep slate-teal surfaces avoid OLED scroll smear while keeping glare low.
  - **Text (`#DEE4E1` primary `> 11:1`, `#B6C1BD` variant `7.6:1`)** paired with desaturated **Soft Teal (`#68D7CC` on `#003732`, `9.4:1`)** and **Warm Amber (`#F6BA75` on `#472500`, `8.2:1`)**.
- **Interactive Controls (`#677370` light, `#74827E` dark):** Maintain `>= 4.1:1` non-text contrast against adjacent surfaces.

## Typography

- **Primary Families:** `Roboto Flex` on Android 13+ (API 33+) with automatic fallback to system `Roboto` on API 29-32. `Roboto Mono` is restricted strictly to file paths, SHA-256 hashes, and tabular storage readouts (`fontFeatureSettings = "tnum"`).
- **Scale & Accessibility:** All text uses `sp` units with flexible container heights so UI scales cleanly up to `200%` system font size without clipping or horizontal overflow.
- **Key Roles:** `headline-display` (`32sp`) for detected total GB storage, `title-lg` (`20sp`) for collapsing screen headers, `title-md` (`16sp`) for Bento category titles, `body-md` (`14sp`) for folder paths/subtitles, and `label-md` (`12sp` minimum) for navigation labels and counts.

## Layout

- **8dp Baseline Grid:** All spacing uses multiples of `4dp` / `8dp` (`16dp` outer screen margins on phones `< 600dp`, `24dp` margins on medium/expanded tablet screens).
- **Adaptive Navigation (`NavigationSuiteScaffold`):**
  - **Phones (`< 600dp`):** Collapsing Expressive Top App Bar + detached floating bottom pill toolbar (`Home`, `Grid`, `Rules`, `Log`, `12dp-16dp` bottom/side inset) paired with a detached `56dp` squircle FAB. Scrollable lists reserve bottom content padding (`88dp+`) so the floating toolbar never occludes final items.
  - **Tablets / Foldables (`>= 600dp`):** Automatically transitions to a left `NavigationRail` + `ListDetailPaneScaffold` showing category overview on the left and media grid / dry-run diff on the right.
- **Overview Hierarchy (Bento Mosaic):**
  1. Hero Storage Card (`28dp` radius) displaying total WhatsApp + WA Business footprint and a `LinearWavyProgressIndicator` showing organized ratio.
  2. Asymmetric 2-column Bento row: tall left `Images` card (`24dp` radius) containing a `2x2` visual thumbnail collage (`8dp` inner corners) beside two stacked right tiles (`Duplicates` in Ochre tertiary container + `Voice Notes` in secondary container).
  3. Expandable category/rule rows below as needed.

## Elevation & Depth

- **Tonal Surface Stepping Over Drop Shadows:** Hierarchy is communicated by stepping between `background` (`#F5FAF8`), `surfaceContainer` (`#E8F2EE`), and `secondaryContainer` (`#CBE9E3`) rather than casting soft shadows on every card.
- **Focused Floating Elevation:** Only the detached bottom floating pill toolbar and squircle FAB carry real Material elevation (`3dp`-`6dp`) to stay distinct above scrolling media grids.

## Shapes

- **Intentional Radius Variation (`antislop` R-11):**
  - `28dp` (`hero`): Primary storage summary container.
  - `20dp`-`24dp` (`xl`): Asymmetric Bento tiles, media grid cards, and modal bottom sheets.
  - `16dp` (`lg`): Detached squircle FAB and primary filled buttons.
  - `12dp` (`md`): Nested rule rows, journal entries, and action cards.
  - `8dp` (`sm`): Inner thumbnail frames inside the `2x2` photo collage and path preview boxes.
  - `full` (pill): Floating bottom toolbar container and interactive `FilterChip` selectors.

## Components

- **Iconography:** **Material Symbols Rounded** (`24dp` standard, `FILL=1` for active navigation items, `FILL=0` for inactive items). Zero emoji in UI chrome.
- **Floating Pill Toolbar + FAB:** `56dp` height pill housing 4 top-level destinations (`Home`, `Grid`, `Rules`, `Log`) beside a `56dp x 56dp` squircle action button (`tertiary` Ochre) for launching organization or scanning.
- **Wavy Progress & Scanning Indicators:** `LinearWavyProgressIndicator` during active scans and organized-ratio display, paired with explicit text progress counts and a `48dp` `Cancel` button.
- **Interactive Media Grid (`Grid` / Organize):** Horizontal `FilterChip` bar (`All`, `Images`, `Video`, `Docs`, `Voice`) above a 3-column thumbnail grid (or adaptive multi-column grid on tablets). Tapping a thumbnail opens a **Telephoto** `ZoomableImage` bottom sheet/viewer; selection targets maintain `48dp x 48dp` minimum hit areas with `>= 8dp` spacing.
- **UI States (`antislop` R-27):**
  - **Empty State:** Explains missing folder grant (`No WhatsApp folder granted`) and presents a single `48dp+` primary button (`Select WhatsApp Folder`) plus optional All Files Access guidance.
  - **Scanning State:** `LinearWavyProgressIndicator`, live item counter, and `Cancel` button.
  - **Error State:** Names the specific cause (e.g., revoked SAF URI for `com.whatsapp` or `com.whatsapp.w4b`) with explicit `Re-grant SAF Access` and `Enable All Files Access` recovery actions.
- **Confirmation & Undo:** Destructive deletes require an explicit Material 3 confirmation dialog before permanent removal; file moves immediately log to Room and present a `Snackbar` with a one-tap `Undo` action.

## Do's and Don'ts

- **Do** preserve `>= 48dp x 48dp` touch targets and `>= 8dp` spacing on every interactive chip, checkbox, toolbar icon, and grid selection control.
- **Do** reserve `tertiary` Ochre (`#8F4E00` / `#F6BA75`) strictly for high-priority cleanup signals (duplicates, staged trash) and the detached primary FAB.
- **Do** reserve badges/pills strictly for real dynamic counts, status (`84`, `Reversible`), or interactive filter chips (`All`, `Images`, `Video`, `Docs`, `Voice`) per `AGENTS.md` § 7.
- **Do** pair every color indicator with text or an icon so status never relies on color alone (`antislop` C-4).
- **Don't** add decorative blur (`Haze`), purple/violet fallback colors, generic skeleton grey blocks, or invented metrics (`antislop` R-17, R-38).
- **Don't** allow the detached floating bottom toolbar to cover the last item in any scrollable list; always apply matching bottom `contentPadding` plus system navigation bar insets (`edge-to-edge`).
- **Don't** place swipe-only gestures without an explicit accessible button equivalent for TalkBack and switch users.
