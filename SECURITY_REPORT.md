# Swadhyay (স্বাধ্যায়) — Security & Privacy Report

## 1. Threat Model & Implemented Defenses

| Threat | Mitigation Implemented | File |
|---|---|---|
| **ZIP Slip / Path Traversal** | Rejects `..`, leading `/` or `\`, drive letters (`C:`), and null bytes on every ZIP entry before extraction; validates normalized relative path segments | `src/engines/archiveEngine.ts` |
| **Decompression Bombs** | Enforces max entry count (`500`), max single uncompressed entry (`64 MB`), max total uncompressed size (`150 MB`), and warns when compression ratio exceeds `100:1` | `src/engines/archiveEngine.ts` |
| **Oversized File DoS** | Validates upload size limits (default `100 MB` per PDF/archive, `25 MB` per image) before loading into memory | `src/engines/securityGuards.ts` |
| **Malicious PDF JavaScript & Actions** | Never executes embedded PDF JS (`pdfjs-dist` script execution disabled). Scans raw PDF dictionary bytes for `/JS`, `/JavaScript`, `/OpenAction`, `/Launch`, `/AA`, `/EmbeddedFile`, `/RichMedia`, `/URI` and reports findings transparently. `sanitizePdf` strips `/Names` JS entries, `/OpenAction`, `/AA`, and document metadata into a clean rebuilt copy | `src/engines/pdfEngine.ts` |
| **Silent Original Overwrite** | All PDF manipulations and annotation exports create **new** derived files (`-merged`, `-split`, `-sanitized`, `-annotated`) with original documents preserved intact | `src/engines/pdfEngine.ts`, `src/App.tsx` |
| **XSS via Imported Documents / HTML** | Strict DOM text rendering via React escaping; HTML previews strip `<script>`, `<iframe>`, `on*` event attributes, and `javascript:` URLs before rendering | `src/engines/securityGuards.ts` |
| **Formula Injection (CSV)** | Notes/UI do not `eval()` spreadsheet formulas; custom recursive-descent tokenizer/parser executes only allowlisted functions (`SUM`, `AVERAGE`, `IF`, etc.) — zero `eval` / `new Function`! | `src/engines/officeEngine.ts` |
| **Unintended Cloud Uploads** | All PDF, Office, Image, Archive, Note, and Workflow processing executes 100% locally in the browser. Only explicit user actions (World Books search via Gutendex, or optional first-time OCR language pack fetch) touch the network | Architecture |
| **Secrets & Credentials** | Zero API keys, tokens, or passwords hardcoded in source. Android `GOOGLE_WEB_CLIENT_ID` reads from env/local properties | Repo-wide scan |
| **Database Integrity** | `core.db` and `ramayana_core.db` are never written to or altered by workspace tools | Android + Web |

## 2. Known Security Limitations

1. **No Server-Side ClamAV**: Because the AI Studio web runtime is pure client-side static Vite/React with no backend antivirus daemon, malware scanning is limited to static MIME/extension checks, magic-byte validation, and PDF action-token inspection.
2. **True Cryptographic Redaction Not Available in Browser**: Removing underlying PDF text/glyph streams requires PDFium/MuPDF/`qpdf`. Drawing opaque boxes is prohibited from being labeled "Redaction" to prevent accidental data leaks.
3. **Browser `localStorage` Encryption**: Metadata and notes stored locally in the browser are not encrypted at rest with a user passphrase. Sensitive documents should be handled accordingly.
