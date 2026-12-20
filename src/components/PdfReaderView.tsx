import React, { useEffect, useMemo, useRef, useState } from "react";
import {
  Bookmark,
  ChevronLeft,
  ChevronRight,
  Download,
  Eraser,
  FileText,
  Highlighter,
  Maximize2,
  Minimize2,
  MousePointer2,
  NotebookPen,
  PenTool,
  Redo2,
  RotateCw,
  Search,
  Square,
  StickyNote,
  Undo2,
  Upload,
  ZoomIn,
  ZoomOut,
  Circle,
  Minus,
} from "lucide-react";
import type { PDFDocumentProxy } from "pdfjs-dist";
import type {
  AnnotationKind,
  NormPoint,
  PageAnnotation,
  PdfBookmark,
  ReaderViewMode,
  ReadingTheme,
  SavedSignature,
  WorkspaceDoc,
} from "../types/workspace";
import {
  burnAnnotationsToPdf,
  bytesToBlob,
  extractPdfAllText,
  openPdfJsDocument,
  searchExtractedPages,
} from "../engines/pdfEngine";
import { getDocBlob } from "../engines/storageEngine";
import { downloadBlob } from "../engines/securityGuards";

interface PdfReaderViewProps {
  doc: WorkspaceDoc | null;
  allPdfs: WorkspaceDoc[];
  bookmarks: PdfBookmark[];
  annotations: Record<number, PageAnnotation[]>;
  signatures: SavedSignature[];
  onSelectDoc: (doc: WorkspaceDoc) => void;
  onUploadFile: (files: FileList) => void;
  onUpdateProgress: (docId: string, lastPage: number, zoom: number, rotation: number, viewMode: ReaderViewMode, pageCount: number) => void;
  onToggleBookmark: (docId: string, pageIndex: number, label: string) => void;
  onSaveAnnotations: (docId: string, pageIndex: number, list: PageAnnotation[]) => void;
  onSaveSignature: (name: string, dataUrl: string) => void;
  onSaveGeneratedPdf: (title: string, bytes: Uint8Array, sourceLabel: string) => Promise<void>;
  onSendToNotes: (title: string, body: string, docId?: string) => void;
  onOpenOcr: () => void;
}

interface OutlineEntry {
  title: string;
  pageIndex: number | null;
}

export const PdfReaderView: React.FC<PdfReaderViewProps> = ({
  doc,
  allPdfs,
  bookmarks,
  annotations,
  signatures,
  onSelectDoc,
  onUploadFile,
  onUpdateProgress,
  onToggleBookmark,
  onSaveAnnotations,
  onSaveSignature,
  onSaveGeneratedPdf,
  onSendToNotes,
  onOpenOcr,
}) => {
  const fileRef = useRef<HTMLInputElement | null>(null);
  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const canvas2Ref = useRef<HTMLCanvasElement | null>(null);
  const overlayRef = useRef<HTMLCanvasElement | null>(null);
  const sigCanvasRef = useRef<HTMLCanvasElement | null>(null);
  const containerRef = useRef<HTMLDivElement | null>(null);

  const [pdfBytes, setPdfBytes] = useState<Uint8Array | null>(null);
  const [pdfProxy, setPdfProxy] = useState<PDFDocumentProxy | null>(null);
  const [numPages, setNumPages] = useState(0);
  const [pageIdx, setPageIdx] = useState(0);
  const [zoom, setZoom] = useState(1.25);
  const [rotation, setRotation] = useState(0);
  const [viewMode, setViewMode] = useState<ReaderViewMode>("single");
  const [theme, setTheme] = useState<ReadingTheme>("day");
  const [fullscreen, setFullscreen] = useState(false);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  // Side panels
  const [sideTab, setSideTab] = useState<"thumbs" | "search" | "outline" | "bookmarks">("thumbs");
  const [thumbs, setThumbs] = useState<Record<number, string>>({});
  const [outline, setOutline] = useState<OutlineEntry[]>([]);
  const [extractedPages, setExtractedPages] = useState<string[] | null>(null);
  const [isLikelyScanned, setIsLikelyScanned] = useState(false);
  const [searchQuery, setSearchQuery] = useState("");
  const [caseSensitive, setCaseSensitive] = useState(false);
  const [matchCursor, setMatchCursor] = useState(0);
  const [extractingText, setExtractingText] = useState(false);

  // Annotations
  const [tool, setTool] = useState<"none" | AnnotationKind>("none");
  const [drawColor, setDrawColor] = useState("#F5B749");
  const [strokeWidth, setStrokeWidth] = useState(3);
  const [opacity] = useState(0.9);
  const [undoStack, setUndoStack] = useState<PageAnnotation[][]>([]);
  const [redoStack, setRedoStack] = useState<PageAnnotation[][]>([]);
  const [noteInput, setNoteInput] = useState("");
  const [pendingDraft, setPendingDraft] = useState<PageAnnotation | null>(null);
  const [savingPdf, setSavingPdf] = useState(false);
  const [saveMessage, setSaveMessage] = useState<string | null>(null);
  const [showSigModal, setShowSigModal] = useState(false);
  const [sigName, setSigName] = useState("");
  const [selectedSigId, setSelectedSigId] = useState<string>("");
  const sigDrawing = useRef(false);

  const activeDocId = doc?.id ?? "";
  const pageAnns = useMemo(() => annotations[pageIdx] ?? [], [annotations, pageIdx]);
  const docBookmarks = useMemo(() => bookmarks.filter((b) => b.docId === activeDocId), [bookmarks, activeDocId]);

  // Load selected PDF bytes & pdf.js proxy
  useEffect(() => {
    let cancelled = false;
    let proxy: PDFDocumentProxy | null = null;
    setPdfProxy(null);
    setPdfBytes(null);
    setThumbs({});
    setOutline([]);
    setExtractedPages(null);
    setIsLikelyScanned(false);
    setError(null);
    setSaveMessage(null);

    if (!doc) return;
    if (doc.format !== "PDF") return;

    setLoading(true);
    setPageIdx(doc.lastPage || 0);
    setZoom(doc.zoom || 1.25);
    setRotation(doc.rotation || 0);
    setViewMode(doc.viewMode || "single");

    (async () => {
      try {
        const blob = await getDocBlob(doc.id);
        if (!blob) throw new Error("Binary file not found in local IndexedDB. Re-upload this PDF.");
        const bytes = new Uint8Array(await blob.arrayBuffer());
        if (cancelled) return;
        setPdfBytes(bytes);
        proxy = await openPdfJsDocument(bytes);
        if (cancelled) {
          await proxy.loadingTask.destroy();
          return;
        }
        setPdfProxy(proxy);
        setNumPages(proxy.numPages);
        const safePage = Math.min(Math.max(doc.lastPage || 0, 0), Math.max(0, proxy.numPages - 1));
        setPageIdx(safePage);

        // Load PDF outline/TOC
        try {
          const rawOutline = await proxy.getOutline();
          if (rawOutline && rawOutline.length > 0) {
            const parsed: OutlineEntry[] = [];
            for (const item of rawOutline.slice(0, 60)) {
              let destIdx: number | null = null;
              try {
                if (typeof item.dest === "string") {
                  const dest = await proxy.getDestination(item.dest);
                  if (dest && dest[0]) destIdx = await proxy.getPageIndex(dest[0] as never);
                } else if (Array.isArray(item.dest) && item.dest[0]) {
                  destIdx = await proxy.getPageIndex(item.dest[0] as never);
                }
              } catch {
                destIdx = null;
              }
              parsed.push({ title: item.title, pageIndex: destIdx });
            }
            if (!cancelled) setOutline(parsed);
          }
        } catch {
          // Outline optional
        }
      } catch (e) {
        if (!cancelled) {
          setError(e instanceof Error ? e.message : "Could not open PDF. It may be corrupted or encrypted.");
        }
      } finally {
        if (!cancelled) setLoading(false);
      }
    })();

    return () => {
      cancelled = true;
      if (proxy) void proxy.loadingTask.destroy();
    };
  }, [doc?.id]);

  // Persist reading progress automatically
  useEffect(() => {
    if (!doc || doc.format !== "PDF" || numPages <= 0) return;
    onUpdateProgress(doc.id, pageIdx, zoom, rotation, viewMode, numPages);
  }, [pageIdx, zoom, rotation, viewMode, numPages]);

  // Render active page(s) to Canvas
  useEffect(() => {
    if (!pdfProxy || !canvasRef.current || numPages <= 0) return;
    let renderTask: { cancel: () => void; promise: Promise<void> } | null = null;
    let renderTask2: { cancel: () => void; promise: Promise<void> } | null = null;
    let cancelled = false;

    const renderTo = async (idx: number, target: HTMLCanvasElement, isPrimary: boolean) => {
      if (idx < 0 || idx >= pdfProxy.numPages) {
        const ctx = target.getContext("2d");
        ctx?.clearRect(0, 0, target.width, target.height);
        return;
      }
      const page = await pdfProxy.getPage(idx + 1);
      if (cancelled) return;
      const vp = page.getViewport({ scale: zoom, rotation });
      const dpr = Math.min(window.devicePixelRatio || 1, 2);
      target.width = Math.max(1, Math.round(vp.width * dpr));
      target.height = Math.max(1, Math.round(vp.height * dpr));
      target.style.width = `${Math.round(vp.width)}px`;
      target.style.height = `${Math.round(vp.height)}px`;
      const ctx = target.getContext("2d");
      if (!ctx) return;
      ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
      ctx.fillStyle = theme === "sepia" ? "#FBF4E4" : "#FFFFFF";
      ctx.fillRect(0, 0, vp.width, vp.height);

      const task = page.render({ canvas: target, canvasContext: ctx, viewport: vp });
      if (isPrimary) renderTask = task;
      else renderTask2 = task;
      try {
        await task.promise;
      } catch {
        // cancelled render is expected on fast page turns
      }
      if (isPrimary && overlayRef.current) {
        overlayRef.current.width = Math.round(vp.width);
        overlayRef.current.height = Math.round(vp.height);
        overlayRef.current.style.width = `${Math.round(vp.width)}px`;
        overlayRef.current.style.height = `${Math.round(vp.height)}px`;
      }
    };

    void renderTo(pageIdx, canvasRef.current, true);
    if (viewMode === "two-page" && canvas2Ref.current) {
      void renderTo(pageIdx + 1, canvas2Ref.current, false);
    }

    return () => {
      cancelled = true;
      renderTask?.cancel();
      renderTask2?.cancel();
    };
  }, [pdfProxy, pageIdx, zoom, rotation, viewMode, theme, numPages]);

  // Lazy thumbnails around current page
  useEffect(() => {
    if (!pdfProxy || sideTab !== "thumbs") return;
    let cancelled = false;
    const indices: number[] = [];
    for (let i = Math.max(0, pageIdx - 4); i < Math.min(pdfProxy.numPages, pageIdx + 12); i++) {
      if (!thumbs[i]) indices.push(i);
    }
    if (indices.length === 0) return;

    (async () => {
      for (const i of indices) {
        if (cancelled) break;
        try {
          const page = await pdfProxy.getPage(i + 1);
          const vp = page.getViewport({ scale: 0.22 });
          const c = document.createElement("canvas");
          c.width = Math.max(1, Math.round(vp.width));
          c.height = Math.max(1, Math.round(vp.height));
          const ctx = c.getContext("2d");
          if (!ctx) continue;
          ctx.fillStyle = "#FFFFFF";
          ctx.fillRect(0, 0, c.width, c.height);
          await page.render({ canvas: c, canvasContext: ctx, viewport: vp }).promise;
          const url = c.toDataURL("image/jpeg", 0.72);
          if (!cancelled) setThumbs((prev) => ({ ...prev, [i]: url }));
        } catch {
          // ignore
        }
      }
    })();

    return () => {
      cancelled = true;
    };
  }, [pdfProxy, sideTab, pageIdx]);

  // Draw saved annotations + active draft on overlay canvas
  useEffect(() => {
    const c = overlayRef.current;
    if (!c) return;
    const ctx = c.getContext("2d");
    if (!ctx) return;
    ctx.clearRect(0, 0, c.width, c.height);

    const drawItem = (ann: PageAnnotation) => {
      ctx.save();
      ctx.globalAlpha = ann.kind === "highlighter" ? Math.min(0.35, ann.opacity) : ann.opacity;
      ctx.strokeStyle = ann.color;
      ctx.fillStyle = ann.color;
      ctx.lineWidth = ann.strokeWidth;
      ctx.lineCap = "round";
      ctx.lineJoin = "round";

      if ((ann.kind === "pen" || ann.kind === "highlighter") && ann.points.length >= 2) {
        ctx.beginPath();
        ann.points.forEach((p, idx) => {
          const x = p.x * c.width;
          const y = p.y * c.height;
          if (idx === 0) ctx.moveTo(x, y);
          else ctx.lineTo(x, y);
        });
        ctx.stroke();
      } else if (ann.kind === "rect" && ann.points.length >= 2) {
        const [a, b] = ann.points;
        ctx.strokeRect(a.x * c.width, a.y * c.height, (b.x - a.x) * c.width, (b.y - a.y) * c.height);
      } else if (ann.kind === "circle" && ann.points.length >= 2) {
        const [a, b] = ann.points;
        const cx = ((a.x + b.x) / 2) * c.width;
        const cy = ((a.y + b.y) / 2) * c.height;
        ctx.beginPath();
        ctx.ellipse(
          cx,
          cy,
          Math.abs((b.x - a.x) * c.width) / 2,
          Math.abs((b.y - a.y) * c.height) / 2,
          0,
          0,
          Math.PI * 2
        );
        ctx.stroke();
      } else if (ann.kind === "line" && ann.points.length >= 2) {
        const [a, b] = ann.points;
        ctx.beginPath();
        ctx.moveTo(a.x * c.width, a.y * c.height);
        ctx.lineTo(b.x * c.width, b.y * c.height);
        ctx.stroke();
      } else if (ann.kind === "note" && ann.points[0] && ann.text) {
        const x = ann.points[0].x * c.width;
        const y = ann.points[0].y * c.height;
        ctx.globalAlpha = 0.96;
        ctx.font = "12px 'Lora', 'Hind Siliguri', sans-serif";
        const tw = Math.min(c.width * 0.45, Math.max(90, ctx.measureText(ann.text).width + 16));
        ctx.fillStyle = "#FEF3C7";
        ctx.strokeStyle = "#B45309";
        ctx.lineWidth = 1;
        ctx.fillRect(x, y, tw, 24);
        ctx.strokeRect(x, y, tw, 24);
        ctx.fillStyle = "#1C1917";
        ctx.fillText(ann.text.slice(0, 48), x + 8, y + 16);
      } else if (ann.kind === "signature" && ann.points[0] && ann.imageDataUrl) {
        const img = new Image();
        img.src = ann.imageDataUrl;
        img.onload = () => {
          const dw = c.width * (ann.widthRatio ?? 0.28);
          const dh = dw * (img.height / Math.max(1, img.width));
          ctx.drawImage(img, ann.points[0].x * c.width, ann.points[0].y * c.height, dw, dh);
        };
      }
      ctx.restore();
    };

    pageAnns.forEach(drawItem);
    if (pendingDraft) drawItem(pendingDraft);
  }, [pageAnns, pendingDraft, pageIdx, zoom, rotation, numPages]);

  const ensureTextExtracted = async () => {
    if (extractedPages || !pdfBytes || extractingText) return;
    setExtractingText(true);
    try {
      const res = await extractPdfAllText(pdfBytes);
      setExtractedPages(res.pages);
      setIsLikelyScanned(res.isLikelyScanned);
    } finally {
      setExtractingText(false);
    }
  };

  useEffect(() => {
    if (sideTab === "search" && pdfBytes && !extractedPages) {
      void ensureTextExtracted();
    }
  }, [sideTab, pdfBytes]);

  const matches = useMemo(
    () => (extractedPages ? searchExtractedPages(extractedPages, searchQuery, caseSensitive) : []),
    [extractedPages, searchQuery, caseSensitive]
  );

  const commitAnnotations = (next: PageAnnotation[]) => {
    if (!doc) return;
    setUndoStack((s) => [...s.slice(-20), pageAnns]);
    setRedoStack([]);
    onSaveAnnotations(doc.id, pageIdx, next);
  };

  const getNormPos = (e: React.PointerEvent<HTMLCanvasElement>): NormPoint => {
    const rect = e.currentTarget.getBoundingClientRect();
    return {
      x: Math.min(1, Math.max(0, (e.clientX - rect.left) / rect.width)),
      y: Math.min(1, Math.max(0, (e.clientY - rect.top) / rect.height)),
    };
  };

  const handlePointerDown = (e: React.PointerEvent<HTMLCanvasElement>) => {
    if (tool === "none") return;
    const pt = getNormPos(e);
    if (tool === "note") {
      const text = noteInput.trim() || "Note";
      commitAnnotations([
        ...pageAnns,
        { id: `ann_${Date.now()}`, kind: "note", color: "#B45309", opacity: 1, strokeWidth: 1, points: [pt], text },
      ]);
      return;
    }
    if (tool === "signature") {
      const sig = signatures.find((s) => s.id === selectedSigId) ?? signatures[0];
      if (!sig) {
        setShowSigModal(true);
        return;
      }
      commitAnnotations([
        ...pageAnns,
        {
          id: `ann_${Date.now()}`,
          kind: "signature",
          color: "#0F172A",
          opacity: 1,
          strokeWidth: 1,
          points: [pt],
          imageDataUrl: sig.dataUrl,
          widthRatio: 0.28,
        },
      ]);
      return;
    }
    e.currentTarget.setPointerCapture(e.pointerId);
    setPendingDraft({
      id: `draft_${Date.now()}`,
      kind: tool,
      color: drawColor,
      opacity: tool === "highlighter" ? 0.35 : opacity,
      strokeWidth: tool === "highlighter" ? Math.max(12, strokeWidth * 3) : strokeWidth,
      points: [pt, pt],
    });
  };

  const handlePointerMove = (e: React.PointerEvent<HTMLCanvasElement>) => {
    if (!pendingDraft) return;
    const pt = getNormPos(e);
    if (pendingDraft.kind === "pen" || pendingDraft.kind === "highlighter") {
      setPendingDraft({ ...pendingDraft, points: [...pendingDraft.points, pt] });
    } else {
      setPendingDraft({ ...pendingDraft, points: [pendingDraft.points[0], pt] });
    }
  };

  const handlePointerUp = () => {
    if (!pendingDraft) return;
    commitAnnotations([...pageAnns, pendingDraft]);
    setPendingDraft(null);
  };

  const handleUndo = () => {
    if (!doc || undoStack.length === 0) return;
    const prev = undoStack[undoStack.length - 1];
    setUndoStack((s) => s.slice(0, -1));
    setRedoStack((s) => [...s, pageAnns]);
    onSaveAnnotations(doc.id, pageIdx, prev);
  };

  const handleRedo = () => {
    if (!doc || redoStack.length === 0) return;
    const next = redoStack[redoStack.length - 1];
    setRedoStack((s) => s.slice(0, -1));
    setUndoStack((s) => [...s, pageAnns]);
    onSaveAnnotations(doc.id, pageIdx, next);
  };

  const handleExportAnnotated = async () => {
    if (!pdfBytes || !doc) return;
    setSavingPdf(true);
    setSaveMessage(null);
    try {
      const outBytes = await burnAnnotationsToPdf(pdfBytes, annotations);
      const outTitle = `${doc.title} (Annotated)`;
      await onSaveGeneratedPdf(outTitle, outBytes, "PDF Annotated Export");
      downloadBlob(bytesToBlob(outBytes, "application/pdf"), `${outTitle}.pdf`);
      setSaveMessage("Saved new annotated PDF copy to library and downloaded. Original file left untouched.");
    } catch (e) {
      setSaveMessage(`Export failed: ${e instanceof Error ? e.message : "Unknown error"}`);
    } finally {
      setSavingPdf(false);
    }
  };

  const isBookmarked = docBookmarks.some((b) => b.pageIndex === pageIdx);

  // Empty state if no PDF selected
  if (!doc) {
    return (
      <div className="space-y-6">
        <div className="flex flex-wrap items-end justify-between gap-4">
          <div>
            <h1 className="font-display text-3xl font-semibold text-slate-900 dark:text-slate-100">PDF Reader</h1>
            <p className="mt-1 text-sm text-slate-600 dark:text-slate-400">
              High-resolution offline reader powered by pdf.js with local worker, search, thumbnails, outline, and persistent annotations.
            </p>
          </div>
          <button
            type="button"
            onClick={() => fileRef.current?.click()}
            className="btn-press flex min-h-[40px] items-center gap-2 rounded-lg bg-[#0A84FF] px-4 py-2 text-xs font-medium text-white hover:bg-[#0070E0]"
          >
            <Upload className="h-4 w-4" />
            Open PDF File
          </button>
          <input ref={fileRef} type="file" accept=".pdf" multiple className="hidden" onChange={(e) => e.target.files && onUploadFile(e.target.files)} />
        </div>

        {allPdfs.length > 0 ? (
          <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
            {allPdfs.map((p) => (
              <button
                key={p.id}
                type="button"
                onClick={() => onSelectDoc(p)}
                className="workspace-surface btn-press rounded-xl p-4 text-left hover:border-[#0A84FF]/40"
              >
                <div className="flex items-center gap-2 text-xs text-slate-500 dark:text-slate-400">
                  <FileText className="h-3.5 w-3.5" />
                  <span className="font-mono-tabular">{p.pageCount} pages</span>
                </div>
                <div className="mt-2 truncate font-medium text-slate-900 dark:text-slate-100">{p.title}</div>
                <div className="mt-1 text-xs text-slate-500 dark:text-slate-400">Resume page {p.lastPage + 1}</div>
              </button>
            ))}
          </div>
        ) : (
          <div className="workspace-surface rounded-2xl p-12 text-center">
            <FileText className="mx-auto h-10 w-10 text-slate-400" />
            <h2 className="mt-3 font-display text-2xl font-semibold text-slate-900 dark:text-slate-100">No PDFs in Library Yet</h2>
            <p className="mx-auto mt-1 max-w-md text-sm text-slate-600 dark:text-slate-400">
              Upload any local PDF to read offline, search text, add bookmarks, draw highlights, and export an annotated copy. Your files never leave this browser.
            </p>
            <button
              type="button"
              onClick={() => fileRef.current?.click()}
              className="btn-press mt-5 inline-flex min-h-[40px] items-center gap-2 rounded-lg bg-[#0A84FF] px-5 py-2 text-xs font-medium text-white hover:bg-[#0070E0]"
            >
              <Upload className="h-4 w-4" />
              Select PDF
            </button>
          </div>
        )}
      </div>
    );
  }

  // Non-PDF text reader fallback
  if (doc.format !== "PDF") {
    return (
      <div className="space-y-4">
        <div className="workspace-surface flex flex-wrap items-center justify-between gap-3 rounded-xl px-4 py-3">
          <div>
            <div className="font-display text-2xl font-semibold text-slate-900 dark:text-slate-100">{doc.title}</div>
            <div className="text-xs text-slate-500 dark:text-slate-400">{doc.format} · {doc.author}</div>
          </div>
          <button
            type="button"
            onClick={() => onSendToNotes(doc.title, doc.textContent ?? "", doc.id)}
            className="btn-press flex min-h-[38px] items-center gap-2 rounded-lg bg-[#0D9488] px-3.5 py-2 text-xs font-medium text-white"
          >
            <NotebookPen className="h-3.5 w-3.5" />
            Save to Notes
          </button>
        </div>
        <article className="workspace-surface mx-auto max-w-3xl whitespace-pre-wrap rounded-2xl p-8 text-sm leading-relaxed text-slate-800 dark:text-slate-200">
          {doc.textContent || "No preview text available. Download or convert this file in File Manager."}
        </article>
      </div>
    );
  }

  return (
    <div ref={containerRef} className={`flex flex-col gap-3 ${fullscreen ? "fixed inset-0 z-50 bg-slate-100 p-3 dark:bg-[#0B0E14]" : ""}`}>
      {/* Primary Reader Toolbar */}
      <div className="workspace-surface flex flex-wrap items-center justify-between gap-2 rounded-xl px-3 py-2">
        <div className="flex min-w-0 items-center gap-2">
          <select
            value={doc.id}
            onChange={(e) => {
              const found = allPdfs.find((x) => x.id === e.target.value);
              if (found) onSelectDoc(found);
            }}
            aria-label="Select PDF document"
            className="max-w-[200px] truncate rounded-lg border border-slate-200 bg-white px-2.5 py-1.5 text-xs font-medium text-slate-900 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-100"
          >
            {allPdfs.map((p) => (
              <option key={p.id} value={p.id}>{p.title}</option>
            ))}
          </select>
          <button type="button" onClick={() => fileRef.current?.click()} className="rounded-lg border border-slate-200 px-2.5 py-1.5 text-xs text-slate-700 hover:bg-slate-100 dark:border-slate-700 dark:text-slate-200 dark:hover:bg-slate-800">
            Open
          </button>
          <input ref={fileRef} type="file" accept=".pdf" multiple className="hidden" onChange={(e) => e.target.files && onUploadFile(e.target.files)} />
        </div>

        {/* Page navigation */}
        <div className="flex items-center gap-1.5">
          <button type="button" disabled={pageIdx <= 0} onClick={() => setPageIdx((p) => Math.max(0, p - 1))} aria-label="Previous page" className="rounded-lg p-1.5 text-slate-700 hover:bg-slate-100 disabled:opacity-35 dark:text-slate-200 dark:hover:bg-slate-800">
            <ChevronLeft className="h-4 w-4" />
          </button>
          <input
            type="number"
            min={1}
            max={Math.max(1, numPages)}
            value={pageIdx + 1}
            onChange={(e) => {
              const n = Number(e.target.value);
              if (n >= 1 && n <= numPages) setPageIdx(n - 1);
            }}
            aria-label="Current page number"
            className="font-mono-tabular w-12 rounded-md border border-slate-200 bg-white px-1.5 py-1 text-center text-xs text-slate-900 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-100"
          />
          <span className="font-mono-tabular text-xs text-slate-500 dark:text-slate-400">/ {numPages}</span>
          <button type="button" disabled={pageIdx >= numPages - 1} onClick={() => setPageIdx((p) => Math.min(numPages - 1, p + 1))} aria-label="Next page" className="rounded-lg p-1.5 text-slate-700 hover:bg-slate-100 disabled:opacity-35 dark:text-slate-200 dark:hover:bg-slate-800">
            <ChevronRight className="h-4 w-4" />
          </button>
        </div>

        {/* Zoom / Layout / Theme */}
        <div className="flex flex-wrap items-center gap-1">
          <button type="button" onClick={() => setZoom((z) => Math.max(0.5, Math.round((z - 0.15) * 100) / 100))} aria-label="Zoom out" className="rounded-lg p-1.5 text-slate-700 hover:bg-slate-100 dark:text-slate-200 dark:hover:bg-slate-800">
            <ZoomOut className="h-4 w-4" />
          </button>
          <span className="font-mono-tabular w-11 text-center text-xs text-slate-700 dark:text-slate-200">{Math.round(zoom * 100)}%</span>
          <button type="button" onClick={() => setZoom((z) => Math.min(3, Math.round((z + 0.15) * 100) / 100))} aria-label="Zoom in" className="rounded-lg p-1.5 text-slate-700 hover:bg-slate-100 dark:text-slate-200 dark:hover:bg-slate-800">
            <ZoomIn className="h-4 w-4" />
          </button>
          <button type="button" onClick={() => setRotation((r) => (r + 90) % 360)} aria-label="Rotate view" className="rounded-lg p-1.5 text-slate-700 hover:bg-slate-100 dark:text-slate-200 dark:hover:bg-slate-800">
            <RotateCw className="h-4 w-4" />
          </button>
          <select value={viewMode} onChange={(e) => setViewMode(e.target.value as ReaderViewMode)} aria-label="View mode" className="rounded-lg border border-slate-200 bg-white px-2 py-1 text-xs text-slate-700 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-200">
            <option value="single">Single</option>
            <option value="two-page">Two-page</option>
          </select>
          <select value={theme} onChange={(e) => setTheme(e.target.value as ReadingTheme)} aria-label="Reading theme" className="rounded-lg border border-slate-200 bg-white px-2 py-1 text-xs text-slate-700 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-200">
            <option value="day">Day</option>
            <option value="sepia">Sepia</option>
            <option value="night">Night</option>
          </select>
          <button type="button" onClick={() => onToggleBookmark(doc.id, pageIdx, `Page ${pageIdx + 1}`)} aria-label="Toggle bookmark" className={`rounded-lg p-1.5 ${isBookmarked ? "bg-amber-100 text-amber-800 dark:bg-amber-900/50 dark:text-amber-200" : "text-slate-700 hover:bg-slate-100 dark:text-slate-200 dark:hover:bg-slate-800"}`}>
            <Bookmark className="h-4 w-4" />
          </button>
          <button type="button" onClick={() => setFullscreen((v) => !v)} aria-label="Toggle fullscreen" className="rounded-lg p-1.5 text-slate-700 hover:bg-slate-100 dark:text-slate-200 dark:hover:bg-slate-800">
            {fullscreen ? <Minimize2 className="h-4 w-4" /> : <Maximize2 className="h-4 w-4" />}
          </button>
        </div>
      </div>

      {/* Annotation & Export Toolbar */}
      <div className="workspace-surface flex flex-wrap items-center gap-1.5 rounded-xl px-3 py-2 text-xs">
        {(
          [
            { id: "none", label: "Select", Icon: MousePointer2 },
            { id: "highlighter", label: "Highlight", Icon: Highlighter },
            { id: "pen", label: "Pen", Icon: PenTool },
            { id: "rect", label: "Box", Icon: Square },
            { id: "circle", label: "Circle", Icon: Circle },
            { id: "line", label: "Line", Icon: Minus },
            { id: "note", label: "Note", Icon: StickyNote },
            { id: "signature", label: "Sign", Icon: PenTool },
          ] as const
        ).map(({ id, label, Icon }) => (
          <button
            key={id}
            type="button"
            onClick={() => setTool(id)}
            className={`btn-press flex items-center gap-1 whitespace-nowrap rounded-lg px-2.5 py-1.5 font-medium ${
              tool === id
                ? "bg-slate-900 text-white dark:bg-slate-100 dark:text-slate-900"
                : "text-slate-700 hover:bg-slate-100 dark:text-slate-300 dark:hover:bg-slate-800"
            }`}
          >
            <Icon className="h-3.5 w-3.5" />
            {label}
          </button>
        ))}

        <input type="color" value={drawColor} onChange={(e) => setDrawColor(e.target.value)} aria-label="Annotation color" className="h-7 w-7 cursor-pointer rounded border border-slate-300 bg-transparent p-0.5 dark:border-slate-600" />
        <input type="range" min={1} max={10} value={strokeWidth} onChange={(e) => setStrokeWidth(Number(e.target.value))} aria-label="Stroke width" className="w-16 accent-[#0A84FF]" />
        {tool === "note" && (
          <input value={noteInput} onChange={(e) => setNoteInput(e.target.value)} placeholder="Sticky note text..." className="w-36 rounded-md border border-slate-200 bg-white px-2 py-1 text-xs text-slate-900 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-100" />
        )}
        {tool === "signature" && (
          <button type="button" onClick={() => setShowSigModal(true)} className="rounded-md border border-slate-200 px-2 py-1 text-slate-700 hover:bg-slate-100 dark:border-slate-700 dark:text-slate-200">
            Manage Signature
          </button>
        )}

        <div className="ml-auto flex items-center gap-1">
          <button type="button" disabled={undoStack.length === 0} onClick={handleUndo} aria-label="Undo annotation" className="rounded-lg p-1.5 text-slate-700 hover:bg-slate-100 disabled:opacity-35 dark:text-slate-200 dark:hover:bg-slate-800">
            <Undo2 className="h-3.5 w-3.5" />
          </button>
          <button type="button" disabled={redoStack.length === 0} onClick={handleRedo} aria-label="Redo annotation" className="rounded-lg p-1.5 text-slate-700 hover:bg-slate-100 disabled:opacity-35 dark:text-slate-200 dark:hover:bg-slate-800">
            <Redo2 className="h-3.5 w-3.5" />
          </button>
          <button type="button" disabled={pageAnns.length === 0} onClick={() => commitAnnotations([])} aria-label="Clear page annotations" className="rounded-lg p-1.5 text-slate-700 hover:bg-red-50 hover:text-red-600 disabled:opacity-35 dark:text-slate-200 dark:hover:bg-red-950/40">
            <Eraser className="h-3.5 w-3.5" />
          </button>
          <button
            type="button"
            disabled={savingPdf || !pdfBytes}
            onClick={() => void handleExportAnnotated()}
            className="btn-press flex items-center gap-1.5 whitespace-nowrap rounded-lg bg-[#0A84FF] px-3 py-1.5 font-medium text-white hover:bg-[#0070E0] disabled:opacity-50"
          >
            <Download className="h-3.5 w-3.5" />
            {savingPdf ? "Saving…" : "Save Annotated Copy"}
          </button>
        </div>
      </div>

      {saveMessage && (
        <div className="rounded-lg border border-sky-200 bg-sky-50 px-3 py-2 text-xs text-sky-900 dark:border-sky-800 dark:bg-sky-950/50 dark:text-sky-200">
          {saveMessage}
        </div>
      )}

      {/* Main Split: Sidebar + Canvas Viewport */}
      <div className="grid min-h-[68vh] gap-3 lg:grid-cols-[240px_1fr]">
        {/* Left Sidebar */}
        <aside className="workspace-surface flex flex-col overflow-hidden rounded-xl">
          <div className="grid grid-cols-4 border-b border-slate-200 text-[11px] font-medium dark:border-slate-800">
            {(["thumbs", "search", "outline", "bookmarks"] as const).map((tab) => (
              <button
                key={tab}
                type="button"
                onClick={() => setSideTab(tab)}
                className={`py-2 capitalize ${sideTab === tab ? "border-b-2 border-[#0A84FF] text-[#0A84FF]" : "text-slate-500 dark:text-slate-400"}`}
              >
                {tab === "thumbs" ? "Pages" : tab === "bookmarks" ? "Marks" : tab}
              </button>
            ))}
          </div>
          <div className="max-h-[66vh] flex-1 overflow-y-auto p-2.5">
            {sideTab === "thumbs" && (
              <div className="grid grid-cols-2 gap-2">
                {Array.from({ length: numPages }, (_, i) => (
                  <button
                    key={i}
                    type="button"
                    onClick={() => setPageIdx(i)}
                    className={`overflow-hidden rounded-lg border p-1 text-center ${
                      i === pageIdx ? "border-[#0A84FF] bg-sky-50 dark:bg-sky-950/40" : "border-slate-200 dark:border-slate-800"
                    }`}
                  >
                    {thumbs[i] ? (
                      <img src={thumbs[i]} alt={`Page ${i + 1}`} className="mx-auto w-full rounded bg-white" />
                    ) : (
                      <div className="flex h-20 items-center justify-center bg-slate-100 text-xs text-slate-400 dark:bg-slate-800">{i + 1}</div>
                    )}
                    <div className="font-mono-tabular mt-1 text-[10px] text-slate-600 dark:text-slate-400">{i + 1}</div>
                  </button>
                ))}
              </div>
            )}

            {sideTab === "search" && (
              <div className="space-y-2.5">
                <div className="flex items-center gap-1.5 rounded-lg border border-slate-200 bg-white px-2 py-1.5 dark:border-slate-700 dark:bg-slate-900">
                  <Search className="h-3.5 w-3.5 text-slate-400" />
                  <input
                    value={searchQuery}
                    onChange={(e) => {
                      setSearchQuery(e.target.value);
                      setMatchCursor(0);
                    }}
                    placeholder="Find in PDF…"
                    className="w-full bg-transparent text-xs text-slate-900 focus:outline-none dark:text-slate-100"
                  />
                </div>
                <label className="flex items-center gap-1.5 text-[11px] text-slate-600 dark:text-slate-400">
                  <input type="checkbox" checked={caseSensitive} onChange={(e) => setCaseSensitive(e.target.checked)} />
                  Case sensitive
                </label>
                {extractingText && <div className="text-xs text-slate-500">Indexing document text…</div>}
                {isLikelyScanned && (
                  <div className="rounded-lg border border-amber-200 bg-amber-50 p-2.5 text-[11px] text-amber-900 dark:border-amber-800 dark:bg-amber-950/50 dark:text-amber-200">
                    This PDF looks scanned (very little selectable text).
                    <button type="button" onClick={onOpenOcr} className="mt-1.5 block font-semibold underline">
                      Run OCR in Scanner &amp; OCR →
                    </button>
                  </div>
                )}
                {searchQuery.trim() && (
                  <div className="flex items-center justify-between text-[11px] text-slate-500 dark:text-slate-400">
                    <span className="font-mono-tabular">{matches.length} matching page(s)</span>
                    {matches.length > 0 && (
                      <div className="flex gap-1">
                        <button
                          type="button"
                          onClick={() => {
                            const next = (matchCursor - 1 + matches.length) % matches.length;
                            setMatchCursor(next);
                            setPageIdx(matches[next].pageIndex);
                          }}
                          className="rounded border px-1.5 py-0.5 dark:border-slate-700"
                        >
                          Prev
                        </button>
                        <button
                          type="button"
                          onClick={() => {
                            const next = (matchCursor + 1) % matches.length;
                            setMatchCursor(next);
                            setPageIdx(matches[next].pageIndex);
                          }}
                          className="rounded border px-1.5 py-0.5 dark:border-slate-700"
                        >
                          Next
                        </button>
                      </div>
                    )}
                  </div>
                )}
                <div className="space-y-1.5">
                  {matches.map((m, idx) => (
                    <button
                      key={m.pageIndex}
                      type="button"
                      onClick={() => {
                        setMatchCursor(idx);
                        setPageIdx(m.pageIndex);
                      }}
                      className="w-full rounded-lg border border-slate-200 p-2 text-left text-[11px] hover:bg-slate-50 dark:border-slate-800 dark:hover:bg-slate-800/60"
                    >
                      <div className="font-mono-tabular font-semibold text-[#0A84FF]">Page {m.pageIndex + 1} · {m.countOnPage} hits</div>
                      <div className="mt-0.5 line-clamp-3 text-slate-600 dark:text-slate-300">{m.snippet}</div>
                    </button>
                  ))}
                </div>
                {extractedPages && extractedPages[pageIdx] && (
                  <button
                    type="button"
                    onClick={() => onSendToNotes(`${doc.title} — p.${pageIdx + 1}`, extractedPages[pageIdx], doc.id)}
                    className="w-full rounded-lg border border-slate-200 px-2.5 py-1.5 text-[11px] font-medium text-slate-700 hover:bg-slate-50 dark:border-slate-700 dark:text-slate-200 dark:hover:bg-slate-800"
                  >
                    Copy Current Page Text to Note
                  </button>
                )}
              </div>
            )}

            {sideTab === "outline" && (
              <div className="space-y-1 text-xs">
                {outline.length === 0 ? (
                  <div className="p-2 text-slate-500 dark:text-slate-400">No embedded outline / TOC in this PDF.</div>
                ) : (
                  outline.map((o, i) => (
                    <button
                      key={i}
                      type="button"
                      disabled={o.pageIndex === null}
                      onClick={() => o.pageIndex !== null && setPageIdx(o.pageIndex)}
                      className="flex w-full items-center justify-between gap-2 rounded-md px-2 py-1.5 text-left hover:bg-slate-100 disabled:opacity-50 dark:hover:bg-slate-800"
                    >
                      <span className="truncate text-slate-800 dark:text-slate-200">{o.title}</span>
                      {o.pageIndex !== null && <span className="font-mono-tabular text-[10px] text-slate-500">{o.pageIndex + 1}</span>}
                    </button>
                  ))
                )}
              </div>
            )}

            {sideTab === "bookmarks" && (
              <div className="space-y-1.5 text-xs">
                {docBookmarks.length === 0 ? (
                  <div className="p-2 text-slate-500 dark:text-slate-400">No bookmarks yet. Click the bookmark icon in the toolbar to save this page.</div>
                ) : (
                  docBookmarks.map((b) => (
                    <button
                      key={b.id}
                      type="button"
                      onClick={() => setPageIdx(b.pageIndex)}
                      className="flex w-full items-center justify-between rounded-md border border-slate-200 px-2.5 py-1.5 text-left hover:bg-slate-50 dark:border-slate-800 dark:hover:bg-slate-800/60"
                    >
                      <span className="text-slate-800 dark:text-slate-200">{b.label}</span>
                      <span className="font-mono-tabular text-[10px] text-slate-500">p.{b.pageIndex + 1}</span>
                    </button>
                  ))
                )}
              </div>
            )}
          </div>
        </aside>

        {/* Canvas Viewport */}
        <div
          className={`flex items-start justify-center overflow-auto rounded-xl border border-slate-200 p-4 dark:border-slate-800 ${
            theme === "night" ? "bg-[#0F131A]" : theme === "sepia" ? "bg-[#EFE5D0]" : "bg-slate-200/60 dark:bg-[#0E1218]"
          }`}
        >
          {loading && <div className="py-16 text-sm text-slate-500">Rendering PDF locally…</div>}
          {error && <div className="max-w-md rounded-xl border border-red-200 bg-red-50 p-5 text-sm text-red-700 dark:border-red-900 dark:bg-red-950/50 dark:text-red-300">{error}</div>}
          {!loading && !error && (
            <div className={`flex items-start gap-4 ${theme === "night" ? "invert hue-rotate-180" : ""}`}>
              <div className="relative shadow-lg">
                <canvas ref={canvasRef} className="block bg-white" />
                <canvas
                  ref={overlayRef}
                  onPointerDown={handlePointerDown}
                  onPointerMove={handlePointerMove}
                  onPointerUp={handlePointerUp}
                  onPointerLeave={handlePointerUp}
                  className={`absolute inset-0 touch-none ${tool === "none" ? "pointer-events-none" : "cursor-crosshair"}`}
                />
              </div>
              {viewMode === "two-page" && pageIdx + 1 < numPages && (
                <div className="relative shadow-lg">
                  <canvas ref={canvas2Ref} className="block bg-white" />
                </div>
              )}
            </div>
          )}
        </div>
      </div>

      {/* Note on vector vs burned-in annotations */}
      <div className="text-[11px] text-slate-500 dark:text-slate-400">
        Annotations auto-save locally per page as vector overlays. Click <strong>Save Annotated Copy</strong> to burn drawings, notes, and visual signature stamps into a real new PDF file without overwriting the original. Visual signature stamps are <strong>not</strong> cryptographically verified PKCS#7 digital signatures.
      </div>

      {/* Signature Pad Modal */}
      {showSigModal && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/40 p-4 backdrop-blur-sm">
          <div className="w-full max-w-md rounded-2xl border border-slate-200 bg-white p-5 shadow-xl dark:border-slate-700 dark:bg-slate-900">
            <h3 className="font-display text-2xl font-semibold text-slate-900 dark:text-slate-100">Visual Signature Pad</h3>
            <p className="mt-1 text-xs text-slate-500 dark:text-slate-400">
              Draws a transparent PNG stamp. Not a cryptographic X.509/PKCS#7 certificate signature.
            </p>
            <input
              value={sigName}
              onChange={(e) => setSigName(e.target.value)}
              placeholder="Signature label"
              className="mt-3 w-full rounded-lg border border-slate-200 bg-white px-3 py-2 text-xs text-slate-900 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-100"
            />
            <canvas
              ref={sigCanvasRef}
              width={400}
              height={140}
              onPointerDown={(e) => {
                const ctx = sigCanvasRef.current?.getContext("2d");
                if (!ctx) return;
                const r = e.currentTarget.getBoundingClientRect();
                sigDrawing.current = true;
                ctx.strokeStyle = "#0F172A";
                ctx.lineWidth = 2.5;
                ctx.lineCap = "round";
                ctx.beginPath();
                ctx.moveTo(e.clientX - r.left, e.clientY - r.top);
              }}
              onPointerMove={(e) => {
                if (!sigDrawing.current) return;
                const ctx = sigCanvasRef.current?.getContext("2d");
                if (!ctx) return;
                const r = e.currentTarget.getBoundingClientRect();
                ctx.lineTo(e.clientX - r.left, e.clientY - r.top);
                ctx.stroke();
              }}
              onPointerUp={() => { sigDrawing.current = false; }}
              onPointerLeave={() => { sigDrawing.current = false; }}
              className="mt-3 w-full cursor-crosshair rounded-lg border border-slate-300 bg-white touch-none"
            />
            <div className="mt-3 flex justify-between gap-2">
              <button
                type="button"
                onClick={() => {
                  const ctx = sigCanvasRef.current?.getContext("2d");
                  if (ctx && sigCanvasRef.current) ctx.clearRect(0, 0, sigCanvasRef.current.width, sigCanvasRef.current.height);
                }}
                className="rounded-lg border border-slate-200 px-3 py-1.5 text-xs dark:border-slate-700"
              >
                Clear
              </button>
              <div className="flex gap-2">
                <button type="button" onClick={() => setShowSigModal(false)} className="rounded-lg border border-slate-200 px-3 py-1.5 text-xs dark:border-slate-700">
                  Close
                </button>
                <button
                  type="button"
                  onClick={() => {
                    if (!sigCanvasRef.current) return;
                    const dataUrl = sigCanvasRef.current.toDataURL("image/png");
                    onSaveSignature(sigName.trim() || "My Signature", dataUrl);
                    setSigName("");
                    setShowSigModal(false);
                  }}
                  className="rounded-lg bg-[#0A84FF] px-3 py-1.5 text-xs font-medium text-white"
                >
                  Save Signature
                </button>
              </div>
            </div>
            {signatures.length > 0 && (
              <div className="mt-4 space-y-1.5 border-t border-slate-200 pt-3 dark:border-slate-800">
                <div className="text-[11px] font-medium text-slate-500">Saved stamps (click to select):</div>
                {signatures.map((s) => (
                  <button
                    key={s.id}
                    type="button"
                    onClick={() => {
                      setSelectedSigId(s.id);
                      setTool("signature");
                      setShowSigModal(false);
                    }}
                    className="flex w-full items-center justify-between rounded-lg border border-slate-200 p-2 text-xs hover:bg-slate-50 dark:border-slate-700 dark:hover:bg-slate-800"
                  >
                    <span>{s.name}</span>
                    <img src={s.dataUrl} alt={s.name} className="h-7 rounded bg-white px-1" />
                  </button>
                ))}
              </div>
            )}
          </div>
        </div>
      )}
    </div>
  );
};
