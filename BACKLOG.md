# Otium Backlog (60-Day Feature Freeze)

> **Rule:** For the next 60 days, no new features outside the **Core 4** are implemented. Ideas go here first and are prioritized strictly after real user feedback and Golden PDF tests pass.

## Core 4 (Active Focus Only)
1. **PDF Reading** — Fast opening, smooth scrolling/zoom, low memory, reliable crop/spread modes.
2. **Search** — Accurate Arabic/RTL + English full-text search with SQLite/FTS.
3. **Highlighter & Notes** — Unified `SharedHighlightGeometry`, clean rendering, fast edit/recolor/delete/export.
4. **Beam Local Sync** — Reliable handshake (`BEAM_PROTOCOL_VERSION`), progress + annotation LWW sync (`SharedAnnotationSyncEngine`).

## Deferred Ideas (Do NOT Start Yet)
- Cloud folder snapshot sync (Syncthing / OneDrive / Google Drive / WebDAV)
- Cross-library global search UI
- OCR text layer indexing & mobile sync bundle
- Obsidian / Notion export template picker UI
- Custom highlight color meanings / labels
- Onboarding flow (2-step theme/language + first PDF)
- Document Scanner / Camera capture
- Extra themes (E-Ink, Paper variants)
- Version number unification (`v6.0.0` / `desktop-v6.0.0`)
