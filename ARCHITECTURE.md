# Otium Mobile — Modular Architecture & Engineering Standard

> **Strict Rule:** Every feature in this repository MUST be built from decoupled, single-responsibility, modular components. Monolithic screen files and mixed concerns are strictly forbidden.

---

## 1. Directory & Package Conventions

Every feature must follow this strict modular structure:

```
com.otium.lab.<feature>/
├── <Feature>Screen.kt          # Lean orchestrator ONLY (< 200 lines). Coordinates subcomponents.
├── model/                      # Data classes, enums, matrices, state models.
│   ├── <ModelA>.kt
│   └── <ModelB>.kt
├── components/                 # Discrete, reusable UI widgets (< 150 lines per file).
│   ├── <Feature>Header.kt
│   ├── <Feature>ItemCard.kt
│   └── <Feature>ActionDialog.kt
└── store/ OR repository/       # Data persistence, state management, API/disk IO.
    └── <Feature>Store.kt
```

---

## 2. Strict Engineering Constraints

1. **Max File Size Limit:**
   - Screen orchestrator files: **< 200 lines**.
   - Sub-component files: **< 150 lines**.
   - If a composable or class exceeds 180 lines, it **must** be broken down into sub-components.

2. **No Inline Dialogs in Screens:**
   - Every dialog, bottom sheet, or complex popup must be placed in a dedicated file under `components/` (e.g. `PdfJumpDialog.kt`, `DocumentDeleteDialog.kt`).

3. **Separation of Concerns:**
   - **UI Layer (`components/`):** Purely declarative `@Composable` functions accepting state and emitting callbacks. No direct disk I/O or database queries.
   - **Data/Domain Layer (`store/`):** Pure Kotlin classes managing IO, caches, and business models with coroutine dispatchers.
   - **Orchestrator Layer (`Screen.kt`):** Connects state from stores to UI components.

4. **Zero Layout Shifts (Zero-CLS):**
   - Immersive reading views must decouple full-screen background canvases from overlay bars using floating overlays, never modifying base Scaffold content measurements on focus.

5. **Back Navigation Integrity:**
   - Every sub-screen, dialog, reader, or scanner must register an explicit `BackHandler` returning to the logical parent. No unhandled back presses that accidentally exit the app.

---

## 3. Modular Feature Registry

| Feature Module | Core Orchestrator | Sub-Components Package | Model / Logic Package |
| :--- | :--- | :--- | :--- |
| **PDF Reader** | `PdfViewerScreen.kt` | `pdf.components.*` (`PdfTopOverlay`, `PdfBottomScrubber`, `PdfPageItem`, `PdfJumpDialog`, `PdfHighlightNoteDialog`, `PdfContentCanvas`, `PdfTextSelectionOverlay`, `PdfSelectionActionBar`, `PdfResumePill`, `TocHighlightsList`, `TocBookmarksList`) | `pdf.model.*` (`PageColorMode`, `ReadingLayout`, `PdfHighlight`, `PdfTextSpan`), `pdf.store.AnnotationStore`, `pdf.text.PdfTextExtractor` |
| **Document Library** | `LibraryScreen.kt` | `library.components.*` (`ContinueReadingHero`, `DocumentCard`, `DocumentCardMenu`, `DocumentFilterChips`, `LibraryBodyContent`, `LibrarySelectionTopBar`, `EmptyLibraryState`, `LibraryHeader`) | `library.LibraryViewModel.kt`, `library.DocumentStore.kt`, `library.StoredDocument.kt`, `library.util.*` |
| **Settings & Specs** | `SettingsScreen.kt` | `ui.settings.components.*` (`ThemeSelectionCard`, `LanguageSelectionCard`, `ReadingPreferencesCard`, `StorageCacheCard`, `AboutOtiumCard`) | `ui.settings.SettingsViewModel.kt`, `ui.theme.ThemePreferences.kt` |
| **Core & DI** | `OtiumApp.kt`, `OtiumApplication.kt` | `ui.components.*` (`AppNavigationShell`, `UpdateBanner`) | `core.di.AppContainer`, `core.database.OtiumDbHelper`, `core.extensions.*`, `otium-bridge` |

---

## 4. Monorepo Module Topology & Isolation Rules

This repository is structured as a **strictly isolated Monorepo** targeting Android (`:app`) and Windows Desktop (`:desktop`) with shared visual tokens (`:shared-design`).

```text
Otium/
├── :app             # Android-only app (Jetpack Compose, PdfRenderer, SQLite+FTS, otium-bridge)
├── :shared-design   # KMP UI tokens ONLY (Light/Cream/AMOLED palettes, OtiumShapes, Typography)
├── :shared-core     # KMP pure domain helpers (Arabic search fallback, Markdown export, jump history, sync merge)
├── :shared-protocol # KMP Beam protocol & strict zero-dependency JSON codec
├── :desktop         # Desktop-only app (Compose Desktop, PDFBox, SQLite+FTS5 store, EXE self-updater)
├── crates/          # Rust workspace (otium-core, otium-bridge for Android JNI & Desktop JNA)
├── scripts/         # Local helpers (e.g. install-desktop-local.ps1)
└── .github/workflows/
    ├── release.yml          # Android APK release (v* tags)
    └── release-desktop.yml  # Windows EXE + latest-desktop.json release (desktop-v* tags)
```

### Module Boundary Rules (Zero-Bloat Guarantee)
1. **No Cross-Platform Leakage:**
   - `:app` MUST NEVER depend on `:desktop` or JVM-only libraries (`pdfbox-jvm`, `java.awt.*`).
   - `:desktop` MUST NEVER depend on `:app` or Android APIs (`android.*`, `androidx.*` non-KMP).
2. **`:shared-design` Stays Pure:**
   - Contains ONLY platform-agnostic Compose Material 3 tokens (`OtiumThemeMode`, `OtiumLanguageMode`, `OtiumLightPalette`, `OtiumCreamPalette`, `OtiumAmoledPalette`, `OtiumShapes`, `createOtiumTypography`, `OtiumTheme`).
   - No disk IO, no networking, no platform-specific `expect/actual` bloat unless strictly needed by both targets.
3. **Desktop Modularity:**
   - `:desktop` follows the exact same `< 200` / `< 150` line limits and package split (`library/`, `reader/`, `settings/`, `update/`, `store/`, `pdf/`, `i18n/`, `ui/`).

---

## 5. Desktop Packaging & In-App Self-Update Invariants

To guarantee seamless in-place EXE upgrades **without manual uninstall/reinstall**, NEVER break these invariants in `desktop/build.gradle.kts` and `DesktopUpdateManager.kt`:

1. **Fixed `upgradeUuid`:**
   - `upgradeUuid = "9a7e4f2c-8b13-4d6e-a21c-3f8b5e1d9c40"` MUST NEVER be changed across releases. Changing it causes Windows to treat new versions as a separate app instead of upgrading in-place.
2. **Version Bump:**
   - Update `val desktopVersion = "x.y.z"` in `desktop/build.gradle.kts` before tagging `desktop-vx.y.z`. The `generateVersionProps` task embeds `version.properties` automatically into the JAR so `DesktopUpdateManager` always knows the running version.
3. **Release Channels (Separated):**
   - **Mobile:** Tag `v*` triggers `.github/workflows/release.yml` -> publishes APKs + `latest.json`.
   - **Desktop:** Tag `desktop-v*` triggers `.github/workflows/release-desktop.yml` -> runs `.\gradlew.bat :desktop:packageExe`, computes `SHA-256`, and publishes `Otium-Desktop-<version>.exe` + `latest-desktop.json`.
4. **Local Build & Verification Commands:**
   - Run Desktop directly: `.\gradlew.bat :desktop:run`
   - Compile Desktop check: `.\gradlew.bat :desktop:classes`
   - Build Windows EXE installer: `.\gradlew.bat :desktop:packageExe`
   - Output path: `desktop/build/compose/binaries/main/exe/Otium Desktop-<version>.exe`

---

## Search Engine Benchmark Note

- **Corpus:** 500 synthetic Arabic pages with diacritics & tatweel (3,000 multi-word stemmed matches for `"الكتاب المفيد"`, measured in `GoldenPdfFixturesTest`).
- **Results:** Rust `otium-bridge` via JNA: **25.36 ms** (`cargo test --workspace`: 10/10 passed in 0.00s) vs pure Kotlin `SharedArabicSearchMatcher`: **34.36 ms** (~1.35× faster in Rust despite FFI overhead, with exact match parity: 3,000 == 3,000).
- **Decision:** **Keep Rust (`otium-core` / `otium-bridge`)** for peak native throughput and bounded-Levenshtein OCR fuzzy search, while retaining pure KMP `SharedArabicSearchMatcher` for FTS normalization and zero-dependency fallback when native libs are unavailable.

---
*Enforced across all future commits, pull requests, and automated agents.*
