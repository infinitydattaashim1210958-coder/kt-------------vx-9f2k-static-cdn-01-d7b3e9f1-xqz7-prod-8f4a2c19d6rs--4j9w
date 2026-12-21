# Screen Implementation Matrix

| Surface / Screen | Platform | Glass Treatment | Content Integrity | Status |
| --- | --- | --- | --- | --- |
| App Shell Header & Mobile Nav Island | Web (`src/App.tsx`) | Sticky optical header + floating mobile `LiquidGlassTabBar` | Crisp main content, 5 quick destinations + full drawer | Implemented & Web-build verified |
| Settings & Storage (`SettingsView`) | Web (`WorkspaceExtraViews.tsx`) | Opt-in GPU switch + live WebGPU/WebGL2/CSS capability readout | Defaults OFF (`false`), persists in `localStorage` | Implemented & Web-build verified |
| PDF Reader Toolbars (`PdfReaderView`) | Web (`PdfReaderView.tsx`) | `lg-clear-media` toolbars (`data-lg-surface`) | PDF canvas 100% sharp & unblurred | Implemented & Web-build verified |
| All Other Web Workspaces (Dockyard, Religious, OCR, Office, Notes, Files, Reports) | Web | Unified CSS tokens + light/dark editorial contrast | Props, state, and IndexedDB untouched | Inherited unified tokens |
| Shell Home / Settings (`ShellActivity`) | Android | Opt-in master toggle (default `false`), floating header & bottom capsule | Classic layout preserved when OFF | Statically checked (no Gradle in container) |
| Dockyard, PDF Tools, Desk, Library | Android | Opt-in `wrapWithFloatingHeader` optical chrome | Scrollable body & tools untouched | Statically checked (no Gradle in container) |
| PDF Reader (`ArtefactPdfReaderActivity`) | Android | Floating `CLEAR_MEDIA` top & bottom glass capsules via `GlassBackdropHost` | PDF `ImageView` & annotations 100% unblurred; classic mode bug-free | Statically checked (no Gradle in container) |
