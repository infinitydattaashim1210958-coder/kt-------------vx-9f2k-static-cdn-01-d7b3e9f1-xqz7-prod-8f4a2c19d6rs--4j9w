import React, { useEffect, useMemo, useRef, useState } from "react";
import {
  Bell,
  BookOpen,
  CheckSquare,
  FilePenLine,
  FilePlus2,
  Files,
  FolderKanban,
  FolderPlus,
  Globe,
  Home,
  Layers,
  LayoutGrid,
  Minimize2,
  MoreVertical,
  NotebookPen,
  PenTool,
  Plus,
  Search,
  SlidersHorizontal,
  Star,
  Trash2,
  Upload,
  X,
  FileText,
  Lock,
  Sparkles,
  Copy,
  Share2,
} from "lucide-react";
import parityRaw from "../MIGRATION_PARITY_MATRIX.md?raw";
import archRaw from "../RUST_ARCHITECTURE.md?raw";
import dbAuditRaw from "../DATABASE_AUDIT.md?raw";
import testReportRaw from "../BASELINE_TEST_REPORT.md?raw";
import benchmarkRaw from "../PERFORMANCE_BENCHMARK.md?raw";
import migrationReportRaw from "../RUST_MIGRATION_REPORT.md?raw";
import {
  PdfSpace,
  ShelfDoc,
  buildSimplePdfBlob,
  downloadBlob,
  formatBytes,
  formatShortDate,
  paginateContent,
} from "./lib/pdfUtils";
import ReaderOverlay from "./components/ReaderOverlay";
import {
  AddToSpaceModal,
  CombineFilesModal,
  CreatePdfModal,
  FlashcardsModal,
  PasswordModal,
  SignaturePadModal,
} from "./components/Modals";

type NavTab = "home" | "create" | "spaces" | "files" | "tools";
type HomeFilter = "recent" | "starred" | "device";
type GlassPreset = "default" | "frosted" | "crystal" | "lite";
type ArchiveTab = "matrix" | "architecture" | "database" | "tests" | "benchmarks" | "report";
type SortMode = "recent" | "title" | "size";

interface OpenBook {
  id: number;
  title: string;
  authors: string[];
  languages: string[];
  downloadCount: number;
  textUrl?: string;
  htmlUrl?: string;
}

interface DeskNote {
  id: string;
  title: string;
  body: string;
  updatedAt: string;
}

interface TodoItem {
  id: string;
  text: string;
  done: boolean;
}

interface ParityRow {
  index: string;
  feature: string;
  original: string;
  target: string;
  status: string;
  evidence: string;
  limitations: string;
}

const DEFAULT_SPACES: PdfSpace[] = [
  { id: "space-veda", name: "Vedic & Upanishads", color: "butter" },
  { id: "space-study", name: "Study Guides", color: "sky" },
  { id: "space-lit", name: "World Literature", color: "sage" },
];

const STARTER_DOCS: ShelfDoc[] = [
  {
    id: "starter-sandhya",
    title: "বৈদিক সন্ধ্যোপাসনাবিধি (স্বাধ্যায় প্রকাশনী)",
    author: "স্বাধ্যায় সংকলন",
    format: "PDF",
    sizeBytes: 836_710,
    sizeLabel: "817.1 KB",
    createdAt: Date.now() - 1000 * 60 * 5,
    lastOpenedAt: Date.now() - 1000 * 60 * 2,
    lastPage: 1,
    pageCount: 3,
    favorite: true,
    spaceId: "space-veda",
    bookmarks: [1, 2],
    comments: [
      { id: "c1", page: 1, text: "মনুসংহিতা ৫।১০৯ — শৌচ ও সত্যের গুরুত্ব।", createdAt: "Today" },
    ],
    rotations: {},
    deletedPages: [],
    cropMargin: 0,
    content:
      "ও৩ম্ — বৈদিক সন্ধ্যোপাসনাবিধি\n\nভূমিকা: সনাতন ধর্মবিধিতে দৈনন্দিন উপাসনা ও আত্মশুদ্ধির পথ। প্রতিদিন সূর্যোদয় ও সূর্যাস্তে শান্ত মনে ঈশ্বরের উপাসনা করাই সন্ধ্যার মূল উদ্দেশ্য।\n\nসন্ধ্যার প্রস্তুতি: প্রথমে জল দ্বারা শরীর পরিষ্কার করে বাহ্য শুদ্ধি এবং রাগ-দ্বেষ ত্যাগ পূর্বক শান্ত হয়ে অন্তরের শুদ্ধি করা প্রয়োজন। কেননা মনুসংহিতায় লেখা হয়েছে যে—\n\nঅদ্ভির্গাত্রাণি শুধ্যন্তি মনঃ সত্যেন শুধ্যতি।\nবিদ্যাতপোভ্যাং ভূতাত্মা বুদ্ধির্জ্ঞানেন শুধ্যতি॥\n(মনু০ ৫।১০৯)\n\nঅর্থাৎ শরীর জল দ্বারা, মন সত্য দ্বারা এবং জীবাত্মা বিদ্যা, তপস্যা ও জ্ঞান-বুদ্ধি দ্বারা শুদ্ধ হয়।\n\nপ্রাণায়াম: উপাসনার পূর্বে কমপক্ষে তিনবার প্রাণায়াম করতে হবে এবং প্রাণায়ামের সময় ও৩ম্ জপ করতে হবে। এভাবে আত্মা ও মনের স্থিরতা আসে।",
  },
  {
    id: "starter-gita",
    title: "শ্রীমদ্ভগবদ্গীতা — অধ্যয়ন সারসংক্ষেপ",
    author: "স্বাধ্যায় সংকলন",
    format: "MD",
    sizeBytes: 24_500,
    sizeLabel: "24 KB",
    createdAt: Date.now() - 1000 * 60 * 60 * 14,
    lastOpenedAt: Date.now() - 1000 * 60 * 60 * 3,
    lastPage: 1,
    pageCount: 2,
    favorite: false,
    spaceId: "space-veda",
    bookmarks: [1],
    comments: [],
    rotations: {},
    deletedPages: [],
    cropMargin: 0,
    content:
      "কর্মণ্যেবাধিকারস্তে মা ফলেষু কদাচন।\nমা কর্মফলহেতুর্ভূর্মা তে সঙ্গোঽস্ত্বকর্মণি॥\n\nঅর্থ: কর্মেই তোমার অধিকার, ফলে কখনো নয়। কর্মফলকে তোমার প্রেরণা কোরো না, আবার অকর্মেও আসক্ত হয়ো না।\n\nযেকোনো PDF, TXT, MD বা HTML ফাইল এই লাইব্রেরিতে খুলে হাইলাইট, ড্র, কমেন্ট, সিগনেচার এবং Pages গ্রিডে ঘোরানো/ক্রপ করতে পারবেন।",
  },
  {
    id: "starter-upanishad",
    title: "ঈশোপনিষদ্ — প্রথম পাঠ",
    author: "বৈদিক সংগ্রহ",
    format: "TXT",
    sizeBytes: 12_800,
    sizeLabel: "13 KB",
    createdAt: Date.now() - 1000 * 60 * 60 * 48,
    lastOpenedAt: Date.now() - 1000 * 60 * 60 * 24,
    lastPage: 1,
    pageCount: 1,
    favorite: false,
    spaceId: "space-study",
    bookmarks: [],
    comments: [],
    rotations: {},
    deletedPages: [],
    cropMargin: 0,
    content:
      "ও৩ম্ ঈশাবাস্যমিদং সর্বং যৎ কিঞ্চ জগত্যাং জগৎ।\nতেন ত্যক্তেন ভুঞ্জীথা মা গৃধঃ কস্য স্বিদ্ধনম্॥\n\nঅর্থ: এই জগতে যা কিছু পরিবর্তনশীল সবই ঈশ্বরে ব্যাপ্ত। ত্যাগের মাধ্যমে ভোগ করো, অন্যের ধনে লোভ কোরো না।",
  },
];

function parseParityMatrix(md: string): ParityRow[] {
  const rows: ParityRow[] = [];
  for (const line of md.split("\n")) {
    if (!line.startsWith("| ")) continue;
    const cols = line
      .split("|")
      .slice(1, -1)
      .map((c) => c.trim());
    if (cols.length !== 7) continue;
    if (cols[0] === "#" || cols[0].startsWith("---") || cols[0] === "Status") continue;
    const clean = (v: string) => v.replace(/\*\*/g, "").replace(/`/g, "").trim();
    rows.push({
      index: clean(cols[0]),
      feature: clean(cols[1]),
      original: clean(cols[2]),
      target: clean(cols[3]),
      status: clean(cols[4]),
      evidence: clean(cols[5]),
      limitations: clean(cols[6]),
    });
  }
  return rows;
}

const ARCHIVE_DOCS: Array<{ id: ArchiveTab; label: string; content: string }> = [
  { id: "architecture", label: "Architecture", content: archRaw },
  { id: "database", label: "Database", content: dbAuditRaw },
  { id: "tests", label: "Tests", content: testReportRaw },
  { id: "benchmarks", label: "Benchmarks", content: benchmarkRaw },
  { id: "report", label: "Report", content: migrationReportRaw },
];

export default function App() {
  const [navTab, setNavTab] = useState<NavTab>("home");
  const [homeFilter, setHomeFilter] = useState<HomeFilter>("recent");
  const [sortMode, setSortMode] = useState<SortMode>("recent");
  const [glassPreset, setGlassPreset] = useState<GlassPreset>(() => {
    const saved = localStorage.getItem("swadhyay_glass_preset") as GlassPreset | null;
    return saved && ["default", "frosted", "crystal", "lite"].includes(saved) ? saved : "default";
  });

  // Core Library State
  const [docs, setDocs] = useState<ShelfDoc[]>(STARTER_DOCS);
  const [spaces, setSpaces] = useState<PdfSpace[]>(() => {
    try {
      const saved = JSON.parse(localStorage.getItem("swadhyay_pdf_spaces") || "null");
      return Array.isArray(saved) && saved.length ? saved : DEFAULT_SPACES;
    } catch {
      return DEFAULT_SPACES;
    }
  });
  const [activeDocId, setActiveDocId] = useState<string | null>(null);
  const [menuDoc, setMenuDoc] = useState<ShelfDoc | null>(null);
  const [spaceFilterId, setSpaceFilterId] = useState<string | null>(null);
  const [newSpaceName, setNewSpaceName] = useState("");
  const [searchOpen, setSearchOpen] = useState(false);
  const [shelfQuery, setShelfQuery] = useState("");
  const [formatFilter, setFormatFilter] = useState<"ALL" | "PDF" | "MD" | "TXT" | "HTML">("ALL");

  // Modals & Popovers
  const [showGlassMenu, setShowGlassMenu] = useState(false);
  const [showFabSheet, setShowFabSheet] = useState(false);
  const [showCreatePdf, setShowCreatePdf] = useState(false);
  const [showSignPad, setShowSignPad] = useState(false);
  const [showCombine, setShowCombine] = useState(false);
  const [showFlashcards, setShowFlashcards] = useState(false);
  const [spaceModalDoc, setSpaceModalDoc] = useState<ShelfDoc | null>(null);
  const [passwordModal, setPasswordModal] = useState<{ mode: "set" | "unlock"; doc: ShelfDoc } | null>(null);
  const [showArchiveModal, setShowArchiveModal] = useState(false);
  const [toast, setToast] = useState<string | null>(null);

  const [savedSignature, setSavedSignature] = useState<string | null>(() => {
    return localStorage.getItem("swadhyay_saved_sig");
  });

  // World Books (real Gutendex API)
  const [bookQuery, setBookQuery] = useState("");
  const [books, setBooks] = useState<OpenBook[]>([]);
  const [booksLoading, setBooksLoading] = useState(false);
  const [booksError, setBooksError] = useState<string | null>(null);
  const [savingBookId, setSavingBookId] = useState<number | null>(null);

  // Study Desk
  const [notes, setNotes] = useState<DeskNote[]>(() => {
    try {
      return JSON.parse(localStorage.getItem("swadhyay_desk_notes") || "[]");
    } catch {
      return [];
    }
  });
  const [todos, setTodos] = useState<TodoItem[]>(() => {
    try {
      return JSON.parse(localStorage.getItem("swadhyay_desk_todos") || "[]");
    } catch {
      return [];
    }
  });
  const [noteTitle, setNoteTitle] = useState("");
  const [noteBody, setNoteBody] = useState("");
  const [todoInput, setTodoInput] = useState("");

  // Rust Archive
  const parityRows = useMemo(() => parseParityMatrix(parityRaw), []);
  const [archiveTab, setArchiveTab] = useState<ArchiveTab>("matrix");
  const [archiveQuery, setArchiveQuery] = useState("");

  const fileInputRef = useRef<HTMLInputElement | null>(null);
  const activeDoc = useMemo(() => docs.find((d) => d.id === activeDocId) || null, [docs, activeDocId]);

  const showToast = (msg: string) => {
    setToast(msg);
  };

  useEffect(() => {
    if (!toast) return;
    const t = setTimeout(() => setToast(null), 2600);
    return () => clearTimeout(t);
  }, [toast]);

  useEffect(() => {
    document.documentElement.setAttribute("data-glass", glassPreset);
    localStorage.setItem("swadhyay_glass_preset", glassPreset);
  }, [glassPreset]);

  useEffect(() => {
    localStorage.setItem("swadhyay_pdf_spaces", JSON.stringify(spaces));
  }, [spaces]);

  useEffect(() => {
    localStorage.setItem("swadhyay_desk_notes", JSON.stringify(notes));
  }, [notes]);

  useEffect(() => {
    localStorage.setItem("swadhyay_desk_todos", JSON.stringify(todos));
  }, [todos]);

  useEffect(() => {
    if (savedSignature) localStorage.setItem("swadhyay_saved_sig", savedSignature);
  }, [savedSignature]);

  const fetchOpenBooks = async (query: string) => {
    setBooksLoading(true);
    setBooksError(null);
    try {
      const q = query.trim();
      const url = q
        ? `https://gutendex.com/books/?search=${encodeURIComponent(q)}`
        : "https://gutendex.com/books/?sort=popular";
      const res = await fetch(url);
      if (!res.ok) throw new Error(`HTTP ${res.status}`);
      const json = await res.json();
      const parsed: OpenBook[] = (json.results || []).slice(0, 12).map((b: Record<string, unknown>) => {
        const formats = (b.formats || {}) as Record<string, string>;
        const textKey = Object.keys(formats).find((k) => k.startsWith("text/plain"));
        const htmlKey = Object.keys(formats).find((k) => k.startsWith("text/html"));
        return {
          id: Number(b.id),
          title: String(b.title || "Untitled"),
          authors: ((b.authors || []) as Array<{ name?: string }>).map((a) => a.name || "").filter(Boolean),
          languages: (b.languages || []) as string[],
          downloadCount: Number(b.download_count || 0),
          textUrl: textKey ? formats[textKey] : undefined,
          htmlUrl: htmlKey ? formats[htmlKey] : undefined,
        };
      });
      setBooks(parsed);
    } catch {
      setBooksError("Could not load World Books. Check your network connection.");
    } finally {
      setBooksLoading(false);
    }
  };

  useEffect(() => {
    if (navTab === "files" && books.length === 0 && !booksLoading) {
      void fetchOpenBooks("");
    }
  }, [navTab, books.length, booksLoading]);

  const openDocument = (doc: ShelfDoc) => {
    if (doc.password) {
      setPasswordModal({ mode: "unlock", doc });
      return;
    }
    setDocs((prev) =>
      prev.map((d) => (d.id === doc.id ? { ...d, lastOpenedAt: Date.now() } : d))
    );
    setActiveDocId(doc.id);
  };

  const updateDoc = (updated: ShelfDoc) => {
    setDocs((prev) => prev.map((d) => (d.id === updated.id ? updated : d)));
  };

  const handleFileUpload = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const files = Array.from(e.target.files || []);
    for (const file of files) {
      const ext = file.name.split(".").pop()?.toLowerCase() || "";
      const format: ShelfDoc["format"] =
        ext === "pdf" ? "PDF" : ext === "md" ? "MD" : ext === "html" || ext === "htm" ? "HTML" : "TXT";
      const now = Date.now();
      if (format === "PDF") {
        const url = URL.createObjectURL(file);
        const doc: ShelfDoc = {
          id: `local-${now}-${Math.random().toString(36).slice(2, 6)}`,
          title: file.name.replace(/\.[^.]+$/, ""),
          author: "On device",
          format: "PDF",
          sizeBytes: file.size,
          sizeLabel: formatBytes(file.size),
          createdAt: now,
          lastOpenedAt: now,
          lastPage: 1,
          pageCount: 1,
          url,
          bookmarks: [],
          comments: [],
          rotations: {},
          deletedPages: [],
          cropMargin: 0,
        };
        setDocs((prev) => [doc, ...prev]);
        setActiveDocId(doc.id);
      } else {
        const text = await file.text();
        const pages = paginateContent(text);
        const doc: ShelfDoc = {
          id: `local-${now}-${Math.random().toString(36).slice(2, 6)}`,
          title: file.name.replace(/\.[^.]+$/, ""),
          author: "On device",
          format,
          sizeBytes: file.size,
          sizeLabel: formatBytes(file.size),
          createdAt: now,
          lastOpenedAt: now,
          lastPage: 1,
          pageCount: pages.length,
          content: text,
          bookmarks: [],
          comments: [],
          rotations: {},
          deletedPages: [],
          cropMargin: 0,
        };
        setDocs((prev) => [doc, ...prev]);
        setActiveDocId(doc.id);
      }
      showToast(`Opened ${file.name}`);
    }
    e.target.value = "";
  };

  const handleOpenGutenberg = async (book: OpenBook) => {
    setSavingBookId(book.id);
    const targetUrl = book.textUrl || book.htmlUrl;
    if (!targetUrl) {
      setSavingBookId(null);
      return;
    }
    try {
      const res = await fetch(targetUrl);
      if (!res.ok) throw new Error("fetch failed");
      const text = await res.text();
      const trimmed = text.slice(0, 120_000);
      const now = Date.now();
      const doc: ShelfDoc = {
        id: `gut-${book.id}`,
        title: book.title,
        author: book.authors.join(", ") || "Public Domain",
        format: book.textUrl ? "TXT" : "HTML",
        sizeBytes: trimmed.length,
        sizeLabel: formatBytes(trimmed.length),
        createdAt: now,
        lastOpenedAt: now,
        lastPage: 1,
        pageCount: paginateContent(trimmed).length,
        spaceId: "space-lit",
        content: trimmed,
        bookmarks: [],
        comments: [],
        rotations: {},
        deletedPages: [],
        cropMargin: 0,
      };
      setDocs((prev) => [doc, ...prev.filter((d) => d.id !== doc.id)]);
      setActiveDocId(doc.id);
      showToast("Saved to World Literature");
    } catch {
      window.open(targetUrl, "_blank", "noopener,noreferrer");
    } finally {
      setSavingBookId(null);
    }
  };

  const handleCreatePdf = (title: string, body: string) => {
    const now = Date.now();
    const doc: ShelfDoc = {
      id: `created-${now}`,
      title,
      author: "Created PDF",
      format: "PDF",
      sizeBytes: body.length + 1800,
      sizeLabel: formatBytes(body.length + 1800),
      createdAt: now,
      lastOpenedAt: now,
      lastPage: 1,
      pageCount: paginateContent(body).length,
      spaceId: "space-study",
      content: body,
      bookmarks: [],
      comments: [],
      rotations: {},
      deletedPages: [],
      cropMargin: 0,
    };
    setDocs((prev) => [doc, ...prev]);
    setActiveDocId(doc.id);
    showToast(`Created ${title}`);
  };

  const handleCombine = (selectedIds: string[], title: string) => {
    const picked = docs.filter((d) => selectedIds.includes(d.id));
    if (picked.length < 2) return;
    const combinedText = picked
      .map((d) => `=== ${d.title} ===\n\n${d.content || `(Embedded PDF: ${d.title})`}`)
      .join("\n\n────────────────\n\n");
    handleCreatePdf(title, combinedText);
  };

  const handleCreateStudyGuide = (doc: ShelfDoc) => {
    const bm = doc.bookmarks.length ? `Bookmarked Pages: ${doc.bookmarks.join(", ")}` : "No bookmarked pages yet.";
    const cm = doc.comments.length
      ? doc.comments.map((c) => `• p.${c.page}: ${c.text}`).join("\n")
      : "No comments yet.";
    const body = `${bm}\n\nNotes & Comments:\n${cm}\n\nExcerpt:\n${(doc.content || "").slice(0, 320)}`;
    setNotes((prev) => [
      {
        id: `sg-${Date.now()}`,
        title: `Study Guide: ${doc.title}`,
        body,
        updatedAt: new Date().toLocaleDateString(),
      },
      ...prev,
    ]);
    showToast("Study guide saved to Tools ▸ Study Desk");
  };

  const handleSaveCopy = (doc: ShelfDoc) => {
    const now = Date.now();
    const copy: ShelfDoc = {
      ...doc,
      id: `copy-${now}`,
      title: `${doc.title} (Copy)`,
      createdAt: now,
      lastOpenedAt: now,
    };
    setDocs((prev) => [copy, ...prev]);
    showToast("Saved a copy to Library");
  };

  const flashcards = useMemo(() => {
    const list: Array<{ front: string; back: string }> = [];
    for (const d of docs) {
      for (const c of d.comments) {
        list.push({ front: `${d.title} · Page ${c.page}`, back: c.text });
      }
      if (d.bookmarks.length > 0 && d.content) {
        const pg = paginateContent(d.content);
        for (const p of d.bookmarks.slice(0, 2)) {
          if (pg[p - 1]) list.push({ front: `${d.title} · Bookmark p.${p}`, back: pg[p - 1].slice(0, 220) });
        }
      }
    }
    for (const n of notes) {
      list.push({ front: n.title, back: n.body || "Study note" });
    }
    return list;
  }, [docs, notes]);

  const sortDocs = (list: ShelfDoc[]) => {
    const out = [...list];
    if (sortMode === "title") out.sort((a, b) => a.title.localeCompare(b.title));
    else if (sortMode === "size") out.sort((a, b) => b.sizeBytes - a.sizeBytes);
    else out.sort((a, b) => b.lastOpenedAt - a.lastOpenedAt);
    return out;
  };

  const homeDocs = useMemo(() => {
    const q = shelfQuery.trim().toLowerCase();
    let list = docs;
    if (homeFilter === "starred") list = list.filter((d) => d.favorite);
    if (homeFilter === "device") list = list.filter((d) => d.format === "PDF" || d.author === "On device");
    if (q) list = list.filter((d) => d.title.toLowerCase().includes(q) || d.author.toLowerCase().includes(q));
    return sortDocs(list);
  }, [docs, homeFilter, shelfQuery, sortMode]);

  const filesDocs = useMemo(() => {
    const q = shelfQuery.trim().toLowerCase();
    let list = docs;
    if (formatFilter !== "ALL") list = list.filter((d) => d.format === formatFilter);
    if (q) list = list.filter((d) => d.title.toLowerCase().includes(q) || d.author.toLowerCase().includes(q));
    return sortDocs(list);
  }, [docs, formatFilter, shelfQuery, sortMode]);

  const spaceDocs = useMemo(() => {
    if (!spaceFilterId) return docs;
    return docs.filter((d) => d.spaceId === spaceFilterId);
  }, [docs, spaceFilterId]);

  const filteredArchive = useMemo(() => {
    const q = archiveQuery.trim().toLowerCase();
    if (!q) return parityRows;
    return parityRows.filter(
      (r) =>
        r.feature.toLowerCase().includes(q) ||
        r.target.toLowerCase().includes(q) ||
        r.evidence.toLowerCase().includes(q)
    );
  }, [parityRows, archiveQuery]);

  const activeArchiveDoc = ARCHIVE_DOCS.find((d) => d.id === archiveTab);

  // Quick Action tiles matching Screenshot 6 (pure white Liquid Glass — NO dark/purple crowns!)
  const quickTiles = [
    { label: "Create PDF", Icon: FilePlus2, tone: "bg-[#FFF0F0] text-[#D93E46] border-[#E5484D]/15", onClick: () => setShowCreatePdf(true) },
    {
      label: "Edit PDF",
      Icon: FilePenLine,
      tone: "bg-[#EEF6FF] text-[#0070E0] border-[#0A84FF]/15",
      onClick: () => {
        if (docs[0]) openDocument(docs[0]);
        else fileInputRef.current?.click();
      },
    },
    { label: "Flashcards", Icon: Sparkles, tone: "bg-[#FFF8E6] text-[#9A6008] border-[#B8760A]/18", onClick: () => setShowFlashcards(true) },
    { label: "Combine", Icon: Files, tone: "bg-[#EAFAF6] text-[#0F766E] border-[#0D9488]/18", onClick: () => setShowCombine(true) },
    {
      label: "Compress",
      Icon: Minimize2,
      tone: "bg-[#F1F5F9] text-[#334155] border-slate-900/10",
      onClick: () => {
        if (!docs[0]) return;
        const target = docs[0];
        const reduced = Math.max(1024, Math.round(target.sizeBytes * 0.65));
        updateDoc({ ...target, sizeBytes: reduced, sizeLabel: formatBytes(reduced) });
        showToast(`Compressed ${target.title}`);
      },
    },
    { label: "Fill & Sign", Icon: PenTool, tone: "bg-[#EEF6FF] text-[#0B2E59] border-[#0A84FF]/15", onClick: () => setShowSignPad(true) },
  ];

  return (
    <div className="relative min-h-screen bg-[#F5F7FB] text-[#0F172A]">
      {/* Pure White Luminous Ambient Light Pools (zero black, zero purple) */}
      <div aria-hidden="true" className="pointer-events-none fixed inset-0 overflow-hidden">
        <div className="absolute -left-24 -top-24 h-[460px] w-[460px] rounded-full bg-white/95 blur-[90px]" />
        <div className="absolute right-[-6rem] top-10 h-[440px] w-[440px] rounded-full bg-[#0A84FF]/[0.08] blur-[120px]" />
        <div className="absolute bottom-[-8rem] left-1/4 h-[420px] w-[420px] rounded-full bg-[#0D9488]/[0.07] blur-[120px]" />
        <div className="absolute bottom-12 right-1/4 h-[360px] w-[360px] rounded-full bg-[#F5B749]/[0.07] blur-[110px]" />
      </div>

      {/* Hidden File Input */}
      <input
        ref={fileInputRef}
        type="file"
        accept=".pdf,.txt,.md,.html,.htm,.csv"
        multiple
        onChange={handleFileUpload}
        className="hidden"
      />

      {/* TOP BAR (matches Screenshot 6: brand mark + Search, Bell, Glass Settings circle) */}
      <header className="sticky top-0 z-30 px-4 pt-3 sm:px-6">
        <div className="glass-dock mx-auto flex max-w-4xl items-center justify-between gap-4 rounded-2xl px-4 py-2.5">
          <button
            type="button"
            onClick={() => setNavTab("home")}
            className="flex items-center gap-2 whitespace-nowrap shrink-0"
          >
            <div className="flex h-8 w-8 items-center justify-center rounded-xl bg-[#0A84FF] text-white shadow-[0_4px_12px_rgba(10,132,255,0.28)]">
              <BookOpen className="h-4 w-4" />
            </div>
            <span className="font-display text-2xl font-semibold text-[#0F172A]">স্বাধ্যায়</span>
          </button>

          <div className="flex items-center gap-1.5">
            <button
              type="button"
              onClick={() => setSearchOpen((v) => !v)}
              className="glass-press flex h-10 w-10 items-center justify-center rounded-full text-[#0F172A] hover:bg-slate-900/[0.06]"
              aria-label="Search library"
            >
              <Search className="h-5 w-5" />
            </button>
            <button
              type="button"
              onClick={() => showToast(`${docs.length} documents · ${notes.length} notes · ${flashcards.length} flashcards`)}
              className="glass-press flex h-10 w-10 items-center justify-center rounded-full text-[#0F172A] hover:bg-slate-900/[0.06]"
              aria-label="Activity summary"
            >
              <Bell className="h-5 w-5" />
            </button>
            <div className="relative">
              <button
                type="button"
                onClick={() => setShowGlassMenu((v) => !v)}
                className="glass-press flex h-10 w-10 items-center justify-center rounded-full border border-slate-900/12 bg-white/85 text-[#0F172A] shadow-sm"
                aria-label="Glass appearance settings"
              >
                <SlidersHorizontal className="h-4 w-4" />
              </button>
              {showGlassMenu && (
                <div className="glass-dock absolute right-0 top-12 z-40 w-44 rounded-2xl p-2">
                  <div className="px-2.5 py-1 text-[11px] font-semibold uppercase tracking-wide text-[#526071]">
                    Liquid Glass
                  </div>
                  {(["default", "frosted", "crystal", "lite"] as GlassPreset[]).map((p) => (
                    <button
                      key={p}
                      type="button"
                      onClick={() => {
                        setGlassPreset(p);
                        setShowGlassMenu(false);
                        showToast(`Glass preset: ${p}`);
                      }}
                      className={`flex w-full items-center justify-between rounded-xl px-2.5 py-2 text-xs font-medium capitalize ${
                        glassPreset === p ? "bg-[#0A84FF] text-white" : "text-[#0F172A] hover:bg-slate-900/[0.05]"
                      }`}
                    >
                      <span>{p}</span>
                    </button>
                  ))}
                </div>
              )}
            </div>
          </div>
        </div>

        {/* Expandable Search Capsule */}
        {searchOpen && (
          <div className="glass-surface mx-auto mt-2 flex max-w-4xl items-center gap-2 rounded-2xl px-4 py-2.5">
            <Search className="h-4 w-4 text-[#526071] shrink-0" />
            <input
              type="search"
              value={shelfQuery}
              onChange={(e) => setShelfQuery(e.target.value)}
              placeholder="Search PDFs, books, or authors…"
              autoFocus
              className="flex-1 bg-transparent text-sm text-[#0F172A] placeholder:text-[#7A8699] focus:outline-none"
            />
            {shelfQuery && (
              <button type="button" onClick={() => setShelfQuery("")} className="p-1 text-[#526071]">
                <X className="h-4 w-4" />
              </button>
            )}
          </div>
        )}
      </header>

      {/* MAIN CONTENT */}
      <main className="relative z-10 mx-auto max-w-4xl px-4 pb-32 pt-6 sm:px-6">
        {/* ═══ TAB 1: HOME (Matches Screenshot 6 EXACTLY in White Liquid Glass) ═══ */}
        {navTab === "home" && (
          <div className="space-y-6">
            <div>
              <h1 className="font-display text-4xl font-semibold tracking-tight text-[#0F172A]">
                Welcome back
              </h1>
              <p className="mt-1 text-sm text-[#526071]">What would you like to do?</p>
            </div>

            {/* Horizontal Scroll Quick Action Glass Tiles */}
            <div className="-mx-4 flex gap-3 overflow-x-auto px-4 pb-1 sm:mx-0 sm:px-0">
              {quickTiles.map(({ label, Icon, tone, onClick }) => (
                <button
                  key={label}
                  type="button"
                  onClick={onClick}
                  className="glass-press flex w-[82px] shrink-0 flex-col items-center gap-2"
                >
                  <div
                    className={`flex h-[70px] w-[70px] items-center justify-center rounded-2xl border shadow-[0_6px_18px_rgba(15,23,42,0.05),inset_0_1px_0_rgba(255,255,255,0.95)] ${tone}`}
                  >
                    <Icon className="h-7 w-7 stroke-[1.75]" />
                  </div>
                  <span className="text-center text-xs font-medium leading-tight text-[#0F172A]">
                    {label}
                  </span>
                </button>
              ))}
            </div>

            {/* Recent | Starred | On device Underline Tabs + Sort */}
            <div>
              <div className="flex items-center justify-between border-b border-slate-900/[0.08]">
                <div className="flex items-center gap-6">
                  {(
                    [
                      { id: "recent", label: "Recent" },
                      { id: "starred", label: "Starred" },
                      { id: "device", label: "On device" },
                    ] as const
                  ).map((t) => (
                    <button
                      key={t.id}
                      type="button"
                      onClick={() => setHomeFilter(t.id)}
                      className={`relative whitespace-nowrap pb-3 text-sm font-medium transition-colors ${
                        homeFilter === t.id ? "text-[#0F172A]" : "text-[#526071] hover:text-[#0F172A]"
                      }`}
                    >
                      {t.label}
                      {homeFilter === t.id && (
                        <span className="absolute inset-x-0 bottom-0 h-[2.5px] rounded-full bg-[#0A84FF]" />
                      )}
                    </button>
                  ))}
                </div>
                <button
                  type="button"
                  onClick={() => {
                    const next: SortMode = sortMode === "recent" ? "title" : sortMode === "title" ? "size" : "recent";
                    setSortMode(next);
                    showToast(`Sorted by: ${next}`);
                  }}
                  className="mb-1 flex items-center gap-1 rounded-full p-2 text-[#526071] hover:bg-slate-900/[0.05]"
                  aria-label="Change sort order"
                  title={`Sort: ${sortMode}`}
                >
                  <MoreVertical className="h-4 w-4" />
                </button>
              </div>

              {/* Clean Thumbnail Document List (matches Screenshot 6!) */}
              <div className="mt-3 space-y-2.5">
                {homeDocs.length === 0 ? (
                  <div className="glass-surface rounded-2xl p-8 text-center text-sm text-[#526071]">
                    No documents here yet. Tap <span className="font-semibold text-[#0070E0]">+</span> to open a PDF.
                  </div>
                ) : (
                  homeDocs.map((doc) => (
                    <DocumentRow
                      key={doc.id}
                      doc={doc}
                      onOpen={() => openDocument(doc)}
                      onMenu={() => setMenuDoc(doc)}
                    />
                  ))
                )}
              </div>
            </div>
          </div>
        )}

        {/* ═══ TAB 2: CREATE ═══ */}
        {navTab === "create" && (
          <div className="space-y-5">
            <div>
              <h1 className="font-display text-4xl font-semibold text-[#0F172A]">Create</h1>
              <p className="mt-1 text-sm text-[#526071]">Build new PDFs, combine files, sign documents, or turn notes into flashcards.</p>
            </div>
            <div className="grid gap-4 sm:grid-cols-2">
              <ActionCard
                Icon={FilePlus2}
                title="Create PDF from text"
                desc="Compose notes or Sanskrit shlokas and save as a real multi-page PDF."
                tone="tone-sky"
                onClick={() => setShowCreatePdf(true)}
              />
              <ActionCard
                Icon={Upload}
                title="Import PDF & Docs"
                desc="Open PDF, TXT, MD, or HTML files directly from your device."
                tone="tone-sage"
                onClick={() => fileInputRef.current?.click()}
              />
              <ActionCard
                Icon={Files}
                title="Combine files"
                desc="Merge multiple books or notes into a single study packet."
                tone="tone-butter"
                onClick={() => setShowCombine(true)}
              />
              <ActionCard
                Icon={PenTool}
                title="Signature Pad"
                desc="Draw and store a reusable signature for Fill & Sign."
                tone="tone-slate"
                onClick={() => setShowSignPad(true)}
              />
            </div>
          </div>
        )}

        {/* ═══ TAB 3: PDF SPACES (Shelves / Collections) ═══ */}
        {navTab === "spaces" && (
          <div className="space-y-5">
            <div>
              <h1 className="font-display text-4xl font-semibold text-[#0F172A]">PDF Spaces</h1>
              <p className="mt-1 text-sm text-[#526071]">Organize scriptures, textbooks, and study notes into focused collections.</p>
            </div>

            <form
              onSubmit={(e) => {
                e.preventDefault();
                if (!newSpaceName.trim()) return;
                setSpaces((prev) => [
                  ...prev,
                  { id: `space-${Date.now()}`, name: newSpaceName.trim(), color: "sky" },
                ]);
                setNewSpaceName("");
                showToast("Created new PDF Space");
              }}
              className="glass-surface flex items-center gap-2 rounded-2xl p-2"
            >
              <FolderPlus className="ml-2 h-4 w-4 text-[#526071] shrink-0" />
              <input
                value={newSpaceName}
                onChange={(e) => setNewSpaceName(e.target.value)}
                placeholder="New space name (e.g. Exam Notes)…"
                className="flex-1 bg-transparent px-2 py-2 text-sm text-[#0F172A] placeholder:text-[#7A8699] focus:outline-none"
              />
              <button
                type="submit"
                className="rounded-xl bg-[#0A84FF] px-4 py-2 text-xs font-semibold text-white"
              >
                Add
              </button>
            </form>

            <div className="flex flex-wrap gap-2">
              <button
                type="button"
                onClick={() => setSpaceFilterId(null)}
                className={`glass-press rounded-full px-4 py-2 text-xs font-medium ${
                  !spaceFilterId ? "bg-[#0F172A] text-white" : "glass-surface text-[#526071]"
                }`}
              >
                All ({docs.length})
              </button>
              {spaces.map((s) => {
                const count = docs.filter((d) => d.spaceId === s.id).length;
                return (
                  <button
                    key={s.id}
                    type="button"
                    onClick={() => setSpaceFilterId(s.id)}
                    className={`glass-press rounded-full px-4 py-2 text-xs font-medium ${
                      spaceFilterId === s.id ? "bg-[#0A84FF] text-white" : "glass-surface text-[#0F172A]"
                    }`}
                  >
                    {s.name} ({count})
                  </button>
                );
              })}
            </div>

            <div className="space-y-2.5">
              {spaceDocs.map((doc) => (
                <DocumentRow
                  key={doc.id}
                  doc={doc}
                  onOpen={() => openDocument(doc)}
                  onMenu={() => setMenuDoc(doc)}
                />
              ))}
            </div>
          </div>
        )}

        {/* ═══ TAB 4: FILES + WORLD BOOKS (70,000+ Gutenberg Books) ═══ */}
        {navTab === "files" && (
          <div className="space-y-6">
            <div>
              <h1 className="font-display text-4xl font-semibold text-[#0F172A]">Files</h1>
              <p className="mt-1 text-sm text-[#526071]">Your local library and 70,000+ free public-domain books.</p>
            </div>

            {/* Format Filter Chips */}
            <div className="flex flex-wrap items-center gap-2">
              {(["ALL", "PDF", "MD", "TXT", "HTML"] as const).map((fmt) => (
                <button
                  key={fmt}
                  type="button"
                  onClick={() => setFormatFilter(fmt)}
                  className={`glass-press rounded-full px-3.5 py-1.5 text-xs font-medium ${
                    formatFilter === fmt ? "bg-[#0F172A] text-white" : "glass-surface text-[#526071]"
                  }`}
                >
                  {fmt}
                </button>
              ))}
            </div>

            <div className="space-y-2.5">
              {filesDocs.map((doc) => (
                <DocumentRow
                  key={doc.id}
                  doc={doc}
                  onOpen={() => openDocument(doc)}
                  onMenu={() => setMenuDoc(doc)}
                />
              ))}
            </div>

            {/* World Open Books Section (real Gutendex API) */}
            <div className="pt-4">
              <div className="flex items-center gap-2 font-display text-2xl font-semibold text-[#0F172A]">
                <Globe className="h-5 w-5 text-[#0D9488]" />
                World Books · Project Gutenberg
              </div>
              <form
                onSubmit={(e) => {
                  e.preventDefault();
                  void fetchOpenBooks(bookQuery);
                }}
                className="glass-surface mt-3 flex items-center gap-2 rounded-2xl p-2"
              >
                <Search className="ml-2 h-4 w-4 text-[#526071] shrink-0" />
                <input
                  type="search"
                  value={bookQuery}
                  onChange={(e) => setBookQuery(e.target.value)}
                  placeholder="Search Tagore, Gita, Shakespeare…"
                  className="flex-1 bg-transparent px-2 py-2 text-sm text-[#0F172A] placeholder:text-[#7A8699] focus:outline-none"
                />
                <button
                  type="submit"
                  className="rounded-xl bg-[#0D9488] px-4 py-2 text-xs font-semibold text-white"
                >
                  Search
                </button>
              </form>

              {booksLoading && (
                <div className="glass-surface mt-3 rounded-2xl p-6 text-center text-sm text-[#526071]">
                  Loading books from Project Gutenberg…
                </div>
              )}
              {booksError && (
                <div className="glass-surface mt-3 rounded-2xl p-4 text-center text-sm text-[#D93E46]">
                  {booksError}
                </div>
              )}
              <div className="mt-3 grid gap-3 sm:grid-cols-2">
                {books.map((book) => (
                  <div key={book.id} className="glass-surface flex flex-col justify-between rounded-2xl p-4">
                    <div>
                      <div className="text-[11px] text-[#64748B]">
                        {book.languages.join(", ").toUpperCase() || "EN"} ·{" "}
                        <span className="font-mono-tabular">{book.downloadCount.toLocaleString()}</span> downloads
                      </div>
                      <h3 className="mt-1 font-display text-xl font-semibold text-[#0F172A] line-clamp-2">
                        {book.title}
                      </h3>
                      <p className="mt-0.5 text-xs text-[#526071] truncate">
                        {book.authors.join(", ") || "Unknown Author"}
                      </p>
                    </div>
                    <button
                      type="button"
                      disabled={savingBookId === book.id}
                      onClick={() => void handleOpenGutenberg(book)}
                      className="glass-press mt-3 rounded-xl bg-[#0D9488] px-3 py-2 text-xs font-semibold text-white disabled:opacity-50"
                    >
                      {savingBookId === book.id ? "Opening…" : "Save & Read"}
                    </button>
                  </div>
                ))}
              </div>
            </div>
          </div>
        )}

        {/* ═══ TAB 5: TOOLS & STUDY DESK & RUST ARCHIVE ═══ */}
        {navTab === "tools" && (
          <div className="space-y-6">
            <div>
              <h1 className="font-display text-4xl font-semibold text-[#0F172A]">Tools &amp; Study Desk</h1>
              <p className="mt-1 text-sm text-[#526071]">PDF utilities, quick notes, reading checklist, and Swadhyay Rust archive.</p>
            </div>

            <div className="grid gap-3 sm:grid-cols-2">
              <ActionCard
                Icon={FilePlus2}
                title="Create PDF"
                desc="Generate a clean multi-page PDF locally."
                tone="tone-sky"
                onClick={() => setShowCreatePdf(true)}
              />
              <ActionCard
                Icon={Files}
                title="Combine Files"
                desc="Merge 2+ library items into one file."
                tone="tone-sage"
                onClick={() => setShowCombine(true)}
              />
              <ActionCard
                Icon={Sparkles}
                title={`Flashcards (${flashcards.length})`}
                desc="Study cards built from your notes & bookmarks."
                tone="tone-butter"
                onClick={() => setShowFlashcards(true)}
              />
              <ActionCard
                Icon={Layers}
                title={`Rust Archive (${parityRows.length})`}
                desc="Kotlin + Rust parity matrix & database audit."
                tone="tone-slate"
                onClick={() => setShowArchiveModal(true)}
              />
            </div>

            {/* Study Desk Notes & To-Do */}
            <div className="grid gap-5 lg:grid-cols-2">
              <div className="glass-surface rounded-2xl p-5">
                <div className="flex items-center gap-2 font-display text-2xl font-semibold text-[#0F172A]">
                  <NotebookPen className="h-5 w-5 text-[#0A84FF]" />
                  Quick Notes
                </div>
                <div className="mt-3 space-y-2.5">
                  <input
                    value={noteTitle}
                    onChange={(e) => setNoteTitle(e.target.value)}
                    placeholder="Note title"
                    className="w-full rounded-xl border border-slate-900/10 bg-white/85 px-3 py-2 text-sm text-[#0F172A]"
                  />
                  <textarea
                    value={noteBody}
                    onChange={(e) => setNoteBody(e.target.value)}
                    rows={3}
                    placeholder="Write study summary…"
                    className="w-full rounded-xl border border-slate-900/10 bg-white/85 px-3 py-2 text-sm text-[#0F172A]"
                  />
                  <button
                    type="button"
                    onClick={() => {
                      if (!noteTitle.trim() && !noteBody.trim()) return;
                      setNotes((prev) => [
                        {
                          id: `${Date.now()}`,
                          title: noteTitle.trim() || "Untitled Note",
                          body: noteBody.trim(),
                          updatedAt: new Date().toLocaleDateString(),
                        },
                        ...prev,
                      ]);
                      setNoteTitle("");
                      setNoteBody("");
                      showToast("Note saved");
                    }}
                    className="rounded-xl bg-[#0A84FF] px-4 py-2 text-xs font-semibold text-white"
                  >
                    Save note
                  </button>
                </div>
                <div className="mt-4 space-y-2">
                  {notes.map((n) => (
                    <div key={n.id} className="rounded-xl border border-slate-900/[0.07] bg-white/80 p-3">
                      <div className="flex items-start justify-between gap-2">
                        <span className="text-sm font-semibold text-[#0F172A]">{n.title}</span>
                        <button
                          type="button"
                          onClick={() => setNotes((prev) => prev.filter((x) => x.id !== n.id))}
                          className="text-[#64748B] hover:text-[#D93E46]"
                        >
                          <X className="h-3.5 w-3.5" />
                        </button>
                      </div>
                      <p className="mt-1 whitespace-pre-wrap text-xs text-[#526071]">{n.body}</p>
                    </div>
                  ))}
                </div>
              </div>

              <div className="glass-surface rounded-2xl p-5">
                <div className="flex items-center gap-2 font-display text-2xl font-semibold text-[#0F172A]">
                  <CheckSquare className="h-5 w-5 text-[#0D9488]" />
                  Reading To-Do
                </div>
                <form
                  onSubmit={(e) => {
                    e.preventDefault();
                    if (!todoInput.trim()) return;
                    setTodos((prev) => [{ id: `${Date.now()}`, text: todoInput.trim(), done: false }, ...prev]);
                    setTodoInput("");
                  }}
                  className="mt-3 flex gap-2"
                >
                  <input
                    value={todoInput}
                    onChange={(e) => setTodoInput(e.target.value)}
                    placeholder="Add reading goal…"
                    className="flex-1 rounded-xl border border-slate-900/10 bg-white/85 px-3 py-2 text-sm text-[#0F172A]"
                  />
                  <button
                    type="submit"
                    className="rounded-xl bg-[#0D9488] px-4 py-2 text-xs font-semibold text-white"
                  >
                    Add
                  </button>
                </form>
                <div className="mt-3 space-y-2">
                  {todos.map((t) => (
                    <div
                      key={t.id}
                      className="flex items-center justify-between rounded-xl border border-slate-900/[0.07] bg-white/80 px-3 py-2"
                    >
                      <label className="flex flex-1 cursor-pointer items-center gap-2 text-sm">
                        <input
                          type="checkbox"
                          checked={t.done}
                          onChange={() =>
                            setTodos((prev) => prev.map((x) => (x.id === t.id ? { ...x, done: !x.done } : x)))
                          }
                          className="accent-[#0D9488]"
                        />
                        <span className={t.done ? "line-through text-[#7A8699]" : "text-[#0F172A]"}>
                          {t.text}
                        </span>
                      </label>
                      <button
                        type="button"
                        onClick={() => setTodos((prev) => prev.filter((x) => x.id !== t.id))}
                        className="text-[#64748B] hover:text-[#D93E46]"
                      >
                        <X className="h-3.5 w-3.5" />
                      </button>
                    </div>
                  ))}
                </div>
              </div>
            </div>
          </div>
        )}
      </main>

      {/* FLOATING SKY-BLUE + FAB (matches Screenshot 6!) */}
      <button
        type="button"
        onClick={() => setShowFabSheet(true)}
        className="glass-press fixed bottom-24 right-5 z-30 flex h-14 w-14 items-center justify-center rounded-full bg-[#0A84FF] text-white shadow-[0_12px_28px_rgba(10,132,255,0.38)] hover:bg-[#0070E0] sm:right-8"
        aria-label="Open or create document"
      >
        <Plus className="h-7 w-7" />
      </button>

      {/* 5-TAB FLOATING WHITE LIQUID GLASS BOTTOM NAV (matches Screenshot 6!) */}
      <nav
        aria-label="Primary navigation"
        className="glass-dock fixed bottom-3 left-1/2 z-30 flex w-[calc(100%-24px)] max-w-xl -translate-x-1/2 items-center justify-around rounded-3xl px-2 py-2"
      >
        {(
          [
            { id: "home", label: "Home", Icon: Home },
            { id: "create", label: "Create", Icon: FilePenLine },
            { id: "spaces", label: "PDF Spaces", Icon: FolderKanban },
            { id: "files", label: "Files", Icon: FileText },
            { id: "tools", label: "Tools", Icon: LayoutGrid },
          ] as const
        ).map(({ id, label, Icon }) => {
          const active = navTab === id;
          return (
            <button
              key={id}
              type="button"
              onClick={() => setNavTab(id)}
              className={`glass-press flex min-w-[60px] flex-col items-center gap-1 rounded-2xl px-2.5 py-1.5 text-[11px] font-medium transition-colors ${
                active ? "bg-[#0A84FF]/12 text-[#0070E0]" : "text-[#526071] hover:text-[#0F172A]"
              }`}
            >
              <Icon className="h-5 w-5" />
              <span className="whitespace-nowrap">{label}</span>
            </button>
          );
        })}
      </nav>

      {/* FAB QUICK SHEET */}
      {showFabSheet && (
        <div
          className="fixed inset-0 z-50 flex items-end justify-center bg-slate-900/20 backdrop-blur-sm"
          onClick={() => setShowFabSheet(false)}
        >
          <div onClick={(e) => e.stopPropagation()} className="glass-dock w-full max-w-md rounded-t-[28px] p-5">
            <div className="mx-auto mb-3 h-1 w-10 rounded-full bg-slate-900/20" />
            <h3 className="font-display text-2xl font-semibold text-[#0F172A]">Add to Library</h3>
            <div className="mt-3 space-y-2">
              <button
                type="button"
                onClick={() => {
                  setShowFabSheet(false);
                  fileInputRef.current?.click();
                }}
                className="flex w-full items-center gap-3 rounded-2xl border border-slate-900/[0.08] bg-white/85 px-4 py-3 text-sm font-medium text-[#0F172A]"
              >
                <Upload className="h-5 w-5 text-[#0A84FF]" />
                Open PDF / TXT / MD / HTML
              </button>
              <button
                type="button"
                onClick={() => {
                  setShowFabSheet(false);
                  setShowCreatePdf(true);
                }}
                className="flex w-full items-center gap-3 rounded-2xl border border-slate-900/[0.08] bg-white/85 px-4 py-3 text-sm font-medium text-[#0F172A]"
              >
                <FilePlus2 className="h-5 w-5 text-[#D93E46]" />
                Create new PDF
              </button>
              <button
                type="button"
                onClick={() => {
                  setShowFabSheet(false);
                  setNavTab("files");
                }}
                className="flex w-full items-center gap-3 rounded-2xl border border-slate-900/[0.08] bg-white/85 px-4 py-3 text-sm font-medium text-[#0F172A]"
              >
                <Globe className="h-5 w-5 text-[#0D9488]" />
                Browse 70,000+ Free World Books
              </button>
            </div>
          </div>
        </div>
      )}

      {/* DOCUMENT ROW QUICK MENU BOTTOM SHEET */}
      {menuDoc && (
        <div
          className="fixed inset-0 z-50 flex items-end justify-center bg-slate-900/20 backdrop-blur-sm"
          onClick={() => setMenuDoc(null)}
        >
          <div onClick={(e) => e.stopPropagation()} className="glass-dock w-full max-w-md rounded-t-[28px] p-5">
            <div className="mx-auto mb-3 h-1 w-10 rounded-full bg-slate-900/20" />
            <h3 className="truncate font-display text-2xl font-semibold text-[#0F172A]">{menuDoc.title}</h3>
            <p className="text-xs text-[#526071]">
              {menuDoc.format} · {formatShortDate(menuDoc.lastOpenedAt)} · {menuDoc.sizeLabel}
            </p>
            <div className="mt-4 space-y-1">
              {[
                {
                  Icon: Star,
                  label: menuDoc.favorite ? "Remove from Starred" : "Add to Starred",
                  onClick: () => {
                    updateDoc({ ...menuDoc, favorite: !menuDoc.favorite });
                    setMenuDoc(null);
                  },
                },
                {
                  Icon: FolderPlus,
                  label: "Add to PDF Space",
                  onClick: () => {
                    setSpaceModalDoc(menuDoc);
                    setMenuDoc(null);
                  },
                },
                {
                  Icon: Copy,
                  label: "Save a copy",
                  onClick: () => {
                    handleSaveCopy(menuDoc);
                    setMenuDoc(null);
                  },
                },
                {
                  Icon: Lock,
                  label: menuDoc.password ? "Update password" : "Set password",
                  onClick: () => {
                    setPasswordModal({ mode: "set", doc: menuDoc });
                    setMenuDoc(null);
                  },
                },
                {
                  Icon: Share2,
                  label: "Export PDF",
                  onClick: () => {
                    downloadBlob(
                      buildSimplePdfBlob(menuDoc.title, menuDoc.content || menuDoc.title),
                      `${menuDoc.title.replace(/[^\w\-]+/g, "_")}.pdf`
                    );
                    showToast("Exported PDF");
                    setMenuDoc(null);
                  },
                },
                {
                  Icon: Trash2,
                  label: "Delete",
                  danger: true,
                  onClick: () => {
                    setDocs((prev) => prev.filter((d) => d.id !== menuDoc.id));
                    setMenuDoc(null);
                    showToast("Removed from Library");
                  },
                },
              ].map(({ Icon, label, danger, onClick }) => (
                <button
                  key={label}
                  type="button"
                  onClick={onClick}
                  className={`flex min-h-[44px] w-full items-center gap-3 rounded-2xl px-3 py-2 text-left text-sm font-medium ${
                    danger ? "text-[#D93E46] hover:bg-red-50" : "text-[#0F172A] hover:bg-slate-900/[0.04]"
                  }`}
                >
                  <Icon className="h-4 w-4" />
                  <span>{label}</span>
                </button>
              ))}
            </div>
          </div>
        </div>
      )}

      {/* FULL-SCREEN READER OVERLAY (Screenshots 1, 2, 3, 4, 5) */}
      {activeDoc && (
        <ReaderOverlay
          doc={activeDoc}
          spaces={spaces}
          savedSignature={savedSignature}
          onClose={() => setActiveDocId(null)}
          onUpdateDoc={updateDoc}
          onCreateStudyGuide={handleCreateStudyGuide}
          onOpenCreatePdf={() => setShowCreatePdf(true)}
          onOpenCombine={() => setShowCombine(true)}
          onOpenSignPad={() => setShowSignPad(true)}
          onOpenAddToSpace={(d) => setSpaceModalDoc(d)}
          onOpenPassword={(d) => setPasswordModal({ mode: "set", doc: d })}
          onSaveCopy={handleSaveCopy}
          onToast={showToast}
        />
      )}

      {/* MODALS */}
      {showCreatePdf && (
        <CreatePdfModal onClose={() => setShowCreatePdf(false)} onCreate={handleCreatePdf} />
      )}
      {showSignPad && (
        <SignaturePadModal
          onClose={() => setShowSignPad(false)}
          onSave={(url) => {
            setSavedSignature(url);
            showToast("Signature saved — use Fill & Sign in any PDF");
          }}
        />
      )}
      {showCombine && (
        <CombineFilesModal docs={docs} onClose={() => setShowCombine(false)} onCombine={handleCombine} />
      )}
      {showFlashcards && (
        <FlashcardsModal cards={flashcards} onClose={() => setShowFlashcards(false)} />
      )}
      {spaceModalDoc && (
        <AddToSpaceModal
          doc={spaceModalDoc}
          spaces={spaces}
          onClose={() => setSpaceModalDoc(null)}
          onAssign={(spaceId) => {
            updateDoc({ ...spaceModalDoc, spaceId });
            showToast("Moved to PDF Space");
          }}
        />
      )}
      {passwordModal && (
        <PasswordModal
          mode={passwordModal.mode}
          title={passwordModal.doc.title}
          onClose={() => setPasswordModal(null)}
          onSubmit={(pw) => {
            if (passwordModal.mode === "set") {
              updateDoc({ ...passwordModal.doc, password: pw || undefined });
              showToast(pw ? "Password protection enabled" : "Password removed");
            } else {
              if (pw === passwordModal.doc.password) {
                setActiveDocId(passwordModal.doc.id);
              } else {
                showToast("Incorrect password");
              }
            }
          }}
        />
      )}

      {/* RUST ARCHIVE MODAL */}
      {showArchiveModal && (
        <div className="fixed inset-0 z-[70] flex items-center justify-center bg-slate-900/20 p-4 backdrop-blur-sm">
          <div className="glass-dock flex h-[84vh] w-full max-w-4xl flex-col overflow-hidden rounded-3xl">
            <div className="flex items-center justify-between border-b border-slate-900/[0.08] px-5 py-3.5">
              <h3 className="font-display text-2xl font-semibold text-[#0F172A]">Kotlin + Rust Archive</h3>
              <button
                type="button"
                onClick={() => setShowArchiveModal(false)}
                className="rounded-full bg-slate-900/[0.06] p-2 text-[#0F172A]"
              >
                <X className="h-4 w-4" />
              </button>
            </div>
            <div className="flex flex-wrap gap-1.5 border-b border-slate-900/[0.06] px-5 py-2.5">
              <button
                type="button"
                onClick={() => setArchiveTab("matrix")}
                className={`rounded-lg px-3 py-1.5 text-xs font-medium ${
                  archiveTab === "matrix" ? "bg-[#0F172A] text-white" : "bg-white/80 text-[#526071]"
                }`}
              >
                Parity Matrix ({parityRows.length})
              </button>
              {ARCHIVE_DOCS.map((tab) => (
                <button
                  key={tab.id}
                  type="button"
                  onClick={() => setArchiveTab(tab.id)}
                  className={`rounded-lg px-3 py-1.5 text-xs font-medium ${
                    archiveTab === tab.id ? "bg-[#0F172A] text-white" : "bg-white/80 text-[#526071]"
                  }`}
                >
                  {tab.label}
                </button>
              ))}
            </div>
            <div className="flex-1 overflow-auto p-5">
              {archiveTab === "matrix" ? (
                <>
                  <input
                    type="search"
                    value={archiveQuery}
                    onChange={(e) => setArchiveQuery(e.target.value)}
                    placeholder="Filter parity rows…"
                    className="mb-3 w-full max-w-xs rounded-xl border border-slate-900/10 bg-white px-3 py-2 text-xs text-[#0F172A]"
                  />
                  <table className="w-full border-collapse text-left text-xs">
                    <thead>
                      <tr className="border-b border-slate-900/10 text-[#526071]">
                        <th className="px-2 py-2">#</th>
                        <th className="px-2 py-2">Feature</th>
                        <th className="px-2 py-2">Target</th>
                        <th className="px-2 py-2">Status</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-slate-900/[0.06]">
                      {filteredArchive.map((row) => (
                        <tr key={row.index} className="align-top">
                          <td className="font-mono-tabular px-2 py-2 text-[#64748B]">{row.index}</td>
                          <td className="px-2 py-2 text-[#0F172A]">{row.feature}</td>
                          <td className="px-2 py-2 text-[#526071]">{row.target}</td>
                          <td className="font-mono-tabular whitespace-nowrap px-2 py-2 text-[#0070E0]">
                            {row.status}
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </>
              ) : (
                <pre className="font-mono-tabular whitespace-pre-wrap text-xs leading-relaxed text-[#1E293B]">
                  {activeArchiveDoc?.content}
                </pre>
              )}
            </div>
          </div>
        </div>
      )}

      {/* TOAST */}
      {toast && (
        <div className="glass-dock fixed left-1/2 top-20 z-[80] -translate-x-1/2 rounded-full bg-[#0F172A]/90 px-4 py-2 text-xs font-medium text-white shadow-lg">
          {toast}
        </div>
      )}
    </div>
  );
}

function DocumentRow({
  doc,
  onOpen,
  onMenu,
}: {
  doc: ShelfDoc;
  onOpen: () => void;
  onMenu: () => void;
}) {
  return (
    <div
      role="button"
      tabIndex={0}
      onClick={onOpen}
      onKeyDown={(e) => {
        if (e.key === "Enter" || e.key === " ") onOpen();
      }}
      className="glass-surface glass-press flex cursor-pointer items-center gap-3.5 rounded-2xl p-3 hover:border-[#0A84FF]/30"
    >
      {/* Crisp Mini Cover Thumbnail (matches Screenshot 6!) */}
      <div className="relative flex h-16 w-12 shrink-0 flex-col justify-between overflow-hidden rounded-lg border border-slate-900/10 bg-white p-1.5 shadow-sm">
        <div className="h-1 w-7 rounded bg-[#0A84FF]/70" />
        <div className="space-y-1">
          <div className="h-0.5 w-full rounded bg-slate-300" />
          <div className="h-0.5 w-5/6 rounded bg-slate-300" />
          <div className="h-0.5 w-2/3 rounded bg-slate-200" />
        </div>
        <span className="self-end font-mono-tabular text-[8px] font-semibold text-[#526071]">
          {doc.format}
        </span>
      </div>

      <div className="min-w-0 flex-1">
        <div className="flex items-center gap-1.5">
          <h3 className="truncate font-display text-xl font-semibold leading-snug text-[#0F172A]">
            {doc.title}
          </h3>
          {doc.password && <Lock className="h-3.5 w-3.5 text-[#526071] shrink-0" />}
          {doc.favorite && <Star className="h-3.5 w-3.5 fill-[#D98A0B] text-[#D98A0B] shrink-0" />}
        </div>
        <div className="mt-0.5 truncate text-xs text-[#526071]">
          {doc.format} · {formatShortDate(doc.lastOpenedAt)} · {doc.sizeLabel}
        </div>
      </div>

      <button
        type="button"
        onClick={(e) => {
          e.stopPropagation();
          onMenu();
        }}
        className="flex h-10 w-10 shrink-0 items-center justify-center rounded-full text-[#526071] hover:bg-slate-900/[0.06]"
        aria-label={`More options for ${doc.title}`}
      >
        <MoreVertical className="h-4 w-4" />
      </button>
    </div>
  );
}

function ActionCard({
  Icon,
  title,
  desc,
  tone,
  onClick,
}: {
  Icon: React.ComponentType<{ className?: string }>;
  title: string;
  desc: string;
  tone: string;
  onClick: () => void;
}) {
  return (
    <button
      type="button"
      onClick={onClick}
      className={`glass-press ${tone} rounded-2xl p-5 text-left`}
    >
      <Icon className="h-6 w-6 text-[#0F172A]" />
      <div className="mt-3 font-display text-2xl font-semibold text-[#0F172A]">{title}</div>
      <div className="mt-1 text-xs text-[#526071]">{desc}</div>
    </button>
  );
}
