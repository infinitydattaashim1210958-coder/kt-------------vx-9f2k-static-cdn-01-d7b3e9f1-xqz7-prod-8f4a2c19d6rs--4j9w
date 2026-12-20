import React, { useCallback, useEffect, useMemo, useRef, useState } from "react";
import {
  Archive,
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
  lang: "swadhyay_lang_v1",
};

const DEFAULT_SHELVES: WorkspaceShelf[] = [
  { id: "shelf-study", name: "Scripture & Study", color: "#0a84ff", createdAt: 1700000000000 },
  { id: "shelf-pdfs", name: "Generated PDFs", color: "#0d9488", createdAt: 1700000000001 },
  { id: "shelf-books", name: "World Books", color: "#b8760a", createdAt: 1700000000002 },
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
    body: "Use this desk for study commentary, linked PDF notes, and reading checklists.\n\nTry opening PDF Tools to merge/split/watermark real PDFs, or inspect the 13 audit & architecture reports in the Reports tab.",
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
    labelEn: "Workspace",
    labelBn: "ওয়ার্কস্পেস",
    items: [
      { id: "home", en: "Home", bn: "হোম", Icon: Home },
      { id: "files", en: "File Manager", bn: "ফাইল ম্যানেজার", Icon: FolderOpen },
      { id: "notes", en: "Notes & Desk", bn: "নোট ও ডেস্ক", Icon: NotebookPen },
    ],
  },
  {
    labelEn: "Studies",
    labelBn: "স্বাধ্যায়",
    items: [{ id: "religious", en: "Religious Studies", bn: "শাস্ত্র ও গবেষণা", Icon: BookOpen }],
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
    labelEn: "System",
    labelBn: "সিস্টেম",
    items: [
      { id: "reports", en: "Audit Reports", bn: "রিপোর্টসমূহ", Icon: FileBarChart2 },
      { id: "settings", en: "Settings", bn: "সেটিংস", Icon: Settings },
    ],
  },
];

export function App() {
  const [section, setSection] = useState<AppSection>("home");
  const [mobileNavOpen, setMobileNavOpen] = useState(false);
  const [notice, setNotice] = useState<{ kind: "info" | "error"; text: string } | null>(null);
  const uploadInputRef = useRef<HTMLInputElement | null>(null);

  // Persisted Workspace State
  const [theme, setTheme] = useState<AppTheme>(() => loadJson<AppTheme>(STORAGE_KEYS.theme, "light"));
  const [glassPreset, setGlassPreset] = useState<GlassPreset>(() =>
    loadJson<GlassPreset>(STORAGE_KEYS.glass, "default")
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

  // Sync theme & glass preset to <html>
  useEffect(() => {
    const root = document.documentElement;
    root.classList.toggle("dark", theme === "dark");
    root.setAttribute("data-glass", glassPreset);
    saveJson(STORAGE_KEYS.theme, theme);
    saveJson(STORAGE_KEYS.glass, glassPreset);
    saveJson(STORAGE_KEYS.lang, lang);
  }, [theme, glassPreset, lang]);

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
      showNotice("info", `Created note "${title}".`);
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

  const renderSidebarContent = () => (
    <div className="flex h-full flex-col">
      <div className="flex items-center justify-between border-b border-slate-200/80 px-4 py-4 dark:border-slate-800/80">
        <div>
          <div className="font-display text-2xl font-semibold leading-none tracking-tight text-slate-900 dark:text-slate-100">
            Swadhyay
          </div>
          <div className="mt-1 text-[11px] text-slate-500 dark:text-slate-400">স্বাধ্যায় · Artefact Suite</div>
        </div>
        <button
          type="button"
          onClick={() => setMobileNavOpen(false)}
          className="rounded-lg p-1.5 text-slate-500 hover:bg-slate-200/60 lg:hidden dark:hover:bg-slate-800"
          aria-label="Close navigation"
        >
          <X className="h-4 w-4" />
        </button>
      </div>

      <nav className="flex-1 space-y-4 overflow-y-auto px-3 py-4">
        {NAV_GROUPS.map((group) => (
          <div key={group.labelEn} className="space-y-0.5">
            <div className="px-2.5 pb-1 text-[10px] font-semibold uppercase tracking-wider text-slate-400">
              {lang === "bn" ? group.labelBn : group.labelEn}
            </div>
            {group.items.map(({ id, en, bn, Icon }) => {
              const active = section === id;
              return (
                <button
                  key={id}
                  type="button"
                  onClick={() => {
                    setSection(id);
                    setMobileNavOpen(false);
                  }}
                  className={`flex w-full items-center gap-2.5 rounded-lg px-2.5 py-2 text-left text-xs font-medium transition ${
                    active
                      ? "bg-[#0A84FF] text-white shadow-sm"
                      : "text-slate-700 hover:bg-slate-200/60 dark:text-slate-300 dark:hover:bg-slate-800/70"
                  }`}
                >
                  <Icon className="h-4 w-4 shrink-0" />
                  <span className="truncate">{lang === "bn" ? bn : en}</span>
                </button>
              );
            })}
          </div>
        ))}
      </nav>

      <div className="border-t border-slate-200/80 px-4 py-3 text-[11px] text-slate-500 dark:border-slate-800/80 dark:text-slate-400">
        <div className="font-mono-tabular">Local-First · Zero Cloud Keys</div>
      </div>
    </div>
  );

  return (
    <div className="flex min-h-screen bg-[var(--bg-canvas)] text-[var(--text-primary)]">
      {/* Desktop Sidebar */}
      <aside className="hidden w-[240px] shrink-0 border-r border-slate-200/80 bg-[var(--bg-surface-solid)] lg:block dark:border-slate-800/80">
        <div className="sticky top-0 h-screen">{renderSidebarContent()}</div>
      </aside>

      {/* Mobile Drawer */}
      {mobileNavOpen && (
        <div className="fixed inset-0 z-50 flex lg:hidden">
          <div className="fixed inset-0 bg-slate-950/40" onClick={() => setMobileNavOpen(false)} />
          <aside className="relative z-10 w-[260px] bg-[var(--bg-surface-solid)] shadow-xl">
            {renderSidebarContent()}
          </aside>
        </div>
      )}

      {/* Main Content */}
      <div className="flex min-w-0 flex-1 flex-col">
        {/* Top Bar */}
        <header className="sticky top-0 z-30 flex items-center justify-between gap-3 border-b border-slate-200/80 bg-[var(--bg-surface)] px-4 py-3 backdrop-blur-md lg:px-6 dark:border-slate-800/80">
          <div className="flex min-w-0 items-center gap-2.5">
            <button
              type="button"
              onClick={() => setMobileNavOpen(true)}
              className="rounded-lg border border-slate-200 p-1.5 text-slate-600 lg:hidden dark:border-slate-700 dark:text-slate-300"
              aria-label="Open menu"
            >
              <Menu className="h-4 w-4" />
            </button>
            <div className="min-w-0 truncate text-sm font-semibold text-slate-900 dark:text-slate-100">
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
              className="btn-press inline-flex items-center gap-1.5 whitespace-nowrap shrink-0 rounded-lg bg-[#0A84FF] px-3 py-1.5 text-xs font-medium text-white"
            >
              <Upload className="h-3.5 w-3.5" />
              <span className="hidden sm:inline">{lang === "bn" ? "ফাইল আপলোড" : "Upload"}</span>
            </button>
            <button
              type="button"
              onClick={() => setLang((l) => (l === "en" ? "bn" : "en"))}
              className="whitespace-nowrap shrink-0 rounded-lg border border-slate-200 px-2.5 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-100 dark:border-slate-700 dark:text-slate-200 dark:hover:bg-slate-800"
              title="Switch UI language"
            >
              {lang === "en" ? "বাংলা" : "EN"}
            </button>
            <button
              type="button"
              onClick={() => setTheme((t) => (t === "light" ? "dark" : "light"))}
              className="rounded-lg border border-slate-200 p-1.5 text-slate-700 hover:bg-slate-100 dark:border-slate-700 dark:text-slate-200 dark:hover:bg-slate-800"
              aria-label="Toggle light or dark theme"
            >
              {theme === "light" ? <Moon className="h-4 w-4" /> : <Sun className="h-4 w-4" />}
            </button>
          </div>
        </header>

        {/* Inline Notice Banner */}
        {notice && (
          <div className="px-4 pt-3 lg:px-6">
            <div
              className={`rounded-lg border px-3 py-2 text-xs ${
                notice.kind === "error"
                  ? "border-red-200 bg-red-50 text-red-700 dark:border-red-900 dark:bg-red-950/40 dark:text-red-300"
                  : "border-emerald-200 bg-emerald-50 text-emerald-800 dark:border-emerald-900 dark:bg-emerald-950/40 dark:text-emerald-300"
              }`}
            >
              {notice.text}
            </div>
          </div>
        )}

        {/* Active View */}
        <main className="mx-auto w-full max-w-7xl flex-1 p-4 lg:p-6">
          {section === "home" && (
            <div className="space-y-6">
              <div className="flex flex-wrap items-end justify-between gap-4">
                <div>
                  <h1 className="font-display text-4xl font-semibold tracking-tight text-slate-900 dark:text-slate-100">
                    Swadhyay · স্বাধ্যায়
                  </h1>
                  <p className="mt-1.5 max-w-2xl text-sm text-slate-600 dark:text-slate-400">
                    Unified offline-first workspace combining scripture study safeguards with a real browser PDF toolkit, OCR scanner, document/sheet/slide editors, image tools, and hardened ZIP archive utilities.
                  </p>
                </div>
                <div className="flex flex-wrap gap-2">
                  <button
                    type="button"
                    onClick={() => setSection("pdf-tools")}
                    className="btn-press whitespace-nowrap shrink-0 rounded-lg bg-[#0A84FF] px-4 py-2 text-xs font-medium text-white"
                  >
                    Open PDF Toolkit
                  </button>
                  <button
                    type="button"
                    onClick={() => setSection("religious")}
                    className="btn-press whitespace-nowrap shrink-0 rounded-lg border border-slate-300 px-4 py-2 text-xs font-medium text-slate-800 hover:bg-slate-100 dark:border-slate-700 dark:text-slate-200 dark:hover:bg-slate-800"
                  >
                    Religious Studies
                  </button>
                </div>
              </div>

              {/* Metrics Grid */}
              <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
                <div className="workspace-surface rounded-2xl p-4">
                  <div className="text-[11px] font-medium text-slate-500">Library Documents</div>
                  <div className="font-mono-tabular mt-1 text-3xl font-semibold text-slate-900 dark:text-slate-100">{docs.length}</div>
                  <div className="mt-1 text-[11px] text-slate-500">{allPdfs.length} PDF file(s) stored</div>
                </div>
                <div className="workspace-surface rounded-2xl p-4">
                  <div className="text-[11px] font-medium text-slate-500">Notes &amp; Checklists</div>
                  <div className="font-mono-tabular mt-1 text-3xl font-semibold text-slate-900 dark:text-slate-100">{notes.length}</div>
                  <div className="mt-1 text-[11px] text-slate-500">{todos.filter((t) => !t.done).length} open study task(s)</div>
                </div>
                <div className="workspace-surface rounded-2xl p-4">
                  <div className="text-[11px] font-medium text-slate-500">PDF Workflows</div>
                  <div className="font-mono-tabular mt-1 text-3xl font-semibold text-slate-900 dark:text-slate-100">{workflows.length}</div>
                  <div className="mt-1 text-[11px] text-slate-500">{wfHistory.length} recorded run(s)</div>
                </div>
                <div className="workspace-surface rounded-2xl p-4">
                  <div className="text-[11px] font-medium text-slate-500">Protected Corpus Rows</div>
                  <div className="font-mono-tabular mt-1 text-3xl font-semibold text-[#0D9488]">{totalDbRows.toLocaleString()}</div>
                  <div className="mt-1 text-[11px] text-slate-500">Release v1 DB gates untouched</div>
                </div>
              </div>

              {/* Quick Launch */}
              <div className="grid gap-4 md:grid-cols-3">
                {[
                  { id: "reader" as AppSection, title: "PDF Reader & Annotator", desc: "Zoom, rotate, bookmarks, search, pen/highlighter, shapes, notes & visual signatures.", Icon: FileText },
                  { id: "scanner" as AppSection, title: "Scanner & WASM OCR", desc: "Camera/image scan filters and client-side Tesseract OCR (EN, BN, SA, HI, AR).", Icon: ScanText },
                  { id: "spreadsheet" as AppSection, title: "Spreadsheet & Formulas", desc: "Zero-eval formula engine with SUM, AVERAGE, IF, VLOOKUP, SUMIF, CSV round-trip.", Icon: Table2 },
                  { id: "document" as AppSection, title: "Document Studio", desc: "Rich-text editing, RTL toggle, DOCX import via mammoth, and Unicode PDF export.", Icon: FileEdit },
                  { id: "archive-tools" as AppSection, title: "Safe ZIP Archive Tools", desc: "Create and inspect ZIPs with ZIP-Slip traversal & decompression bomb guards.", Icon: Archive },
                  { id: "reports" as AppSection, title: "Audit & Engineering Reports", desc: "Read all 7 governance deliverables plus the 6 original repository audit files.", Icon: FileBarChart2 },
                ].map(({ id, title, desc, Icon }) => (
                  <button
                    key={id}
                    type="button"
                    onClick={() => setSection(id)}
                    className="workspace-surface btn-press flex flex-col items-start rounded-2xl p-5 text-left transition hover:border-[#0A84FF]/50"
                  >
                    <Icon className="h-5 w-5 text-[#0A84FF]" />
                    <div className="mt-3 font-display text-xl font-semibold text-slate-900 dark:text-slate-100">{title}</div>
                    <p className="mt-1 text-xs leading-relaxed text-slate-600 dark:text-slate-400">{desc}</p>
                  </button>
                ))}
              </div>

              {/* Recent Library Items */}
              <div className="workspace-surface rounded-2xl p-5">
                <div className="mb-3 flex items-center justify-between">
                  <h2 className="font-display text-2xl font-semibold text-slate-900 dark:text-slate-100">Recent Files</h2>
                  <button
                    type="button"
                    onClick={() => setSection("files")}
                    className="text-xs font-medium text-[#0A84FF] hover:underline"
                  >
                    View all
                  </button>
                </div>
                <div className="divide-y divide-slate-200/70 dark:divide-slate-800">
                  {[...docs]
                    .sort((a, b) => b.lastOpenedAt - a.lastOpenedAt)
                    .slice(0, 5)
                    .map((d) => (
                      <div key={d.id} className="flex items-center justify-between gap-3 py-2.5 text-xs">
                        <button
                          type="button"
                          onClick={() => handleOpenDoc(d)}
                          className="min-w-0 truncate text-left font-medium text-slate-900 hover:text-[#0A84FF] dark:text-slate-100"
                        >
                          {d.title}
                        </button>
                        <span className="font-mono-tabular shrink-0 text-[11px] text-slate-500">
                          {d.format} · {formatBytes(d.sizeBytes)}
                        </span>
                      </div>
                    ))}
                </div>
              </div>
            </div>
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
                  { id: `shelf_${Date.now()}`, name, color: "#0a84ff", createdAt: Date.now() },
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
              lang={lang}
              docCount={docs.length}
              onChangeTheme={setTheme}
              onChangeGlass={setGlassPreset}
              onChangeLang={setLang}
              onClearAllCache={handleClearAllCache}
            />
          )}
        </main>
      </div>
    </div>
  );
}

export default App;
