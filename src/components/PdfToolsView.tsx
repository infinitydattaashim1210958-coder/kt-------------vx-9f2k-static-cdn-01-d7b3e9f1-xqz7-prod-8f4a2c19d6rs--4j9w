import React, { useMemo, useState } from "react";
import {
  AlertTriangle,
  ArrowDown,
  ArrowUp,
  Copy,
  Crop,
  Droplets,
  FileArchive,
  FileCode,
  FileImage,
  FilePlus2,
  FileText,
  GitCompare,
  Hash,
  Info,
  Layers,
  Lock,
  Minimize2,
  Plus,
  RotateCw,
  Scissors,
  Search,
  ShieldCheck,
  Shuffle,
  Trash2,
} from "lucide-react";
import type { PdfMetadataInfo, PdfSecurityFinding, WorkspaceDoc } from "../types/workspace";
import {
  addPageNumbersToPdf,
  addWatermarkToPdf,
  bytesToBlob,
  compareTwoPdfs,
  compressPdf,
  cropPdfPages,
  exportPdfToImagesZip,
  extractPdfAllText,
  getPdfPageCount,
  imagesToPdf,
  mergePdfs,
  mixAlternatePdfs,
  nUpPdf,
  organizePdf,
  readPdfMetadata,
  sanitizePdf,
  splitPdfByIndices,
  splitPdfEveryN,
  stripPdfMetadata,
  unicodeTextToPdf,
  updatePdfMetadata,
  validatePageRangeSpec,
  type PageOp,
} from "../engines/pdfEngine";
import { importDocx } from "../engines/officeEngine";
import { getDocBlob } from "../engines/storageEngine";
import { downloadBlob, formatBytes } from "../engines/securityGuards";

type ToolId =
  | "merge"
  | "mix"
  | "split"
  | "splitN"
  | "organize"
  | "crop"
  | "nup"
  | "img2pdf"
  | "txt2pdf"
  | "docx2pdf"
  | "pdf2img"
  | "pdf2txt"
  | "compress"
  | "watermark"
  | "numbers"
  | "metadata"
  | "sanitize"
  | "compare"
  | "limitations";

interface PdfToolsViewProps {
  allPdfs: WorkspaceDoc[];
  onSaveGeneratedPdf: (title: string, bytes: Uint8Array, sourceLabel: string) => Promise<void>;
}

const TOOL_ITEMS: Array<{
  id: ToolId;
  category: "Organize" | "Convert" | "Optimize" | "Security";
  title: string;
  desc: string;
  Icon: React.FC<{ className?: string }>;
}> = [
  { id: "merge", category: "Organize", title: "Merge PDFs", desc: "Combine 2+ PDFs in custom order.", Icon: Layers },
  { id: "mix", category: "Organize", title: "Alternate Mix", desc: "Interleave pages from multiple PDFs.", Icon: Shuffle },
  { id: "split", category: "Organize", title: "Split / Extract Range", desc: "Ranges like 1-5, 2,4, 8-.", Icon: Scissors },
  { id: "splitN", category: "Organize", title: "Split Every N Pages", desc: "Export chunks into a clean ZIP.", Icon: FileArchive },
  { id: "organize", category: "Organize", title: "Organize Pages", desc: "Reorder, rotate, duplicate, reverse, add blank.", Icon: RotateCw },
  { id: "crop", category: "Organize", title: "Crop Margins", desc: "Trim top/right/bottom/left margins (pt).", Icon: Crop },
  { id: "nup", category: "Organize", title: "N-Up Sheet", desc: "Place 2 or 4 pages per A4 sheet.", Icon: Layers },
  { id: "img2pdf", category: "Convert", title: "Images to PDF", desc: "JPG/PNG/WebP to multi-page A4 PDF.", Icon: FileImage },
  { id: "txt2pdf", category: "Convert", title: "Text / MD to PDF", desc: "Unicode-safe Bengali/Devanagari/Latin PDF.", Icon: FilePlus2 },
  { id: "docx2pdf", category: "Convert", title: "DOCX to Text / PDF", desc: "Extract DOCX via mammoth (BSD-2) to PDF.", Icon: FileCode },
  { id: "pdf2img", category: "Convert", title: "PDF to Images (ZIP)", desc: "Render pages to PNG or JPEG archive.", Icon: FileImage },
  { id: "pdf2txt", category: "Convert", title: "PDF to Text / Markdown", desc: "Extract selectable text from all pages.", Icon: FileText },
  { id: "compress", category: "Optimize", title: "Compress PDF", desc: "Downsample/JPEG encode with honest size guard.", Icon: Minimize2 },
  { id: "watermark", category: "Optimize", title: "Text Watermark", desc: "Diagonal watermark on all or selected pages.", Icon: Droplets },
  { id: "numbers", category: "Optimize", title: "Page Numbers & Header", desc: "Number pages and add header/footer text.", Icon: Hash },
  { id: "metadata", category: "Security", title: "Metadata Editor", desc: "Inspect, edit, or strip PDF info fields.", Icon: Info },
  { id: "sanitize", category: "Security", title: "Sanitize & Action Scan", desc: "Detect /JS, /Launch, /OpenAction & rebuild.", Icon: ShieldCheck },
  { id: "compare", category: "Security", title: "Compare Two PDFs", desc: "Page count, dimensions, and text diffs.", Icon: GitCompare },
  { id: "limitations", category: "Security", title: "Encrypt / Redact / Cert", desc: "Honest capability & engine limitations.", Icon: Lock },
];

export const PdfToolsView: React.FC<PdfToolsViewProps> = ({ allPdfs, onSaveGeneratedPdf }) => {
  const [activeTool, setActiveTool] = useState<ToolId>("merge");
  const [query, setQuery] = useState("");
  const [busy, setBusy] = useState(false);
  const [progress, setProgress] = useState<string | null>(null);
  const [resultMsg, setResultMsg] = useState<string | null>(null);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);

  // Common file inputs
  const [selectedIds, setSelectedIds] = useState<string[]>([]);
  const [singleId, setSingleId] = useState<string>("");
  const [secondId, setSecondId] = useState<string>("");
  const [localFiles, setLocalFiles] = useState<File[]>([]);

  // Tool options
  const [rangeSpec, setRangeSpec] = useState("1-3");
  const [splitN, setSplitN] = useState(2);
  const [ops, setOps] = useState<PageOp[]>([]);
  const [cropMargin, setCropMargin] = useState({ top: 24, right: 24, bottom: 24, left: 24 });
  const [perSheet, setPerSheet] = useState<2 | 4>(2);
  const [imgGrayscale, setImgGrayscale] = useState(false);
  const [txtTitle, setTxtTitle] = useState("");
  const [txtBody, setTxtBody] = useState("");
  const [imgFmt, setImgFmt] = useState<"png" | "jpeg">("png");
  const [compQuality, setCompQuality] = useState(0.62);
  const [compScale, setCompScale] = useState(1.25);
  const [compGray, setCompGray] = useState(false);
  const [wmText, setWmText] = useState("STUDY COPY");
  const [wmOpacity, setWmOpacity] = useState(0.2);
  const [wmRange, setWmRange] = useState("");
  const [numPrefix, setNumPrefix] = useState("Page ");
  const [numPos, setNumPos] = useState<"bottom-center" | "bottom-right" | "top-right">("bottom-center");
  const [hdrText, setHdrText] = useState("");
  const [ftrText, setFtrText] = useState("");
  const [metaInfo, setMetaInfo] = useState<PdfMetadataInfo | null>(null);
  const [scanFindings, setScanFindings] = useState<{ before: PdfSecurityFinding[]; after?: PdfSecurityFinding[] } | null>(null);
  const [compareResult, setCompareResult] = useState<Awaited<ReturnType<typeof compareTwoPdfs>> | null>(null);
  const [extractedText, setExtractedText] = useState<string | null>(null);

  const filteredTools = useMemo(() => {
    const q = query.trim().toLowerCase();
    if (!q) return TOOL_ITEMS;
    return TOOL_ITEMS.filter(
      (t) =>
        t.title.toLowerCase().includes(q) ||
        t.desc.toLowerCase().includes(q) ||
        t.category.toLowerCase().includes(q)
    );
  }, [query]);

  const readSingleBytes = async (): Promise<{ name: string; bytes: Uint8Array }> => {
    if (localFiles[0]) {
      return { name: localFiles[0].name, bytes: new Uint8Array(await localFiles[0].arrayBuffer()) };
    }
    const id = singleId || allPdfs[0]?.id;
    const doc = allPdfs.find((d) => d.id === id);
    if (!doc) throw new Error("Choose a library PDF or upload a local PDF file.");
    const blob = await getDocBlob(doc.id);
    if (!blob) throw new Error("File bytes missing from local IndexedDB.");
    return { name: `${doc.title}.pdf`, bytes: new Uint8Array(await blob.arrayBuffer()) };
  };

  const readMultipleBytes = async (): Promise<Array<{ name: string; bytes: Uint8Array }>> => {
    if (localFiles.length > 0) {
      return Promise.all(localFiles.map(async (f) => ({ name: f.name, bytes: new Uint8Array(await f.arrayBuffer()) })));
    }
    const out: Array<{ name: string; bytes: Uint8Array }> = [];
    for (const id of selectedIds) {
      const doc = allPdfs.find((d) => d.id === id);
      if (!doc) continue;
      const blob = await getDocBlob(doc.id);
      if (blob) out.push({ name: `${doc.title}.pdf`, bytes: new Uint8Array(await blob.arrayBuffer()) });
    }
    return out;
  };

  const runTool = async (fn: () => Promise<void>) => {
    setBusy(true);
    setErrorMsg(null);
    setResultMsg(null);
    setProgress(null);
    try {
      await fn();
    } catch (e) {
      setErrorMsg(e instanceof Error ? e.message : "Operation failed.");
    } finally {
      setBusy(false);
      setProgress(null);
    }
  };

  const resetMessages = () => {
    setErrorMsg(null);
    setResultMsg(null);
    setScanFindings(null);
    setCompareResult(null);
    setExtractedText(null);
    setMetaInfo(null);
    setLocalFiles([]);
  };

  const toggleMultiId = (id: string) => {
    setSelectedIds((prev) => (prev.includes(id) ? prev.filter((x) => x !== id) : [...prev, id]));
  };

  return (
    <div className="space-y-6">
      <div>
        <h1 className="font-display text-3xl font-semibold text-slate-900 dark:text-slate-100">PDF Toolkit</h1>
        <p className="mt-1 text-sm text-slate-600 dark:text-slate-400">
          All processing runs locally in your browser using pdf-lib (MIT), pdf.js (Apache-2.0), and JSZip (MIT). Originals are never overwritten.
        </p>
      </div>

      <div className="grid gap-5 lg:grid-cols-[300px_1fr]">
        {/* Tool Catalog */}
        <aside className="space-y-3">
          <div className="workspace-surface flex items-center gap-2 rounded-xl px-3 py-2">
            <Search className="h-4 w-4 text-slate-400" />
            <input
              type="search"
              value={query}
              onChange={(e) => setQuery(e.target.value)}
              placeholder="Search PDF tools…"
              className="w-full bg-transparent text-xs text-slate-900 focus:outline-none dark:text-slate-100"
            />
          </div>
          <div className="max-h-[70vh] space-y-1.5 overflow-y-auto pr-1">
            {filteredTools.map((t) => (
              <button
                key={t.id}
                type="button"
                onClick={() => {
                  setActiveTool(t.id);
                  resetMessages();
                }}
                className={`btn-press flex w-full items-start gap-3 rounded-xl border px-3 py-2.5 text-left ${
                  activeTool === t.id
                    ? "border-[#0A84FF] bg-sky-50 text-slate-900 dark:bg-sky-950/40 dark:text-slate-100"
                    : "border-transparent bg-white/70 text-slate-700 hover:border-slate-200 dark:bg-slate-900/60 dark:text-slate-300 dark:hover:border-slate-700"
                }`}
              >
                <t.Icon className="mt-0.5 h-4 w-4 shrink-0 text-[#0A84FF]" />
                <div className="min-w-0">
                  <div className="truncate text-xs font-semibold">{t.title}</div>
                  <div className="text-[11px] text-slate-500 dark:text-slate-400">{t.category} · {t.desc}</div>
                </div>
              </button>
            ))}
          </div>
        </aside>

        {/* Active Tool Panel */}
        <div className="workspace-surface rounded-2xl p-6 space-y-4">
          <div className="border-b border-slate-200 pb-3 dark:border-slate-800">
            <h2 className="font-display text-2xl font-semibold text-slate-900 dark:text-slate-100">
              {TOOL_ITEMS.find((t) => t.id === activeTool)?.title}
            </h2>
            <p className="mt-0.5 text-xs text-slate-500 dark:text-slate-400">
              {TOOL_ITEMS.find((t) => t.id === activeTool)?.desc}
            </p>
          </div>

          {/* Multi-file PDF selector for Merge / Mix */}
          {(activeTool === "merge" || activeTool === "mix") && (
            <div className="space-y-3">
              <div className="text-xs font-medium text-slate-700 dark:text-slate-300">Upload PDFs or select 2+ from library (order preserved):</div>
              <input
                type="file"
                accept=".pdf"
                multiple
                onChange={(e) => setLocalFiles(Array.from(e.target.files ?? []))}
                className="block w-full text-xs text-slate-600 file:mr-3 file:rounded-lg file:border-0 file:bg-slate-900 file:px-3 file:py-1.5 file:text-xs file:font-medium file:text-white dark:text-slate-300 dark:file:bg-slate-100 dark:file:text-slate-900"
              />
              {allPdfs.length > 0 && localFiles.length === 0 && (
                <div className="space-y-1.5">
                  {allPdfs.map((d) => (
                    <label key={d.id} className="flex cursor-pointer items-center gap-2.5 rounded-lg border border-slate-200 px-3 py-2 text-xs dark:border-slate-800">
                      <input type="checkbox" checked={selectedIds.includes(d.id)} onChange={() => toggleMultiId(d.id)} className="accent-[#0A84FF]" />
                      <span className="flex-1 truncate font-medium text-slate-900 dark:text-slate-100">{d.title}</span>
                      <span className="font-mono-tabular text-slate-500">{d.pageCount}p · {formatBytes(d.sizeBytes)}</span>
                    </label>
                  ))}
                </div>
              )}
              <button
                type="button"
                disabled={busy}
                onClick={() =>
                  void runTool(async () => {
                    const list = await readMultipleBytes();
                    const out =
                      activeTool === "merge"
                        ? await mergePdfs(list.map((x) => x.bytes))
                        : await mixAlternatePdfs(list.map((x) => x.bytes));
                    const title = activeTool === "merge" ? `Merged (${list.length} PDFs)` : `Mixed (${list.length} PDFs)`;
                    await onSaveGeneratedPdf(title, out, `PDF ${activeTool}`);
                    downloadBlob(bytesToBlob(out, "application/pdf"), `${title}.pdf`);
                    setResultMsg(`${title} created (${formatBytes(out.byteLength)}). Saved to library and downloaded.`);
                  })
                }
                className="btn-press rounded-lg bg-[#0A84FF] px-4 py-2 text-xs font-medium text-white disabled:opacity-50"
              >
                {busy ? "Processing…" : activeTool === "merge" ? "Merge PDFs" : "Alternate Mix PDFs"}
              </button>
            </div>
          )}

          {/* Single-PDF selector shared by most tools */}
          {["split", "splitN", "organize", "crop", "nup", "pdf2img", "pdf2txt", "compress", "watermark", "numbers", "metadata", "sanitize"].includes(activeTool) && (
            <div className="grid gap-3 sm:grid-cols-2">
              <label className="block text-xs text-slate-600 dark:text-slate-400">
                Library PDF
                <select
                  value={singleId || allPdfs[0]?.id || ""}
                  onChange={(e) => {
                    setSingleId(e.target.value);
                    setLocalFiles([]);
                  }}
                  className="mt-1 w-full rounded-lg border border-slate-200 bg-white px-3 py-2 text-xs text-slate-900 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-100"
                >
                  {allPdfs.length === 0 && <option value="">No PDFs saved — upload a file →</option>}
                  {allPdfs.map((d) => (
                    <option key={d.id} value={d.id}>{d.title} ({d.pageCount}p)</option>
                  ))}
                </select>
              </label>
              <label className="block text-xs text-slate-600 dark:text-slate-400">
                Or Upload Local PDF
                <input
                  type="file"
                  accept=".pdf"
                  onChange={(e) => setLocalFiles(e.target.files ? [e.target.files[0]] : [])}
                  className="mt-1 block w-full text-xs text-slate-600 file:mr-2 file:rounded-md file:border-0 file:bg-slate-200 file:px-2.5 file:py-1.5 file:text-xs file:text-slate-800 dark:text-slate-300 dark:file:bg-slate-800 dark:file:text-slate-200"
                />
              </label>
            </div>
          )}

          {/* Tool-specific controls */}
          {activeTool === "split" && (
            <div className="space-y-3">
              <label className="block text-xs text-slate-600 dark:text-slate-400">
                Page range (supports 1-5, 2,4,6, 5-, -3)
                <input value={rangeSpec} onChange={(e) => setRangeSpec(e.target.value)} className="font-mono-tabular mt-1 w-full max-w-xs rounded-lg border border-slate-200 bg-white px-3 py-2 text-xs text-slate-900 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-100" />
              </label>
              <button
                type="button"
                disabled={busy}
                onClick={() =>
                  void runTool(async () => {
                    const { name, bytes } = await readSingleBytes();
                    const count = await getPdfPageCount(bytes);
                    const check = validatePageRangeSpec(rangeSpec, count);
                    if (!check.valid) throw new Error(check.error);
                    const out = await splitPdfByIndices(bytes, check.indices);
                    const title = `${name.replace(/\.pdf$/i, "")} (Extract ${check.indices.length}p)`;
                    await onSaveGeneratedPdf(title, out, "PDF Split");
                    downloadBlob(bytesToBlob(out, "application/pdf"), `${title}.pdf`);
                    setResultMsg(`Extracted ${check.indices.length} page(s) (${formatBytes(out.byteLength)}).`);
                  })
                }
                className="btn-press rounded-lg bg-[#0A84FF] px-4 py-2 text-xs font-medium text-white"
              >
                Extract Pages
              </button>
            </div>
          )}

          {activeTool === "splitN" && (
            <div className="space-y-3">
              <label className="block text-xs text-slate-600 dark:text-slate-400">
                Pages per split PDF (set 1 for individual pages)
                <input type="number" min={1} max={100} value={splitN} onChange={(e) => setSplitN(Math.max(1, Number(e.target.value)))} className="font-mono-tabular mt-1 block w-28 rounded-lg border border-slate-200 bg-white px-3 py-2 text-xs text-slate-900 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-100" />
              </label>
              <button
                type="button"
                disabled={busy}
                onClick={() =>
                  void runTool(async () => {
                    const { name, bytes } = await readSingleBytes();
                    const base = name.replace(/\.pdf$/i, "");
                    const zipBytes = await splitPdfEveryN(bytes, splitN, base);
                    downloadBlob(bytesToBlob(zipBytes, "application/zip"), `${base}_split_every_${splitN}.zip`);
                    setResultMsg(`Split into ZIP archive (${formatBytes(zipBytes.byteLength)}).`);
                  })
                }
                className="btn-press rounded-lg bg-[#0A84FF] px-4 py-2 text-xs font-medium text-white"
              >
                Split &amp; Download ZIP
              </button>
            </div>
          )}

          {activeTool === "organize" && (
            <div className="space-y-3">
              <div className="flex flex-wrap gap-2">
                <button
                  type="button"
                  onClick={() =>
                    void runTool(async () => {
                      const { bytes } = await readSingleBytes();
                      const count = await getPdfPageCount(bytes);
                      setOps(Array.from({ length: count }, (_, i) => ({ sourceIndex: i, rotationDeg: 0 })));
                      setResultMsg(`Loaded ${count} pages for organizing.`);
                    })
                  }
                  className="rounded-lg border border-slate-300 px-3 py-1.5 text-xs font-medium dark:border-slate-700"
                >
                  Load Pages
                </button>
                {ops.length > 0 && (
                  <>
                    <button type="button" onClick={() => setOps((p) => [...p].reverse())} className="rounded-lg border border-slate-300 px-3 py-1.5 text-xs dark:border-slate-700">Reverse All</button>
                    <button type="button" onClick={() => setOps((p) => p.map((x) => ({ ...x, rotationDeg: (x.rotationDeg + 90) % 360 })))} className="rounded-lg border border-slate-300 px-3 py-1.5 text-xs dark:border-slate-700">Rotate All +90°</button>
                    <button type="button" onClick={() => setOps((p) => [...p, { sourceIndex: -1, rotationDeg: 0 }])} className="flex items-center gap-1 rounded-lg border border-slate-300 px-3 py-1.5 text-xs dark:border-slate-700"><Plus className="h-3 w-3" />Blank Page</button>
                  </>
                )}
              </div>
              {ops.length > 0 && (
                <>
                  <div className="max-h-64 space-y-1.5 overflow-y-auto pr-1">
                    {ops.map((op, i) => (
                      <div key={i} className="flex items-center justify-between gap-2 rounded-lg border border-slate-200 px-3 py-1.5 text-xs dark:border-slate-800">
                        <span className="font-mono-tabular">
                          #{i + 1} — {op.sourceIndex === -1 ? "Blank A4" : `Source Page ${op.sourceIndex + 1}`} ({op.rotationDeg}°)
                        </span>
                        <div className="flex items-center gap-1">
                          <button type="button" onClick={() => setOps((p) => p.map((x, k) => (k === i ? { ...x, rotationDeg: (x.rotationDeg + 90) % 360 } : x)))} aria-label="Rotate page" className="rounded p-1 hover:bg-slate-100 dark:hover:bg-slate-800"><RotateCw className="h-3.5 w-3.5" /></button>
                          <button type="button" onClick={() => setOps((p) => [...p.slice(0, i + 1), { ...op }, ...p.slice(i + 1)])} aria-label="Duplicate page" className="rounded p-1 hover:bg-slate-100 dark:hover:bg-slate-800"><Copy className="h-3.5 w-3.5" /></button>
                          <button type="button" disabled={i === 0} onClick={() => setOps((p) => { const c = [...p]; [c[i - 1], c[i]] = [c[i], c[i - 1]]; return c; })} aria-label="Move up" className="rounded p-1 hover:bg-slate-100 disabled:opacity-30 dark:hover:bg-slate-800"><ArrowUp className="h-3.5 w-3.5" /></button>
                          <button type="button" disabled={i === ops.length - 1} onClick={() => setOps((p) => { const c = [...p]; [c[i + 1], c[i]] = [c[i], c[i + 1]]; return c; })} aria-label="Move down" className="rounded p-1 hover:bg-slate-100 disabled:opacity-30 dark:hover:bg-slate-800"><ArrowDown className="h-3.5 w-3.5" /></button>
                          <button type="button" disabled={ops.length <= 1} onClick={() => setOps((p) => p.filter((_, k) => k !== i))} aria-label="Delete page" className="rounded p-1 text-red-600 hover:bg-red-50 disabled:opacity-30 dark:hover:bg-red-950/40"><Trash2 className="h-3.5 w-3.5" /></button>
                        </div>
                      </div>
                    ))}
                  </div>
                  <button
                    type="button"
                    disabled={busy}
                    onClick={() =>
                      void runTool(async () => {
                        const { name, bytes } = await readSingleBytes();
                        const out = await organizePdf(bytes, ops);
                        const title = `${name.replace(/\.pdf$/i, "")} (Organized)`;
                        await onSaveGeneratedPdf(title, out, "PDF Organize");
                        downloadBlob(bytesToBlob(out, "application/pdf"), `${title}.pdf`);
                        setResultMsg(`Saved organized PDF with ${ops.length} page(s) (${formatBytes(out.byteLength)}).`);
                      })
                    }
                    className="btn-press rounded-lg bg-[#0A84FF] px-4 py-2 text-xs font-medium text-white"
                  >
                    Build Organized PDF
                  </button>
                </>
              )}
            </div>
          )}

          {activeTool === "crop" && (
            <div className="space-y-3">
              <div className="grid grid-cols-2 gap-3 sm:grid-cols-4">
                {(["top", "right", "bottom", "left"] as const).map((side) => (
                  <label key={side} className="block text-xs capitalize text-slate-600 dark:text-slate-400">
                    {side} (pt)
                    <input type="number" min={0} max={250} value={cropMargin[side]} onChange={(e) => setCropMargin((m) => ({ ...m, [side]: Number(e.target.value) }))} className="font-mono-tabular mt-1 w-full rounded-lg border border-slate-200 bg-white px-2.5 py-1.5 text-xs text-slate-900 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-100" />
                  </label>
                ))}
              </div>
              <button
                type="button"
                disabled={busy}
                onClick={() =>
                  void runTool(async () => {
                    const { name, bytes } = await readSingleBytes();
                    const out = await cropPdfPages(bytes, cropMargin);
                    const title = `${name.replace(/\.pdf$/i, "")} (Cropped)`;
                    await onSaveGeneratedPdf(title, out, "PDF Crop");
                    downloadBlob(bytesToBlob(out, "application/pdf"), `${title}.pdf`);
                    setResultMsg(`Cropped PDF saved (${formatBytes(out.byteLength)}).`);
                  })
                }
                className="btn-press rounded-lg bg-[#0A84FF] px-4 py-2 text-xs font-medium text-white"
              >
                Apply Crop
              </button>
            </div>
          )}

          {activeTool === "nup" && (
            <div className="space-y-3">
              <div className="flex gap-2">
                {([2, 4] as const).map((n) => (
                  <button key={n} type="button" onClick={() => setPerSheet(n)} className={`rounded-lg border px-3 py-1.5 text-xs font-medium ${perSheet === n ? "border-[#0A84FF] bg-sky-50 text-[#0A84FF] dark:bg-sky-950/40" : "border-slate-300 dark:border-slate-700"}`}>
                    {n}-Up per A4
                  </button>
                ))}
              </div>
              <button
                type="button"
                disabled={busy}
                onClick={() =>
                  void runTool(async () => {
                    const { name, bytes } = await readSingleBytes();
                    const out = await nUpPdf(bytes, perSheet);
                    const title = `${name.replace(/\.pdf$/i, "")} (${perSheet}-Up)`;
                    await onSaveGeneratedPdf(title, out, "PDF N-Up");
                    downloadBlob(bytesToBlob(out, "application/pdf"), `${title}.pdf`);
                    setResultMsg(`Created ${perSheet}-up PDF (${formatBytes(out.byteLength)}).`);
                  })
                }
                className="btn-press rounded-lg bg-[#0A84FF] px-4 py-2 text-xs font-medium text-white"
              >
                Create {perSheet}-Up PDF
              </button>
            </div>
          )}

          {activeTool === "img2pdf" && (
            <div className="space-y-3">
              <input type="file" accept="image/png,image/jpeg,image/webp,image/bmp" multiple onChange={(e) => setLocalFiles(Array.from(e.target.files ?? []))} className="block w-full text-xs" />
              <label className="flex items-center gap-2 text-xs text-slate-600 dark:text-slate-400">
                <input type="checkbox" checked={imgGrayscale} onChange={(e) => setImgGrayscale(e.target.checked)} />
                Convert to grayscale document scan style
              </label>
              <button
                type="button"
                disabled={busy || localFiles.length === 0}
                onClick={() =>
                  void runTool(async () => {
                    const items = await Promise.all(
                      localFiles.map(async (f) => ({
                        name: f.name,
                        bytes: new Uint8Array(await f.arrayBuffer()),
                        mimeType: f.type,
                      }))
                    );
                    const out = await imagesToPdf(items, { grayscale: imgGrayscale });
                    const title = `Images (${items.length}p)`;
                    await onSaveGeneratedPdf(title, out, "Images to PDF");
                    downloadBlob(bytesToBlob(out, "application/pdf"), `${title}.pdf`);
                    setResultMsg(`Built ${items.length}-page PDF (${formatBytes(out.byteLength)}).`);
                  })
                }
                className="btn-press rounded-lg bg-[#0A84FF] px-4 py-2 text-xs font-medium text-white disabled:opacity-50"
              >
                Convert Images to PDF
              </button>
            </div>
          )}

          {activeTool === "txt2pdf" && (
            <div className="space-y-3">
              <input value={txtTitle} onChange={(e) => setTxtTitle(e.target.value)} placeholder="Document title" className="w-full rounded-lg border border-slate-200 bg-white px-3 py-2 text-xs text-slate-900 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-100" />
              <textarea value={txtBody} onChange={(e) => setTxtBody(e.target.value)} rows={6} placeholder="Paste English, Bengali (বাংলা), Sanskrit (संस्कृतम्), or Markdown text…" className="w-full rounded-lg border border-slate-200 bg-white px-3 py-2 text-xs text-slate-900 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-100" />
              <button
                type="button"
                disabled={busy || !txtBody.trim()}
                onClick={() =>
                  void runTool(async () => {
                    const out = await unicodeTextToPdf(txtTitle, txtBody);
                    const title = txtTitle.trim() || "Text Export";
                    await onSaveGeneratedPdf(title, out, "Text to PDF");
                    downloadBlob(bytesToBlob(out, "application/pdf"), `${title}.pdf`);
                    setResultMsg(`Created Unicode-safe PDF (${formatBytes(out.byteLength)}).`);
                  })
                }
                className="btn-press rounded-lg bg-[#0A84FF] px-4 py-2 text-xs font-medium text-white disabled:opacity-50"
              >
                Generate PDF
              </button>
            </div>
          )}

          {activeTool === "docx2pdf" && (
            <div className="space-y-3">
              <input type="file" accept=".docx" onChange={(e) => setLocalFiles(e.target.files ? [e.target.files[0]] : [])} className="block w-full text-xs" />
              <button
                type="button"
                disabled={busy || localFiles.length === 0}
                onClick={() =>
                  void runTool(async () => {
                    const f = localFiles[0];
                    const res = await importDocx(new Uint8Array(await f.arrayBuffer()));
                    const title = f.name.replace(/\.docx$/i, "");
                    const pdfBytes = await unicodeTextToPdf(title, res.text);
                    setExtractedText(res.text);
                    await onSaveGeneratedPdf(title, pdfBytes, "DOCX to PDF");
                    downloadBlob(bytesToBlob(pdfBytes, "application/pdf"), `${title}.pdf`);
                    setResultMsg(`Extracted text from DOCX and exported PDF (${formatBytes(pdfBytes.byteLength)}). Note: complex tables/shapes may simplify.`);
                  })
                }
                className="btn-press rounded-lg bg-[#0A84FF] px-4 py-2 text-xs font-medium text-white disabled:opacity-50"
              >
                Extract &amp; Convert DOCX → PDF
              </button>
            </div>
          )}

          {activeTool === "pdf2img" && (
            <div className="space-y-3">
              <div className="flex gap-2">
                {(["png", "jpeg"] as const).map((f) => (
                  <button key={f} type="button" onClick={() => setImgFmt(f)} className={`rounded-lg border px-3 py-1.5 text-xs uppercase ${imgFmt === f ? "border-[#0A84FF] bg-sky-50 text-[#0A84FF] dark:bg-sky-950/40" : "border-slate-300 dark:border-slate-700"}`}>
                    {f}
                  </button>
                ))}
              </div>
              <button
                type="button"
                disabled={busy}
                onClick={() =>
                  void runTool(async () => {
                    const { name, bytes } = await readSingleBytes();
                    const base = name.replace(/\.pdf$/i, "");
                    const zip = await exportPdfToImagesZip(bytes, base, imgFmt, 1.6, (c, t) => setProgress(`Rendering page ${c}/${t}…`));
                    downloadBlob(bytesToBlob(zip, "application/zip"), `${base}_${imgFmt}.zip`);
                    setResultMsg(`Exported pages to ${imgFmt.toUpperCase()} ZIP (${formatBytes(zip.byteLength)}).`);
                  })
                }
                className="btn-press rounded-lg bg-[#0A84FF] px-4 py-2 text-xs font-medium text-white"
              >
                Export Images ZIP
              </button>
            </div>
          )}

          {activeTool === "pdf2txt" && (
            <div className="space-y-3">
              <button
                type="button"
                disabled={busy}
                onClick={() =>
                  void runTool(async () => {
                    const { name, bytes } = await readSingleBytes();
                    const res = await extractPdfAllText(bytes);
                    const joined = res.pages.map((p, i) => `## Page ${i + 1}\n\n${p}`).join("\n\n---\n\n");
                    setExtractedText(joined);
                    downloadBlob(new Blob([joined], { type: "text/markdown;charset=utf-8" }), `${name.replace(/\.pdf$/i, "")}.md`);
                    setResultMsg(
                      res.isLikelyScanned
                        ? "Warning: PDF appears scanned (minimal text). Use Scanner & OCR for image-based text."
                        : `Extracted ${res.totalChars} characters across ${res.pages.length} page(s).`
                    );
                  })
                }
                className="btn-press rounded-lg bg-[#0A84FF] px-4 py-2 text-xs font-medium text-white"
              >
                Extract Text / Markdown
              </button>
            </div>
          )}

          {activeTool === "compress" && (
            <div className="space-y-3">
              <div className="grid gap-3 sm:grid-cols-2">
                <label className="block text-xs text-slate-600 dark:text-slate-400">
                  JPEG Quality ({Math.round(compQuality * 100)}%)
                  <input type="range" min={0.25} max={0.9} step={0.05} value={compQuality} onChange={(e) => setCompQuality(Number(e.target.value))} className="mt-1 w-full accent-[#0A84FF]" />
                </label>
                <label className="block text-xs text-slate-600 dark:text-slate-400">
                  Render Scale ({compScale.toFixed(2)}×)
                  <input type="range" min={0.75} max={2} step={0.05} value={compScale} onChange={(e) => setCompScale(Number(e.target.value))} className="mt-1 w-full accent-[#0A84FF]" />
                </label>
              </div>
              <label className="flex items-center gap-2 text-xs text-slate-600 dark:text-slate-400">
                <input type="checkbox" checked={compGray} onChange={(e) => setCompGray(e.target.checked)} />
                Convert to grayscale (reduces scanned PDF size further)
              </label>
              <p className="text-[11px] text-slate-500 dark:text-slate-400">
                Note: Compression rasterizes pages to JPEG. Text selection will be removed in the compressed copy; the original PDF is untouched, and if output is larger, original bytes are returned honestly.
              </p>
              <button
                type="button"
                disabled={busy}
                onClick={() =>
                  void runTool(async () => {
                    const { name, bytes } = await readSingleBytes();
                    const res = await compressPdf(bytes, { scale: compScale, jpegQuality: compQuality, grayscale: compGray }, (c, t) => setProgress(`Compressing page ${c}/${t}…`));
                    if (res.keptOriginal) {
                      setResultMsg(`Output was not smaller than original (${formatBytes(res.originalBytes)}). Kept original — try lower scale/quality or grayscale.`);
                      return;
                    }
                    const title = `${name.replace(/\.pdf$/i, "")} (Compressed)`;
                    await onSaveGeneratedPdf(title, res.bytes, "PDF Compress");
                    downloadBlob(bytesToBlob(res.bytes, "application/pdf"), `${title}.pdf`);
                    setResultMsg(`Compressed ${formatBytes(res.originalBytes)} → ${formatBytes(res.compressedBytes)} (saved ${formatBytes(res.savedBytes)}, ${res.savedPercent}%).`);
                  })
                }
                className="btn-press rounded-lg bg-[#0A84FF] px-4 py-2 text-xs font-medium text-white"
              >
                Compress PDF
              </button>
            </div>
          )}

          {activeTool === "watermark" && (
            <div className="space-y-3">
              <div className="grid gap-3 sm:grid-cols-3">
                <input value={wmText} onChange={(e) => setWmText(e.target.value)} placeholder="Watermark text (Latin)" className="rounded-lg border border-slate-200 bg-white px-3 py-2 text-xs text-slate-900 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-100" />
                <input value={wmRange} onChange={(e) => setWmRange(e.target.value)} placeholder="Pages (blank = all)" className="font-mono-tabular rounded-lg border border-slate-200 bg-white px-3 py-2 text-xs text-slate-900 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-100" />
                <label className="flex items-center gap-2 text-xs text-slate-600 dark:text-slate-400">
                  Opacity {Math.round(wmOpacity * 100)}%
                  <input type="range" min={0.05} max={0.8} step={0.05} value={wmOpacity} onChange={(e) => setWmOpacity(Number(e.target.value))} className="flex-1 accent-[#0A84FF]" />
                </label>
              </div>
              <button
                type="button"
                disabled={busy}
                onClick={() =>
                  void runTool(async () => {
                    const { name, bytes } = await readSingleBytes();
                    const out = await addWatermarkToPdf(bytes, wmText, { opacity: wmOpacity, pageRange: wmRange });
                    const title = `${name.replace(/\.pdf$/i, "")} (Watermarked)`;
                    await onSaveGeneratedPdf(title, out, "PDF Watermark");
                    downloadBlob(bytesToBlob(out, "application/pdf"), `${title}.pdf`);
                    setResultMsg(`Watermark added (${formatBytes(out.byteLength)}).`);
                  })
                }
                className="btn-press rounded-lg bg-[#0A84FF] px-4 py-2 text-xs font-medium text-white"
              >
                Apply Watermark
              </button>
            </div>
          )}

          {activeTool === "numbers" && (
            <div className="space-y-3">
              <div className="grid gap-3 sm:grid-cols-2">
                <input value={numPrefix} onChange={(e) => setNumPrefix(e.target.value)} placeholder="Prefix (e.g. Page )" className="rounded-lg border border-slate-200 bg-white px-3 py-2 text-xs text-slate-900 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-100" />
                <select value={numPos} onChange={(e) => setNumPos(e.target.value as typeof numPos)} className="rounded-lg border border-slate-200 bg-white px-3 py-2 text-xs text-slate-900 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-100">
                  <option value="bottom-center">Bottom Center</option>
                  <option value="bottom-right">Bottom Right</option>
                  <option value="top-right">Top Right</option>
                </select>
                <input value={hdrText} onChange={(e) => setHdrText(e.target.value)} placeholder="Optional header text" className="rounded-lg border border-slate-200 bg-white px-3 py-2 text-xs text-slate-900 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-100" />
                <input value={ftrText} onChange={(e) => setFtrText(e.target.value)} placeholder="Optional footer text" className="rounded-lg border border-slate-200 bg-white px-3 py-2 text-xs text-slate-900 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-100" />
              </div>
              <button
                type="button"
                disabled={busy}
                onClick={() =>
                  void runTool(async () => {
                    const { name, bytes } = await readSingleBytes();
                    const out = await addPageNumbersToPdf(bytes, { prefix: numPrefix, position: numPos, header: hdrText, footer: ftrText });
                    const title = `${name.replace(/\.pdf$/i, "")} (Numbered)`;
                    await onSaveGeneratedPdf(title, out, "PDF Formatting");
                    downloadBlob(bytesToBlob(out, "application/pdf"), `${title}.pdf`);
                    setResultMsg(`Numbered PDF created (${formatBytes(out.byteLength)}).`);
                  })
                }
                className="btn-press rounded-lg bg-[#0A84FF] px-4 py-2 text-xs font-medium text-white"
              >
                Add Page Numbers
              </button>
            </div>
          )}

          {activeTool === "metadata" && (
            <div className="space-y-3">
              <div className="flex flex-wrap gap-2">
                <button
                  type="button"
                  disabled={busy}
                  onClick={() =>
                    void runTool(async () => {
                      const { bytes } = await readSingleBytes();
                      setMetaInfo(await readPdfMetadata(bytes));
                    })
                  }
                  className="rounded-lg border border-slate-300 px-3 py-1.5 text-xs font-medium dark:border-slate-700"
                >
                  Inspect Metadata
                </button>
                <button
                  type="button"
                  disabled={busy}
                  onClick={() =>
                    void runTool(async () => {
                      const { name, bytes } = await readSingleBytes();
                      const out = await stripPdfMetadata(bytes);
                      const title = `${name.replace(/\.pdf$/i, "")} (Metadata Cleared)`;
                      await onSaveGeneratedPdf(title, out, "PDF Metadata");
                      downloadBlob(bytesToBlob(out, "application/pdf"), `${title}.pdf`);
                      setMetaInfo(await readPdfMetadata(out));
                      setResultMsg("All document metadata fields stripped.");
                    })
                  }
                  className="rounded-lg border border-red-300 px-3 py-1.5 text-xs font-medium text-red-700 dark:border-red-800 dark:text-red-300"
                >
                  Strip All Metadata
                </button>
              </div>
              {metaInfo && (
                <div className="space-y-2.5">
                  <div className="grid gap-2.5 sm:grid-cols-2">
                    {(["title", "author", "subject", "keywords", "creator", "producer"] as const).map((k) => (
                      <label key={k} className="block text-xs capitalize text-slate-600 dark:text-slate-400">
                        {k}
                        <input
                          value={metaInfo[k]}
                          onChange={(e) => setMetaInfo((m) => (m ? { ...m, [k]: e.target.value } : m))}
                          className="mt-1 w-full rounded-lg border border-slate-200 bg-white px-2.5 py-1.5 text-xs text-slate-900 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-100"
                        />
                      </label>
                    ))}
                  </div>
                  <button
                    type="button"
                    disabled={busy}
                    onClick={() =>
                      void runTool(async () => {
                        const { name, bytes } = await readSingleBytes();
                        const out = await updatePdfMetadata(bytes, metaInfo);
                        const title = `${name.replace(/\.pdf$/i, "")} (Metadata Updated)`;
                        await onSaveGeneratedPdf(title, out, "PDF Metadata");
                        downloadBlob(bytesToBlob(out, "application/pdf"), `${title}.pdf`);
                        setResultMsg("Updated metadata saved to new PDF copy.");
                      })
                    }
                    className="btn-press rounded-lg bg-[#0A84FF] px-4 py-2 text-xs font-medium text-white"
                  >
                    Save Updated Metadata
                  </button>
                </div>
              )}
            </div>
          )}

          {activeTool === "sanitize" && (
            <div className="space-y-3">
              <button
                type="button"
                disabled={busy}
                onClick={() =>
                  void runTool(async () => {
                    const { name, bytes } = await readSingleBytes();
                    const res = await sanitizePdf(bytes);
                    setScanFindings({ before: res.beforeFindings, after: res.afterFindings });
                    const title = `${name.replace(/\.pdf$/i, "")} (Sanitized)`;
                    await onSaveGeneratedPdf(title, res.bytes, "PDF Sanitize");
                    downloadBlob(bytesToBlob(res.bytes, "application/pdf"), `${title}.pdf`);
                    setResultMsg(`Rebuilt clean PDF (${res.beforeFindings.length} token type(s) before → ${res.afterFindings.length} after).`);
                  })
                }
                className="btn-press rounded-lg bg-[#0D9488] px-4 py-2 text-xs font-medium text-white"
              >
                Scan &amp; Sanitize PDF
              </button>
              {scanFindings && (
                <div className="grid gap-3 sm:grid-cols-2 text-xs">
                  <div className="rounded-lg border border-slate-200 p-3 dark:border-slate-800">
                    <div className="font-semibold text-slate-900 dark:text-slate-100">Before Sanitize</div>
                    {scanFindings.before.length === 0 ? (
                      <div className="mt-1 text-emerald-700 dark:text-emerald-400">No suspicious action tokens found.</div>
                    ) : (
                      <ul className="mt-1 space-y-1">
                        {scanFindings.before.map((f) => (
                          <li key={f.token} className="font-mono-tabular">
                            {f.token} ×{f.count} — {f.severity} ({f.description})
                          </li>
                        ))}
                      </ul>
                    )}
                  </div>
                  <div className="rounded-lg border border-slate-200 p-3 dark:border-slate-800">
                    <div className="font-semibold text-slate-900 dark:text-slate-100">After Rebuild</div>
                    {!scanFindings.after || scanFindings.after.length === 0 ? (
                      <div className="mt-1 text-emerald-700 dark:text-emerald-400">Clean rebuilt output.</div>
                    ) : (
                      <ul className="mt-1 space-y-1">
                        {scanFindings.after.map((f) => (
                          <li key={f.token} className="font-mono-tabular">
                            {f.token} ×{f.count} — {f.severity}
                          </li>
                        ))}
                      </ul>
                    )}
                  </div>
                </div>
              )}
            </div>
          )}

          {activeTool === "compare" && (
            <div className="space-y-3">
              <div className="grid gap-3 sm:grid-cols-2">
                <label className="block text-xs text-slate-600 dark:text-slate-400">
                  PDF A
                  <select value={singleId || allPdfs[0]?.id || ""} onChange={(e) => setSingleId(e.target.value)} className="mt-1 w-full rounded-lg border border-slate-200 bg-white px-3 py-2 text-xs text-slate-900 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-100">
                    {allPdfs.map((d) => <option key={d.id} value={d.id}>{d.title}</option>)}
                  </select>
                </label>
                <label className="block text-xs text-slate-600 dark:text-slate-400">
                  PDF B
                  <select value={secondId || allPdfs[1]?.id || allPdfs[0]?.id || ""} onChange={(e) => setSecondId(e.target.value)} className="mt-1 w-full rounded-lg border border-slate-200 bg-white px-3 py-2 text-xs text-slate-900 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-100">
                    {allPdfs.map((d) => <option key={d.id} value={d.id}>{d.title}</option>)}
                  </select>
                </label>
              </div>
              <button
                type="button"
                disabled={busy || allPdfs.length < 1}
                onClick={() =>
                  void runTool(async () => {
                    const aDoc = allPdfs.find((d) => d.id === (singleId || allPdfs[0]?.id));
                    const bDoc = allPdfs.find((d) => d.id === (secondId || allPdfs[1]?.id || allPdfs[0]?.id));
                    if (!aDoc || !bDoc) throw new Error("Add at least two PDFs to library to compare.");
                    const [ab, bb] = await Promise.all([getDocBlob(aDoc.id), getDocBlob(bDoc.id)]);
                    if (!ab || !bb) throw new Error("Missing PDF binary in IndexedDB.");
                    setCompareResult(await compareTwoPdfs(new Uint8Array(await ab.arrayBuffer()), new Uint8Array(await bb.arrayBuffer())));
                  })
                }
                className="btn-press rounded-lg bg-[#0A84FF] px-4 py-2 text-xs font-medium text-white"
              >
                Compare PDFs
              </button>
              {compareResult && (
                <div className="font-mono-tabular rounded-lg border border-slate-200 p-4 text-xs space-y-1 dark:border-slate-800">
                  <div>Pages: {compareResult.pagesA} vs {compareResult.pagesB}</div>
                  <div>Size: {formatBytes(compareResult.sizeA)} vs {formatBytes(compareResult.sizeB)}</div>
                  <div>First Page Dimensions: {compareResult.firstPageSizeA} vs {compareResult.firstPageSizeB}</div>
                  <div>
                    Text Differences on Pages:{" "}
                    {compareResult.differentPages.length === 0 ? "None (identical extracted text)" : compareResult.differentPages.join(", ")}
                  </div>
                </div>
              )}
            </div>
          )}

          {activeTool === "limitations" && (
            <div className="space-y-3 text-xs text-slate-700 dark:text-slate-300">
              <div className="flex items-start gap-2.5 rounded-xl border border-amber-200 bg-amber-50 p-4 text-amber-900 dark:border-amber-800 dark:bg-amber-950/40 dark:text-amber-200">
                <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0" />
                <div>
                  <strong>Honest Capability Boundaries (No Fake Features)</strong>
                  <p className="mt-1">
                    Permissive browser libraries (pdf-lib MIT, pdf.js Apache-2.0) intentionally do <strong>not</strong> implement the following securely, so Swadhyay does not fake them:
                  </p>
                </div>
              </div>
              <ul className="space-y-2 pl-4 list-disc">
                <li><strong>RC4/AES PDF Password Encryption &amp; Decryption</strong>: Requires `qpdf` WASM or a native backend/NDK library.</li>
                <li><strong>True Content-Stream Redaction</strong>: Drawing a black rectangle over text leaves underlying text extractable. True glyph removal requires PDFium, MuPDF, or `qpdf`.</li>
                <li><strong>Cryptographic X.509 / PKCS#7 Digital Signatures</strong>: The Reader includes a visual signature PNG stamp, clearly separated from certificate-verified cryptographic signatures.</li>
                <li><strong>Native Embedded Text Object Editing</strong>: Reflowing existing PDF text runs requires PDFium/MuPDF/PDFBox stream editors.</li>
              </ul>
            </div>
          )}

          {/* Shared feedback */}
          {progress && <div className="text-xs text-[#0A84FF]">{progress}</div>}
          {errorMsg && <div className="rounded-lg border border-red-200 bg-red-50 px-3 py-2 text-xs text-red-700 dark:border-red-900 dark:bg-red-950/40 dark:text-red-300">{errorMsg}</div>}
          {resultMsg && <div className="rounded-lg border border-emerald-200 bg-emerald-50 px-3 py-2 text-xs text-emerald-800 dark:border-emerald-900 dark:bg-emerald-950/40 dark:text-emerald-300">{resultMsg}</div>}
          {extractedText && (
            <pre className="font-mono-tabular max-h-60 overflow-auto whitespace-pre-wrap rounded-xl border border-slate-200 bg-slate-50 p-3 text-xs text-slate-800 dark:border-slate-800 dark:bg-slate-900 dark:text-slate-200">
              {extractedText}
            </pre>
          )}
        </div>
      </div>
    </div>
  );
};
