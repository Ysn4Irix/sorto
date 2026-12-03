# sorto: 5 Distinct Design Concepts for Review

> **Status:** Recreated draft concepts with genuinely distinct navigation architectures, visual hierarchies, and Jetpack Compose UI library stacks (`AGENTS.md` Design Direction Protocol & `antislop` R-37).
> **Scope:** Native Android (Kotlin + Jetpack Compose + Material 3), Light & Dark theme support, minimum `48dp x 48dp` touch targets, zero decorative badges, and WCAG AA contrast (`>= 4.5:1` text, `>= 3.0:1` non-text boundaries) across every pairing.
> **Note on sample numbers:** Any file counts or byte sizes shown in screen structures or preview mockups are labeled sample previews for illustrating hierarchy (`antislop` R-17, R-38).

---

## Structural & Visual Comparison Matrix

Each concept differs in **navigation chrome, hero visualization, component geometry, and primary Compose UI library**:

| # | Concept Name | Navigation Model | Hero & Primary Layout | Shape Language | Compose UI Library Stack | Dials (`E / R / M`) |
|---|---|---|---|---|---|---|
| **1** | **Field Ledger** | Flat editorial top text tabs (`Scan` · `Diff` · `Log`), **no bottom bar** | Giant typographic byte summary + **zero cards**, full-bleed `1dp` hairline ledger rows | Sharp rectangular (`2dp`-`6dp`), tabular mono columns | `Compose Unstyled` + `Telephoto` + `Roboto Mono` | `1 / 1 / 1` |
| **2** | **Material You Expressive** | Expressive Top App Bar + **detached floating pill toolbar & FAB** (tablet rail) | Asymmetric **2-column Bento Mosaic** (2x2 photo collage tile + Ochre alert tile) + wavy bar | Variable expressive (`28dp` outer bento, `8dp` inner tiles, `32dp` pill dock) | `Material 3 Expressive` (`1.5+`) + `MaterialKolor` + `Telephoto` | `2 / 2 / 2` |
| **3** | **OLED Precision** | Compact top segmented strip (`Inspect` / `Dupes` / `Rules` / `Log`), **no bottom bar** | **SVG Donut Ring Gauge** + proportional inline meter bars + **Haze** frosted action dock | Technical `12dp` hairline-bordered panels (`1dp` stroke, true `#000000`) | `Compose Unstyled` + `Haze` (1 dock) + custom `Canvas` + `Telephoto` | `2 / 3 / 1` |
| **4** | **Tactile Deck** | Minimal 2-pill top header (`Decks` / `Journal`), **zero list-heavy chrome** | **3D layered card stack** with peeking edge cards + 2x2 tactile category stamps + **4-button thumb circle dock** | Large organic `28dp` preview deck + circular/squircle thumb buttons | `M3 Expressive Motion` + `Telephoto` (on-card zoom) + `MaterialKolor` | `3 / 3 / 2` |
| **5** | **Directory Atlas** | **Slim vertical Left Navigation Rail** (`60dp`) separating nav from workspace | Dual-account toggle + **indented directory tree with vertical guide lines** + split `From/To` diff box | Moderate `10dp` tree panels + `8dp` code-style path boxes | `M3 Adaptive ListDetail` + `Compose Unstyled` (`Disclosure`) + `Haze` | `2 / 2 / 1` |

---

## Concept 1: Field Ledger (Card-Free Editorial Index)

### How It Looks & Differs
- **Zero cards, zero drop shadows, zero bottom nav bar.** Looks like a calm archival ledger sheet rather than an Android cleaner app.
- **Navigation:** Top-aligned plain text links (`Scan`, `Diff`, `Log`) with a crisp underline indicator under the active view.
- **Overview:** Opens with a quiet editorial headline (`3.97 GB across 1,855 sample items`), a two-column metric strip separated by a `1dp` vertical divider, and full-width hairline-separated ledger rows (`WhatsApp Images`, `WhatsApp Video`, `Voice Notes`, `Duplicates`) using right-aligned `Roboto Mono` tabular numerals.
- **Organize (Diff):** Two-column Before/After ledger table with sharp square checkboxes (`2dp` radius) and a full-width rectangular bottom execution bar (`6dp` corners).
- **UI Library Stack:** **Compose Unstyled** (`composeunstyled`) removes all default Material pill rounding and elevation; **Telephoto** handles zoomed receipt/document inspection.

### Verified Palette (WCAG AA Checked)
| Role | Light Mode | Dark Mode |
|---|---|---|
| `background` / `surface` | `#F7F6F2` / `#FFFFFF` | `#121412` / `#1B1E1B` |
| `onSurface` / `onSurfaceVariant` | `#171917` (> 15:1) / `#525650` (6.9:1+) | `#ECEBE6` (> 13:1) / `#B0B5AE` (8.0:1+) |
| `outline` (controls) / `outlineVariant` | `#7A7D75` (4.1:1) / `#D6D3C9` | `#6E746D` (3.9:1) / `#313631` |
| `primary` / `onPrimary` | `#1B5E3F` / `#FFFFFF` (7.7:1) | `#6DD59E` / `#0D2619` (8.9:1) |
| `accent` (`tertiary`) | `#B4431F` / `#FFFFFF` (5.5:1) | `#F29F79` / `#2E0F05` (7.5:1) |

---

## Concept 2: Material You Expressive (Bento Mosaic + Floating Dock)

### How It Looks & Differs
- **Asymmetric tonal Bento Mosaic + Detached Floating Pill Toolbar + FAB.** Embraces Google's Material 3 Expressive design grammar (`SPEC_2025`) with dynamic wallpaper colors and variable container radii.
- **Navigation:** Collapsing expressive Top App Bar (`sorto`) + **detached floating pill toolbar** hovering above the bottom edge (`16dp` inset, `32dp` pill radius) paired with a detached squircle **FAB** (`56dp`). On tablets/foldables, transitions via `NavigationSuiteScaffold` to a rail + `ListDetailPaneScaffold`.
- **Overview:** Asymmetric hero container with a **Material 3 Expressive wavy progress track** + inline `Sort All` action pill, followed by a 2-column Bento layout: a tall left tile featuring a **2x2 visual thumbnail collage** of recent WhatsApp photos, stacked alongside an Ochre `Duplicates` container and a `Voice Notes` tile.
- **Organize:** Interactive `FilterChip` bar above a **3-column visual photo/media grid** with top-right selection badges (`48dp` hit boxes).
- **UI Library Stack:** **Material 3 Expressive (`1.5+`)** + **MaterialKolor** (fallback dynamic color seed engine on Android 10-11) + **Telephoto**.

### Verified Palette (Dynamic Color Primary + Static Fallback)
| Role | Light Fallback | Dark Fallback |
|---|---|---|
| `background` / `surfaceContainer` | `#F5FAF8` / `#EDF4F1` | `#0E1513` / `#18211E` |
| `onSurface` / `onSurfaceVariant` | `#141D1B` (> 14:1) / `#3E4A47` (8.4:1) | `#DEE4E1` (> 11:1) / `#B6C1BD` (7.6:1) |
| `primary` / `secondaryContainer` | `#0B6B63` (`#FFFFFF` 6.3:1) / `#CBE9E3` | `#68D7CC` (`#003732` 9.4:1) / `#1E433E` |
| `accent` (`tertiary`) | `#8F4E00` / `#FFFFFF` (6.4:1) | `#F6BA75` / `#472500` (8.2:1) |

---

## Concept 3: OLED Precision (Telemetry Ring + Proportional Meters)

### How It Looks & Differs
- **Dark-first `#000000` telemetry instrument panel.** Built around visual storage proportion rather than generic lists.
- **Navigation:** Compact `36dp`-tall top segmented pill switcher (`Inspect` | `Dupes` | `Rules` | `Log`) + Light/Dark theme switch icon in the header.
- **Overview:** Split top telemetry panel pairing an **SVG Donut Ring Gauge** (reclaimable MB in the center) with a 4-item color-keyed breakdown legend, followed by crisp `1dp`-bordered directory bars where each row displays an inline proportional storage meter bar and monospace byte counter. Anchored at the bottom by a single **Haze** frosted translucent dock (`antislop` R-10).
- **Organize (Dupes):** Side-by-side **Duplicate Pair Comparison Cards** showing `Keep Original` vs `Stage Copy (1)` with thumbnail previews and SHA-256 hash tags.
- **UI Library Stack:** **Compose Unstyled** (`1dp` flat controls) + **Haze** (`haze-blur` capped strictly to the single floating dock) + custom `Canvas` ring/meter bars + **Telephoto**.

### Verified Palette (Dark-First Default + Verified Light Toggle)
| Role | Dark Default | Light Mode |
|---|---|---|
| `background` / `surface` | `#000000` / `#101417` | `#F8FAFB` / `#FFFFFF` |
| `onSurface` / `onSurfaceVariant` | `#F1F5F7` (> 16:1) / `#A3B0B8` (7.6:1) | `#0D1216` (> 16:1) / `#495660` (7.3:1) |
| `outline` (controls) / `outlineVariant` | `#6B7882` (4.1:1) / `#2E373F` | `#6B7882` (4.4:1) / `#CBD4DA` |
| `primary` / `onPrimary` | `#2ED39A` / `#04261A` (8.3:1) | `#0D7A56` / `#FFFFFF` (5.3:1) |
| `accent` | `#F5A524` / `#1F1200` (8.8:1) | `#9E5800` / `#FFFFFF` (5.4:1) |

---

## Concept 4: Tactile Deck (Layered Card Stack + Thumb Circle Dock)

### How It Looks & Differs
- **Looks like a dedicated one-handed photo/media triage deck, not a directory list.** Eliminates dense folder tables on the main flows.
- **Navigation:** Minimal 2-destination top pill (`Decks` | `Journal`) keeping vertical space clear for media cards.
- **Overview:** Features a **3D layered stacked deck preview** (with visible peeking cards beneath the top card) for the primary unorganized media queue (`1,420 items`), paired with a bold `Start Sorting Deck` CTA and a clean **2x2 grid of tactile category stamps** (`Videos`, `Voice Notes`, `Documents`, `.Statuses`) below.
- **Organize (Triage Deck):** Full-height layered card showing a large pinch-zoomable thumbnail (**Telephoto**), filename, WhatsApp source folder, and proposed destination path. Underneath sits a **4-button circular/squircle thumb dock**: `Trash` (`C23B22`), compact `Undo`, `Keep` (`2F6B3B`), and `Move` (`1D4ED8`).
- **UI Library Stack:** **Material 3 Expressive Motion** (spring card physics) + **Telephoto** (`ZoomableImage` embedded in the deck card) + **MaterialKolor** (`TonalSpot` warm sand palette).

### Verified Palette
| Role | Light Mode | Dark Mode |
|---|---|---|
| `background` / `surface` / `surfaceSecondary` | `#FAF7F2` / `#FFFFFF` / `#F1ECE3` | `#161412` / `#211E1A` / `#2B2722` |
| `onSurface` / `onSurfaceVariant` | `#1E1B18` (> 15:1) / `#5C554C` (6.9:1) | `#F3EFE8` (> 14:1) / `#BEB6AB` (7.8:1) |
| `primary` (`Move`) | `#1D4ED8` / `#FFFFFF` (6.6:1) | `#8FB3FF` / `#09225C` (8.5:1) |
| `keep` (`Keep`) | `#2F6B3B` / `#FFFFFF` (6.4:1) | `#7AD48B` / `#0A2B11` (8.8:1) |
| `accent` (`Trash`) | `#C23B22` / `#FFFFFF` (5.3:1) | `#FF9B85` / `#521104` (7.4:1) |

---

## Concept 5: Directory Atlas (Slim Left Rail + Indented Folder Tree)

### How It Looks & Differs
- **Vertical Left Navigation Rail + Connected Indented Tree + Before/After Diff Cards.** Built for managing both WhatsApp and WhatsApp Business (`com.whatsapp.w4b`) with exact visibility into directory structure.
- **Navigation:** **Slim `60dp` Left Vertical Navigation Rail** (`Tree`, `Diff`, `Rules`, `Log`) running vertically on the left edge, freeing 100% of the top/bottom height of the workspace pane for folder trees. Expands cleanly into a Material 3 `ListDetailPaneScaffold` on tablets.
- **Overview (Tree):** Top dual-account toggle (`WhatsApp` | `WA Business`) above an **indented file tree with vertical CSS/Canvas guide lines** connecting `Android/media/com.whatsapp/WhatsApp/Media/` to expandable child subfolders (`WhatsApp Images`, `Sent/`, `Voice Notes`, `.Statuses`), showing each folder's storage access mode (`Direct` / `SAF`) and mapped rule inline.
- **Organize (Diff):** Dedicated stacked **Source Path -> Destination Path** blueprint cards above a single **Haze** frosted `Apply Tree Rules` bottom dock.
- **UI Library Stack:** **Material 3 Adaptive** (`ListDetailPaneScaffold`) + **Compose Unstyled** (`Disclosure` expandable tree) + **Haze** (1 dock) + **Telephoto**.

### Verified Palette
| Role | Light Mode | Dark Mode |
|---|---|---|
| `background` / `surface` / `surfaceSubtle` | `#F3F5F8` / `#FFFFFF` / `#E8ECF2` | `#0B0F17` / `#141B29` / `#1D2638` |
| `onSurface` / `onSurfaceVariant` | `#101828` (> 16:1) / `#475467` (7.6:1) | `#F0F4F9` (> 15:1) / `#A8B5C8` (8.1:1) |
| `outline` (controls) | `#687588` (4.3:1) | `#74849C` (4.4:1) |
| `primary` / `accent` | `#175CD3` (6.0:1) / `#067647` (5.7:1) | `#7EB4FF` (8.6:1) / `#5ED99F` (8.4:1) |

---

## Next Step

Review the side-by-side layouts in [sorto-design-concepts.html](file:///C:/Users/lenovo/.gemini/antigravity/brain/5d7d1309-e3ea-479c-bf53-50676a581cb2/sorto-design-concepts.html) and tell me which concept (`1` to `5`) or combination (for example, `Concept 2 layout + Concept 3 dark palette`) you want locked into `DESIGN.md`.
