import React, { useCallback, useEffect, useMemo, useRef, useState } from "react";
import {
  Anchor,
  Archive,
  ArrowRight,
  BookOpen,
  FileBarChart2,
  FileEdit,
  FileText,
  FolderOpen,
  GitBranch,
  Home,
  Image as ImageIcon,
  Menu,
  Moon,
  NotebookPen,
  Presentation,
  ScanText,
  Settings,
  Sun,
  Table2,
  Upload,
  Wrench,
  X,
} from "lucide-react";
import heroManuscriptImg from "./assets/images/swadhyay_hero_manuscript_1797771244997.jpg";
import type {
  AppLang,
  AppSection,
  AppTheme,
  DeskNote,
  GlassPreset,
  PageAnnotation,
  PdfBookmark,
  PresentationDeck,
  ReaderViewMode,
  SavedSignature,
  SpreadsheetWorkbook,
  TodoItem,
  WorkflowDef,
  WorkflowRunRecord,
  WorkspaceDoc,
  WorkspaceShelf,
  WriterDocument,
} from "./types/workspace";
import {
  clearAllDocBlobs,
  deleteDocBlob,
  loadJson,
  putDocBlob,
  saveJson,
} from "./engines/storageEngine";
import {
  detectFormat,
  formatBytes,
  hasPdfMagicBytes,
  validateFileSize,
} from "./engines/securityGuards";
import { bytesToBlob, getPdfPageCount } from "./engines/pdfEngine";
import { importDocx } from "./engines/officeEngine";
import { DEFAULT_WORKFLOWS } from "./engines/workflowEngine";
import { DATABASE_GATE_ROWS } from "./data/religiousCatalog";
import { PdfReaderView } from "./components/PdfReaderView";
import { PdfToolsView } from "./components/PdfToolsView";
import { DockyardView } from "./components/DockyardView";
import { ReligiousView } from "./components/ReligiousView";
import { DocumentEditorView } from "./components/DocumentEditorView";
import { SpreadsheetView } from "./components/SpreadsheetView";
import { PresentationView } from "./components/PresentationView";
import { ScannerOcrView } from "./components/ScannerOcrView";
import { ArchiveToolsView, ImageToolsView } from "./components/ImageArchiveViews";
import { WorkflowsView } from "./components/WorkflowsView";
import {
  FileManagerView,
  NotesDeskView,
  ReportsView,
  SettingsView,
} from "./components/WorkspaceExtraViews";
import { GlassCanvasLayer } from "./components/glass/GlassCanvasLayer";
import { GlassLensFilterDefs } from "./components/glass/GlassLensFilterDefs";
import { LiquidGlassTabBar } from "./components/glass/LiquidGlass";

const STORAGE_KEYS = {
  docs: "swadhyay_docs_v1",
  shelves: "swadhyay_shelves_v1",
  bookmarks: "swadhyay_bookmarks_v1",
  annotations: "swadhyay_annotations_v1",
  signatures: "swadhyay_signatures_v1",
  notes: "swadhyay_notes_v1",
  todos: "swadhyay_todos_v1",
  writer: "swadhyay_writer_v1",
  workbook: "swadhyay_workbook_v1",
  deck: "swadhyay_deck_v1",
  workflows: "swadhyay_workflows_v1",
  wfHistory: "swadhyay_wf_history_v1",
  theme: "swadhyay_theme_v1",
  glass: "swadhyay_glass_v1",
  glassFx: "swadhyay_glass_fx_v1",
  lang: "swadhyay_lang_v1",
};

const DEFAULT_SHELVES: WorkspaceShelf[] = [
  { id: "shelf-study", name: "Scripture & Study", color: "#b44c1e", createdAt: 1700000000000 },
  { id: "shelf-pdfs", name: "Generated PDFs", color: "#1f6e4a", createdAt: 1700000000001 },
  { id: "shelf-books", name: "World Books", color: "#9a6b1a", createdAt: 1700000000002 },
];

const STARTER_DOCS: WorkspaceDoc[] = [
  {
    id: "starter-gita",
    title: "Bhagavad Gita 2.47 — Study Excerpt",
    author: "Swadhyay Core Sample",
    shelfId: "shelf-study",
    format: "TXT",
    mimeType: "text/plain",
    sizeBytes: 342,
    pageCount: 1,
    lastPage: 0,
    zoom: 1,
    rotation: 0,
    viewMode: "continuous",
    favorite: true,
    tags: ["gita", "sample"],
    sourceLabel: "Starter Study Note",
    hasBlob: false,
    textContent:
      "कर्मण्येवाधिकारस्ते मा फलेषु कदाचन।\nमा कर्मफलहेतुर्भूर्मा ते सङ्गोऽस्त्वकर्मणि॥\n\nকর্মণ্যেবাধিকারস্তে মা ফলেষু কদাচন।\nYou have a right to action alone, never to its fruits.",
    createdAt: 1700000000000,
    lastOpenedAt: 1700000000000,
  },
  {
    id: "starter-upanishad",
    title: "Isha Upanishad 1 — Study Excerpt",
    author: "Swadhyay Core Sample",
    shelfId: "shelf-study",
    format: "TXT",
    mimeType: "text/plain",
    sizeBytes: 248,
    pageCount: 1,
    lastPage: 0,
    zoom: 1,
    rotation: 0,
    viewMode: "continuous",
    favorite: false,
    tags: ["upanishad", "sample"],
    sourceLabel: "Starter Study Note",
    hasBlob: false,
    textContent:
      "ঈশাবাস্যমিদং সর্বং যৎ কিঞ্চ জগত্যাং জগৎ।\nতেন ত্যক্তেন ভুঞ্জীথা মা গৃধঃ কস্য স্বিদ্ধনম্॥\n\nAll this — whatever moves in this moving world — is enveloped by the Divine.",
    createdAt: 1700000000001,
    lastOpenedAt: 1700000000001,
  },
];

const STARTER_WRITER: WriterDocument = {
  id: "writer-1",
  title: "Swadhyay Study Notes",
  html: "<h1>Swadhyay Study Notes</h1><p>Write essays, Sanskrit/Bengali commentary, or import <strong>.docx</strong>, <strong>.md</strong>, <strong>.txt</strong>, or <strong>.html</strong> files directly in your browser. Export cleanly to HTML, Markdown, TXT, or Unicode PDF.</p>",
  rtl: false,
  fontFamily: "Lora",
  pageSize: "A4",
  updatedAt: 1700000000000,
};

const STARTER_WORKBOOK: SpreadsheetWorkbook = {
  id: "wb-1",
  title: "Corpus Verification Sheet",
  activeSheetId: "sheet-1",
  updatedAt: 1700000000000,
  sheets: [
    {
      id: "sheet-1",
      name: "DB Counts",
      rows: 20,
      cols: 8,
      cells: {
        A1: "Database",
        B1: "Table",
        C1: "Rows",
        A2: "core.db",
        B2: "vedas",
        C2: "4",
        A3: "core.db",
        B3: "mantras",
        C3: "20380",
        A4: "core.db",
        B4: "scholars",
        C4: "115",
        A5: "ramayana_core.db",
        B5: "kandas",
        C5: "6",
        A6: "ramayana_core.db",
        B6: "shlokas",
        C6: "17802",
        A8: "Total Tracked",
        C8: "=SUM(C2:C6)",
        A9: "Average Rows",
        C9: "=AVERAGE(C2:C6)",
      },
    },
  ],
};

const STARTER_DECK: PresentationDeck = {
  id: "deck-1",
  title: "Swadhyay Overview Deck",
  updatedAt: 1700000000000,
  slides: [
    {
      id: "slide-1",
      title: "Swadhyay · স্বাধ্যায়",
      body: "Unified offline-first study, PDF toolkit, document editor, and archive workspace.",
      notes: "Welcome slide — note that all core scripture DBs remain untouched in the Android/Rust repo.",
      theme: "ivory",
      accentShape: "bar",
    },
    {
      id: "slide-2",
      title: "Privacy-First Architecture",
      body: "• 100% client-side PDF, OCR, Office & ZIP processing\n• Zero API keys stored in repository\n• ZIP-Slip and decompression bomb defenses enabled",
      notes: "Only optional World Books (Gutendex) and OCR language packs use network access.",
      theme: "ocean",
      accentShape: "corner",
    },
  ],
};

const STARTER_NOTES: DeskNote[] = [
  {
    id: "note-welcome",
    docId: "starter-gita",
    title: "Welcome to Swadhyay Desk",
    body: "Use this desk for study commentary, linked PDF notes, and reading checklists.\n\nTry opening PDF Tools to merge, split, or watermark real PDFs, or inspect the 13 audit & architecture reports in the Reports section.",
    category: "Study",
    tags: ["guide", "swadhyay"],
    pinned: true,
    favorite: false,
    updatedAt: 1700000000000,
  },
];

const STARTER_TODOS: TodoItem[] = [
  { id: "todo-1", listName: "Reading Desk", text: "Review Release v1 DB counts in Religious Studies", done: false, createdAt: 1700000000000 },
  { id: "todo-2", listName: "PDF Tools", text: "Test local PDF upload, annotations & watermark export", done: false, createdAt: 1700000000001 },
];

type NavGroup = {
  labelEn: string;
  labelBn: string;
  items: Array<{
    id: AppSection;
    en: string;
    bn: string;
    Icon: React.FC<{ className?: string }>;
  }>;
};

const NAV_GROUPS: NavGroup[] = [
  {
    labelEn: "Study",
    labelBn: "স্বাধ্যায়",
    items: [
      { id: "home", en: "Overview", bn: "পরিচিতি", Icon: Home },
      { id: "dockyard", en: "Dockyard", bn: "ডকইয়ার্ড", Icon: Anchor },
      { id: "religious", en: "Scriptures & Agent", bn: "শাস্ত্র ও সহায়ক", Icon: BookOpen },
      { id: "files", en: "Library & Files", bn: "ফাইল ও গ্রন্থাগার", Icon: FolderOpen },
      { id: "notes", en: "Notes & Desk", bn: "নোট ও ডেস্ক", Icon: NotebookPen },
    ],
  },
  {
    labelEn: "PDF & Scan",
    labelBn: "পিডিএফ ও স্ক্যান",
    items: [
      { id: "reader", en: "PDF Reader", bn: "পিডিএফ রিডার", Icon: FileText },
      { id: "pdf-tools", en: "PDF Toolkit", bn: "পিডিএফ টুলকিট", Icon: Wrench },
      { id: "scanner", en: "Scanner & OCR", bn: "স্ক্যানার ও ওসিআর", Icon: ScanText },
      { id: "workflows", en: "Workflows", bn: "ওয়ার্কফ্লো", Icon: GitBranch },
    ],
  },
  {
    labelEn: "Office & Media",
    labelBn: "অফিস ও মিডিয়া",
    items: [
      { id: "document", en: "Document Studio", bn: "ডকুমেন্ট এডিটর", Icon: FileEdit },
      { id: "spreadsheet", en: "Spreadsheet", bn: "স্প্রেডশিট", Icon: Table2 },
      { id: "presentation", en: "Presentation", bn: "প্রেজেন্টেশন", Icon: Presentation },
      { id: "image-tools", en: "Image Tools", bn: "ইমেজ টুলস", Icon: ImageIcon },
      { id: "archive-tools", en: "Archive (ZIP)", bn: "আর্কাইভ (ZIP)", Icon: Archive },
    ],
  },
  {
    labelEn: "Archive",
    labelBn: "আর্কাইভ ও ব্যবস্থা",
    items: [
      { id: "reports", en: "Audit Reports", bn: "রিপোর্টসমূহ", Icon: FileBarChart2 },
      { id: "settings", en: "Settings", bn: "সেটিংস", Icon: Settings },
    ],
  },
];

export function App() {
  const [section, setSection] = useState<AppSection>("home");
  const [mobileNavOpen, setMobileNavOpen] = useState(false);
  const [desktopNavOpen, setDesktopNavOpen] = useState(true);
  const [heroImgFailed, setHeroImgFailed] = useState(false);
  const [notice, setNotice] = useState<{ kind: "info" | "error"; text: string } | null>(null);
  const uploadInputRef = useRef<HTMLInputElement | null>(null);
  const drawerCloseRef = useRef<HTMLButtonElement | null>(null);
  const menuTriggerRef = useRef<HTMLButtonElement | null>(null);

  // Persisted Workspace State
  const [theme, setTheme] = useState<AppTheme>(() => loadJson<AppTheme>(STORAGE_KEYS.theme, "light"));
  const [glassPreset, setGlassPreset] = useState<GlassPreset>(() =>
    loadJson<GlassPreset>(STORAGE_KEYS.glass, "default")
  );
  const [glassOptIn, setGlassOptIn] = useState<boolean>(() =>
    loadJson<boolean>(STORAGE_KEYS.glassFx, false)
  );
  const [lang, setLang] = useState<AppLang>(() => loadJson<AppLang>(STORAGE_KEYS.lang, "en"));

  const [docs, setDocs] = useState<WorkspaceDoc[]>(() => loadJson(STORAGE_KEYS.docs, STARTER_DOCS));
  const [shelves, setShelves] = useState<WorkspaceShelf[]>(() => loadJson(STORAGE_KEYS.shelves, DEFAULT_SHELVES));
  const [bookmarks, setBookmarks] = useState<PdfBookmark[]>(() => loadJson(STORAGE_KEYS.bookmarks, []));
  const [annotationsByDoc, setAnnotationsByDoc] = useState<Record<string, Record<number, PageAnnotation[]>>>(() =>
    loadJson(STORAGE_KEYS.annotations, {})
  );
  const [signatures, setSignatures] = useState<SavedSignature[]>(() => loadJson(STORAGE_KEYS.signatures, []));
  const [notes, setNotes] = useState<DeskNote[]>(() => loadJson(STORAGE_KEYS.notes, STARTER_NOTES));
  const [todos, setTodos] = useState<TodoItem[]>(() => loadJson(STORAGE_KEYS.todos, STARTER_TODOS));
  const [writerDoc, setWriterDoc] = useState<WriterDocument>(() => loadJson(STORAGE_KEYS.writer, STARTER_WRITER));
  const [workbook, setWorkbook] = useState<SpreadsheetWorkbook>(() => loadJson(STORAGE_KEYS.workbook, STARTER_WORKBOOK));
  const [deck, setDeck] = useState<PresentationDeck>(() => loadJson(STORAGE_KEYS.deck, STARTER_DECK));
  const [workflows, setWorkflows] = useState<WorkflowDef[]>(() => loadJson(STORAGE_KEYS.workflows, DEFAULT_WORKFLOWS));
  const [wfHistory, setWfHistory] = useState<WorkflowRunRecord[]>(() => loadJson(STORAGE_KEYS.wfHistory, []));

  const [activeDocId, setActiveDocId] = useState<string | null>(() => {
    const initial = loadJson<WorkspaceDoc[]>(STORAGE_KEYS.docs, STARTER_DOCS);
    return initial.find((d) => d.format === "PDF")?.id ?? null;
  });

  // Sync theme, glass preset, optical mode, language, and native color-scheme
  useEffect(() => {
    const root = document.documentElement;
    root.classList.toggle("dark", theme === "dark");
    root.style.colorScheme = theme;
    root.setAttribute("data-theme", theme);
    root.setAttribute("data-glass", glassPreset);
    root.setAttribute("data-glass-fx", glassOptIn && glassPreset !== "lite" ? "on" : "off");
    root.lang = lang;
    saveJson(STORAGE_KEYS.theme, theme);
    saveJson(STORAGE_KEYS.glass, glassPreset);
    saveJson(STORAGE_KEYS.glassFx, glassOptIn);
    saveJson(STORAGE_KEYS.lang, lang);
  }, [theme, glassPreset, glassOptIn, lang]);

  // Manage mobile drawer keyboard Escape & focus return
  useEffect(() => {
    if (!mobileNavOpen) return;
    drawerCloseRef.current?.focus();
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === "Escape") {
        setMobileNavOpen(false);
        menuTriggerRef.current?.focus();
      }
    };
    window.addEventListener("keydown", onKeyDown);
    return () => window.removeEventListener("keydown", onKeyDown);
  }, [mobileNavOpen]);

  // Persist JSON slices cleanly
  useEffect(() => { saveJson(STORAGE_KEYS.docs, docs); }, [docs]);
  useEffect(() => { saveJson(STORAGE_KEYS.shelves, shelves); }, [shelves]);
  useEffect(() => { saveJson(STORAGE_KEYS.bookmarks, bookmarks); }, [bookmarks]);
  useEffect(() => { saveJson(STORAGE_KEYS.annotations, annotationsByDoc); }, [annotationsByDoc]);
  useEffect(() => { saveJson(STORAGE_KEYS.signatures, signatures); }, [signatures]);
  useEffect(() => { saveJson(STORAGE_KEYS.notes, notes); }, [notes]);
  useEffect(() => { saveJson(STORAGE_KEYS.todos, todos); }, [todos]);
  useEffect(() => { saveJson(STORAGE_KEYS.writer, writerDoc); }, [writerDoc]);
  useEffect(() => { saveJson(STORAGE_KEYS.workbook, workbook); }, [workbook]);
  useEffect(() => { saveJson(STORAGE_KEYS.deck, deck); }, [deck]);
  useEffect(() => { saveJson(STORAGE_KEYS.workflows, workflows); }, [workflows]);
  useEffect(() => { saveJson(STORAGE_KEYS.wfHistory, wfHistory); }, [wfHistory]);

  const allPdfs = useMemo(() => docs.filter((d) => d.format === "PDF"), [docs]);
  const activePdf = useMemo(
    () => allPdfs.find((d) => d.id === activeDocId) ?? allPdfs[0] ?? null,
    [allPdfs, activeDocId]
  );

  const showNotice = useCallback((kind: "info" | "error", text: string) => {
    setNotice({ kind, text });
    window.setTimeout(() => setNotice((curr) => (curr?.text === text ? null : curr)), 5000);
  }, []);

  const handleSaveGeneratedPdf = useCallback(
    async (title: string, bytes: Uint8Array, sourceLabel: string) => {
      const id = `pdf_${Date.now()}_${Math.random().toString(36).slice(2, 6)}`;
      let pageCount = 1;
      try {
        pageCount = await getPdfPageCount(bytes);
      } catch {
        pageCount = 1;
      }
      await putDocBlob(id, bytesToBlob(bytes, "application/pdf"));
      const next: WorkspaceDoc = {
        id,
        title: title || "Generated PDF",
        author: "Swadhyay Workspace",
        shelfId: "shelf-pdfs",
        format: "PDF",
        mimeType: "application/pdf",
        sizeBytes: bytes.byteLength,
        pageCount,
        lastPage: 0,
        zoom: 1,
        rotation: 0,
        viewMode: "continuous",
        favorite: false,
        tags: ["generated"],
        sourceLabel,
        hasBlob: true,
        createdAt: Date.now(),
        lastOpenedAt: Date.now(),
      };
      setDocs((prev) => [next, ...prev]);
      setActiveDocId(id);
    },
    []
  );

  const handleSaveTextBookToLibrary = useCallback(
    async (title: string, author: string, text: string, sourceLabel: string) => {
      const id = `book_${Date.now()}_${Math.random().toString(36).slice(2, 6)}`;
      const blob = new Blob([text], { type: "text/plain;charset=utf-8" });
      await putDocBlob(id, blob);
      const next: WorkspaceDoc = {
        id,
        title,
        author,
        shelfId: "shelf-books",
        format: "TXT",
        mimeType: "text/plain",
        sizeBytes: blob.size,
        pageCount: 1,
        lastPage: 0,
        zoom: 1,
        rotation: 0,
        viewMode: "continuous",
        favorite: false,
        tags: ["world-book"],
        sourceLabel,
        hasBlob: true,
        textContent: text.slice(0, 6000),
        createdAt: Date.now(),
        lastOpenedAt: Date.now(),
      };
      setDocs((prev) => [next, ...prev]);
    },
    []
  );

  const handleUploadFiles = useCallback(
    async (fileList: FileList) => {
      const files = Array.from(fileList);
      let added = 0;
      let firstPdfId: string | null = null;
      for (const file of files) {
        const format = detectFormat(file.name, file.type);
        const sizeCheck = validateFileSize(file.size, format);
        if (!sizeCheck.ok) {
          showNotice("error", `${file.name}: ${sizeCheck.error}`);
          continue;
        }
        const bytes = new Uint8Array(await file.arrayBuffer());
        if (format === "PDF" && !hasPdfMagicBytes(bytes)) {
          showNotice("error", `${file.name} does not start with valid %PDF- magic bytes.`);
          continue;
        }
        let pageCount = 1;
        let textContent: string | undefined;
        if (format === "PDF") {
          try {
            pageCount = await getPdfPageCount(bytes);
          } catch {
            pageCount = 1;
          }
        } else if (format === "TXT" || format === "MD" || format === "CSV" || format === "HTML") {
          textContent = new TextDecoder("utf-8", { fatal: false }).decode(bytes.slice(0, 200_000));
        } else if (format === "DOCX") {
          try {
            const parsed = await importDocx(bytes);
            textContent = parsed.text.slice(0, 200_000);
          } catch {
            textContent = undefined;
          }
        }

        const id = `doc_${Date.now()}_${Math.random().toString(36).slice(2, 6)}`;
        await putDocBlob(id, new Blob([file], { type: file.type || "application/octet-stream" }));
        const item: WorkspaceDoc = {
          id,
          title: file.name.replace(/\.[^.]+$/, ""),
          author: "Local Import",
          shelfId: format === "PDF" ? "shelf-study" : "shelf-pdfs",
          format,
          mimeType: file.type || "application/octet-stream",
          sizeBytes: file.size,
          pageCount,
          lastPage: 0,
          zoom: 1,
          rotation: 0,
          viewMode: "continuous",
          favorite: false,
          tags: [format.toLowerCase()],
          sourceLabel: "Uploaded locally",
          hasBlob: true,
          textContent,
          createdAt: Date.now(),
          lastOpenedAt: Date.now(),
        };
        setDocs((prev) => [item, ...prev]);
        added++;
        if (format === "PDF" && !firstPdfId) firstPdfId = id;
      }
      if (added > 0) {
        showNotice("info", `Added ${added} file(s) to local IndexedDB library.`);
        if (firstPdfId) {
          setActiveDocId(firstPdfId);
          setSection("reader");
        }
      }
    },
    [showNotice]
  );

  const handleOpenDoc = useCallback((doc: WorkspaceDoc) => {
    setDocs((prev) =>
      prev.map((d) => (d.id === doc.id ? { ...d, lastOpenedAt: Date.now() } : d))
    );
    if (doc.format === "PDF") {
      setActiveDocId(doc.id);
      setSection("reader");
      return;
    }
    if (doc.format === "TXT" || doc.format === "MD" || doc.format === "HTML" || doc.format === "DOCX") {
      setWriterDoc((prev) => ({
        ...prev,
        title: doc.title,
        html:
          doc.format === "HTML"
            ? doc.textContent ?? ""
            : `<p>${(doc.textContent ?? "").replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/\n/g, "</p><p>")}</p>`,
        updatedAt: Date.now(),
      }));
      setSection("document");
      return;
    }
    if (doc.format === "IMAGE") {
      setSection("image-tools");
      return;
    }
    if (doc.format === "ZIP") {
      setSection("archive-tools");
      return;
    }
    setSection("files");
  }, []);

  const handleSendToNotes = useCallback(
    (title: string, body: string, docId?: string) => {
      const id = `note_${Date.now()}`;
      setNotes((prev) => [
        {
          id,
          docId,
          title: title || "Extracted Note",
          body,
          category: "Study",
          tags: ["ocr"],
          pinned: false,
          favorite: false,
          updatedAt: Date.now(),
        },
        ...prev,
      ]);
      setSection("notes");
      showNotice("info", `Created note “${title}”.`);
    },
    [showNotice]
  );

  const handleDeleteDoc = useCallback(
    (docId: string) => {
      setDocs((prev) => prev.filter((d) => d.id !== docId));
      setBookmarks((prev) => prev.filter((b) => b.docId !== docId));
      setAnnotationsByDoc((prev) => {
        const next = { ...prev };
        delete next[docId];
        return next;
      });
      void deleteDocBlob(docId);
      if (activeDocId === docId) setActiveDocId(null);
    },
    [activeDocId]
  );

  const handleClearAllCache = useCallback(async () => {
    await clearAllDocBlobs();
    setDocs(STARTER_DOCS);
    setShelves(DEFAULT_SHELVES);
    setBookmarks([]);
    setAnnotationsByDoc({});
    setSignatures([]);
    setNotes(STARTER_NOTES);
    setTodos(STARTER_TODOS);
    setWriterDoc(STARTER_WRITER);
    setWorkbook(STARTER_WORKBOOK);
    setDeck(STARTER_DECK);
    setWorkflows(DEFAULT_WORKFLOWS);
    setWfHistory([]);
    setActiveDocId(null);
  }, []);

  const activeNavMeta = useMemo(() => {
    for (const g of NAV_GROUPS) {
      const found = g.items.find((i) => i.id === section);
      if (found) return found;
    }
    return NAV_GROUPS[0].items[0];
  }, [section]);

  const totalDbRows = useMemo(
    () => DATABASE_GATE_ROWS.reduce((acc, r) => acc + r.verifiedReleaseV1, 0),
    []
  );

  const isOpticalActive = glassOptIn && glassPreset !== "lite";

  const renderSidebarContent = (isMobileDrawer = false) => (
    <div
      className={`flex h-full flex-col ${
        isOpticalActive
          ? isMobileDrawer
            ? "lg-menu-sheet lg-lens-sheet rounded-r-[24px] border-r border-[var(--lg-rim-outer)]"
            : "lg-menu-sheet lg-lens-sheet border-r border-[var(--lg-rim-outer)]"
          : "bg-[var(--bg-surface-solid)]"
      }`}
    >
      <div
        className={`flex items-center justify-between border-b px-5 py-5 ${
          isOpticalActive ? "border-[var(--lg-rim-outer)]/60" : "border-[var(--border-hairline)]"
        }`}
      >
        <button
          type="button"
          onClick={() => {
            setSection("home");
            setMobileNavOpen(false);
          }}
          className="text-left transition-opacity hover:opacity-80"
        >
          <span className="font-display block text-[26px] font-semibold leading-none tracking-tight text-[var(--text-ink)]">
            Swadhyay
          </span>
          <span className="mt-1.5 block text-xs text-[var(--text-muted)]" translate="no">
            স্বাধ্যায়
          </span>
        </button>
        <button
          ref={drawerCloseRef}
          type="button"
          onClick={() => {
            if (typeof window !== "undefined" && window.innerWidth >= 1024) {
              setDesktopNavOpen(false);
            } else {
              setMobileNavOpen(false);
            }
            menuTriggerRef.current?.focus();
          }}
          className="inline-flex min-h-[44px] min-w-[44px] items-center justify-center rounded-lg text-[var(--text-muted)] transition-colors hover:bg-[var(--bg-hover)] hover:text-[var(--text-ink)] lg:min-h-[36px] lg:min-w-[36px]"
          aria-label="Collapse navigation menu"
        >
          <X className="h-5 w-5" aria-hidden="true" />
        </button>
      </div>

      <nav aria-label="Primary workspace navigation" className="flex-1 space-y-6 overflow-y-auto px-3 py-5">
        {NAV_GROUPS.map((group) => (
          <div key={group.labelEn} className="space-y-1">
            <div className="px-3 pb-1 text-xs font-medium text-[var(--text-muted)]">
              {lang === "bn" ? group.labelBn : group.labelEn}
            </div>
            {group.items.map(({ id, en, bn, Icon }) => {
              const active = section === id;
              return (
                <button
                  key={id}
                  type="button"
                  aria-current={active ? "page" : undefined}
                  onClick={() => {
                    setSection(id);
                    setMobileNavOpen(false);
                  }}
                  className={`flex min-h-[44px] w-full items-center gap-3 rounded-lg px-3 py-2 text-left text-sm font-medium transition-colors lg:min-h-[38px] lg:text-[13px] ${
                    active
                      ? "bg-[var(--primary-soft)] text-[var(--primary)]"
                      : "text-[var(--text-body)] hover:bg-[var(--bg-hover)] hover:text-[var(--text-ink)]"
                  }`}
                >
                  <Icon
                    className={`h-4 w-4 shrink-0 ${active ? "text-[var(--primary)]" : "text-[var(--text-muted)]"}`}
                    aria-hidden="true"
                  />
                  <span className="truncate">{lang === "bn" ? bn : en}</span>
                </button>
              );
            })}
          </div>
        ))}
      </nav>

      <div className="border-t border-[var(--border-hairline)] px-5 py-4 text-xs text-[var(--text-muted)]">
        <div className="leading-relaxed">
          {lang === "bn" ? "অফলাইন-ফার্স্ট · নিজস্ব সংরক্ষণ" : "Offline-first · Local storage"}
        </div>
      </div>
    </div>
  );

  return (
    <div className="relative flex min-h-screen bg-[var(--bg-canvas)] text-[var(--text-body)]">
      {isOpticalActive && (
        <div
          aria-hidden="true"
          className="lg-ambient-field pointer-events-none fixed inset-0 z-0"
        />
      )}
      <GlassCanvasLayer enabled={glassOptIn} theme={theme} preset={glassPreset} />
      <GlassLensFilterDefs enabled={isOpticalActive} />
      <a href="#main-content" className="skip-link">
        {lang === "bn" ? "মূল অংশে যান" : "Skip to content"}
      </a>

      {/* Desktop Collapsible Sidebar */}
      {desktopNavOpen && (
        <aside
          className={`relative z-10 hidden w-[252px] shrink-0 lg:block ${
            isOpticalActive ? "" : "border-r border-[var(--border-hairline)]"
          }`}
        >
          <div className="sticky top-0 h-screen">{renderSidebarContent(false)}</div>
        </aside>
      )}

      {/* Mobile Drawer */}
      {mobileNavOpen && (
        <div className="fixed inset-0 z-50 flex lg:hidden" role="dialog" aria-modal="true" aria-label="Navigation menu">
          <div
            className="fixed inset-0 bg-[#121110]/45 backdrop-blur-[2px] transition-opacity"
            onClick={() => setMobileNavOpen(false)}
          />
          <aside
            className={`relative z-10 flex w-[280px] max-w-[85vw] flex-col ${
              isOpticalActive ? "bg-transparent" : "border-r border-[var(--border-hairline)] shadow-2xl"
            }`}
          >
            {renderSidebarContent(true)}
          </aside>
        </div>
      )}

      {/* Main Column */}
      <div className="relative z-10 flex min-w-0 flex-1 flex-col">
        {/* Restrained Liquid-Glass Sticky Header (single row, compact height) */}
        <header
          data-lg-surface={isOpticalActive ? "true" : undefined}
          data-lg-radius={isOpticalActive ? "20" : "0"}
          className={`glass-chrome safe-top sticky top-0 z-30 flex items-center justify-between gap-4 border-b px-4 pb-3 lg:px-8 ${
            isOpticalActive ? "lg-lens-chrome" : ""
          }`}
        >
          <div className="flex min-w-0 items-center gap-3">
            <button
              ref={menuTriggerRef}
              type="button"
              onClick={() => {
                if (typeof window !== "undefined" && window.innerWidth >= 1024) {
                  setDesktopNavOpen((open) => !open);
                } else {
                  setMobileNavOpen((open) => !open);
                }
              }}
              aria-expanded={mobileNavOpen || desktopNavOpen}
              className="inline-flex min-h-[44px] min-w-[44px] items-center justify-center rounded-lg border border-[var(--border-hairline)] bg-[var(--bg-card)] text-[var(--text-ink)] transition-colors hover:bg-[var(--bg-hover)] sm:min-h-[38px] sm:min-w-[38px]"
              aria-label={lang === "bn" ? "মেনু টগল করুন" : "Toggle navigation menu"}
            >
              <Menu className="h-5 w-5" aria-hidden="true" />
            </button>
            <div className="min-w-0 truncate font-display text-lg font-semibold text-[var(--text-ink)] sm:text-xl">
              {lang === "bn" ? activeNavMeta.bn : activeNavMeta.en}
            </div>
          </div>

          <div className="flex shrink-0 items-center gap-2">
            <input
              ref={uploadInputRef}
              type="file"
              multiple
              accept=".pdf,.txt,.md,.html,.docx,.csv,.png,.jpg,.jpeg,.webp,.zip"
              className="hidden"
              onChange={(e) => {
                if (e.target.files?.length) void handleUploadFiles(e.target.files);
                e.target.value = "";
              }}
            />
            <button
              type="button"
              onClick={() => uploadInputRef.current?.click()}
              className="btn-primary btn-press"
              aria-label={lang === "bn" ? "ফাইল আপলোড করুন" : "Upload files"}
            >
              <Upload className="h-4 w-4" aria-hidden="true" />
              <span className="hidden sm:inline">{lang === "bn" ? "ফাইল আপলোড" : "Upload"}</span>
            </button>
            <button
              type="button"
              onClick={() => setLang((l) => (l === "en" ? "bn" : "en"))}
              className="btn-secondary btn-press min-w-[44px] px-3"
              aria-label={lang === "en" ? "Switch interface language to Bengali" : "Switch interface language to English"}
            >
              {lang === "en" ? "বাংলা" : "EN"}
            </button>
            <button
              type="button"
              onClick={() => setTheme((t) => (t === "light" ? "dark" : "light"))}
              className="inline-flex min-h-[44px] min-w-[44px] items-center justify-center rounded-[10px] border border-[var(--border-hairline)] bg-[var(--bg-card)] text-[var(--text-ink)] transition-colors hover:bg-[var(--bg-hover)] sm:min-h-[38px] sm:min-w-[38px]"
              aria-label={theme === "light" ? "Switch to dark theme" : "Switch to light theme"}
            >
              {theme === "light" ? (
                <Moon className="h-4 w-4" aria-hidden="true" />
              ) : (
                <Sun className="h-4 w-4" aria-hidden="true" />
              )}
            </button>
          </div>
        </header>

        {/* Polite live region for notices */}
        <div aria-live="polite" aria-atomic="true" className="px-4 lg:px-8">
          {notice && (
            <div
              role="status"
              className={`mt-4 flex items-center justify-between gap-3 rounded-lg border px-4 py-3 text-sm ${
                notice.kind === "error"
                  ? "border-[var(--status-error)]/30 bg-[var(--status-error-soft)] text-[var(--status-error)]"
                  : "border-[var(--status-grounded)]/30 bg-[var(--status-grounded-soft)] text-[var(--status-grounded)]"
              }`}
            >
              <span>{notice.text}</span>
              <button
                type="button"
                onClick={() => setNotice(null)}
                className="inline-flex min-h-[32px] min-w-[32px] shrink-0 items-center justify-center rounded-md opacity-80 transition-opacity hover:opacity-100"
                aria-label="Dismiss notification"
              >
                <X className="h-4 w-4" aria-hidden="true" />
              </button>
            </div>
          )}
        </div>

        {/* Active View */}
        <main id="main-content" className="safe-bottom mx-auto w-full max-w-[1200px] flex-1 px-4 py-8 lg:px-8 lg:py-10">
          {section === "home" && (
            <div className="space-y-12">
              {/* Editorial Asymmetric Hero Split */}
              <section className="grid items-stretch gap-8 lg:grid-cols-12">
                <div className="flex flex-col justify-between gap-8 lg:col-span-6">
                  <div className="space-y-5">
                    <div className="flex flex-wrap items-center gap-2 text-xs font-medium text-[var(--text-muted)]">
                      <span>Archival Edition</span>
                      <span aria-hidden="true">·</span>
                      <span translate="no">স্বাধ্যায়</span>
                      <span aria-hidden="true">·</span>
                      <span>Local-First</span>
                    </div>
                    <h1 className="font-display text-[clamp(2.25rem,4vw,3.5rem)] font-semibold leading-[1.12] tracking-[-0.02em] text-[var(--text-ink)]">
                      {lang === "bn"
                        ? "শান্ত পাঠে শাস্ত্র ও নথির সংগৃহীত কর্মশালা"
                        : "A calm reading desk for scripture and documents"}
                    </h1>
                    <p className="max-w-[54ch] text-base leading-[1.75] text-[var(--text-body)]">
                      {lang === "bn"
                        ? "বেদ, বাল্মীকি রামায়ণ ও ভগবদ্গীতার যাচাইকৃত উৎস কাঠামোর সাথে অফলাইন পিডিএফ টুলকিট, বাংলা ও সংস্কৃত ওসিআর, ডকুমেন্ট এডিটর এবং সুরক্ষিত আর্কাইভ।"
                        : "Study classical Vedic, Ramayana, and Gita passages with deterministic claim verification alongside a private, browser-native PDF reader, OCR scanner, office editors, and hardened archive tools."}
                    </p>
                  </div>

                  <div className="flex flex-wrap items-center gap-3">
                    <button
                      type="button"
                      onClick={() => setSection("religious")}
                      className="btn-primary btn-press"
                    >
                      <span>{lang === "bn" ? "শাস্ত্র ও সহায়ক খুলুন" : "Open Scriptures & Agent"}</span>
                      <ArrowRight className="h-4 w-4" aria-hidden="true" />
                    </button>
                    <button
                      type="button"
                      onClick={() => setSection("dockyard")}
                      className="btn-secondary btn-press"
                    >
                      <Anchor className="h-4 w-4" aria-hidden="true" />
                      <span>{lang === "bn" ? "ডকইয়ার্ড খুলুন" : "Open Dockyard"}</span>
                    </button>
                    <button
                      type="button"
                      onClick={() => setSection("pdf-tools")}
                      className="btn-secondary btn-press"
                    >
                      <span>{lang === "bn" ? "পিডিএফ টুলকিট" : "PDF Toolkit"}</span>
                    </button>
                  </div>
                </div>

                <figure className="relative overflow-hidden rounded-[14px] border border-[var(--border-hairline)] bg-[var(--bg-sunken)] lg:col-span-6">
                  {!heroImgFailed ? (
                    <img
                      src={heroManuscriptImg}
                      alt="Open Sanskrit manuscript pages with a dark bronze bookmark on warm sunlit travertine paper"
                      referrerPolicy="no-referrer"
                      onError={() => setHeroImgFailed(true)}
                      className="aspect-[16/10] h-full w-full object-cover lg:aspect-auto lg:min-h-[360px]"
                    />
                  ) : (
                    <div className="flex aspect-[16/10] h-full w-full flex-col items-center justify-center bg-[var(--bg-sunken)] p-8 text-center lg:min-h-[360px]">
                      <BookOpen className="h-10 w-10 text-[var(--accent-gold)]" aria-hidden="true" />
                      <p className="font-scripture mt-4 text-xl text-[var(--text-ink)]" translate="no">
                        स्वाध्यायान्मा प्रमदः
                      </p>
                      <p className="mt-1 text-xs text-[var(--text-muted)]">Taittiriya Upanishad 1.11</p>
                    </div>
                  )}
                </figure>
              </section>

              {/* Editorial Summary Strip (Hairline-divided, Zero Cards-in-Cards) */}
              <section
                aria-label="Workspace metrics"
                className="grid grid-cols-2 gap-6 border-y border-[var(--border-hairline)] py-7 lg:grid-cols-4"
              >
                <div>
                  <div className="text-xs text-[var(--text-muted)]">
                    {lang === "bn" ? "সংরক্ষিত নথি" : "Library Documents"}
                  </div>
                  <div className="font-mono-tabular mt-1.5 text-3xl font-medium text-[var(--text-ink)]">
                    {docs.length}
                  </div>
                  <div className="mt-1 text-xs text-[var(--text-muted)]">
                    {allPdfs.length} PDF {allPdfs.length === 1 ? "file" : "files"} stored
                  </div>
                </div>
                <div>
                  <div className="text-xs text-[var(--text-muted)]">
                    {lang === "bn" ? "নোট ও তালিকা" : "Study Notes"}
                  </div>
                  <div className="font-mono-tabular mt-1.5 text-3xl font-medium text-[var(--text-ink)]">
                    {notes.length}
                  </div>
                  <div className="mt-1 text-xs text-[var(--text-muted)]">
                    {todos.filter((t) => !t.done).length} open tasks
                  </div>
                </div>
                <div>
                  <div className="text-xs text-[var(--text-muted)]">
                    {lang === "bn" ? "পিডিএফ ওয়ার্কফ্লো" : "PDF Workflows"}
                  </div>
                  <div className="font-mono-tabular mt-1.5 text-3xl font-medium text-[var(--text-ink)]">
                    {workflows.length}
                  </div>
                  <div className="mt-1 text-xs text-[var(--text-muted)]">
                    {wfHistory.length} recorded runs
                  </div>
                </div>
                <div>
                  <div className="text-xs text-[var(--text-muted)]">
                    {lang === "bn" ? "সুরক্ষিত কর্পাস সারি" : "Verified Corpus Rows"}
                  </div>
                  <div className="font-mono-tabular mt-1.5 text-3xl font-medium text-[var(--status-grounded)]">
                    {totalDbRows.toLocaleString()}
                  </div>
                  <div className="mt-1 text-xs text-[var(--text-muted)]">
                    Release v1 gate intact
                  </div>
                </div>
              </section>

              {/* Editorial Directory of Tools (Clean hairline list-grid, single elevation) */}
              <section className="space-y-6">
                <div className="flex flex-wrap items-baseline justify-between gap-2">
                  <h2 className="font-display text-2xl font-semibold text-[var(--text-ink)] sm:text-3xl">
                    {lang === "bn" ? "প্রধান বিভাগসমূহ" : "Workspace Directory"}
                  </h2>
                  <p className="text-sm text-[var(--text-muted)]">
                    {lang === "bn" ? "সব প্রক্রিয়া ব্রাউজারে সম্পন্ন হয়" : "All document processing executes locally in your browser"}
                  </p>
                </div>

                <div className="grid gap-4 md:grid-cols-2 lg:grid-cols-3">
                  {[
                    {
                      id: "religious" as AppSection,
                      index: "01",
                      title: "শাস্ত্র-সহায়ক & Verifier",
                      desc: "Query Vedas and Ramayana samples with AgentBridge fallback, verbatim Sanskrit citations, and claim verification.",
                    },
                    {
                      id: "reader" as AppSection,
                      index: "02",
                      title: "PDF Reader & Annotator",
                      desc: "Zoom, rotate, bookmarks, full-text search, pen/highlighter marks, shapes, sticky notes, and signatures.",
                    },
                    {
                      id: "scanner" as AppSection,
                      index: "03",
                      title: "Scanner & WASM OCR",
                      desc: "Camera or image scan cleanup paired with client-side Tesseract OCR for Bengali, Sanskrit, Hindi, English, and Arabic.",
                    },
                    {
                      id: "document" as AppSection,
                      index: "04",
                      title: "Document Studio",
                      desc: "Rich-text editing with RTL support, DOCX import via mammoth, Markdown export, and Unicode PDF output.",
                    },
                    {
                      id: "spreadsheet" as AppSection,
                      index: "05",
                      title: "Spreadsheet & Formulas",
                      desc: "Zero-eval formula engine supporting SUM, AVERAGE, IF, VLOOKUP, and SUMIF with CSV round-tripping.",
                    },
                    {
                      id: "reports" as AppSection,
                      index: "06",
                      title: "Audit & Archive Reports",
                      desc: "Inspect all 13 bundled governance, Rust architecture, database integrity, and security verification documents.",
                    },
                  ].map(({ id, index, title, desc }) => (
                    <button
                      key={id}
                      type="button"
                      onClick={() => setSection(id)}
                      className="workspace-surface btn-press group flex h-full flex-col justify-between rounded-[14px] p-6 text-left hover:border-[var(--border-strong)]"
                    >
                      <div>
                        <div className="font-mono-tabular text-xs text-[var(--text-muted)]">
                          {index}
                        </div>
                        <h3 className="font-display mt-2 text-xl font-semibold text-[var(--text-ink)] transition-colors group-hover:text-[var(--primary)]">
                          {title}
                        </h3>
                        <p className="mt-2 text-sm leading-[1.65] text-[var(--text-body)]">
                          {desc}
                        </p>
                      </div>
                      <div className="mt-5 inline-flex items-center gap-1.5 text-xs font-medium text-[var(--primary)]">
                        <span>{lang === "bn" ? "খুলুন" : "Open section"}</span>
                        <ArrowRight className="h-3.5 w-3.5 transition-transform group-hover:translate-x-0.5" aria-hidden="true" />
                      </div>
                    </button>
                  ))}
                </div>
              </section>

              {/* Recent Library Items & Featured Excerpt */}
              <section className="grid gap-8 lg:grid-cols-12">
                <div className="workspace-surface rounded-[14px] p-6 lg:col-span-7">
                  <div className="mb-4 flex items-center justify-between gap-2 border-b border-[var(--border-hairline)] pb-3">
                    <h2 className="font-display text-2xl font-semibold text-[var(--text-ink)]">
                      {lang === "bn" ? "সাম্প্রতিক নথি" : "Recent Files"}
                    </h2>
                    <button
                      type="button"
                      onClick={() => setSection("files")}
                      className="min-h-[36px] text-xs font-medium text-[var(--primary)] hover:underline"
                    >
                      {lang === "bn" ? "সব দেখুন" : "View all"}
                    </button>
                  </div>
                  <div className="divide-y divide-[var(--border-hairline)]">
                    {[...docs]
                      .sort((a, b) => b.lastOpenedAt - a.lastOpenedAt)
                      .slice(0, 5)
                      .map((d) => (
                        <div key={d.id} className="flex items-center justify-between gap-4 py-3">
                          <button
                            type="button"
                            onClick={() => handleOpenDoc(d)}
                            className="min-w-0 flex-1 text-left transition-colors hover:text-[var(--primary)]"
                          >
                            <div className="truncate text-sm font-medium text-[var(--text-ink)]">
                              {d.title}
                            </div>
                            <div className="mt-0.5 text-xs text-[var(--text-muted)]">
                              {d.author} · {d.sourceLabel}
                            </div>
                          </button>
                          <span className="font-mono-tabular shrink-0 text-xs text-[var(--text-muted)]">
                            {d.format} · {formatBytes(d.sizeBytes)}
                          </span>
                        </div>
                      ))}
                  </div>
                </div>

                <aside className="flex flex-col justify-between rounded-[14px] border border-[var(--border-hairline)] bg-[var(--bg-sunken)] p-6 lg:col-span-5">
                  <div>
                    <div className="text-xs font-medium text-[var(--text-muted)]">
                      Featured Excerpt · <span translate="no">core.db</span>
                    </div>
                    <blockquote className="font-scripture mt-4 text-xl leading-[1.85] text-[var(--text-ink)]" translate="no">
                      कर्मण्येवाधिकारस्ते मा फलेषु कदाचन।
                      <br />
                      मा कर्मफलहेतुर्भूर्मा ते सङ्गोऽस्त्वकर्मणि॥
                    </blockquote>
                    <p className="mt-4 text-sm leading-[1.7] text-[var(--text-body)]">
                      “You have a right to action alone, never to its fruits. Let not the fruit of action be your motive, nor let your attachment be to inaction.”
                    </p>
                  </div>
                  <div className="mt-6 flex items-center justify-between border-t border-[var(--border-hairline)] pt-4 text-xs text-[var(--text-muted)]">
                    <span className="font-mono-tabular" translate="no">
                      Bhagavad Gita 2.47
                    </span>
                    <button
                      type="button"
                      onClick={() => setSection("religious")}
                      className="font-medium text-[var(--primary)] hover:underline"
                    >
                      Verify citation
                    </button>
                  </div>
                </aside>
              </section>
            </div>
          )}

          {section === "dockyard" && (
            <DockyardView
              lang={lang}
              allPdfs={allPdfs}
              onSaveGeneratedPdf={handleSaveGeneratedPdf}
              onNavigateSection={setSection}
            />
          )}

          {section === "religious" && <ReligiousView />}

          {section === "reader" && (
            <PdfReaderView
              doc={activePdf}
              allPdfs={allPdfs}
              bookmarks={activePdf ? bookmarks.filter((b) => b.docId === activePdf.id) : []}
              annotations={activePdf ? annotationsByDoc[activePdf.id] ?? {} : {}}
              signatures={signatures}
              onSelectDoc={(d) => setActiveDocId(d.id)}
              onUploadFile={(files) => void handleUploadFiles(files)}
              onUpdateProgress={(docId, lastPage, zoom, rotation, viewMode: ReaderViewMode, pageCount) =>
                setDocs((prev) =>
                  prev.map((d) =>
                    d.id === docId ? { ...d, lastPage, zoom, rotation, viewMode, pageCount, lastOpenedAt: Date.now() } : d
                  )
                )
              }
              onToggleBookmark={(docId, pageIndex, label) =>
                setBookmarks((prev) => {
                  const exists = prev.find((b) => b.docId === docId && b.pageIndex === pageIndex);
                  if (exists) return prev.filter((b) => b.id !== exists.id);
                  return [{ id: `bm_${Date.now()}`, docId, pageIndex, label, createdAt: Date.now() }, ...prev];
                })
              }
              onSaveAnnotations={(docId, pageIndex, list) =>
                setAnnotationsByDoc((prev) => ({
                  ...prev,
                  [docId]: { ...(prev[docId] ?? {}), [pageIndex]: list },
                }))
              }
              onSaveSignature={(name, dataUrl) =>
                setSignatures((prev) => [{ id: `sig_${Date.now()}`, name, dataUrl, createdAt: Date.now() }, ...prev])
              }
              onSaveGeneratedPdf={handleSaveGeneratedPdf}
              onSendToNotes={handleSendToNotes}
              onOpenOcr={() => setSection("scanner")}
            />
          )}

          {section === "pdf-tools" && (
            <PdfToolsView allPdfs={allPdfs} onSaveGeneratedPdf={handleSaveGeneratedPdf} />
          )}

          {section === "document" && (
            <DocumentEditorView
              doc={writerDoc}
              onChangeDoc={setWriterDoc}
              onSavePdfToLibrary={handleSaveGeneratedPdf}
            />
          )}

          {section === "spreadsheet" && (
            <SpreadsheetView
              workbook={workbook}
              onChangeWorkbook={setWorkbook}
              onSavePdfToLibrary={handleSaveGeneratedPdf}
            />
          )}

          {section === "presentation" && (
            <PresentationView
              deck={deck}
              onChangeDeck={setDeck}
              onSavePdfToLibrary={handleSaveGeneratedPdf}
            />
          )}

          {section === "scanner" && (
            <ScannerOcrView
              onSavePdfToLibrary={handleSaveGeneratedPdf}
              onSendToNotes={handleSendToNotes}
            />
          )}

          {section === "image-tools" && (
            <ImageToolsView onSavePdfToLibrary={handleSaveGeneratedPdf} />
          )}

          {section === "archive-tools" && <ArchiveToolsView />}

          {section === "workflows" && (
            <WorkflowsView
              workflows={workflows}
              history={wfHistory}
              allPdfs={allPdfs}
              onChangeWorkflows={setWorkflows}
              onAddHistory={(rec) => setWfHistory((prev) => [rec, ...prev].slice(0, 30))}
              onSaveGeneratedPdf={handleSaveGeneratedPdf}
            />
          )}

          {section === "notes" && (
            <NotesDeskView
              notes={notes}
              todos={todos}
              docs={docs}
              onChangeNotes={setNotes}
              onChangeTodos={setTodos}
              onSavePdfToLibrary={handleSaveGeneratedPdf}
              onOpenDoc={handleOpenDoc}
            />
          )}

          {section === "files" && (
            <FileManagerView
              docs={docs}
              shelves={shelves}
              onUploadFiles={(files) => void handleUploadFiles(files)}
              onOpenDoc={handleOpenDoc}
              onToggleFavorite={(docId) =>
                setDocs((prev) => prev.map((d) => (d.id === docId ? { ...d, favorite: !d.favorite } : d)))
              }
              onRenameDoc={(docId, title) =>
                setDocs((prev) => prev.map((d) => (d.id === docId ? { ...d, title } : d)))
              }
              onMoveDocShelf={(docId, shelfId) =>
                setDocs((prev) => prev.map((d) => (d.id === docId ? { ...d, shelfId } : d)))
              }
              onDeleteDoc={handleDeleteDoc}
              onCreateShelf={(name) =>
                setShelves((prev) => [
                  ...prev,
                  { id: `shelf_${Date.now()}`, name, color: "#b44c1e", createdAt: Date.now() },
                ])
              }
              onSaveTextBookToLibrary={handleSaveTextBookToLibrary}
            />
          )}

          {section === "reports" && <ReportsView />}

          {section === "settings" && (
            <SettingsView
              theme={theme}
              glassPreset={glassPreset}
              glassOptIn={glassOptIn}
              lang={lang}
              docCount={docs.length}
              onChangeTheme={setTheme}
              onChangeGlass={setGlassPreset}
              onChangeGlassOptIn={setGlassOptIn}
              onChangeLang={setLang}
              onClearAllCache={handleClearAllCache}
            />
          )}
          <div className="h-24 lg:hidden" aria-hidden="true" />
        </main>

        {/* Floating iOS-inspired Liquid Glass Navigation Island (Mobile) */}
        <div className="safe-bottom pointer-events-none fixed inset-x-0 bottom-0 z-30 flex justify-center px-3 pb-3 lg:hidden">
          <LiquidGlassTabBar<AppSection>
            className="pointer-events-auto w-full max-w-md"
            activeId={section}
            onSelect={setSection}
            items={[
              { id: "home", label: lang === "bn" ? "হোম" : "Home", icon: Home },
              { id: "dockyard", label: lang === "bn" ? "ডকইয়ার্ড" : "Dock", icon: Anchor },
              { id: "files", label: lang === "bn" ? "ফাইল" : "Files", icon: FolderOpen },
              { id: "reader", label: lang === "bn" ? "পাঠক" : "Read", icon: BookOpen },
              { id: "settings", label: lang === "bn" ? "সেটিংস" : "Settings", icon: Settings },
            ]}
          />
        </div>
      </div>
    </div>
  );
}

export default App;
