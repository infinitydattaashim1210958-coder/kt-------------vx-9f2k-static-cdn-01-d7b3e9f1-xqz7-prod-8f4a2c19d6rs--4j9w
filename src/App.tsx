import React, { useEffect, useMemo, useRef, useState } from "react";
import {
  BookOpen,
  CheckSquare,
  FileText,
  Globe,
  Highlighter,
  Layers,
  NotebookPen,
  Plus,
  Search,
  Trash2,
  Upload,
  X,
} from "lucide-react";
import parityRaw from "../MIGRATION_PARITY_MATRIX.md?raw";
import archRaw from "../RUST_ARCHITECTURE.md?raw";
import dbAuditRaw from "../DATABASE_AUDIT.md?raw";
import testReportRaw from "../BASELINE_TEST_REPORT.md?raw";
import benchmarkRaw from "../PERFORMANCE_BENCHMARK.md?raw";
import migrationReportRaw from "../RUST_MIGRATION_REPORT.md?raw";

type AppSection = "library" | "discover" | "desk" | "archive";
type GlassPreset = "default" | "frosted" | "crystal" | "lite";
type ReadingTheme = "day" | "sepia" | "mist";
type ArchiveTab = "matrix" | "architecture" | "database" | "tests" | "benchmarks" | "report";

interface ShelfDoc {
  id: string;
  title: string;
  author: string;
  format: "PDF" | "TXT" | "MD" | "HTML";
  sizeLabel: string;
  progress: number;
  url?: string;
  content?: string;
  favorite?: boolean;
}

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

const STARTER_DOCS: ShelfDoc[] = [
  {
    id: "starter-gita",
    title: "শ্রীমদ্ভগবদ্গীতা — অধ্যয়ন সারসংক্ষেপ",
    author: "স্বাধ্যায় সংকলন",
    format: "MD",
    sizeLabel: "Sample",
    progress: 35,
    favorite: true,
    content:
      "কর্মণ্যেবাধিকারস্তে মা ফলেষু কদাচন।\nমা কর্মফলহেতুর্ভূর্মা তে সঙ্গোঽস্ত্বকর্মণি॥\n\nঅর্থ: কর্মেই তোমার অধিকার, ফলে কখনো নয়। কর্মফলকে তোমার প্রেরণা কোরো না, আবার অকর্মেও আসক্ত হয়ো না।\n\nArtefact রিডারে আপনি যেকোনো স্থানীয় PDF, TXT, MD বা HTML ফাইল আপলোড করে সরাসরি পড়তে, দাগাতে ও নোট রাখতে পারেন।",
  },
  {
    id: "starter-upanishad",
    title: "ঈশোপনিষদ্ — প্রথম পাঠ",
    author: "বৈদিক সংগ্রহ",
    format: "TXT",
    sizeLabel: "Sample",
    progress: 60,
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

const ARCHIVE_DOCS: Array<{ id: ArchiveTab; label: string; title: string; content: string }> = [
  { id: "architecture", label: "Architecture", title: "Kotlin + Rust Hybrid Architecture", content: archRaw },
  { id: "database", label: "Database Audit", title: "Verified Release v1 Schemas", content: dbAuditRaw },
  { id: "tests", label: "Test Baseline", title: "Repairs & CI Verification", content: testReportRaw },
  { id: "benchmarks", label: "Benchmarks", title: "Performance Protocol", content: benchmarkRaw },
  { id: "report", label: "Migration Report", title: "Final Migration Report", content: migrationReportRaw },
];

export default function App() {
  const [section, setSection] = useState<AppSection>("library");
  const [glassPreset, setGlassPreset] = useState<GlassPreset>(() => {
    const saved = localStorage.getItem("swadhyay_glass_preset") as GlassPreset | null;
    return saved && ["default", "frosted", "crystal", "lite"].includes(saved) ? saved : "default";
  });

  // Library state
  const [docs, setDocs] = useState<ShelfDoc[]>(STARTER_DOCS);
  const [shelfQuery, setShelfQuery] = useState("");
  const [activeDoc, setActiveDoc] = useState<ShelfDoc | null>(null);
  const [readingTheme, setReadingTheme] = useState<ReadingTheme>("day");
  const [annotateMode, setAnnotateMode] = useState(false);
  const [drawColor, setDrawColor] = useState("#F5B749");
  const fileInputRef = useRef<HTMLInputElement | null>(null);
  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const drawingRef = useRef(false);

  // Discover state (real Gutendex API)
  const [bookQuery, setBookQuery] = useState("");
  const [books, setBooks] = useState<OpenBook[]>([]);
  const [booksLoading, setBooksLoading] = useState(false);
  const [booksError, setBooksError] = useState<string | null>(null);
  const [savingBookId, setSavingBookId] = useState<number | null>(null);

  // Study Desk state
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

  // Archive state
  const parityRows = useMemo(() => parseParityMatrix(parityRaw), []);
  const [archiveTab, setArchiveTab] = useState<ArchiveTab>("matrix");
  const [archiveQuery, setArchiveQuery] = useState("");

  useEffect(() => {
    document.documentElement.setAttribute("data-glass", glassPreset);
    localStorage.setItem("swadhyay_glass_preset", glassPreset);
  }, [glassPreset]);

  useEffect(() => {
    localStorage.setItem("swadhyay_desk_notes", JSON.stringify(notes));
  }, [notes]);

  useEffect(() => {
    localStorage.setItem("swadhyay_desk_todos", JSON.stringify(todos));
  }, [todos]);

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
      const parsed: OpenBook[] = (json.results || []).slice(0, 18).map((b: Record<string, unknown>) => {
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
      setBooksError("বিশ্ব গ্রন্থাগার লোড করা যায়নি। ইন্টারনেট সংযোগ পরীক্ষা করুন।");
    } finally {
      setBooksLoading(false);
    }
  };

  useEffect(() => {
    if (section === "discover" && books.length === 0 && !booksLoading) {
      void fetchOpenBooks("");
    }
  }, [section, books.length, booksLoading]);

  const handleFileUpload = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const files = Array.from(e.target.files || []);
    for (const file of files) {
      const ext = file.name.split(".").pop()?.toLowerCase() || "";
      const format: ShelfDoc["format"] =
        ext === "pdf" ? "PDF" : ext === "md" ? "MD" : ext === "html" || ext === "htm" ? "HTML" : "TXT";
      const sizeLabel =
        file.size > 1024 * 1024
          ? `${(file.size / (1024 * 1024)).toFixed(1)} MB`
          : `${Math.max(1, Math.round(file.size / 1024))} KB`;

      if (format === "PDF") {
        const url = URL.createObjectURL(file);
        const doc: ShelfDoc = {
          id: `local-${Date.now()}-${Math.random().toString(36).slice(2, 7)}`,
          title: file.name.replace(/\.[^.]+$/, ""),
          author: "Local PDF",
          format: "PDF",
          sizeLabel,
          progress: 0,
          url,
        };
        setDocs((prev) => [doc, ...prev]);
        setActiveDoc(doc);
      } else {
        const text = await file.text();
        const doc: ShelfDoc = {
          id: `local-${Date.now()}-${Math.random().toString(36).slice(2, 7)}`,
          title: file.name.replace(/\.[^.]+$/, ""),
          author: "Local Document",
          format,
          sizeLabel,
          progress: 0,
          content: text,
        };
        setDocs((prev) => [doc, ...prev]);
        setActiveDoc(doc);
      }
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
      const doc: ShelfDoc = {
        id: `gut-${book.id}`,
        title: book.title,
        author: book.authors.join(", ") || "Public Domain",
        format: book.textUrl ? "TXT" : "HTML",
        sizeLabel: `${Math.max(1, Math.round(text.length / 1024))} KB`,
        progress: 0,
        content: text.slice(0, 120000),
      };
      setDocs((prev) => [doc, ...prev.filter((d) => d.id !== doc.id)]);
      setActiveDoc(doc);
      setSection("library");
    } catch {
      window.open(targetUrl, "_blank", "noopener,noreferrer");
    } finally {
      setSavingBookId(null);
    }
  };

  const filteredDocs = useMemo(() => {
    const q = shelfQuery.trim().toLowerCase();
    if (!q) return docs;
    return docs.filter((d) => d.title.toLowerCase().includes(q) || d.author.toLowerCase().includes(q));
  }, [docs, shelfQuery]);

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

  const getPos = (e: React.PointerEvent<HTMLCanvasElement>) => {
    const rect = e.currentTarget.getBoundingClientRect();
    return { x: e.clientX - rect.left, y: e.clientY - rect.top };
  };

  const startDraw = (e: React.PointerEvent<HTMLCanvasElement>) => {
    if (!annotateMode || !canvasRef.current) return;
    const ctx = canvasRef.current.getContext("2d");
    if (!ctx) return;
    drawingRef.current = true;
    const { x, y } = getPos(e);
    ctx.strokeStyle = drawColor;
    ctx.lineWidth = drawColor === "#F5B749" ? 14 : 3;
    ctx.globalAlpha = drawColor === "#F5B749" ? 0.35 : 0.9;
    ctx.lineCap = "round";
    ctx.beginPath();
    ctx.moveTo(x, y);
  };

  const moveDraw = (e: React.PointerEvent<HTMLCanvasElement>) => {
    if (!drawingRef.current || !annotateMode || !canvasRef.current) return;
    const ctx = canvasRef.current.getContext("2d");
    if (!ctx) return;
    const { x, y } = getPos(e);
    ctx.lineTo(x, y);
    ctx.stroke();
  };

  const endDraw = () => {
    drawingRef.current = false;
  };

  const clearCanvas = () => {
    if (!canvasRef.current) return;
    const ctx = canvasRef.current.getContext("2d");
    if (!ctx) return;
    ctx.clearRect(0, 0, canvasRef.current.width, canvasRef.current.height);
  };

  const readingThemeClasses =
    readingTheme === "day"
      ? "bg-white text-[#111827]"
      : readingTheme === "sepia"
      ? "bg-[#FBF4E4] text-[#3B2E1E]"
      : "bg-[#EEF3F9] text-[#152033]";

  const activeArchiveDoc = ARCHIVE_DOCS.find((d) => d.id === archiveTab);

  return (
    <div className="relative min-h-screen bg-[#F5F7FB] text-[#111827]">
      {/* Pure White Luminous Ambient Light Pools (zero black, zero purple) */}
      <div aria-hidden="true" className="pointer-events-none fixed inset-0 overflow-hidden">
        <div className="absolute -left-28 -top-28 h-[520px] w-[520px] rounded-full bg-white/95 blur-[90px]" />
        <div className="absolute right-[-6rem] top-10 h-[460px] w-[460px] rounded-full bg-[#0A84FF]/[0.08] blur-[120px]" />
        <div className="absolute bottom-[-8rem] left-1/4 h-[460px] w-[460px] rounded-full bg-[#0D9488]/[0.07] blur-[120px]" />
        <div className="absolute bottom-10 right-1/4 h-[380px] w-[380px] rounded-full bg-[#F5B749]/[0.08] blur-[110px]" />
      </div>

      {/* Top Bar: strict 3-zone frosted white glass header */}
      <header className="sticky top-0 z-30 px-4 pt-3 sm:px-6">
        <div className="glass-dock mx-auto flex max-w-6xl items-center justify-between gap-8 rounded-2xl px-5 py-3">
          <a
            href="#library"
            onClick={(e) => {
              e.preventDefault();
              setSection("library");
            }}
            className="font-display text-2xl font-semibold tracking-wide text-[#0F172A] whitespace-nowrap shrink-0"
          >
            স্বাধ্যায় · Artefact
          </a>

          <nav aria-label="Primary sections" className="hidden md:flex items-center gap-6 text-sm text-[#526071]">
            {(
              [
                { id: "library", label: "Digital Library" },
                { id: "discover", label: "World Books" },
                { id: "desk", label: "Study Desk" },
                { id: "archive", label: "Rust Archive" },
              ] as const
            ).map((item) => (
              <button
                key={item.id}
                type="button"
                onClick={() => setSection(item.id)}
                className={`whitespace-nowrap shrink-0 transition-colors hover:text-[#0F172A] ${
                  section === item.id ? "font-medium text-[#0070E0] underline underline-offset-4" : ""
                }`}
              >
                {item.label}
              </button>
            ))}
          </nav>

          <button
            type="button"
            onClick={() => fileInputRef.current?.click()}
            className="glass-press flex min-h-[40px] items-center gap-2 whitespace-nowrap shrink-0 rounded-full bg-[#0A84FF] px-4 py-2 text-xs font-semibold text-white shadow-[0_6px_18px_rgba(10,132,255,0.28)] hover:bg-[#0070E0]"
          >
            <Upload className="h-3.5 w-3.5" />
            Open PDF
          </button>
          <input
            ref={fileInputRef}
            type="file"
            accept=".pdf,.txt,.md,.html,.htm,.csv"
            multiple
            onChange={handleFileUpload}
            className="hidden"
          />
        </div>
      </header>

      <main className="relative z-10 mx-auto max-w-6xl px-4 pb-28 pt-8 sm:px-6">
        {/* Hero & Glass Preset Selector */}
        <section className="flex flex-col gap-5 sm:flex-row sm:items-end sm:justify-between">
          <div>
            <h1 className="max-w-2xl font-display text-4xl font-semibold leading-tight text-[#0F172A] sm:text-5xl text-balance">
              Liquid Glass Scripture &amp; PDF Library
            </h1>
            <p className="mt-2 max-w-2xl text-sm leading-relaxed text-[#526071]">
              Artefact-এর স্বচ্ছ সাদা Liquid Glass ডিজাইন সিস্টেম ও অফলাইন PDF রিডার — সরাসরি ফাইল আপলোড করে পড়ুন, দাগান, নোট রাখুন, অথবা ৭০,০০০+ মুক্ত বই খুঁজুন।
            </p>
          </div>

          <div
            role="group"
            aria-label="Glass preset"
            className="glass-surface flex items-center gap-1 rounded-2xl p-1.5 self-start"
          >
            {(["default", "frosted", "crystal", "lite"] as GlassPreset[]).map((p) => (
              <button
                key={p}
                type="button"
                onClick={() => setGlassPreset(p)}
                className={`glass-press min-h-[36px] whitespace-nowrap shrink-0 rounded-xl px-3 py-1.5 text-xs font-medium capitalize transition-colors ${
                  glassPreset === p
                    ? "bg-[#0F172A] text-white shadow-sm"
                    : "text-[#526071] hover:bg-white/70 hover:text-[#0F172A]"
                }`}
              >
                {p}
              </button>
            ))}
          </div>
        </section>

        {/* SECTION 1: DIGITAL LIBRARY */}
        {section === "library" && (
          <section className="mt-8 space-y-6">
            {/* Soft luminous Artefact light-glass overview cards */}
            <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
              <button
                type="button"
                onClick={() => fileInputRef.current?.click()}
                className="glass-press tone-sky rounded-2xl p-5 text-left"
              >
                <div className="flex items-center gap-2 text-xs font-medium text-[#0070E0]">
                  <Upload className="h-4 w-4" />
                  PDF &amp; Docs
                </div>
                <div className="mt-2 font-display text-2xl font-semibold text-[#0B2E59]">ফাইল খুলুন</div>
                <div className="mt-1 text-xs text-[#2B4E78]">PDF · MD · TXT · HTML</div>
              </button>

              <button
                type="button"
                onClick={() => setSection("discover")}
                className="glass-press tone-sage rounded-2xl p-5 text-left"
              >
                <div className="flex items-center gap-2 text-xs font-medium text-[#0F766E]">
                  <Globe className="h-4 w-4" />
                  Project Gutenberg
                </div>
                <div className="mt-2 font-display text-2xl font-semibold text-[#0E3B33]">৭০,০০০+ বই</div>
                <div className="mt-1 text-xs text-[#2C5C52]">ফ্রি পড়ুন ও সংরক্ষণ করুন</div>
              </button>

              <button
                type="button"
                onClick={() => setSection("desk")}
                className="glass-press tone-slate rounded-2xl p-5 text-left"
              >
                <div className="flex items-center gap-2 text-xs font-medium text-[#475569]">
                  <NotebookPen className="h-4 w-4" />
                  Study Desk
                </div>
                <div className="mt-2 font-display text-2xl font-semibold text-[#0F172A]">
                  {notes.length} নোট · {todos.length} কাজ
                </div>
                <div className="mt-1 text-xs text-[#526071]">কুইক নোটস ও টু-ডু</div>
              </button>

              <button
                type="button"
                onClick={() => setSection("archive")}
                className="glass-press tone-butter rounded-2xl p-5 text-left"
              >
                <div className="flex items-center gap-2 text-xs font-medium text-[#9A6008]">
                  <Layers className="h-4 w-4" />
                  Kotlin + Rust
                </div>
                <div className="mt-2 font-display text-2xl font-semibold text-[#4A3408]">
                  {parityRows.length} ফিচার
                </div>
                <div className="mt-1 text-xs text-[#6B4E16]">প্যারিটি ও ডাটাবেজ অডিট</div>
              </button>
            </div>

            {/* Search bar */}
            <div className="glass-surface flex items-center gap-3 rounded-2xl px-4 py-3">
              <Search className="h-4 w-4 text-[#64748B] shrink-0" />
              <input
                type="search"
                value={shelfQuery}
                onChange={(e) => setShelfQuery(e.target.value)}
                placeholder="আপনার শেল্ফে বই বা PDF খুঁজুন..."
                className="w-full bg-transparent text-sm text-[#111827] placeholder:text-[#7A8699] focus:outline-none"
              />
            </div>

            {/* Books grid */}
            <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
              {filteredDocs.map((doc) => (
                <div
                  key={doc.id}
                  onClick={() => setActiveDoc(doc)}
                  role="button"
                  tabIndex={0}
                  onKeyDown={(e) => {
                    if (e.key === "Enter" || e.key === " ") setActiveDoc(doc);
                  }}
                  className="glass-surface glass-press cursor-pointer rounded-2xl p-5 text-left hover:border-[#0A84FF]/35 hover:shadow-[0_14px_34px_rgba(15,23,42,0.09)]"
                >
                  <div className="flex items-center justify-between text-xs text-[#64748B]">
                    <span>
                      {doc.format} · {doc.sizeLabel}
                    </span>
                    <button
                      type="button"
                      onClick={(e) => {
                        e.stopPropagation();
                        setDocs((prev) => prev.filter((x) => x.id !== doc.id));
                        if (activeDoc?.id === doc.id) setActiveDoc(null);
                      }}
                      className="rounded-md p-1 text-[#64748B] hover:bg-red-50 hover:text-[#E5484D]"
                      aria-label={`Remove ${doc.title}`}
                    >
                      <Trash2 className="h-3.5 w-3.5" />
                    </button>
                  </div>
                  <h3 className="mt-3 font-display text-2xl font-semibold text-[#0F172A]">
                    {doc.title}
                  </h3>
                  <p className="mt-1 text-xs text-[#526071]">{doc.author}</p>
                  <div className="mt-4 h-1.5 w-full overflow-hidden rounded-full bg-slate-900/[0.08]">
                    <div
                      className="h-full rounded-full bg-[#0A84FF]"
                      style={{ width: `${Math.max(8, doc.progress)}%` }}
                    />
                  </div>
                </div>
              ))}
            </div>
          </section>
        )}

        {/* SECTION 2: WORLD BOOKS (GUTENDEX) */}
        {section === "discover" && (
          <section className="mt-8 space-y-5">
            <form
              onSubmit={(e) => {
                e.preventDefault();
                void fetchOpenBooks(bookQuery);
              }}
              className="glass-surface flex items-center gap-3 rounded-2xl px-4 py-2.5"
            >
              <Search className="h-4 w-4 text-[#64748B] shrink-0" />
              <input
                type="search"
                value={bookQuery}
                onChange={(e) => setBookQuery(e.target.value)}
                placeholder="বই বা লেখকের নাম লিখুন (যেমন: Tagore, Gita, Shakespeare)..."
                className="w-full bg-transparent text-sm text-[#111827] placeholder:text-[#7A8699] focus:outline-none"
              />
              <button
                type="submit"
                className="glass-press min-h-[40px] whitespace-nowrap shrink-0 rounded-xl bg-[#0A84FF] px-4 py-2 text-xs font-semibold text-white shadow-[0_4px_14px_rgba(10,132,255,0.24)] hover:bg-[#0070E0]"
              >
                খুঁজুন
              </button>
            </form>

            {booksLoading && (
              <div className="glass-surface rounded-2xl p-8 text-center text-sm text-[#526071]">
                বিশ্ব গ্রন্থাগার থেকে বই লোড হচ্ছে...
              </div>
            )}
            {booksError && (
              <div className="glass-surface rounded-2xl p-6 text-center text-sm text-[#E5484D]">
                {booksError}
              </div>
            )}

            <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
              {books.map((book) => (
                <div key={book.id} className="glass-surface flex flex-col justify-between rounded-2xl p-5">
                  <div>
                    <div className="text-xs text-[#64748B]">
                      {book.languages.join(", ").toUpperCase() || "EN"} ·{" "}
                      <span className="font-mono-tabular">{book.downloadCount.toLocaleString()}</span> downloads
                    </div>
                    <h3 className="mt-2 font-display text-2xl font-semibold text-[#0F172A]">
                      {book.title}
                    </h3>
                    <p className="mt-1 text-xs text-[#526071]">
                      {book.authors.join(", ") || "Unknown Author"}
                    </p>
                  </div>
                  <button
                    type="button"
                    disabled={savingBookId === book.id}
                    onClick={() => void handleOpenGutenberg(book)}
                    className="glass-press mt-4 min-h-[40px] w-full rounded-xl bg-[#0D9488] px-4 py-2.5 text-xs font-semibold text-white shadow-[0_4px_12px_rgba(13,148,136,0.22)] hover:bg-[#0F766E] disabled:opacity-60"
                  >
                    {savingBookId === book.id ? "খোলা হচ্ছে..." : "শেল্ফে সেভ ও পড়ুন"}
                  </button>
                </div>
              ))}
            </div>
          </section>
        )}

        {/* SECTION 3: STUDY DESK */}
        {section === "desk" && (
          <section className="mt-8 grid gap-6 lg:grid-cols-2">
            <div className="glass-surface rounded-2xl p-6">
              <div className="flex items-center gap-2 font-display text-2xl font-semibold text-[#0F172A]">
                <NotebookPen className="h-5 w-5 text-[#0A84FF]" />
                Quick Notes
              </div>
              <div className="mt-4 space-y-3">
                <input
                  value={noteTitle}
                  onChange={(e) => setNoteTitle(e.target.value)}
                  placeholder="নোটের শিরোনাম"
                  className="w-full rounded-xl border border-slate-900/10 bg-white/80 px-3.5 py-2.5 text-sm text-[#111827] placeholder:text-[#7A8699] focus:border-[#0A84FF]/50 focus:outline-none"
                />
                <textarea
                  value={noteBody}
                  onChange={(e) => setNoteBody(e.target.value)}
                  rows={3}
                  placeholder="পাঠের সারসংক্ষেপ বা মন্তব্য লিখুন..."
                  className="w-full rounded-xl border border-slate-900/10 bg-white/80 px-3.5 py-2.5 text-sm text-[#111827] placeholder:text-[#7A8699] focus:border-[#0A84FF]/50 focus:outline-none"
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
                  }}
                  className="glass-press flex min-h-[40px] items-center gap-2 rounded-xl bg-[#0A84FF] px-4 py-2 text-xs font-semibold text-white shadow-[0_4px_12px_rgba(10,132,255,0.22)]"
                >
                  <Plus className="h-3.5 w-3.5" />
                  নোট সেভ করুন
                </button>
              </div>
              <div className="mt-5 space-y-3">
                {notes.map((n) => (
                  <div key={n.id} className="rounded-xl border border-slate-900/[0.07] bg-white/75 p-3.5">
                    <div className="flex items-start justify-between gap-2">
                      <div className="text-sm font-semibold text-[#0F172A]">{n.title}</div>
                      <button
                        type="button"
                        onClick={() => setNotes((prev) => prev.filter((x) => x.id !== n.id))}
                        className="text-[#64748B] hover:text-[#E5484D]"
                        aria-label={`Delete note ${n.title}`}
                      >
                        <X className="h-3.5 w-3.5" />
                      </button>
                    </div>
                    <p className="mt-1 whitespace-pre-wrap text-xs text-[#526071]">{n.body}</p>
                    <div className="mt-2 font-mono-tabular text-[11px] text-[#7A8699]">{n.updatedAt}</div>
                  </div>
                ))}
              </div>
            </div>

            <div className="glass-surface rounded-2xl p-6">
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
                className="mt-4 flex gap-2"
              >
                <input
                  value={todoInput}
                  onChange={(e) => setTodoInput(e.target.value)}
                  placeholder="নতুন পড়ার লক্ষ্য..."
                  className="flex-1 rounded-xl border border-slate-900/10 bg-white/80 px-3.5 py-2.5 text-sm text-[#111827] placeholder:text-[#7A8699] focus:border-[#0D9488]/50 focus:outline-none"
                />
                <button
                  type="submit"
                  className="glass-press min-h-[40px] rounded-xl bg-[#0D9488] px-4 py-2 text-xs font-semibold text-white shadow-[0_4px_12px_rgba(13,148,136,0.2)]"
                >
                  যোগ
                </button>
              </form>
              <div className="mt-4 space-y-2">
                {todos.map((t) => (
                  <div
                    key={t.id}
                    className="flex items-center justify-between gap-3 rounded-xl border border-slate-900/[0.07] bg-white/75 px-3.5 py-2.5"
                  >
                    <label className="flex flex-1 cursor-pointer items-center gap-2.5 text-sm">
                      <input
                        type="checkbox"
                        checked={t.done}
                        onChange={() =>
                          setTodos((prev) => prev.map((x) => (x.id === t.id ? { ...x, done: !x.done } : x)))
                        }
                        className="accent-[#0D9488]"
                      />
                      <span className={t.done ? "line-through text-[#7A8699]" : "text-[#111827]"}>
                        {t.text}
                      </span>
                    </label>
                    <button
                      type="button"
                      onClick={() => setTodos((prev) => prev.filter((x) => x.id !== t.id))}
                      className="text-[#64748B] hover:text-[#E5484D]"
                      aria-label={`Delete task ${t.text}`}
                    >
                      <X className="h-3.5 w-3.5" />
                    </button>
                  </div>
                ))}
              </div>
            </div>
          </section>
        )}

        {/* SECTION 4: RUST ARCHIVE */}
        {section === "archive" && (
          <section className="mt-8 space-y-5">
            <div className="flex flex-wrap items-center gap-2">
              <button
                type="button"
                onClick={() => setArchiveTab("matrix")}
                className={`glass-press min-h-[36px] rounded-xl px-3.5 py-2 text-xs font-medium ${
                  archiveTab === "matrix"
                    ? "bg-[#0F172A] text-white"
                    : "glass-surface text-[#526071] hover:text-[#0F172A]"
                }`}
              >
                Parity Matrix ({parityRows.length})
              </button>
              {ARCHIVE_DOCS.map((tab) => (
                <button
                  key={tab.id}
                  type="button"
                  onClick={() => setArchiveTab(tab.id)}
                  className={`glass-press min-h-[36px] rounded-xl px-3.5 py-2 text-xs font-medium ${
                    archiveTab === tab.id
                      ? "bg-[#0F172A] text-white"
                      : "glass-surface text-[#526071] hover:text-[#0F172A]"
                  }`}
                >
                  {tab.label}
                </button>
              ))}
            </div>

            {archiveTab === "matrix" ? (
              <div className="glass-surface overflow-x-auto rounded-2xl p-4">
                <input
                  type="search"
                  value={archiveQuery}
                  onChange={(e) => setArchiveQuery(e.target.value)}
                  placeholder="Filter parity rows..."
                  className="mb-4 w-full max-w-xs rounded-xl border border-slate-900/10 bg-white/80 px-3 py-2 text-xs text-[#111827] placeholder:text-[#7A8699] focus:border-[#0A84FF]/50 focus:outline-none"
                />
                <table className="w-full border-collapse text-left text-xs">
                  <thead>
                    <tr className="border-b border-slate-900/10 text-[#526071]">
                      <th className="px-3 py-2">#</th>
                      <th className="px-3 py-2">Feature</th>
                      <th className="px-3 py-2">Target</th>
                      <th className="px-3 py-2">Status</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-900/[0.06]">
                    {filteredArchive.map((row) => (
                      <tr key={row.index} className="align-top">
                        <td className="font-mono-tabular px-3 py-2.5 text-[#64748B]">{row.index}</td>
                        <td className="px-3 py-2.5 text-[#0F172A]">{row.feature}</td>
                        <td className="px-3 py-2.5 text-[#526071]">{row.target}</td>
                        <td className="font-mono-tabular whitespace-nowrap px-3 py-2.5 text-[#0070E0]">
                          {row.status}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            ) : (
              <pre className="glass-surface font-mono-tabular overflow-x-auto whitespace-pre-wrap rounded-2xl p-6 text-xs leading-relaxed text-[#1E293B]">
                {activeArchiveDoc?.content}
              </pre>
            )}
          </section>
        )}
      </main>

      {/* FLOATING WHITE LIQUID GLASS READER MODAL */}
      {activeDoc && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/20 p-4 backdrop-blur-md">
          <div className="glass-dock flex h-[88vh] w-full max-w-5xl flex-col overflow-hidden rounded-3xl">
            <div className="flex flex-wrap items-center justify-between gap-3 border-b border-slate-900/[0.08] bg-white/60 px-5 py-3">
              <div className="min-w-0">
                <div className="truncate font-display text-2xl font-semibold text-[#0F172A]">
                  {activeDoc.title}
                </div>
                <div className="text-xs text-[#526071]">
                  {activeDoc.format} · {activeDoc.author}
                </div>
              </div>
              <div className="flex items-center gap-2">
                {(["day", "sepia", "mist"] as ReadingTheme[]).map((t) => (
                  <button
                    key={t}
                    type="button"
                    onClick={() => setReadingTheme(t)}
                    className={`rounded-lg px-2.5 py-1.5 text-xs font-medium capitalize transition-colors ${
                      readingTheme === t
                        ? "bg-[#0F172A] text-white"
                        : "bg-slate-900/[0.06] text-[#526071] hover:text-[#0F172A]"
                    }`}
                  >
                    {t}
                  </button>
                ))}
                <button
                  type="button"
                  onClick={() => setAnnotateMode((v) => !v)}
                  className={`flex items-center gap-1 rounded-lg px-2.5 py-1.5 text-xs font-medium transition-colors ${
                    annotateMode
                      ? "bg-[#F5B749] text-[#111827]"
                      : "bg-slate-900/[0.06] text-[#111827] hover:bg-slate-900/10"
                  }`}
                >
                  <Highlighter className="h-3.5 w-3.5" />
                  দাগান
                </button>
                {annotateMode && (
                  <>
                    <button
                      type="button"
                      onClick={() => setDrawColor("#F5B749")}
                      className="h-6 w-6 rounded-full border border-slate-900/20 bg-[#F5B749]"
                      aria-label="Highlighter"
                    />
                    <button
                      type="button"
                      onClick={() => setDrawColor("#E5484D")}
                      className="h-6 w-6 rounded-full border border-slate-900/20 bg-[#E5484D]"
                      aria-label="Red pen"
                    />
                    <button
                      type="button"
                      onClick={clearCanvas}
                      className="rounded-lg bg-slate-900/[0.06] px-2.5 py-1.5 text-xs text-[#111827] hover:bg-slate-900/10"
                    >
                      মুছুন
                    </button>
                  </>
                )}
                <button
                  type="button"
                  onClick={() => {
                    setActiveDoc(null);
                    setAnnotateMode(false);
                  }}
                  className="rounded-full bg-slate-900/[0.06] p-2 text-[#111827] hover:bg-slate-900/12"
                  aria-label="Close reader"
                >
                  <X className="h-4 w-4" />
                </button>
              </div>
            </div>

            <div className={`relative flex-1 overflow-auto ${readingThemeClasses}`}>
              {activeDoc.format === "PDF" && activeDoc.url ? (
                <iframe src={activeDoc.url} title={activeDoc.title} className="h-full w-full border-0" />
              ) : (
                <article className="mx-auto max-w-2xl whitespace-pre-wrap px-6 py-8 text-base leading-relaxed">
                  {activeDoc.content}
                </article>
              )}

              {annotateMode && (
                <canvas
                  ref={canvasRef}
                  width={1200}
                  height={900}
                  onPointerDown={startDraw}
                  onPointerMove={moveDraw}
                  onPointerUp={endDraw}
                  onPointerLeave={endDraw}
                  className="absolute inset-0 h-full w-full cursor-crosshair touch-none"
                />
              )}
            </div>
          </div>
        </div>
      )}

      {/* Floating White Glass Mobile Bottom Dock */}
      <nav
        aria-label="Mobile navigation"
        className="glass-dock fixed bottom-4 left-1/2 z-30 flex -translate-x-1/2 items-center gap-1 rounded-full p-1.5 md:hidden"
      >
        {(
          [
            { id: "library", label: "লাইব্রেরি", Icon: BookOpen },
            { id: "discover", label: "বই", Icon: Globe },
            { id: "desk", label: "ডেস্ক", Icon: FileText },
            { id: "archive", label: "আর্কাইভ", Icon: Layers },
          ] as const
        ).map(({ id, label, Icon }) => (
          <button
            key={id}
            type="button"
            onClick={() => setSection(id)}
            className={`glass-press flex min-h-[40px] items-center gap-1.5 whitespace-nowrap shrink-0 rounded-full px-3.5 py-2 text-xs font-medium ${
              section === id ? "bg-[#0A84FF] text-white" : "text-[#526071]"
            }`}
          >
            <Icon className="h-3.5 w-3.5" />
            <span>{label}</span>
          </button>
        ))}
      </nav>
    </div>
  );
}
