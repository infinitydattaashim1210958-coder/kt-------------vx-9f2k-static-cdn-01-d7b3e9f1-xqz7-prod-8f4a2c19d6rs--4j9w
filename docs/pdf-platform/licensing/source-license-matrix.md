# Upstream Source License Matrix — Swadhyay Dockyard

**Swadhyay Workspace Status**: Private repository (`"private": true` in `package.json`), client-side Vite + React + TypeScript SPA with local IndexedDB/localStorage persistence. Distribution model is unresolved / personal-private; therefore **no AGPL or GPL code is copied into this repository**.

| Upstream Project | Repository | Baseline License | Integration Mode in Swadhyay | Notes & Compliance Status |
|---|---|---|---|---|
| Stirling PDF | https://github.com/Stirling-Tools/Stirling-PDF | MIT baseline (directory exceptions apply) | Clean-room functional reference | Server PDFBox/qpdf/LibreOffice features are marked `requires_optional_dependency` rather than faked or copied. |
| BentoPDF | https://github.com/alam00000/bentopdf | AGPL-3.0 / Commercial | Clean-room spec only | No code, WASM binaries, or assets copied. Core browser ops use MIT `pdf-lib` & Apache-2.0 `pdfjs-dist` directly. |
| PdfCraft (Rust) | https://github.com/storytold/pdfcraft | MIT OR Apache-2.0 | Reader UX & inspection architecture reference | No trademarked branding or bundled fonts reused. |
| PDFCraft (Browser) | https://github.com/PDFCraftTool/pdfcraft | AGPL-3.0 | Clean-room spec only | No code copied. |
| Okular | https://github.com/KDE/okular | GPL-2.0-or-later | Reader mode & annotation UX reference | No KDE/KParts GPL code copied. |
| LibreOffice Core / Draw | https://github.com/LibreOffice/core | MPL-2.0 + mixed notices | Optional external headless service only | Direct in-stream editing & legacy Office conversions clearly marked `platform_unavailable` / `requires_optional_dependency`. |
| PDFsam Basic | https://github.com/torakiki/pdfsam | AGPL-3.0 | Clean-room spec only | Page ranges, odd/even split, alternate mix, and booklet imposition implemented independently using `pdf-lib` (MIT). |

## Bundled Runtime Dependencies (Browser Execution)
- `pdf-lib` (`^1.17.1`) — MIT
- `pdfjs-dist` (`^6.5.438`) — Apache-2.0 (worker bundled offline via Vite `?url`)
- `jszip` (`^3.10.2`) — MIT
- `mammoth` (`^1.13.1`) — BSD-2-Clause
- `tesseract.js` (`^7.0.0`) — Apache-2.0 (language packs downloaded only on explicit user OCR action)
- `lucide-react` (`^1.94.0`) — ISC
- `react` / `react-dom` (`^19.3.1`) — MIT
