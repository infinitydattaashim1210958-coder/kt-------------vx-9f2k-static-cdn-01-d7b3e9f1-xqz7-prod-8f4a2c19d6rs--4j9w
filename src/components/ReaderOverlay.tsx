import React, { useEffect, useMemo, useRef, useState } from "react";
import {
  ArrowLeft,
  Bookmark,
  BookmarkPlus,
  BookOpen,
  Crop,
  Droplets,
  FileOutput,
  FilePenLine,
  FilePlus2,
  Files,
  FolderPlus,
  Highlighter,
  LayoutGrid,
  Lock,
  MessageSquareText,
  Minimize2,
  PenTool,
  Printer,
  RotateCw,
  Save,
  Search,
  Share2,
  SlidersHorizontal,
  Star,
  Trash2,
  Volume2,
  VolumeX,
  X,
  ChevronRight,
  Check,
  Undo2,
  Eraser,
  MoreVertical,
} from "lucide-react";
import {
  DocComment,
  PdfSpace,
  ShelfDoc,
  buildSimplePdfBlob,
  downloadBlob,
  formatShortDate,
  paginateContent,
} from "../lib/pdfUtils";

type ReadingTheme = "day" | "sepia" | "mist" | "night";
type ActiveTool = "none" | "comment" | "highlight" | "draw" | "sign";

interface ReaderOverlayProps {
  doc: ShelfDoc;
  spaces: PdfSpace[];
  savedSignature: string | null;
  onClose: () => void;
  onUpdateDoc: (updated: ShelfDoc) => void;
  onCreateStudyGuide: (doc: ShelfDoc) => void;
  onOpenCreatePdf: () => void;
  onOpenCombine: () => void;
  onOpenSignPad: () => void;
  onOpenAddToSpace: (doc: ShelfDoc) => void;
  onOpenPassword: (doc: ShelfDoc) => void;
  onSaveCopy: (doc: ShelfDoc) => void;
  onToast: (msg: string) => void;
}

export default function ReaderOverlay({
  doc,
  spaces,
  savedSignature,
  onClose,
  onUpdateDoc,
  onCreateStudyGuide,
  onOpenCreatePdf,
  onOpenCombine,
  onOpenSignPad,
  onOpenAddToSpace,
  onOpenPassword,
  onSaveCopy,
  onToast,
}: ReaderOverlayProps) {
  const [theme, setTheme] = useState<ReadingTheme>("day");
  const [liquidMode, setLiquidMode] = useState(false);
  const [continuousScroll, setContinuousScroll] = useState(true);
  const [currentPage, setCurrentPage] = useState(doc.lastPage || 1);
  const [searchOpen, setSearchOpen] = useState(false);
  const [searchQuery, setSearchQuery] = useState("");
  const [activeTool, setActiveTool] = useState<ActiveTool>("none");
  const [drawColor, setDrawColor] = useState("#F5B749");
  const [showMoreSheet, setShowMoreSheet] = useState(false);
  const [showViewSettings, setShowViewSettings] = useState(false);
  const [showPagesGrid, setShowPagesGrid] = useState(false);
  const [pagesEditMode, setPagesEditMode] = useState(false);
  const [showCropBar, setShowCropBar] = useState(false);
  const [showBookmarksSheet, setShowBookmarksSheet] = useState(false);
  const [showCommentsSheet, setShowCommentsSheet] = useState(false);
  const [showJumpDialog, setShowJumpDialog] = useState(false);
  const [jumpInput, setJumpInput] = useState(String(doc.lastPage || 1));
  const [commentInput, setCommentInput] = useState("");
  const [isSpeaking, setIsSpeaking] = useState(false);
  const [placedSigs, setPlacedSigs] = useState<Array<{ id: string; page: number; x: number; y: number }>>([]);

  const scrollContainerRef = useRef<HTMLDivElement | null>(null);
  const pageRefs = useRef<Record<number, HTMLDivElement | null>>({});
  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const drawingRef = useRef(false);
  const undoStackRef = useRef<ImageData[]>([]);

  const rawPages = useMemo(() => {
    if (doc.format === "PDF" && doc.url) {
      return [];
    }
    return paginateContent(doc.content || "", liquidMode ? 620 : 820);
  }, [doc.format, doc.url, doc.content, liquidMode]);

  const visiblePageNumbers = useMemo(() => {
    if (doc.format === "PDF" && doc.url) {
      const count = Math.max(1, doc.pageCount || 1);
      return Array.from({ length: count }, (_, i) => i + 1).filter((p) => !doc.deletedPages.includes(p));
    }
    return rawPages.map((_, i) => i + 1).filter((p) => !doc.deletedPages.includes(p));
  }, [doc.format, doc.url, doc.pageCount, doc.deletedPages, rawPages]);

  const totalPages = Math.max(1, visiblePageNumbers.length);

  // Stop speech synthesis on unmount
  useEffect(() => {
    return () => {
      if (typeof window !== "undefined" && "speechSynthesis" in window) {
        window.speechSynthesis.cancel();
      }
    };
  }, []);

  // Track visible page during continuous vertical scroll
  const handleScroll = () => {
    if (!continuousScroll || !scrollContainerRef.current) return;
    const containerTop = scrollContainerRef.current.getBoundingClientRect().top + 120;
    let closest = visiblePageNumbers[0] || 1;
    let minDist = Infinity;
    for (const p of visiblePageNumbers) {
      const el = pageRefs.current[p];
      if (!el) continue;
      const dist = Math.abs(el.getBoundingClientRect().top - containerTop);
      if (dist < minDist) {
        minDist = dist;
        closest = p;
      }
    }
    if (closest !== currentPage) {
      setCurrentPage(closest);
    }
  };

  const jumpToPage = (pageNum: number) => {
    const clamped = Math.max(1, Math.min(totalPages, pageNum));
    setCurrentPage(clamped);
    onUpdateDoc({ ...doc, lastPage: clamped, lastOpenedAt: Date.now() });
    setShowPagesGrid(false);
    setShowJumpDialog(false);
    setShowBookmarksSheet(false);
    setShowCommentsSheet(false);
    if (continuousScroll && pageRefs.current[clamped]) {
      setTimeout(() => {
        pageRefs.current[clamped]?.scrollIntoView({ behavior: "smooth", block: "start" });
      }, 40);
    }
  };

  const toggleBookmark = () => {
    const exists = doc.bookmarks.includes(currentPage);
    const bookmarks = exists
      ? doc.bookmarks.filter((b) => b !== currentPage)
      : [...doc.bookmarks, currentPage].sort((a, b) => a - b);
    onUpdateDoc({ ...doc, bookmarks });
    onToast(exists ? `Bookmark removed (Page ${currentPage})` : `Bookmarked Page ${currentPage}`);
  };

  const addComment = () => {
    const text = commentInput.trim();
    if (!text) return;
    const item: DocComment = {
      id: `c-${Date.now()}`,
      page: currentPage,
      text,
      createdAt: new Date().toLocaleDateString("en-US", { month: "short", day: "numeric" }),
    };
    onUpdateDoc({ ...doc, comments: [item, ...doc.comments] });
    setCommentInput("");
    setActiveTool("none");
    onToast(`Comment added on Page ${currentPage}`);
  };

  const rotatePage = (pageNum: number) => {
    const next = ((doc.rotations[pageNum] || 0) + 90) % 360;
    onUpdateDoc({ ...doc, rotations: { ...doc.rotations, [pageNum]: next } });
  };

  const deletePage = (pageNum: number) => {
    if (visiblePageNumbers.length <= 1) {
      onToast("Cannot delete the last remaining page.");
      return;
    }
    onUpdateDoc({ ...doc, deletedPages: [...doc.deletedPages, pageNum] });
    onToast(`Removed Page ${pageNum}`);
  };

  const toggleReadAloud = () => {
    if (typeof window === "undefined" || !("speechSynthesis" in window)) {
      onToast("Read aloud is not supported in this browser.");
      return;
    }
    if (isSpeaking) {
      window.speechSynthesis.cancel();
      setIsSpeaking(false);
      onToast("Read aloud stopped");
      return;
    }
    const text = doc.content || `${doc.title}. Reading page ${currentPage}.`;
    const utter = new SpeechSynthesisUtterance(text.slice(0, 2500));
    utter.onend = () => setIsSpeaking(false);
    utter.onerror = () => setIsSpeaking(false);
    window.speechSynthesis.cancel();
    window.speechSynthesis.speak(utter);
    setIsSpeaking(true);
    setShowMoreSheet(false);
    onToast("Reading aloud…");
  };

  const handleExportPdf = () => {
    const blob = buildSimplePdfBlob(doc.title, doc.content || `Exported from ${doc.title}`);
    downloadBlob(blob, `${doc.title.replace(/[^\w\-]+/g, "_") || "document"}.pdf`);
    onToast("Exported PDF copy");
  };

  const handleExportText = () => {
    const blob = new Blob([doc.content || doc.title], { type: "text/plain;charset=utf-8" });
    downloadBlob(blob, `${doc.title.replace(/[^\w\-]+/g, "_") || "document"}.txt`);
    onToast("Exported TXT copy");
  };

  const handleCompress = () => {
    const reduced = Math.max(1024, Math.round(doc.sizeBytes * 0.62));
    onUpdateDoc({
      ...doc,
      sizeBytes: reduced,
      sizeLabel: reduced > 1024 * 1024 ? `${(reduced / (1024 * 1024)).toFixed(1)} MB` : `${Math.round(reduced / 1024)} KB`,
    });
    setShowMoreSheet(false);
    onToast("Optimized copy size (approx. 38% smaller)");
  };

  const handleShare = async () => {
    const shareText = `${doc.title} (${doc.format} · Page ${currentPage}/${totalPages})`;
    if (navigator.share) {
      try {
        await navigator.share({ title: doc.title, text: shareText });
        return;
      } catch {
        // user cancelled or unavailable
      }
    }
    try {
      await navigator.clipboard.writeText(shareText);
      onToast("Document details copied to clipboard");
    } catch {
      onToast("Ready to share");
    }
  };

  // Drawing / Highlight canvas handlers
  const getPos = (e: React.PointerEvent<HTMLCanvasElement>) => {
    const rect = e.currentTarget.getBoundingClientRect();
    const scaleX = e.currentTarget.width / rect.width;
    const scaleY = e.currentTarget.height / rect.height;
    return { x: (e.clientX - rect.left) * scaleX, y: (e.clientY - rect.top) * scaleY };
  };

  const startDraw = (e: React.PointerEvent<HTMLCanvasElement>) => {
    if ((activeTool !== "draw" && activeTool !== "highlight") || !canvasRef.current) return;
    const ctx = canvasRef.current.getContext("2d");
    if (!ctx) return;
    undoStackRef.current.push(ctx.getImageData(0, 0, canvasRef.current.width, canvasRef.current.height));
    if (undoStackRef.current.length > 15) undoStackRef.current.shift();
    drawingRef.current = true;
    const { x, y } = getPos(e);
    ctx.strokeStyle = activeTool === "highlight" ? "#F5B749" : drawColor;
    ctx.lineWidth = activeTool === "highlight" ? 26 : 4;
    ctx.globalAlpha = activeTool === "highlight" ? 0.34 : 0.92;
    ctx.lineCap = "round";
    ctx.lineJoin = "round";
    ctx.beginPath();
    ctx.moveTo(x, y);
  };

  const moveDraw = (e: React.PointerEvent<HTMLCanvasElement>) => {
    if (!drawingRef.current || !canvasRef.current) return;
    const ctx = canvasRef.current.getContext("2d");
    if (!ctx) return;
    const { x, y } = getPos(e);
    ctx.lineTo(x, y);
    ctx.stroke();
  };

  const endDraw = () => {
    drawingRef.current = false;
  };

  const undoCanvas = () => {
    if (!canvasRef.current || undoStackRef.current.length === 0) return;
    const ctx = canvasRef.current.getContext("2d");
    const last = undoStackRef.current.pop();
    if (ctx && last) ctx.putImageData(last, 0, 0);
  };

  const clearCanvas = () => {
    if (!canvasRef.current) return;
    const ctx = canvasRef.current.getContext("2d");
    if (!ctx) return;
    ctx.clearRect(0, 0, canvasRef.current.width, canvasRef.current.height);
    undoStackRef.current = [];
  };

  const searchMatches = useMemo(() => {
    const q = searchQuery.trim().toLowerCase();
    if (!q || !doc.content) return 0;
    const re = new RegExp(q.replace(/[.*+?^${}()|[\]\\]/g, "\\$&"), "gi");
    return (doc.content.match(re) || []).length;
  }, [searchQuery, doc.content]);

  const highlightSearch = (text: string) => {
    const q = searchQuery.trim();
    if (!q) return text;
    const parts = text.split(new RegExp(`(${q.replace(/[.*+?^${}()|[\]\\]/g, "\\$&")})`, "gi"));
    return parts.map((part, idx) =>
      part.toLowerCase() === q.toLowerCase() ? (
        <mark key={idx} className="rounded bg-[#F5B749]/45 px-0.5 text-[#111827]">
          {part}
        </mark>
      ) : (
        <React.Fragment key={idx}>{part}</React.Fragment>
      )
    );
  };

  const pageSurfaceClass =
    theme === "day"
      ? "bg-white text-[#111827]"
      : theme === "sepia"
      ? "bg-[#FBF4E4] text-[#3B2E1E]"
      : theme === "mist"
      ? "bg-[#EEF3F9] text-[#152033]"
      : "bg-[#1A202C] text-[#F1F5F9]";

  const isBookmarked = doc.bookmarks.includes(currentPage);
  const spaceName = spaces.find((s) => s.id === doc.spaceId)?.name;

  // ── PAGES 2-COLUMN THUMBNAIL GRID VIEW (Screenshot 3) ───────────────────────
  if (showPagesGrid) {
    return (
      <div className="fixed inset-0 z-50 flex flex-col bg-[#F5F7FB] text-[#0F172A]">
        {/* Top bar */}
        <header className="glass-dock flex items-center gap-3 px-4 py-3">
          <button
            type="button"
            onClick={() => {
              setShowPagesGrid(false);
              setPagesEditMode(false);
              setShowCropBar(false);
            }}
            className="glass-press flex h-10 w-10 items-center justify-center rounded-full bg-white/80 text-[#0F172A] shadow-sm"
            aria-label="Back to reader"
          >
            <ArrowLeft className="h-5 w-5" />
          </button>
          <div className="flex-1">
            <h2 className="font-display text-2xl font-semibold leading-tight text-[#0F172A]">Pages</h2>
            <p className="text-xs text-[#526071]">
              {totalPages} {totalPages === 1 ? "page" : "pages"}
              {pagesEditMode ? " · Edit mode active" : ""}
            </p>
          </div>
          {pagesEditMode && (
            <button
              type="button"
              onClick={() => setPagesEditMode(false)}
              className="glass-press rounded-full bg-[#0A84FF] px-4 py-2 text-xs font-semibold text-white"
            >
              Done
            </button>
          )}
        </header>

        {/* 2-Column Page Thumbnail Grid */}
        <div className="flex-1 overflow-y-auto px-4 pb-28 pt-5">
          <div className="mx-auto grid max-w-2xl grid-cols-2 gap-4">
            {visiblePageNumbers.map((pageNum, idx) => {
              const snippet = rawPages[pageNum - 1] || `${doc.title}\n\nPDF Page ${pageNum}`;
              const isCurrent = pageNum === currentPage;
              const rot = doc.rotations[pageNum] || 0;
              return (
                <div key={pageNum} className="flex flex-col items-center">
                  <div
                    role="button"
                    tabIndex={0}
                    onClick={() => (pagesEditMode ? rotatePage(pageNum) : jumpToPage(pageNum))}
                    onKeyDown={(e) => {
                      if (e.key === "Enter" || e.key === " ") {
                        pagesEditMode ? rotatePage(pageNum) : jumpToPage(pageNum);
                      }
                    }}
                    className={`glass-press relative flex aspect-[3/4] w-full cursor-pointer flex-col overflow-hidden rounded-2xl p-3 transition-all ${
                      isCurrent
                        ? "border-2 border-[#0A84FF] bg-white shadow-[0_12px_28px_rgba(10,132,255,0.16)]"
                        : "glass-surface bg-white/85"
                    }`}
                  >
                    <div
                      className="flex-1 overflow-hidden rounded-lg border border-slate-900/[0.06] bg-white p-2.5 text-[9.5px] leading-snug text-[#334155] transition-transform"
                      style={{ transform: `rotate(${rot}deg)` }}
                    >
                      <div className="mb-1 font-display text-[11px] font-semibold text-[#0F172A] line-clamp-1">
                        {doc.title}
                      </div>
                      <p className="whitespace-pre-wrap line-clamp-[11]">{snippet}</p>
                    </div>
                    {doc.bookmarks.includes(pageNum) && (
                      <div className="absolute right-2.5 top-2.5 rounded-full bg-[#0A84FF] p-1 text-white shadow">
                        <Bookmark className="h-3 w-3 fill-current" />
                      </div>
                    )}
                    {pagesEditMode && (
                      <div className="absolute inset-x-2 bottom-2 flex items-center justify-center gap-1.5">
                        <button
                          type="button"
                          onClick={(e) => {
                            e.stopPropagation();
                            rotatePage(pageNum);
                          }}
                          className="flex h-8 w-8 items-center justify-center rounded-full bg-white/95 text-[#0F172A] shadow border border-slate-900/10"
                          aria-label={`Rotate page ${pageNum}`}
                        >
                          <RotateCw className="h-3.5 w-3.5" />
                        </button>
                        <button
                          type="button"
                          onClick={(e) => {
                            e.stopPropagation();
                            deletePage(pageNum);
                          }}
                          className="flex h-8 w-8 items-center justify-center rounded-full bg-white/95 text-[#E5484D] shadow border border-slate-900/10"
                          aria-label={`Delete page ${pageNum}`}
                        >
                          <Trash2 className="h-3.5 w-3.5" />
                        </button>
                      </div>
                    )}
                  </div>
                  <span
                    className={`mt-2 font-mono-tabular text-xs font-medium ${
                      isCurrent ? "text-[#0070E0]" : "text-[#526071]"
                    }`}
                  >
                    {idx + 1}
                  </span>
                </div>
              );
            })}
          </div>
        </div>

        {/* Crop Pages Slider Panel */}
        {showCropBar && (
          <div className="glass-dock mx-4 mb-2 rounded-2xl px-5 py-3.5">
            <div className="flex items-center justify-between text-xs font-medium text-[#0F172A]">
              <span>Crop margins</span>
              <span className="font-mono-tabular text-[#0070E0]">{doc.cropMargin}px</span>
            </div>
            <input
              type="range"
              min={0}
              max={48}
              value={doc.cropMargin}
              onChange={(e) => onUpdateDoc({ ...doc, cropMargin: Number(e.target.value) })}
              className="mt-2 w-full accent-[#0A84FF]"
            />
          </div>
        )}

        {/* Bottom Dock: Edit PDF + Crop pages (matches Screenshot 3!) */}
        <div className="glass-dock flex items-center justify-around px-6 py-3">
          <button
            type="button"
            onClick={() => setPagesEditMode((v) => !v)}
            className={`glass-press flex min-w-[96px] flex-col items-center gap-1 rounded-2xl px-4 py-2 text-xs font-medium ${
              pagesEditMode ? "bg-[#0A84FF]/12 text-[#0070E0]" : "text-[#0F172A]"
            }`}
          >
            <FilePenLine className="h-5 w-5" />
            <span>Edit PDF</span>
          </button>
          <button
            type="button"
            onClick={() => setShowCropBar((v) => !v)}
            className={`glass-press flex min-w-[96px] flex-col items-center gap-1 rounded-2xl px-4 py-2 text-xs font-medium ${
              showCropBar ? "bg-[#0A84FF]/12 text-[#0070E0]" : "text-[#0F172A]"
            }`}
          >
            <Crop className="h-5 w-5" />
            <span>Crop pages</span>
          </button>
        </div>
      </div>
    );
  }

  // ── FULL-SCREEN LIQUID GLASS READER VIEW (Screenshots 1 & 2) ────────────────
  return (
    <div className="fixed inset-0 z-50 flex flex-col bg-[#EDF1F7] text-[#0F172A]">
      {/* TOP BAR (matches Screenshots 1 & 2 in pure white Liquid Glass) */}
      <header className="glass-dock z-20 flex items-center justify-between gap-2 px-3 py-2.5">
        <div className="flex items-center gap-2">
          <button
            type="button"
            onClick={onClose}
            className="glass-press flex h-10 w-10 items-center justify-center rounded-full text-[#0F172A] hover:bg-slate-900/[0.06]"
            aria-label="Back to library"
          >
            <ArrowLeft className="h-5 w-5" />
          </button>

          <div className="h-5 w-px bg-slate-900/12" />

          {/* Liquid Mode / Read-Aloud Pill Toggle */}
          <button
            type="button"
            onClick={toggleReadAloud}
            className={`glass-press flex h-9 items-center gap-1.5 rounded-full border px-2.5 transition-colors ${
              isSpeaking
                ? "border-[#0A84FF] bg-[#0A84FF] text-white"
                : "border-slate-900/12 bg-white/80 text-[#334155]"
            }`}
            aria-label="Toggle read aloud"
            title="Read aloud"
          >
            {isSpeaking ? <Volume2 className="h-4 w-4" /> : <VolumeX className="h-4 w-4" />}
            <span className="h-2 w-2 rounded-full bg-current opacity-40" />
          </button>
        </div>

        <div className="flex items-center gap-1">
          {/* Liquid Reflow Toggle */}
          <button
            type="button"
            onClick={() => {
              setLiquidMode((v) => !v);
              onToast(!liquidMode ? "Liquid reading reflow enabled" : "Fixed page view enabled");
            }}
            className={`glass-press flex h-10 w-10 items-center justify-center rounded-full transition-colors ${
              liquidMode ? "bg-[#0A84FF]/14 text-[#0070E0]" : "text-[#0F172A] hover:bg-slate-900/[0.06]"
            }`}
            aria-label="Toggle Liquid Reflow Mode"
            title="Liquid Mode"
          >
            <Droplets className="h-5 w-5" />
          </button>
          <button
            type="button"
            onClick={() => setSearchOpen((v) => !v)}
            className={`glass-press flex h-10 w-10 items-center justify-center rounded-full transition-colors ${
              searchOpen ? "bg-[#0A84FF]/14 text-[#0070E0]" : "text-[#0F172A] hover:bg-slate-900/[0.06]"
            }`}
            aria-label="Search in document"
          >
            <Search className="h-5 w-5" />
          </button>
          <button
            type="button"
            onClick={handleShare}
            className="glass-press flex h-10 w-10 items-center justify-center rounded-full text-[#0F172A] hover:bg-slate-900/[0.06]"
            aria-label="Share document"
          >
            <Share2 className="h-5 w-5" />
          </button>
          <button
            type="button"
            onClick={() => setShowMoreSheet(true)}
            className="glass-press flex h-10 w-10 items-center justify-center rounded-full bg-slate-900/[0.06] text-[#0F172A] hover:bg-slate-900/12"
            aria-label="More options"
          >
            <MoreVertical className="h-5 w-5" />
          </button>
        </div>
      </header>

      {/* Optional In-Document Search Bar */}
      {searchOpen && (
        <div className="glass-surface z-20 flex items-center gap-2 border-b border-slate-900/[0.06] px-4 py-2">
          <Search className="h-4 w-4 text-[#526071] shrink-0" />
          <input
            type="search"
            value={searchQuery}
            onChange={(e) => setSearchQuery(e.target.value)}
            placeholder="Find in document…"
            autoFocus
            className="flex-1 bg-transparent text-sm text-[#0F172A] placeholder:text-[#7A8699] focus:outline-none"
          />
          {searchQuery && (
            <span className="font-mono-tabular text-xs text-[#0070E0]">{searchMatches} found</span>
          )}
          <button
            type="button"
            onClick={() => {
              setSearchQuery("");
              setSearchOpen(false);
            }}
            className="p-1 text-[#526071]"
            aria-label="Close search"
          >
            <X className="h-4 w-4" />
          </button>
        </div>
      )}

      {/* Draw / Highlight / Comment Active Tool Sub-bar */}
      {(activeTool === "draw" || activeTool === "highlight") && (
        <div className="glass-dock z-20 mx-3 mt-2 flex items-center justify-between gap-2 rounded-2xl px-3.5 py-2">
          <div className="flex items-center gap-2">
            <span className="text-xs font-semibold text-[#0F172A]">
              {activeTool === "highlight" ? "Highlighter" : "Freehand Draw"}
            </span>
            {activeTool === "draw" &&
              ["#0A84FF", "#E5484D", "#0D9488", "#111827"].map((c) => (
                <button
                  key={c}
                  type="button"
                  onClick={() => setDrawColor(c)}
                  className={`h-6 w-6 rounded-full border-2 ${
                    drawColor === c ? "border-[#0F172A] scale-110" : "border-white"
                  }`}
                  style={{ backgroundColor: c }}
                  aria-label={`Color ${c}`}
                />
              ))}
          </div>
          <div className="flex items-center gap-1.5">
            <button
              type="button"
              onClick={undoCanvas}
              className="rounded-lg bg-slate-900/[0.06] p-1.5 text-[#0F172A]"
              aria-label="Undo"
            >
              <Undo2 className="h-4 w-4" />
            </button>
            <button
              type="button"
              onClick={clearCanvas}
              className="rounded-lg bg-slate-900/[0.06] p-1.5 text-[#0F172A]"
              aria-label="Clear annotations"
            >
              <Eraser className="h-4 w-4" />
            </button>
            <button
              type="button"
              onClick={() => setActiveTool("none")}
              className="rounded-lg bg-[#0A84FF] px-3 py-1 text-xs font-semibold text-white"
            >
              Done
            </button>
          </div>
        </div>
      )}

      {activeTool === "comment" && (
        <div className="glass-dock z-20 mx-3 mt-2 flex items-center gap-2 rounded-2xl p-2.5">
          <input
            value={commentInput}
            onChange={(e) => setCommentInput(e.target.value)}
            placeholder={`Add comment on Page ${currentPage}…`}
            autoFocus
            onKeyDown={(e) => {
              if (e.key === "Enter") addComment();
            }}
            className="flex-1 rounded-xl border border-slate-900/10 bg-white px-3 py-2 text-sm text-[#0F172A] placeholder:text-[#7A8699] focus:outline-none"
          />
          <button
            type="button"
            onClick={addComment}
            className="rounded-xl bg-[#0A84FF] px-3.5 py-2 text-xs font-semibold text-white"
          >
            Post
          </button>
          <button
            type="button"
            onClick={() => setActiveTool("none")}
            className="p-1.5 text-[#526071]"
            aria-label="Cancel comment"
          >
            <X className="h-4 w-4" />
          </button>
        </div>
      )}

      {/* CONTINUOUS VERTICAL SCROLLING PAGE CANVAS */}
      <div
        ref={scrollContainerRef}
        onScroll={handleScroll}
        className="relative flex-1 overflow-y-auto px-3 pb-24 pt-3 sm:px-6"
      >
        {doc.format === "PDF" && doc.url ? (
          <div className="relative mx-auto h-full min-h-[72vh] max-w-4xl overflow-hidden rounded-2xl bg-white shadow-[0_12px_36px_rgba(15,23,42,0.09)]">
            <iframe src={doc.url} title={doc.title} className="h-full min-h-[72vh] w-full border-0" />
            {(activeTool === "draw" || activeTool === "highlight") && (
              <canvas
                ref={canvasRef}
                width={1200}
                height={1500}
                onPointerDown={startDraw}
                onPointerMove={moveDraw}
                onPointerUp={endDraw}
                onPointerLeave={endDraw}
                className="absolute inset-0 h-full w-full cursor-crosshair touch-none"
              />
            )}
          </div>
        ) : (
          <div className="relative mx-auto flex max-w-3xl flex-col gap-4">
            {(continuousScroll ? visiblePageNumbers : [visiblePageNumbers.includes(currentPage) ? currentPage : visiblePageNumbers[0] || 1]).map(
              (pageNum, idx) => {
                const pageContent = rawPages[pageNum - 1] || "";
                const pageComments = doc.comments.filter((c) => c.page === pageNum);
                const pageSigs = placedSigs.filter((s) => s.page === pageNum);
                const rot = doc.rotations[pageNum] || 0;

                return (
                  <div
                    key={pageNum}
                    ref={(el) => {
                      pageRefs.current[pageNum] = el;
                    }}
                    onClick={(e) => {
                      if (activeTool === "sign" && savedSignature) {
                        const rect = e.currentTarget.getBoundingClientRect();
                        setPlacedSigs((prev) => [
                          ...prev,
                          {
                            id: `sig-${Date.now()}`,
                            page: pageNum,
                            x: Math.max(12, Math.min(72, ((e.clientX - rect.left) / rect.width) * 100)),
                            y: Math.max(12, Math.min(82, ((e.clientY - rect.top) / rect.height) * 100)),
                          },
                        ]);
                        setActiveTool("none");
                        onToast("Signature stamped on page");
                      }
                    }}
                    style={{
                      padding: `${Math.max(18, 42 - doc.cropMargin / 2)}px`,
                      transform: rot ? `rotate(${rot}deg)` : undefined,
                    }}
                    className={`relative min-h-[520px] overflow-hidden rounded-2xl border border-slate-900/[0.08] shadow-[0_8px_28px_rgba(15,23,42,0.06)] transition-all ${pageSurfaceClass} ${
                      activeTool === "sign" ? "cursor-crosshair ring-2 ring-[#0A84FF]/40" : ""
                    }`}
                  >
                    {idx === 0 && (
                      <div className="mb-5 border-b border-current/10 pb-3">
                        <div className="font-display text-2xl font-semibold sm:text-3xl">{doc.title}</div>
                        <div className="mt-1 text-xs opacity-60">
                          {doc.author} · Page {pageNum} of {totalPages}
                        </div>
                      </div>
                    )}

                    <article
                      className={`whitespace-pre-wrap leading-relaxed ${
                        liquidMode ? "text-[17px] leading-[1.85]" : "text-[15px] leading-[1.75]"
                      }`}
                    >
                      {highlightSearch(pageContent)}
                    </article>

                    {/* Page Comments Badges */}
                    {pageComments.length > 0 && (
                      <div className="mt-6 space-y-2 border-t border-current/10 pt-4">
                        {pageComments.map((c) => (
                          <div
                            key={c.id}
                            className="rounded-xl border border-[#F5B749]/40 bg-[#FFF8E6] px-3 py-2 text-xs text-[#4A3408]"
                          >
                            <span className="font-semibold">Note · </span>
                            {c.text}
                          </div>
                        ))}
                      </div>
                    )}

                    {/* Stamped Signatures */}
                    {pageSigs.map((s) => (
                      <img
                        key={s.id}
                        src={savedSignature || ""}
                        alt="Stamped signature"
                        style={{ left: `${s.x}%`, top: `${s.y}%` }}
                        className="pointer-events-none absolute h-12 w-auto -translate-x-1/2 -translate-y-1/2 opacity-90"
                      />
                    ))}

                    <div className="mt-6 flex items-center justify-between text-[11px] opacity-50">
                      <span>{doc.format}</span>
                      <span className="font-mono-tabular">
                        {pageNum} / {totalPages}
                      </span>
                    </div>
                  </div>
                );
              }
            )}

            {/* Shared Annotation Canvas over document pages */}
            {(activeTool === "draw" || activeTool === "highlight") && (
              <canvas
                ref={canvasRef}
                width={1000}
                height={1800}
                onPointerDown={startDraw}
                onPointerMove={moveDraw}
                onPointerUp={endDraw}
                onPointerLeave={endDraw}
                className="fixed inset-0 top-[60px] z-10 h-[calc(100vh-140px)] w-full cursor-crosshair touch-none"
              />
            )}
          </div>
        )}

        {/* FLOATING RIGHT-EDGE PAGE NUMBER PILL (matches Screenshots 1 & 2!) */}
        <button
          type="button"
          onClick={() => {
            setJumpInput(String(currentPage));
            setShowJumpDialog(true);
          }}
          className="glass-dock glass-press fixed right-0 top-1/3 z-20 flex min-h-[38px] min-w-[40px] items-center justify-center rounded-l-full border-r-0 px-3 font-mono-tabular text-xs font-semibold text-[#0F172A] shadow-md"
          aria-label={`Current page ${currentPage}. Tap to jump.`}
        >
          {currentPage}
        </button>
      </div>

      {/* 6-TOOL FLOATING WHITE LIQUID GLASS BOTTOM TOOLBAR (matches Screenshots 1 & 2!) */}
      <div className="glass-dock z-20 flex flex-col rounded-t-3xl border-b-0 px-2 pb-3 pt-2">
        <button
          type="button"
          onClick={() => setShowMoreSheet(true)}
          className="mx-auto mb-1.5 h-1 w-10 rounded-full bg-slate-900/18"
          aria-label="Expand document options"
        />
        <div className="mx-auto grid w-full max-w-2xl grid-cols-6 gap-1">
          {[
            {
              id: "edit",
              label: "Edit PDF",
              Icon: FilePenLine,
              active: false,
              onClick: () => {
                setPagesEditMode(true);
                setShowPagesGrid(true);
              },
            },
            {
              id: "comment",
              label: "Comment",
              Icon: MessageSquareText,
              active: activeTool === "comment",
              onClick: () => setActiveTool(activeTool === "comment" ? "none" : "comment"),
            },
            {
              id: "highlight",
              label: "Highlight",
              Icon: Highlighter,
              active: activeTool === "highlight",
              onClick: () => setActiveTool(activeTool === "highlight" ? "none" : "highlight"),
            },
            {
              id: "draw",
              label: "Draw",
              Icon: PenTool,
              active: activeTool === "draw",
              onClick: () => setActiveTool(activeTool === "draw" ? "none" : "draw"),
            },
            {
              id: "sign",
              label: "Fill & Sign",
              Icon: FileOutput,
              active: activeTool === "sign",
              onClick: () => {
                if (!savedSignature) {
                  onOpenSignPad();
                } else {
                  setActiveTool(activeTool === "sign" ? "none" : "sign");
                  onToast("Tap any page to stamp your signature");
                }
              },
            },
            {
              id: "more",
              label: "More tools",
              Icon: LayoutGrid,
              active: showMoreSheet,
              onClick: () => setShowMoreSheet(true),
            },
          ].map(({ id, label, Icon, active, onClick }) => (
            <button
              key={id}
              type="button"
              onClick={onClick}
              className={`glass-press flex flex-col items-center justify-center gap-1 rounded-2xl px-1 py-2 text-[10.5px] font-medium transition-colors ${
                active ? "bg-[#0A84FF]/14 text-[#0070E0]" : "text-[#0F172A] hover:bg-slate-900/[0.04]"
              }`}
            >
              <Icon className="h-5 w-5" />
              <span className="truncate leading-none">{label}</span>
            </button>
          ))}
        </div>
      </div>

      {/* JUMP TO PAGE DIALOG */}
      {showJumpDialog && (
        <div className="fixed inset-0 z-[60] flex items-center justify-center bg-slate-900/20 p-4 backdrop-blur-sm">
          <div className="glass-dock w-full max-w-xs rounded-3xl p-5">
            <h3 className="font-display text-2xl font-semibold text-[#0F172A]">Go to page</h3>
            <p className="mt-1 text-xs text-[#526071]">Enter a number from 1 to {totalPages}</p>
            <input
              type="number"
              min={1}
              max={totalPages}
              value={jumpInput}
              onChange={(e) => setJumpInput(e.target.value)}
              autoFocus
              className="mt-3 w-full rounded-xl border border-slate-900/12 bg-white px-3.5 py-2.5 font-mono-tabular text-sm text-[#0F172A] focus:border-[#0A84FF] focus:outline-none"
            />
            <div className="mt-4 flex justify-end gap-2">
              <button
                type="button"
                onClick={() => setShowJumpDialog(false)}
                className="rounded-xl px-4 py-2 text-xs font-medium text-[#526071]"
              >
                Cancel
              </button>
              <button
                type="button"
                onClick={() => jumpToPage(Number(jumpInput) || 1)}
                className="rounded-xl bg-[#0A84FF] px-4 py-2 text-xs font-semibold text-white"
              >
                Go
              </button>
            </div>
          </div>
        </div>
      )}

      {/* FULL MORE OPTIONS BOTTOM SHEET (Screenshots 4 & 5 — Pure White Liquid Glass) */}
      {showMoreSheet && (
        <div
          className="fixed inset-0 z-[60] flex items-end justify-center bg-slate-900/20 backdrop-blur-sm"
          onClick={() => setShowMoreSheet(false)}
        >
          <div
            onClick={(e) => e.stopPropagation()}
            className="glass-dock flex max-h-[82vh] w-full max-w-xl flex-col overflow-hidden rounded-t-[30px]"
          >
            <div className="mx-auto mt-2.5 h-1 w-10 rounded-full bg-slate-900/20" />
            {/* Header matching Screenshots 4 & 5 */}
            <div className="flex items-start justify-between gap-3 border-b border-slate-900/[0.08] px-5 pb-4 pt-3">
              <div className="min-w-0">
                <h3 className="truncate font-display text-2xl font-semibold text-[#0F172A]">
                  {doc.title}
                </h3>
                <p className="mt-0.5 text-xs text-[#526071]">
                  {doc.format} · {formatShortDate(doc.createdAt)} · {doc.sizeLabel}
                  {spaceName ? ` · ${spaceName}` : ""}
                </p>
              </div>
              <div className="flex items-center gap-1.5 shrink-0">
                <button
                  type="button"
                  onClick={() => window.print()}
                  className="glass-press flex h-10 w-10 items-center justify-center rounded-full bg-white/80 text-[#0F172A] shadow-sm border border-slate-900/[0.07]"
                  aria-label="Print"
                >
                  <Printer className="h-4 w-4" />
                </button>
                <button
                  type="button"
                  onClick={() => onUpdateDoc({ ...doc, favorite: !doc.favorite })}
                  className={`glass-press flex h-10 w-10 items-center justify-center rounded-full border shadow-sm ${
                    doc.favorite
                      ? "border-[#F5B749]/40 bg-[#FFF8E6] text-[#D98A0B]"
                      : "border-slate-900/[0.07] bg-white/80 text-[#0F172A]"
                  }`}
                  aria-label="Toggle favorite"
                >
                  <Star className={`h-4 w-4 ${doc.favorite ? "fill-current" : ""}`} />
                </button>
              </div>
            </div>

            {/* Scrollable Action Menu matching Screenshots 4 & 5 */}
            <div className="overflow-y-auto px-3 py-2">
              <SheetRow
                Icon={SlidersHorizontal}
                label="View settings"
                chevron
                onClick={() => {
                  setShowMoreSheet(false);
                  setShowViewSettings(true);
                }}
              />
              <SheetRow
                Icon={LayoutGrid}
                label="Pages"
                chevron
                onClick={() => {
                  setShowMoreSheet(false);
                  setPagesEditMode(false);
                  setShowPagesGrid(true);
                }}
              />
              <SheetRow
                Icon={Bookmark}
                label={`Bookmarks (${doc.bookmarks.length})`}
                chevron
                onClick={() => {
                  setShowMoreSheet(false);
                  setShowBookmarksSheet(true);
                }}
              />
              <SheetRow
                Icon={MessageSquareText}
                label={`Comment List (${doc.comments.length})`}
                chevron
                onClick={() => {
                  setShowMoreSheet(false);
                  setShowCommentsSheet(true);
                }}
              />
              <SheetRow
                Icon={BookmarkPlus}
                label={isBookmarked ? "Remove bookmark" : "Add bookmark"}
                onClick={() => {
                  toggleBookmark();
                  setShowMoreSheet(false);
                }}
              />

              <div className="my-2 border-t border-slate-900/[0.08]" />

              <SheetRow
                Icon={FilePenLine}
                label="Edit PDF"
                onClick={() => {
                  setShowMoreSheet(false);
                  setPagesEditMode(true);
                  setShowPagesGrid(true);
                }}
              />
              <SheetRow
                Icon={FileOutput}
                label="Export as PDF"
                onClick={() => {
                  handleExportPdf();
                  setShowMoreSheet(false);
                }}
              />
              <SheetRow
                Icon={FileOutput}
                label="Export as TXT"
                onClick={() => {
                  handleExportText();
                  setShowMoreSheet(false);
                }}
              />
              <SheetRow Icon={Minimize2} label="Compress PDF" onClick={handleCompress} />
              <SheetRow
                Icon={Files}
                label="Combine files"
                onClick={() => {
                  setShowMoreSheet(false);
                  onOpenCombine();
                }}
              />
              <SheetRow
                Icon={Lock}
                label={doc.password ? "Update password" : "Set password"}
                onClick={() => {
                  setShowMoreSheet(false);
                  onOpenPassword(doc);
                }}
              />
              <SheetRow
                Icon={FilePlus2}
                label="Create PDF"
                onClick={() => {
                  setShowMoreSheet(false);
                  onOpenCreatePdf();
                }}
              />

              <div className="my-2 border-t border-slate-900/[0.08]" />

              <SheetRow
                Icon={FolderPlus}
                label="Add to PDF Space"
                onClick={() => {
                  setShowMoreSheet(false);
                  onOpenAddToSpace(doc);
                }}
              />
              <SheetRow
                Icon={BookOpen}
                label="Create a Study guide"
                onClick={() => {
                  onCreateStudyGuide(doc);
                  setShowMoreSheet(false);
                }}
              />
              <SheetRow
                Icon={Volume2}
                label={isSpeaking ? "Stop Read aloud" : "Read aloud"}
                onClick={toggleReadAloud}
              />
              <SheetRow
                Icon={Save}
                label="Save a copy"
                onClick={() => {
                  onSaveCopy(doc);
                  setShowMoreSheet(false);
                }}
              />
              <SheetRow
                Icon={Share2}
                label="Share document"
                onClick={() => {
                  void handleShare();
                  setShowMoreSheet(false);
                }}
              />
            </div>
          </div>
        </div>
      )}

      {/* VIEW SETTINGS SUB-SHEET */}
      {showViewSettings && (
        <div
          className="fixed inset-0 z-[60] flex items-end justify-center bg-slate-900/20 backdrop-blur-sm"
          onClick={() => setShowViewSettings(false)}
        >
          <div onClick={(e) => e.stopPropagation()} className="glass-dock w-full max-w-xl rounded-t-[30px] p-5">
            <div className="mx-auto mb-3 h-1 w-10 rounded-full bg-slate-900/20" />
            <h3 className="font-display text-2xl font-semibold text-[#0F172A]">View settings</h3>
            <p className="mt-1 text-xs text-[#526071]">Paper tone & scroll layout</p>

            <div className="mt-4 grid grid-cols-4 gap-2">
              {(["day", "sepia", "mist", "night"] as ReadingTheme[]).map((t) => (
                <button
                  key={t}
                  type="button"
                  onClick={() => setTheme(t)}
                  className={`glass-press rounded-xl border px-3 py-2.5 text-xs font-semibold capitalize ${
                    theme === t
                      ? "border-[#0A84FF] bg-[#0A84FF] text-white"
                      : "border-slate-900/10 bg-white/80 text-[#0F172A]"
                  }`}
                >
                  {t}
                </button>
              ))}
            </div>

            <div className="mt-4 space-y-2">
              <button
                type="button"
                onClick={() => setContinuousScroll((v) => !v)}
                className="flex w-full items-center justify-between rounded-2xl border border-slate-900/[0.08] bg-white/80 px-4 py-3 text-sm text-[#0F172A]"
              >
                <span>Continuous vertical scrolling</span>
                {continuousScroll && <Check className="h-4 w-4 text-[#0A84FF]" />}
              </button>
              <button
                type="button"
                onClick={() => setLiquidMode((v) => !v)}
                className="flex w-full items-center justify-between rounded-2xl border border-slate-900/[0.08] bg-white/80 px-4 py-3 text-sm text-[#0F172A]"
              >
                <span>Liquid reading reflow mode</span>
                {liquidMode && <Check className="h-4 w-4 text-[#0A84FF]" />}
              </button>
            </div>
          </div>
        </div>
      )}

      {/* BOOKMARKS LIST SUB-SHEET */}
      {showBookmarksSheet && (
        <div
          className="fixed inset-0 z-[60] flex items-end justify-center bg-slate-900/20 backdrop-blur-sm"
          onClick={() => setShowBookmarksSheet(false)}
        >
          <div onClick={(e) => e.stopPropagation()} className="glass-dock max-h-[70vh] w-full max-w-xl overflow-y-auto rounded-t-[30px] p-5">
            <div className="mx-auto mb-3 h-1 w-10 rounded-full bg-slate-900/20" />
            <h3 className="font-display text-2xl font-semibold text-[#0F172A]">Bookmarks</h3>
            {doc.bookmarks.length === 0 ? (
              <p className="mt-4 text-sm text-[#526071]">No bookmarks yet. Tap “Add bookmark” in More tools.</p>
            ) : (
              <div className="mt-3 space-y-2">
                {doc.bookmarks.map((p) => (
                  <div key={p} className="flex items-center justify-between rounded-2xl border border-slate-900/[0.08] bg-white/85 px-4 py-3">
                    <button
                      type="button"
                      onClick={() => jumpToPage(p)}
                      className="flex-1 text-left text-sm font-medium text-[#0F172A]"
                    >
                      Page {p}
                    </button>
                    <button
                      type="button"
                      onClick={() => onUpdateDoc({ ...doc, bookmarks: doc.bookmarks.filter((b) => b !== p) })}
                      className="text-xs text-[#E5484D]"
                    >
                      Remove
                    </button>
                  </div>
                ))}
              </div>
            )}
          </div>
        </div>
      )}

      {/* COMMENT LIST SUB-SHEET */}
      {showCommentsSheet && (
        <div
          className="fixed inset-0 z-[60] flex items-end justify-center bg-slate-900/20 backdrop-blur-sm"
          onClick={() => setShowCommentsSheet(false)}
        >
          <div onClick={(e) => e.stopPropagation()} className="glass-dock max-h-[70vh] w-full max-w-xl overflow-y-auto rounded-t-[30px] p-5">
            <div className="mx-auto mb-3 h-1 w-10 rounded-full bg-slate-900/20" />
            <h3 className="font-display text-2xl font-semibold text-[#0F172A]">Comment List</h3>
            {doc.comments.length === 0 ? (
              <p className="mt-4 text-sm text-[#526071]">No comments yet. Tap Comment in the bottom toolbar.</p>
            ) : (
              <div className="mt-3 space-y-2">
                {doc.comments.map((c) => (
                  <div key={c.id} className="rounded-2xl border border-slate-900/[0.08] bg-white/85 p-3.5">
                    <div className="flex items-center justify-between text-xs text-[#526071]">
                      <button
                        type="button"
                        onClick={() => jumpToPage(c.page)}
                        className="font-semibold text-[#0070E0]"
                      >
                        Page {c.page} · {c.createdAt}
                      </button>
                      <button
                        type="button"
                        onClick={() => onUpdateDoc({ ...doc, comments: doc.comments.filter((x) => x.id !== c.id) })}
                        className="text-[#E5484D]"
                      >
                        Delete
                      </button>
                    </div>
                    <p className="mt-1 text-sm text-[#0F172A]">{c.text}</p>
                  </div>
                ))}
              </div>
            )}
          </div>
        </div>
      )}
    </div>
  );
}

function SheetRow({
  Icon,
  label,
  chevron = false,
  onClick,
}: {
  Icon: React.ComponentType<{ className?: string }>;
  label: string;
  chevron?: boolean;
  onClick: () => void;
}) {
  return (
    <button
      type="button"
      onClick={onClick}
      className="glass-press flex min-h-[48px] w-full items-center gap-3.5 rounded-2xl px-3 py-2.5 text-left text-[15px] font-medium text-[#0F172A] hover:bg-slate-900/[0.04]"
    >
      <Icon className="h-5 w-5 text-[#334155] shrink-0" />
      <span className="flex-1">{label}</span>
      {chevron && <ChevronRight className="h-4 w-4 text-[#7A8699]" />}
    </button>
  );
}
