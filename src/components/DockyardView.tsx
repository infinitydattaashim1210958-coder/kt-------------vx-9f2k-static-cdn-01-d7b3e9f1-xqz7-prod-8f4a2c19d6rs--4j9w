import React, { useCallback, useEffect, useMemo, useRef, useState } from "react";
import {
  AlertTriangle,
  Anchor,
  ArrowLeft,
  ArrowRight,
  CheckCircle2,
  Clock,
  Download,
  ExternalLink,
  History,
  Info,
  Lock,
  Play,
  Search,
  ShieldCheck,
  Star,
  Trash2,
  X,
} from "lucide-react";
import type { AppLang, AppSection, PdfMetadataInfo, WorkspaceDoc } from "../types/workspace";
import type {
  AcroFormInspectionResult,
  CapabilityStatus,
  EmbeddedAttachmentInfo,
  PdfCapability,
  PdfCapabilityCategory,
  PdfFullInspectionResult,
  PdfJobRecord,
  PdfValidationResult,
} from "../types/pdfPlatform";
import {
  DOCKYARD_CAPABILITIES,
  DOCKYARD_CATEGORIES,
  UPSTREAM_LICENSE_MATRIX,
  getDockyardStats,
} from "../data/dockyardCatalog";
import {
  addBatesNumbersToPdf,
  addBackgroundTintToPdf,
  addEmbeddedAttachment,
  addImageWatermarkOrOverlay,
  addTextOverlayBox,
  analyzePdfAccessibility,
  buildPdfHtmlExport,
  buildPdfJsonExport,
  createBookletPdf,
  createJobRecord,
  createSampleAcroFormPdf,
  csvToPdf,
  extractTablesToCsv,
  fillAcroFormFields,
  finalizeJobRecord,
  flattenAcroForms,
  insertPdfPagesIntoPdf,
  inspectAcroForms,
  inspectEmbeddedAttachments,
  inspectPdfSecurityAndSignatures,
  removeAllAnnotationsFromPdf,
  repairRebuildPdf,
  resizeStandardizePages,
  splitOddEvenPdf,
  validatePdfStructure,
} from "../engines/pdfPlatformCore";
import {
  detectAndRemoveBlankPages,
  inspectPdfFullStructure,
  invertPdfColors,
  pdfToGrayscaleImagesZip,
  redactPdfPagesTruly,
  runBatchPdfJob,
  splitPdfByBookmarks,
  type BatchOperationType,
  type RedactionBoxNorm,
} from "../engines/pdfPlatformBrowser";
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
  renderPdfPageToBlob,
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
import { getDocBlob, loadJson, saveJson } from "../engines/storageEngine";
import { downloadBlob, formatBytes, sanitizeFilename } from "../engines/securityGuards";

interface DockyardViewProps {
  lang: AppLang;
  allPdfs: WorkspaceDoc[];
  onSaveGeneratedPdf: (title: string, bytes: Uint8Array, sourceLabel: string) => Promise<void>;
  onNavigateSection: (sec: AppSection) => void;
}

const FAV_KEY = "swadhyay_dockyard_favs_v1";
const RECENT_KEY = "swadhyay_dockyard_recent_v1";
const JOBS_KEY = "swadhyay_dockyard_jobs_v1";

type DockyardTab = "catalog" | "jobs" | "licenses";

function statusMeta(status: CapabilityStatus): { label: string; toneClass: string } {
  switch (status) {
    case "verified":
      return { label: "Verified", toneClass: "bg-[var(--status-grounded-soft)] text-[var(--status-grounded)]" };
    case "tested":
      return { label: "Tested", toneClass: "bg-[var(--status-grounded-soft)] text-[var(--status-grounded)]" };
    case "implemented":
      return { label: "Implemented", toneClass: "bg-[var(--primary-soft)] text-[var(--primary)]" };
    case "experimental":
      return { label: "Experimental", toneClass: "bg-[var(--status-warning-soft)] text-[var(--status-warning)]" };
    case "requires_optional_dependency":
      return { label: "Optional Engine", toneClass: "bg-[var(--bg-sunken)] text-[var(--text-muted)]" };
    case "blocked_by_license":
      return { label: "License Review", toneClass: "bg-[var(--status-error-soft)] text-[var(--status-error)]" };
    case "platform_unavailable":
      return { label: "Desktop/Server Only", toneClass: "bg-[var(--bg-sunken)] text-[var(--text-muted)]" };
    default:
      return { label: "Planned", toneClass: "bg-[var(--bg-sunken)] text-[var(--text-muted)]" };
  }
}

export const DockyardView: React.FC<DockyardViewProps> = ({
  lang,
  allPdfs,
  onSaveGeneratedPdf,
  onNavigateSection,
}) => {
  const [tab, setTab] = useState<DockyardTab>("catalog");
  const [categoryFilter, setCategoryFilter] = useState<PdfCapabilityCategory | "all" | "favorites">("all");
  const [query, setQuery] = useState("");
  const [activeCap, setActiveCap] = useState<PdfCapability | null>(null);

  const [favs, setFavs] = useState<string[]>(() => loadJson<string[]>(FAV_KEY, ["PDF-ORG-001", "PDF-SEC-003", "PDF-FORM-001", "PDF-META-001"]));
  const [recentIds, setRecentIds] = useState<string[]>(() => loadJson<string[]>(RECENT_KEY, []));
  const [jobs, setJobs] = useState<PdfJobRecord[]>(() => loadJson<PdfJobRecord[]>(JOBS_KEY, []));

  useEffect(() => { saveJson(FAV_KEY, favs); }, [favs]);
  useEffect(() => { saveJson(RECENT_KEY, recentIds); }, [recentIds]);
  useEffect(() => { saveJson(JOBS_KEY, jobs.slice(0, 50)); }, [jobs]);

  // Shared runner states
  const [busy, setBusy] = useState(false);
  const [progressText, setProgressText] = useState<string | null>(null);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [resultMsg, setResultMsg] = useState<string | null>(null);
  const [textOutput, setTextOutput] = useState<string | null>(null);
  const abortRef = useRef<AbortController | null>(null);

  // File inputs
  const [singleId, setSingleId] = useState<string>("");
  const [secondId, setSecondId] = useState<string>("");
  const [selectedMultiIds, setSelectedMultiIds] = useState<string[]>([]);
  const [localFiles, setLocalFiles] = useState<File[]>([]);
  const [secondaryFile, setSecondaryFile] = useState<File | null>(null);

  // Specific operation parameters
  const [rangeSpec, setRangeSpec] = useState("1-3");
  const [splitN, setSplitN] = useState(2);
  const [oddEvenMode, setOddEvenMode] = useState<"odd" | "even">("odd");
  const [insertPos, setInsertPos] = useState(0);
  const [pageOps, setPageOps] = useState<PageOp[]>([]);
  const [cropMargins, setCropMargins] = useState({ top: 24, right: 24, bottom: 24, left: 24 });
  const [resizePreset, setResizePreset] = useState<"A4" | "Letter" | "Legal">("A4");
  const [resizeOrient, setResizeOrient] = useState<"portrait" | "landscape">("portrait");
  const [perSheet, setPerSheet] = useState<2 | 4>(2);
  const [batesPrefix, setBatesPrefix] = useState("SWAD-");
  const [batesStart, setBatesStart] = useState(1);
  const [batesDigits, setBatesDigits] = useState(6);
  const [batesPos, setBatesPos] = useState<"bottom-right" | "bottom-left" | "top-right" | "top-left">("bottom-right");
  const [numPrefix, setNumPrefix] = useState("Page ");
  const [numPos, setNumPos] = useState<"bottom-center" | "bottom-right" | "top-right">("bottom-center");
  const [hdrText, setHdrText] = useState("");
  const [ftrText, setFtrText] = useState("");
  const [wmText, setWmText] = useState("SWADHYAY STUDY COPY");
  const [wmOpacity, setWmOpacity] = useState(0.22);
  const [wmRange, setWmRange] = useState("");
  const [imgWmRatio, setImgWmRatio] = useState(0.32);
  const [imgWmPos, setImgWmPos] = useState<"center" | "top-right" | "bottom-right" | "bottom-left">("center");
  const [bgHex, setBgHex] = useState("#FAF8F3");
  const [bgOpacity, setBgOpacity] = useState(0.45);
  const [overlayPage, setOverlayPage] = useState(1);
  const [overlayText, setOverlayText] = useState("Verified study note overlay");
  const [overlayX, setOverlayX] = useState(48);
  const [overlayY, setOverlayY] = useState(740);
  const [overlaySize, setOverlaySize] = useState(12);
  const [overlayBox, setOverlayBox] = useState(true);
  const [txtTitle, setTxtTitle] = useState("");
  const [txtBody, setTxtBody] = useState("");
  const [csvInput, setCsvInput] = useState("Verse,Theme,Status\nGita 2.47,Nishkama Karma,Verified\nIsha 1,Divine Unity,Verified");
  const [imgGrayscale, setImgGrayscale] = useState(false);
  const [imgFmt, setImgFmt] = useState<"png" | "jpeg">("png");
  const [compQuality, setCompQuality] = useState(0.62);
  const [compScale, setCompScale] = useState(1.25);
  const [compGray, setCompGray] = useState(false);
  const [blankThreshold, setBlankThreshold] = useState(0.002);
  const [attachDesc, setAttachDesc] = useState("Supporting reference file");
  const [batchOp, setBatchOp] = useState<BatchOperationType>("sanitize");

  // Inspection states
  const [metaInfo, setMetaInfo] = useState<PdfMetadataInfo | null>(null);
  const [formInspection, setFormInspection] = useState<AcroFormInspectionResult | null>(null);
  const [formValues, setFormValues] = useState<Record<string, string | boolean>>({});
  const [fullInspection, setFullInspection] = useState<PdfFullInspectionResult | null>(null);
  const [validationResult, setValidationResult] = useState<PdfValidationResult | null>(null);
  const [attachmentsList, setAttachmentsList] = useState<Array<EmbeddedAttachmentInfo & { data: Uint8Array }>>([]);
  const [secReport, setSecReport] = useState<Awaited<ReturnType<typeof inspectPdfSecurityAndSignatures>> | null>(null);
  const [accReport, setAccReport] = useState<Awaited<ReturnType<typeof analyzePdfAccessibility>> | null>(null);
  const [compareOut, setCompareOut] = useState<Awaited<ReturnType<typeof compareTwoPdfs>> | null>(null);

  // Interactive Redaction preview state
  const [redactPageIdx, setRedactPageIdx] = useState(0);
  const [redactPageCount, setRedactPageCount] = useState(0);
  const [redactPreviewUrl, setRedactPreviewUrl] = useState<string | null>(null);
  const [redactBoxes, setRedactBoxes] = useState<RedactionBoxNorm[]>([]);
  const [redactDraft, setRedactDraft] = useState<{ startX: number; startY: number; currX: number; currY: number } | null>(null);
  const [redactConfirmed, setRedactConfirmed] = useState(false);
  const redactImgWrapRef = useRef<HTMLDivElement | null>(null);

  const stats = useMemo(() => getDockyardStats(), []);

  useEffect(() => {
    return () => {
      if (redactPreviewUrl) URL.revokeObjectURL(redactPreviewUrl);
    };
  }, [redactPreviewUrl]);

  const filteredCaps = useMemo(() => {
    const q = query.trim().toLowerCase();
    return DOCKYARD_CAPABILITIES.filter((cap) => {
      if (categoryFilter === "favorites" && !favs.includes(cap.id)) return false;
      if (categoryFilter !== "all" && categoryFilter !== "favorites" && cap.category !== categoryFilter) return false;
      if (!q) return true;
      return (
        cap.name.toLowerCase().includes(q) ||
        cap.nameBn.toLowerCase().includes(q) ||
        cap.description.toLowerCase().includes(q) ||
        cap.id.toLowerCase().includes(q) ||
        cap.sourceRepository.toLowerCase().includes(q) ||
        cap.processingEngine.toLowerCase().includes(q)
      );
    });
  }, [categoryFilter, favs, query]);

  const recentCaps = useMemo(
    () =>
      recentIds
        .map((id) => DOCKYARD_CAPABILITIES.find((c) => c.id === id))
        .filter((x): x is PdfCapability => Boolean(x))
        .slice(0, 5),
    [recentIds]
  );

  const toggleFav = (id: string) => {
    setFavs((prev) => (prev.includes(id) ? prev.filter((x) => x !== id) : [id, ...prev]));
  };

  const resetRunnerState = useCallback(() => {
    setErrorMsg(null);
    setResultMsg(null);
    setTextOutput(null);
    setProgressText(null);
    setLocalFiles([]);
    setSecondaryFile(null);
    setMetaInfo(null);
    setFormInspection(null);
    setFormValues({});
    setFullInspection(null);
    setValidationResult(null);
    setAttachmentsList([]);
    setSecReport(null);
    setAccReport(null);
    setCompareOut(null);
    setRedactBoxes([]);
    setRedactDraft(null);
    setRedactConfirmed(false);
    setPageOps([]);
  }, []);

  const openCapability = (cap: PdfCapability) => {
    const sectionMap: Partial<Record<PdfCapability["actionId"], AppSection>> = {
      "open-reader": "reader",
      "open-pdf-tools": "pdf-tools",
      "open-scanner": "scanner",
      "open-workflows": "workflows",
      "open-document": "document",
      "open-spreadsheet": "spreadsheet",
      "open-presentation": "presentation",
      "open-image-tools": "image-tools",
      "open-archive-tools": "archive-tools",
    };
    setRecentIds((prev) => [cap.id, ...prev.filter((x) => x !== cap.id)].slice(0, 8));
    const targetSection = sectionMap[cap.actionId];
    if (targetSection) {
      onNavigateSection(targetSection);
      return;
    }
    resetRunnerState();
    setActiveCap(cap);
  };

  const readSingleBytes = async (): Promise<{ name: string; bytes: Uint8Array }> => {
    if (localFiles[0]) {
      return { name: localFiles[0].name, bytes: new Uint8Array(await localFiles[0].arrayBuffer()) };
    }
    const id = singleId || allPdfs[0]?.id;
    const doc = allPdfs.find((d) => d.id === id);
    if (!doc) throw new Error("Upload a local PDF file or select one from your library.");
    const blob = await getDocBlob(doc.id);
    if (!blob) throw new Error("Selected PDF bytes are missing from local IndexedDB.");
    return { name: `${doc.title}.pdf`, bytes: new Uint8Array(await blob.arrayBuffer()) };
  };

  const readMultipleBytes = async (): Promise<Array<{ name: string; bytes: Uint8Array }>> => {
    if (localFiles.length > 0) {
      return Promise.all(localFiles.map(async (f) => ({ name: f.name, bytes: new Uint8Array(await f.arrayBuffer()) })));
    }
    const out: Array<{ name: string; bytes: Uint8Array }> = [];
    for (const id of selectedMultiIds) {
      const doc = allPdfs.find((d) => d.id === id);
      if (!doc) continue;
      const blob = await getDocBlob(doc.id);
      if (blob) out.push({ name: `${doc.title}.pdf`, bytes: new Uint8Array(await blob.arrayBuffer()) });
    }
    return out;
  };

  const readSecondBytes = async (): Promise<{ name: string; bytes: Uint8Array }> => {
    if (secondaryFile) {
      return { name: secondaryFile.name, bytes: new Uint8Array(await secondaryFile.arrayBuffer()) };
    }
    const id = secondId || allPdfs[1]?.id || allPdfs[0]?.id;
    const doc = allPdfs.find((d) => d.id === id);
    if (!doc) throw new Error("Choose a second PDF file.");
    const blob = await getDocBlob(doc.id);
    if (!blob) throw new Error("Second PDF bytes are missing from local IndexedDB.");
    return { name: `${doc.title}.pdf`, bytes: new Uint8Array(await blob.arrayBuffer()) };
  };

  const runWithJob = async (
    cap: PdfCapability,
    inputNames: string[],
    fn: (signal: AbortSignal) => Promise<{ outputName?: string; outputBytes?: number; validationSummary?: string; warnings?: string[] } | void>
  ) => {
    const controller = new AbortController();
    abortRef.current = controller;
    const job = createJobRecord(cap.id, cap.name, cap.processingEngine, inputNames);
    setJobs((prev) => [job, ...prev].slice(0, 50));
    setBusy(true);
    setErrorMsg(null);
    setResultMsg(null);
    setProgressText("Starting local operation…");
    try {
      const meta = await fn(controller.signal);
      const done = finalizeJobRecord(job, {
        status: "completed",
        outputName: meta?.outputName,
        outputBytes: meta?.outputBytes,
        validationSummary: meta?.validationSummary,
        warnings: meta?.warnings,
      });
      setJobs((prev) => prev.map((j) => (j.jobId === job.jobId ? done : j)));
    } catch (e) {
      const msg = e instanceof Error ? e.message : "Operation failed.";
      setErrorMsg(msg);
      const failed = finalizeJobRecord(job, {
        status: controller.signal.aborted ? "cancelled" : "failed",
        errorMessage: msg,
      });
      setJobs((prev) => prev.map((j) => (j.jobId === job.jobId ? failed : j)));
    } finally {
      abortRef.current = null;
      setBusy(false);
      setProgressText(null);
    }
  };

  const loadRedactionPreview = async (pageIndex: number) => {
    try {
      const { bytes } = await readSingleBytes();
      const total = await getPdfPageCount(bytes);
      const safe = Math.min(Math.max(0, pageIndex), Math.max(0, total - 1));
      setRedactPageCount(total);
      setRedactPageIdx(safe);
      const rendered = await renderPdfPageToBlob(bytes, safe, 1.35, "image/png", 0.9);
      const nextUrl = URL.createObjectURL(rendered.blob);
      setRedactPreviewUrl((old) => {
        if (old) URL.revokeObjectURL(old);
        return nextUrl;
      });
    } catch (e) {
      setErrorMsg(e instanceof Error ? e.message : "Could not render PDF page preview.");
    }
  };

  const finishRedactionDrag = () => {
    if (!redactDraft) return;
    const x = Math.min(redactDraft.startX, redactDraft.currX);
    const y = Math.min(redactDraft.startY, redactDraft.currY);
    const w = Math.abs(redactDraft.currX - redactDraft.startX);
    const h = Math.abs(redactDraft.currY - redactDraft.startY);
    setRedactDraft(null);
    if (w > 0.015 && h > 0.015) {
      setRedactBoxes((prev) => [...prev, { pageIndex: redactPageIdx, x, y, w, h }]);
    }
  };

  const getRelPointer = (e: React.PointerEvent<HTMLDivElement>) => {
    const rect = redactImgWrapRef.current?.getBoundingClientRect();
    if (!rect || rect.width === 0 || rect.height === 0) return { x: 0, y: 0 };
    return {
      x: Math.min(1, Math.max(0, (e.clientX - rect.left) / rect.width)),
      y: Math.min(1, Math.max(0, (e.clientY - rect.top) / rect.height)),
    };
  };

  const needsSinglePdf = activeCap && [
    "split", "splitN", "splitOddEven", "splitBookmarks", "organize", "crop", "resizePages",
    "nup", "booklet", "bates", "pageNumbers", "pdf2img", "pdf2grayImg", "pdf2txt", "pdf2json",
    "pdf2html", "pdf2csvTables", "textWatermark", "imgWatermark", "bgTint", "textOverlay",
    "stripAnnots", "inspectForms", "fillForms", "flattenForms", "inspectSecurity", "sanitize",
    "redact", "inspectSignatures", "compress", "removeBlankPages", "repair", "validate",
    "invertColors", "inspectStructure", "metadata", "addAttachment", "extractAttachments",
    "accessibility",
  ].includes(activeCap.actionId);

  const renderToolRunner = (cap: PdfCapability) => {
    const st = statusMeta(cap.implementationStatus);
    const isInfoOnly = cap.actionId === "info-only";

    return (
      <div className="space-y-5">
        <button
          type="button"
          onClick={() => {
            setActiveCap(null);
            resetRunnerState();
          }}
          className="btn-secondary btn-press min-h-[40px]"
        >
          <ArrowLeft className="h-4 w-4" aria-hidden="true" />
          <span>{lang === "bn" ? "ডকইয়ার্ড তালিকায় ফিরুন" : "Back to Dockyard"}</span>
        </button>

        <div className="workspace-surface rounded-[14px] p-5 sm:p-6 space-y-5">
          {/* Header */}
          <div className="flex flex-wrap items-start justify-between gap-4 border-b border-[var(--border-hairline)] pb-4">
            <div className="space-y-1.5">
              <div className="flex flex-wrap items-center gap-2 text-xs">
                <span className="font-mono-tabular text-[var(--text-muted)]">{cap.id}</span>
                <span className={`rounded px-2 py-0.5 font-medium ${st.toneClass}`}>{st.label}</span>
                <span className="text-[var(--text-muted)]">· {cap.offlineSupport ? "Offline" : "Pack Download Required"}</span>
              </div>
              <h2 className="font-display text-2xl font-semibold text-[var(--text-ink)] sm:text-3xl">
                {lang === "bn" ? cap.nameBn : cap.name}
              </h2>
              <p className="max-w-[68ch] text-sm leading-[1.65] text-[var(--text-body)]">{cap.description}</p>
            </div>
            <button
              type="button"
              onClick={() => toggleFav(cap.id)}
              className="btn-secondary btn-press min-h-[40px]"
              aria-label={favs.includes(cap.id) ? "Remove from favourites" : "Add to favourites"}
            >
              <Star className={`h-4 w-4 ${favs.includes(cap.id) ? "fill-[var(--accent-gold)] text-[var(--accent-gold)]" : ""}`} />
              <span>{favs.includes(cap.id) ? "Pinned" : "Pin"}</span>
            </button>
          </div>

          {/* Provenance & Honesty Strip */}
          <div className="grid gap-3 rounded-[10px] border border-[var(--border-hairline)] bg-[var(--bg-sunken)] p-4 text-xs sm:grid-cols-2 lg:grid-cols-4">
            <div>
              <div className="text-[var(--text-muted)]">Engine</div>
              <div className="mt-0.5 font-medium text-[var(--text-ink)]">{cap.processingEngine}</div>
            </div>
            <div>
              <div className="text-[var(--text-muted)]">Upstream Reference</div>
              <div className="mt-0.5 font-medium text-[var(--text-ink)]">{cap.sourceRepository}</div>
            </div>
            <div>
              <div className="text-[var(--text-muted)]">License</div>
              <div className="mt-0.5 font-medium text-[var(--text-ink)]">{cap.sourceLicense}</div>
            </div>
            <div>
              <div className="text-[var(--text-muted)]">Fidelity / Scope</div>
              <div className="mt-0.5 text-[var(--text-body)]">{cap.fidelityNote}</div>
            </div>
          </div>

          {cap.knownLimitations && (
            <div className="flex items-start gap-2.5 rounded-[10px] border border-[var(--status-warning)]/25 bg-[var(--status-warning-soft)] px-4 py-3 text-xs text-[var(--status-warning)]">
              <Info className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
              <span><strong>Limitation:</strong> {cap.knownLimitations}</span>
            </div>
          )}

          {/* Optional / External / Platform Unavailable panel */}
          {isInfoOnly && (
            <div className="space-y-3 rounded-[10px] border border-[var(--border-hairline)] bg-[var(--bg-card)] p-5 text-sm">
              <div className="flex items-center gap-2 font-semibold text-[var(--text-ink)]">
                <Lock className="h-4 w-4 text-[var(--text-muted)]" />
                <span>External / Optional Dependency Required</span>
              </div>
              <p className="text-[var(--text-body)]">
                <strong>Required runtime:</strong> {cap.dependencyRequirements}
              </p>
              <p className="text-xs text-[var(--text-muted)]">
                Per Swadhyay&apos;s zero-fake-functionality rule, this capability is documented truthfully in the Dockyard registry and is never simulated in the browser. You can use all local MIT/Apache-2.0 operations listed under the same category immediately offline.
              </p>
            </div>
          )}

          {/* Shared Single-PDF Selector */}
          {needsSinglePdf && (
            <div className="grid gap-3 sm:grid-cols-2">
              <label className="block text-xs font-medium text-[var(--text-body)]">
                Library PDF
                <select
                  value={singleId || allPdfs[0]?.id || ""}
                  onChange={(e) => {
                    setSingleId(e.target.value);
                    setLocalFiles([]);
                  }}
                  className="sw-input mt-1 w-full rounded-[10px] border border-[var(--border-hairline)] bg-[var(--bg-card)] px-3 py-2 text-[var(--text-ink)]"
                >
                  {allPdfs.length === 0 && <option value="">No saved PDFs — upload one →</option>}
                  {allPdfs.map((d) => (
                    <option key={d.id} value={d.id}>{d.title} ({d.pageCount}p · {formatBytes(d.sizeBytes)})</option>
                  ))}
                </select>
              </label>
              <label className="block text-xs font-medium text-[var(--text-body)]">
                Or Choose Local PDF
                <input
                  type="file"
                  accept=".pdf"
                  onChange={(e) => setLocalFiles(e.target.files ? [e.target.files[0]] : [])}
                  className="mt-1 block w-full text-xs text-[var(--text-muted)] file:mr-3 file:min-h-[36px] file:rounded-lg file:border file:border-[var(--border-strong)] file:bg-[var(--bg-sunken)] file:px-3 file:py-1 file:text-xs file:font-medium file:text-[var(--text-ink)]"
                />
              </label>
            </div>
          )}

          {/* ── Multi-file Selector (Merge, Mix, Batch) ── */}
          {(cap.actionId === "merge" || cap.actionId === "mix" || cap.actionId === "batchJob") && (
            <div className="space-y-3">
              <div className="text-xs font-medium text-[var(--text-body)]">
                Upload 1+ PDFs or select from your local library:
              </div>
              <input
                type="file"
                accept=".pdf"
                multiple
                onChange={(e) => setLocalFiles(Array.from(e.target.files ?? []))}
                className="block w-full text-xs text-[var(--text-muted)] file:mr-3 file:rounded-lg file:border-0 file:bg-[var(--primary)] file:px-3 file:py-2 file:text-xs file:font-medium file:text-[var(--on-primary)]"
              />
              {allPdfs.length > 0 && localFiles.length === 0 && (
                <div className="grid gap-1.5 sm:grid-cols-2">
                  {allPdfs.map((d) => (
                    <label key={d.id} className="flex min-h-[44px] cursor-pointer items-center gap-2.5 rounded-[10px] border border-[var(--border-hairline)] px-3 py-2 text-xs">
                      <input
                        type="checkbox"
                        checked={selectedMultiIds.includes(d.id)}
                        onChange={() =>
                          setSelectedMultiIds((p) => (p.includes(d.id) ? p.filter((x) => x !== d.id) : [...p, d.id]))
                        }
                        className="h-4 w-4 accent-[var(--primary)]"
                      />
                      <span className="flex-1 truncate font-medium text-[var(--text-ink)]">{d.title}</span>
                      <span className="font-mono-tabular text-[var(--text-muted)]">{d.pageCount}p</span>
                    </label>
                  ))}
                </div>
              )}

              {cap.actionId === "batchJob" && (
                <div className="grid gap-3 sm:grid-cols-2">
                  <label className="block text-xs font-medium text-[var(--text-body)]">
                    Batch Operation
                    <select
                      value={batchOp}
                      onChange={(e) => setBatchOp(e.target.value as BatchOperationType)}
                      className="sw-input mt-1 w-full rounded-[10px] border border-[var(--border-hairline)] bg-[var(--bg-card)] px-3 py-2 text-[var(--text-ink)]"
                    >
                      <option value="sanitize">Sanitize &amp; Strip JS/Metadata</option>
                      <option value="stripMetadata">Strip Metadata Only</option>
                      <option value="rotate90">Rotate +90° Clockwise</option>
                      <option value="reverse">Reverse Page Order</option>
                      <option value="watermark">Apply Watermark</option>
                      <option value="pageNumbers">Add Page Numbers</option>
                      <option value="compress">Compress (JPEG)</option>
                      <option value="imagesZip">Export Pages as PNG ZIP</option>
                    </select>
                  </label>
                  {batchOp === "watermark" && (
                    <label className="block text-xs font-medium text-[var(--text-body)]">
                      Watermark Text (Latin)
                      <input
                        value={wmText}
                        onChange={(e) => setWmText(e.target.value)}
                        className="sw-input mt-1 w-full rounded-[10px] border border-[var(--border-hairline)] bg-[var(--bg-card)] px-3 py-2 text-[var(--text-ink)]"
                      />
                    </label>
                  )}
                </div>
              )}

              <div className="flex flex-wrap gap-2">
                <button
                  type="button"
                  disabled={busy}
                  onClick={() =>
                    void runWithJob(cap, localFiles.map((f) => f.name), async (signal) => {
                      const list = await readMultipleBytes();
                      if (cap.actionId === "batchJob") {
                        const res = await runBatchPdfJob(list, batchOp, {
                          watermarkText: wmText,
                          signal,
                          onProgress: (i, t, n) => setProgressText(`Processing ${i}/${t}: ${n}`),
                        });
                        const outName = `swadhyay_batch_${batchOp}.zip`;
                        downloadBlob(bytesToBlob(res.zipBytes, "application/zip"), outName);
                        setResultMsg(`Batch finished: ${res.successCount} succeeded, ${res.failedCount} failed. Downloaded ${outName} with _batch_report.json.`);
                        setJobs((prev) => [...res.jobs, ...prev].slice(0, 50));
                        return { outputName: outName, outputBytes: res.zipBytes.byteLength, validationSummary: `${res.successCount}/${list.length} succeeded` };
                      }
                      const out = cap.actionId === "merge"
                        ? await mergePdfs(list.map((x) => x.bytes))
                        : await mixAlternatePdfs(list.map((x) => x.bytes));
                      const title = cap.actionId === "merge" ? `Merged (${list.length} PDFs)` : `Mixed (${list.length} PDFs)`;
                      await onSaveGeneratedPdf(title, out, `Dockyard ${cap.actionId}`);
                      downloadBlob(bytesToBlob(out, "application/pdf"), `${title}.pdf`);
                      setResultMsg(`Created ${title} (${formatBytes(out.byteLength)}). Saved to library & downloaded.`);
                      return { outputName: `${title}.pdf`, outputBytes: out.byteLength, validationSummary: "Valid PDF saved" };
                    })
                  }
                  className="btn-primary btn-press"
                >
                  <Play className="h-4 w-4" aria-hidden="true" />
                  <span>{busy ? "Processing…" : cap.actionId === "batchJob" ? "Run Batch & Download ZIP" : cap.actionId === "merge" ? "Merge PDFs" : "Alternate Mix PDFs"}</span>
                </button>
                {busy && (
                  <button type="button" onClick={() => abortRef.current?.abort()} className="btn-secondary">
                    Cancel
                  </button>
                )}
              </div>
            </div>
          )}

          {/* ── Split / Extract / Every N / Odd-Even / Bookmarks ── */}
          {cap.actionId === "split" && (
            <div className="space-y-3">
              <label className="block max-w-xs text-xs font-medium text-[var(--text-body)]">
                Page range (e.g. 1-5, 2,4, 8-)
                <input value={rangeSpec} onChange={(e) => setRangeSpec(e.target.value)} className="sw-input font-mono-tabular mt-1 w-full rounded-[10px] border border-[var(--border-hairline)] bg-[var(--bg-card)] px-3 py-2 text-[var(--text-ink)]" />
              </label>
              <button type="button" disabled={busy} onClick={() => void runWithJob(cap, [singleId || localFiles[0]?.name || "pdf"], async () => {
                const { name, bytes } = await readSingleBytes();
                const count = await getPdfPageCount(bytes);
                const check = validatePageRangeSpec(rangeSpec, count);
                if (!check.valid) throw new Error(check.error);
                const out = await splitPdfByIndices(bytes, check.indices);
                const title = `${name.replace(/\.pdf$/i, "")} (Extract ${check.indices.length}p)`;
                await onSaveGeneratedPdf(title, out, "Dockyard Split");
                downloadBlob(bytesToBlob(out, "application/pdf"), `${title}.pdf`);
                setResultMsg(`Extracted ${check.indices.length} page(s) (${formatBytes(out.byteLength)}).`);
                return { outputName: `${title}.pdf`, outputBytes: out.byteLength, validationSummary: `${check.indices.length} pages` };
              })} className="btn-primary btn-press">Extract Range</button>
            </div>
          )}

          {cap.actionId === "splitN" && (
            <div className="space-y-3">
              <label className="block max-w-[160px] text-xs font-medium text-[var(--text-body)]">
                Pages per file
                <input type="number" min={1} max={100} value={splitN} onChange={(e) => setSplitN(Math.max(1, Number(e.target.value)))} className="sw-input font-mono-tabular mt-1 w-full rounded-[10px] border border-[var(--border-hairline)] bg-[var(--bg-card)] px-3 py-2 text-[var(--text-ink)]" />
              </label>
              <button type="button" disabled={busy} onClick={() => void runWithJob(cap, ["pdf"], async () => {
                const { name, bytes } = await readSingleBytes();
                const base = name.replace(/\.pdf$/i, "");
                const zip = await splitPdfEveryN(bytes, splitN, base);
                const outName = `${base}_every_${splitN}.zip`;
                downloadBlob(bytesToBlob(zip, "application/zip"), outName);
                setResultMsg(`Split into ZIP archive (${formatBytes(zip.byteLength)}).`);
                return { outputName: outName, outputBytes: zip.byteLength, validationSummary: "ZIP archive created" };
              })} className="btn-primary btn-press">Split &amp; Download ZIP</button>
            </div>
          )}

          {cap.actionId === "splitOddEven" && (
            <div className="space-y-3">
              <div className="flex gap-2">
                {(["odd", "even"] as const).map((m) => (
                  <button key={m} type="button" onClick={() => setOddEvenMode(m)} className={`min-h-[40px] rounded-[10px] border px-4 text-xs font-medium capitalize ${oddEvenMode === m ? "border-[var(--primary)] bg-[var(--primary-soft)] text-[var(--primary)]" : "border-[var(--border-hairline)] text-[var(--text-body)]"}`}>
                    {m} pages
                  </button>
                ))}
              </div>
              <button type="button" disabled={busy} onClick={() => void runWithJob(cap, ["pdf"], async () => {
                const { name, bytes } = await readSingleBytes();
                const out = await splitOddEvenPdf(bytes, oddEvenMode);
                const title = `${name.replace(/\.pdf$/i, "")} (${oddEvenMode})`;
                await onSaveGeneratedPdf(title, out, "Dockyard Odd/Even");
                downloadBlob(bytesToBlob(out, "application/pdf"), `${title}.pdf`);
                setResultMsg(`Saved ${oddEvenMode} pages (${formatBytes(out.byteLength)}).`);
                return { outputName: `${title}.pdf`, outputBytes: out.byteLength };
              })} className="btn-primary btn-press">Extract {oddEvenMode} Pages</button>
            </div>
          )}

          {cap.actionId === "splitBookmarks" && (
            <button type="button" disabled={busy} onClick={() => void runWithJob(cap, ["pdf"], async () => {
              const { name, bytes } = await readSingleBytes();
              const base = name.replace(/\.pdf$/i, "");
              const res = await splitPdfByBookmarks(bytes, base);
              const outName = `${base}_chapters.zip`;
              downloadBlob(bytesToBlob(res.zipBytes, "application/zip"), outName);
              setResultMsg(`Split into ${res.sectionCount} bookmark section(s) (${formatBytes(res.zipBytes.byteLength)}).`);
              return { outputName: outName, outputBytes: res.zipBytes.byteLength, validationSummary: `${res.sectionCount} chapters` };
            })} className="btn-primary btn-press">Split by Bookmarks (ZIP)</button>
          )}

          {cap.actionId === "insertPages" && (
            <div className="space-y-3">
              <div className="grid gap-3 sm:grid-cols-2">
                <label className="block text-xs font-medium text-[var(--text-body)]">
                  Secondary PDF to Insert
                  <select value={secondId} onChange={(e) => { setSecondId(e.target.value); setSecondaryFile(null); }} className="sw-input mt-1 w-full rounded-[10px] border border-[var(--border-hairline)] bg-[var(--bg-card)] px-3 py-2 text-[var(--text-ink)]">
                    <option value="">Choose library PDF…</option>
                    {allPdfs.map((d) => <option key={d.id} value={d.id}>{d.title} ({d.pageCount}p)</option>)}
                  </select>
                </label>
                <label className="block text-xs font-medium text-[var(--text-body)]">
                  Or Upload Secondary PDF
                  <input type="file" accept=".pdf" onChange={(e) => setSecondaryFile(e.target.files?.[0] ?? null)} className="mt-1 block w-full text-xs text-[var(--text-muted)]" />
                </label>
              </div>
              <label className="block max-w-[200px] text-xs font-medium text-[var(--text-body)]">
                Insert before page # (0 = prepend, -1 = append)
                <input type="number" value={insertPos} onChange={(e) => setInsertPos(Number(e.target.value))} className="sw-input font-mono-tabular mt-1 w-full rounded-[10px] border border-[var(--border-hairline)] bg-[var(--bg-card)] px-3 py-2 text-[var(--text-ink)]" />
              </label>
              <button type="button" disabled={busy} onClick={() => void runWithJob(cap, ["base.pdf", "insert.pdf"], async () => {
                const base = await readSingleBytes();
                const extra = await readSecondBytes();
                const out = await insertPdfPagesIntoPdf(base.bytes, extra.bytes, insertPos);
                const title = `${base.name.replace(/\.pdf$/i, "")} (Inserted)`;
                await onSaveGeneratedPdf(title, out, "Dockyard Insert");
                downloadBlob(bytesToBlob(out, "application/pdf"), `${title}.pdf`);
                setResultMsg(`Inserted pages from ${extra.name} (${formatBytes(out.byteLength)}).`);
                return { outputName: `${title}.pdf`, outputBytes: out.byteLength };
              })} className="btn-primary btn-press">Insert Pages &amp; Save</button>
            </div>
          )}

          {cap.actionId === "organize" && (
            <div className="space-y-3">
              <div className="flex flex-wrap gap-2">
                <button type="button" onClick={() => void runWithJob(cap, ["pdf"], async () => {
                  const { bytes } = await readSingleBytes();
                  const count = await getPdfPageCount(bytes);
                  setPageOps(Array.from({ length: count }, (_, i) => ({ sourceIndex: i, rotationDeg: 0 })));
                  setResultMsg(`Loaded ${count} page(s) for organization.`);
                })} className="btn-secondary">Load Pages</button>
                {pageOps.length > 0 && (
                  <>
                    <button type="button" onClick={() => setPageOps((p) => [...p].reverse())} className="btn-secondary">Reverse All</button>
                    <button type="button" onClick={() => setPageOps((p) => p.map((x) => ({ ...x, rotationDeg: (x.rotationDeg + 90) % 360 })))} className="btn-secondary">Rotate All +90°</button>
                    <button type="button" onClick={() => setPageOps((p) => [...p, { sourceIndex: -1, rotationDeg: 0 }])} className="btn-secondary">+ Blank Page</button>
                  </>
                )}
              </div>
              {pageOps.length > 0 && (
                <>
                  <div className="max-h-60 divide-y divide-[var(--border-hairline)] overflow-y-auto rounded-[10px] border border-[var(--border-hairline)]">
                    {pageOps.map((op, i) => (
                      <div key={i} className="flex items-center justify-between gap-2 px-3 py-2 text-xs">
                        <span className="font-mono-tabular text-[var(--text-ink)]">
                          #{i + 1} · {op.sourceIndex === -1 ? "Blank A4" : `Source p.${op.sourceIndex + 1}`} · {op.rotationDeg}°
                        </span>
                        <div className="flex items-center gap-1.5">
                          <button type="button" onClick={() => setPageOps((p) => p.map((x, k) => (k === i ? { ...x, rotationDeg: (x.rotationDeg + 90) % 360 } : x)))} className="rounded px-2 py-1 text-[var(--text-body)] hover:bg-[var(--bg-hover)]">↻</button>
                          <button type="button" disabled={i === 0} onClick={() => setPageOps((p) => { const c = [...p]; [c[i - 1], c[i]] = [c[i], c[i - 1]]; return c; })} className="rounded px-2 py-1 disabled:opacity-30 hover:bg-[var(--bg-hover)]">↑</button>
                          <button type="button" disabled={i === pageOps.length - 1} onClick={() => setPageOps((p) => { const c = [...p]; [c[i + 1], c[i]] = [c[i], c[i + 1]]; return c; })} className="rounded px-2 py-1 disabled:opacity-30 hover:bg-[var(--bg-hover)]">↓</button>
                          <button type="button" disabled={pageOps.length <= 1} onClick={() => setPageOps((p) => p.filter((_, k) => k !== i))} className="rounded px-2 py-1 text-[var(--status-error)] disabled:opacity-30">✕</button>
                        </div>
                      </div>
                    ))}
                  </div>
                  <button type="button" disabled={busy} onClick={() => void runWithJob(cap, ["pdf"], async () => {
                    const { name, bytes } = await readSingleBytes();
                    const out = await organizePdf(bytes, pageOps);
                    const title = `${name.replace(/\.pdf$/i, "")} (Organized)`;
                    await onSaveGeneratedPdf(title, out, "Dockyard Organize");
                    downloadBlob(bytesToBlob(out, "application/pdf"), `${title}.pdf`);
                    setResultMsg(`Saved organized PDF with ${pageOps.length} page(s).`);
                    return { outputName: `${title}.pdf`, outputBytes: out.byteLength };
                  })} className="btn-primary btn-press">Build Organized PDF</button>
                </>
              )}
            </div>
          )}

          {cap.actionId === "crop" && (
            <div className="space-y-3">
              <div className="grid grid-cols-2 gap-3 sm:grid-cols-4">
                {(["top", "right", "bottom", "left"] as const).map((side) => (
                  <label key={side} className="block text-xs capitalize text-[var(--text-body)]">
                    {side} (pt)
                    <input type="number" min={0} max={250} value={cropMargins[side]} onChange={(e) => setCropMargins((m) => ({ ...m, [side]: Number(e.target.value) }))} className="sw-input font-mono-tabular mt-1 w-full rounded-[10px] border border-[var(--border-hairline)] bg-[var(--bg-card)] px-3 py-2 text-[var(--text-ink)]" />
                  </label>
                ))}
              </div>
              <button type="button" disabled={busy} onClick={() => void runWithJob(cap, ["pdf"], async () => {
                const { name, bytes } = await readSingleBytes();
                const out = await cropPdfPages(bytes, cropMargins);
                const title = `${name.replace(/\.pdf$/i, "")} (Cropped)`;
                await onSaveGeneratedPdf(title, out, "Dockyard Crop");
                downloadBlob(bytesToBlob(out, "application/pdf"), `${title}.pdf`);
                setResultMsg(`Cropped PDF saved (${formatBytes(out.byteLength)}).`);
                return { outputName: `${title}.pdf`, outputBytes: out.byteLength };
              })} className="btn-primary btn-press">Apply CropBox</button>
            </div>
          )}

          {cap.actionId === "resizePages" && (
            <div className="space-y-3">
              <div className="flex flex-wrap gap-3">
                <select value={resizePreset} onChange={(e) => setResizePreset(e.target.value as "A4" | "Letter" | "Legal")} className="sw-input rounded-[10px] border border-[var(--border-hairline)] bg-[var(--bg-card)] px-3 py-2 text-[var(--text-ink)]">
                  <option value="A4">A4 (210 × 297 mm)</option>
                  <option value="Letter">US Letter</option>
                  <option value="Legal">US Legal</option>
                </select>
                <select value={resizeOrient} onChange={(e) => setResizeOrient(e.target.value as "portrait" | "landscape")} className="sw-input rounded-[10px] border border-[var(--border-hairline)] bg-[var(--bg-card)] px-3 py-2 text-[var(--text-ink)]">
                  <option value="portrait">Portrait</option>
                  <option value="landscape">Landscape</option>
                </select>
              </div>
              <button type="button" disabled={busy} onClick={() => void runWithJob(cap, ["pdf"], async () => {
                const { name, bytes } = await readSingleBytes();
                const out = await resizeStandardizePages(bytes, resizePreset, resizeOrient);
                const title = `${name.replace(/\.pdf$/i, "")} (${resizePreset})`;
                await onSaveGeneratedPdf(title, out, "Dockyard Resize");
                downloadBlob(bytesToBlob(out, "application/pdf"), `${title}.pdf`);
                setResultMsg(`Standardized pages to ${resizePreset} ${resizeOrient} (${formatBytes(out.byteLength)}).`);
                return { outputName: `${title}.pdf`, outputBytes: out.byteLength };
              })} className="btn-primary btn-press">Standardize Page Sizes</button>
            </div>
          )}

          {cap.actionId === "nup" && (
            <div className="space-y-3">
              <div className="flex gap-2">
                {([2, 4] as const).map((n) => (
                  <button key={n} type="button" onClick={() => setPerSheet(n)} className={`min-h-[40px] rounded-[10px] border px-4 text-xs font-medium ${perSheet === n ? "border-[var(--primary)] bg-[var(--primary-soft)] text-[var(--primary)]" : "border-[var(--border-hairline)]"}`}>{n}-Up Sheet</button>
                ))}
              </div>
              <button type="button" disabled={busy} onClick={() => void runWithJob(cap, ["pdf"], async () => {
                const { name, bytes } = await readSingleBytes();
                const out = await nUpPdf(bytes, perSheet);
                const title = `${name.replace(/\.pdf$/i, "")} (${perSheet}-Up)`;
                await onSaveGeneratedPdf(title, out, "Dockyard N-Up");
                downloadBlob(bytesToBlob(out, "application/pdf"), `${title}.pdf`);
                setResultMsg(`Created ${perSheet}-up sheet PDF (${formatBytes(out.byteLength)}).`);
                return { outputName: `${title}.pdf`, outputBytes: out.byteLength };
              })} className="btn-primary btn-press">Create {perSheet}-Up PDF</button>
            </div>
          )}

          {cap.actionId === "booklet" && (
            <button type="button" disabled={busy} onClick={() => void runWithJob(cap, ["pdf"], async () => {
              const { name, bytes } = await readSingleBytes();
              const res = await createBookletPdf(bytes);
              const title = `${name.replace(/\.pdf$/i, "")} (Booklet)`;
              await onSaveGeneratedPdf(title, res.bytes, "Dockyard Booklet");
              downloadBlob(bytesToBlob(res.bytes, "application/pdf"), `${title}.pdf`);
              setResultMsg(`Imposed ${res.originalPages} page(s) into ${res.sheetSides} duplex landscape spread(s) (padded to ${res.paddedPages}).`);
              return { outputName: `${title}.pdf`, outputBytes: res.bytes.byteLength, validationSummary: `${res.sheetSides} spreads` };
            })} className="btn-primary btn-press">Generate Saddle-Stitch Booklet</button>
          )}

          {cap.actionId === "bates" && (
            <div className="space-y-3">
              <div className="grid gap-3 sm:grid-cols-4">
                <label className="block text-xs text-[var(--text-body)]">Prefix<input value={batesPrefix} onChange={(e) => setBatesPrefix(e.target.value)} className="sw-input font-mono-tabular mt-1 w-full rounded-[10px] border border-[var(--border-hairline)] bg-[var(--bg-card)] px-3 py-2 text-[var(--text-ink)]" /></label>
                <label className="block text-xs text-[var(--text-body)]">Start #<input type="number" min={0} value={batesStart} onChange={(e) => setBatesStart(Number(e.target.value))} className="sw-input font-mono-tabular mt-1 w-full rounded-[10px] border border-[var(--border-hairline)] bg-[var(--bg-card)] px-3 py-2 text-[var(--text-ink)]" /></label>
                <label className="block text-xs text-[var(--text-body)]">Digits<input type="number" min={3} max={10} value={batesDigits} onChange={(e) => setBatesDigits(Number(e.target.value))} className="sw-input font-mono-tabular mt-1 w-full rounded-[10px] border border-[var(--border-hairline)] bg-[var(--bg-card)] px-3 py-2 text-[var(--text-ink)]" /></label>
                <label className="block text-xs text-[var(--text-body)]">Corner<select value={batesPos} onChange={(e) => setBatesPos(e.target.value as typeof batesPos)} className="sw-input mt-1 w-full rounded-[10px] border border-[var(--border-hairline)] bg-[var(--bg-card)] px-3 py-2 text-[var(--text-ink)]"><option value="bottom-right">Bottom Right</option><option value="bottom-left">Bottom Left</option><option value="top-right">Top Right</option><option value="top-left">Top Left</option></select></label>
              </div>
              <button type="button" disabled={busy} onClick={() => void runWithJob(cap, ["pdf"], async () => {
                const { name, bytes } = await readSingleBytes();
                const res = await addBatesNumbersToPdf(bytes, { prefix: batesPrefix, startNumber: batesStart, digits: batesDigits, position: batesPos });
                const title = `${name.replace(/\.pdf$/i, "")} (Bates)`;
                await onSaveGeneratedPdf(title, res.bytes, "Dockyard Bates");
                downloadBlob(bytesToBlob(res.bytes, "application/pdf"), `${title}.pdf`);
                setResultMsg(`Stamped ${res.firstLabel} through ${res.lastLabel}.`);
                return { outputName: `${title}.pdf`, outputBytes: res.bytes.byteLength, validationSummary: `${res.firstLabel}..${res.lastLabel}` };
              })} className="btn-primary btn-press">Apply Bates Numbers</button>
            </div>
          )}

          {cap.actionId === "pageNumbers" && (
            <div className="space-y-3">
              <div className="grid gap-3 sm:grid-cols-2">
                <input value={numPrefix} onChange={(e) => setNumPrefix(e.target.value)} placeholder="Prefix (e.g. Page )" className="sw-input rounded-[10px] border border-[var(--border-hairline)] bg-[var(--bg-card)] px-3 py-2 text-[var(--text-ink)]" />
                <select value={numPos} onChange={(e) => setNumPos(e.target.value as typeof numPos)} className="sw-input rounded-[10px] border border-[var(--border-hairline)] bg-[var(--bg-card)] px-3 py-2 text-[var(--text-ink)]"><option value="bottom-center">Bottom Center</option><option value="bottom-right">Bottom Right</option><option value="top-right">Top Right</option></select>
                <input value={hdrText} onChange={(e) => setHdrText(e.target.value)} placeholder="Optional header text" className="sw-input rounded-[10px] border border-[var(--border-hairline)] bg-[var(--bg-card)] px-3 py-2 text-[var(--text-ink)]" />
                <input value={ftrText} onChange={(e) => setFtrText(e.target.value)} placeholder="Optional footer text" className="sw-input rounded-[10px] border border-[var(--border-hairline)] bg-[var(--bg-card)] px-3 py-2 text-[var(--text-ink)]" />
              </div>
              <button type="button" disabled={busy} onClick={() => void runWithJob(cap, ["pdf"], async () => {
                const { name, bytes } = await readSingleBytes();
                const out = await addPageNumbersToPdf(bytes, { prefix: numPrefix, position: numPos, header: hdrText, footer: ftrText });
                const title = `${name.replace(/\.pdf$/i, "")} (Numbered)`;
                await onSaveGeneratedPdf(title, out, "Dockyard Numbers");
                downloadBlob(bytesToBlob(out, "application/pdf"), `${title}.pdf`);
                setResultMsg(`Numbered PDF saved (${formatBytes(out.byteLength)}).`);
                return { outputName: `${title}.pdf`, outputBytes: out.byteLength };
              })} className="btn-primary btn-press">Add Numbers / Header / Footer</button>
            </div>
          )}

          {/* ── Conversions ── */}
          {cap.actionId === "img2pdf" && (
            <div className="space-y-3">
              <input type="file" accept="image/png,image/jpeg,image/webp,image/bmp" multiple onChange={(e) => setLocalFiles(Array.from(e.target.files ?? []))} className="block w-full text-xs text-[var(--text-muted)]" />
              <label className="flex items-center gap-2 text-xs text-[var(--text-body)]"><input type="checkbox" checked={imgGrayscale} onChange={(e) => setImgGrayscale(e.target.checked)} className="h-4 w-4 accent-[var(--primary)]" />Grayscale document scan mode</label>
              <button type="button" disabled={busy || localFiles.length === 0} onClick={() => void runWithJob(cap, localFiles.map((f) => f.name), async () => {
                const items = await Promise.all(localFiles.map(async (f) => ({ name: f.name, bytes: new Uint8Array(await f.arrayBuffer()), mimeType: f.type })));
                const out = await imagesToPdf(items, { grayscale: imgGrayscale });
                const title = `Images (${items.length}p)`;
                await onSaveGeneratedPdf(title, out, "Dockyard Images→PDF");
                downloadBlob(bytesToBlob(out, "application/pdf"), `${title}.pdf`);
                setResultMsg(`Created ${items.length}-page PDF (${formatBytes(out.byteLength)}).`);
                return { outputName: `${title}.pdf`, outputBytes: out.byteLength };
              })} className="btn-primary btn-press">Convert Images to PDF</button>
            </div>
          )}

          {(cap.actionId === "txt2pdf" || cap.actionId === "md2pdf") && (
            <div className="space-y-3">
              <input value={txtTitle} onChange={(e) => setTxtTitle(e.target.value)} placeholder="Title" className="sw-input w-full rounded-[10px] border border-[var(--border-hairline)] bg-[var(--bg-card)] px-3 py-2 text-[var(--text-ink)]" />
              <textarea value={txtBody} onChange={(e) => setTxtBody(e.target.value)} rows={6} placeholder="Paste English, Bengali (বাংলা), Sanskrit (संस्कृतम्), or Markdown text…" className="sw-input w-full rounded-[10px] border border-[var(--border-hairline)] bg-[var(--bg-card)] px-3 py-2 text-[var(--text-ink)]" />
              <button type="button" disabled={busy || !txtBody.trim()} onClick={() => void runWithJob(cap, [txtTitle || "text"], async () => {
                const out = await unicodeTextToPdf(txtTitle, txtBody);
                const title = txtTitle.trim() || "Unicode Text PDF";
                await onSaveGeneratedPdf(title, out, "Dockyard Text→PDF");
                downloadBlob(bytesToBlob(out, "application/pdf"), `${title}.pdf`);
                setResultMsg(`Created Unicode-safe PDF (${formatBytes(out.byteLength)}).`);
                return { outputName: `${title}.pdf`, outputBytes: out.byteLength };
              })} className="btn-primary btn-press">Generate PDF</button>
            </div>
          )}

          {cap.actionId === "csv2pdf" && (
            <div className="space-y-3">
              <textarea value={csvInput} onChange={(e) => setCsvInput(e.target.value)} rows={6} className="sw-input font-mono-tabular w-full rounded-[10px] border border-[var(--border-hairline)] bg-[var(--bg-card)] px-3 py-2 text-[var(--text-ink)]" />
              <button type="button" disabled={busy || !csvInput.trim()} onClick={() => void runWithJob(cap, ["table.csv"], async () => {
                const out = await csvToPdf(csvInput, "Swadhyay CSV Table");
                await onSaveGeneratedPdf("CSV Table Export", out, "Dockyard CSV→PDF");
                downloadBlob(bytesToBlob(out, "application/pdf"), "csv_table_export.pdf");
                setResultMsg(`Created landscape table PDF (${formatBytes(out.byteLength)}).`);
                return { outputName: "csv_table_export.pdf", outputBytes: out.byteLength };
              })} className="btn-primary btn-press">Convert CSV → PDF Table</button>
            </div>
          )}

          {cap.actionId === "docx2pdf" && (
            <div className="space-y-3">
              <input type="file" accept=".docx" onChange={(e) => setLocalFiles(e.target.files ? [e.target.files[0]] : [])} className="block w-full text-xs text-[var(--text-muted)]" />
              <button type="button" disabled={busy || localFiles.length === 0} onClick={() => void runWithJob(cap, [localFiles[0]?.name || "doc.docx"], async () => {
                const f = localFiles[0];
                const parsed = await importDocx(new Uint8Array(await f.arrayBuffer()));
                const title = f.name.replace(/\.docx$/i, "");
                const out = await unicodeTextToPdf(title, parsed.text);
                setTextOutput(parsed.text);
                await onSaveGeneratedPdf(title, out, "Dockyard DOCX→PDF");
                downloadBlob(bytesToBlob(out, "application/pdf"), `${title}.pdf`);
                setResultMsg(`Extracted DOCX text and generated PDF (${formatBytes(out.byteLength)}).`);
                return { outputName: `${title}.pdf`, outputBytes: out.byteLength };
              })} className="btn-primary btn-press">Convert DOCX → PDF</button>
            </div>
          )}

          {(cap.actionId === "pdf2img" || cap.actionId === "pdf2grayImg") && (
            <div className="space-y-3">
              <div className="flex gap-2">
                {(["png", "jpeg"] as const).map((f) => (
                  <button key={f} type="button" onClick={() => setImgFmt(f)} className={`min-h-[40px] rounded-[10px] border px-4 text-xs uppercase font-medium ${imgFmt === f ? "border-[var(--primary)] bg-[var(--primary-soft)] text-[var(--primary)]" : "border-[var(--border-hairline)]"}`}>{f}</button>
                ))}
              </div>
              <button type="button" disabled={busy} onClick={() => void runWithJob(cap, ["pdf"], async () => {
                const { name, bytes } = await readSingleBytes();
                const base = name.replace(/\.pdf$/i, "");
                const zip = cap.actionId === "pdf2grayImg"
                  ? await pdfToGrayscaleImagesZip(bytes, base, imgFmt, 1.5, (c, t) => setProgressText(`Rendering grayscale page ${c}/${t}…`))
                  : await exportPdfToImagesZip(bytes, base, imgFmt, 1.6, (c, t) => setProgressText(`Rendering page ${c}/${t}…`));
                const outName = `${base}_${cap.actionId === "pdf2grayImg" ? "gray_" : ""}${imgFmt}.zip`;
                downloadBlob(bytesToBlob(zip, "application/zip"), outName);
                setResultMsg(`Exported ${imgFmt.toUpperCase()} ZIP (${formatBytes(zip.byteLength)}).`);
                return { outputName: outName, outputBytes: zip.byteLength };
              })} className="btn-primary btn-press">Export Images ZIP</button>
            </div>
          )}

          {(cap.actionId === "pdf2txt" || cap.actionId === "pdf2json" || cap.actionId === "pdf2html" || cap.actionId === "pdf2csvTables") && (
            <button type="button" disabled={busy} onClick={() => void runWithJob(cap, ["pdf"], async () => {
              const { name, bytes } = await readSingleBytes();
              const base = name.replace(/\.pdf$/i, "");
              const res = await extractPdfAllText(bytes);
              if (cap.actionId === "pdf2txt") {
                const md = res.pages.map((p, i) => `## Page ${i + 1}\n\n${p}`).join("\n\n---\n\n");
                setTextOutput(md);
                downloadBlob(new Blob([md], { type: "text/markdown;charset=utf-8" }), `${base}.md`);
                setResultMsg(res.isLikelyScanned ? "Warning: Minimal selectable text found — try Scanner & OCR." : `Extracted ${res.totalChars} characters.`);
                return { outputName: `${base}.md`, outputBytes: md.length };
              }
              if (cap.actionId === "pdf2json") {
                const meta = await readPdfMetadata(bytes);
                const json = buildPdfJsonExport(base, res.pages, { author: meta.author, subject: meta.subject, pageCount: meta.pageCount });
                setTextOutput(json);
                downloadBlob(new Blob([json], { type: "application/json;charset=utf-8" }), `${base}.json`);
                setResultMsg(`Exported structured JSON (${formatBytes(json.length)}).`);
                return { outputName: `${base}.json`, outputBytes: json.length };
              }
              if (cap.actionId === "pdf2html") {
                const html = buildPdfHtmlExport(base, res.pages);
                setTextOutput(html.slice(0, 4000));
                downloadBlob(new Blob([html], { type: "text/html;charset=utf-8" }), `${base}.html`);
                setResultMsg(`Exported sanitized standalone HTML (${formatBytes(html.length)}).`);
                return { outputName: `${base}.html`, outputBytes: html.length };
              }
              const csv = extractTablesToCsv(res.pages);
              setTextOutput(csv);
              downloadBlob(new Blob([csv], { type: "text/csv;charset=utf-8" }), `${base}_tables.csv`);
              setResultMsg(`Extracted heuristic CSV tables (${csv.split("\n").length - 1} row(s)).`);
              return { outputName: `${base}_tables.csv`, outputBytes: csv.length };
            })} className="btn-primary btn-press">Run Extraction &amp; Download</button>
          )}

          {/* ── Editing Overlays ── */}
          {cap.actionId === "textWatermark" && (
            <div className="space-y-3">
              <div className="grid gap-3 sm:grid-cols-3">
                <input value={wmText} onChange={(e) => setWmText(e.target.value)} placeholder="Watermark text (Latin)" className="sw-input rounded-[10px] border border-[var(--border-hairline)] bg-[var(--bg-card)] px-3 py-2 text-[var(--text-ink)]" />
                <input value={wmRange} onChange={(e) => setWmRange(e.target.value)} placeholder="Pages (blank = all)" className="sw-input font-mono-tabular rounded-[10px] border border-[var(--border-hairline)] bg-[var(--bg-card)] px-3 py-2 text-[var(--text-ink)]" />
                <label className="flex items-center gap-2 text-xs text-[var(--text-body)]">Opacity {Math.round(wmOpacity * 100)}%<input type="range" min={0.05} max={0.8} step={0.05} value={wmOpacity} onChange={(e) => setWmOpacity(Number(e.target.value))} className="flex-1 accent-[var(--primary)]" /></label>
              </div>
              <button type="button" disabled={busy} onClick={() => void runWithJob(cap, ["pdf"], async () => {
                const { name, bytes } = await readSingleBytes();
                const out = await addWatermarkToPdf(bytes, wmText, { opacity: wmOpacity, pageRange: wmRange });
                const title = `${name.replace(/\.pdf$/i, "")} (Watermarked)`;
                await onSaveGeneratedPdf(title, out, "Dockyard Watermark");
                downloadBlob(bytesToBlob(out, "application/pdf"), `${title}.pdf`);
                setResultMsg(`Applied watermark (${formatBytes(out.byteLength)}).`);
                return { outputName: `${title}.pdf`, outputBytes: out.byteLength };
              })} className="btn-primary btn-press">Apply Text Watermark</button>
            </div>
          )}

          {cap.actionId === "imgWatermark" && (
            <div className="space-y-3">
              <div className="grid gap-3 sm:grid-cols-3">
                <label className="block text-xs text-[var(--text-body)]">Stamp Image (PNG / JPG)<input type="file" accept="image/png,image/jpeg" onChange={(e) => setSecondaryFile(e.target.files?.[0] ?? null)} className="mt-1 block w-full text-xs" /></label>
                <label className="block text-xs text-[var(--text-body)]">Position<select value={imgWmPos} onChange={(e) => setImgWmPos(e.target.value as typeof imgWmPos)} className="sw-input mt-1 w-full rounded-[10px] border border-[var(--border-hairline)] bg-[var(--bg-card)] px-3 py-2 text-[var(--text-ink)]"><option value="center">Center</option><option value="top-right">Top Right</option><option value="bottom-right">Bottom Right</option><option value="bottom-left">Bottom Left</option></select></label>
                <label className="block text-xs text-[var(--text-body)]">Width Ratio ({Math.round(imgWmRatio * 100)}%)<input type="range" min={0.1} max={0.85} step={0.02} value={imgWmRatio} onChange={(e) => setImgWmRatio(Number(e.target.value))} className="mt-2 w-full accent-[var(--primary)]" /></label>
              </div>
              <button type="button" disabled={busy || !secondaryFile} onClick={() => void runWithJob(cap, ["pdf", secondaryFile?.name || "img"], async () => {
                const { name, bytes } = await readSingleBytes();
                const imgBytes = new Uint8Array(await secondaryFile!.arrayBuffer());
                const out = await addImageWatermarkOrOverlay(bytes, imgBytes, secondaryFile!.type, { opacity: wmOpacity, widthRatio: imgWmRatio, position: imgWmPos, pageRange: wmRange });
                const title = `${name.replace(/\.pdf$/i, "")} (Image Watermark)`;
                await onSaveGeneratedPdf(title, out, "Dockyard Image Watermark");
                downloadBlob(bytesToBlob(out, "application/pdf"), `${title}.pdf`);
                setResultMsg(`Applied image overlay (${formatBytes(out.byteLength)}).`);
                return { outputName: `${title}.pdf`, outputBytes: out.byteLength };
              })} className="btn-primary btn-press">Apply Image Watermark</button>
            </div>
          )}

          {cap.actionId === "bgTint" && (
            <div className="space-y-3">
              <div className="flex flex-wrap items-center gap-4">
                <label className="flex items-center gap-2 text-xs text-[var(--text-body)]">Color<input type="color" value={bgHex} onChange={(e) => setBgHex(e.target.value)} className="h-9 w-12 cursor-pointer rounded border border-[var(--border-hairline)]" /></label>
                <label className="flex items-center gap-2 text-xs text-[var(--text-body)]">Opacity {Math.round(bgOpacity * 100)}%<input type="range" min={0.08} max={0.95} step={0.05} value={bgOpacity} onChange={(e) => setBgOpacity(Number(e.target.value))} className="accent-[var(--primary)]" /></label>
              </div>
              <button type="button" disabled={busy} onClick={() => void runWithJob(cap, ["pdf"], async () => {
                const { name, bytes } = await readSingleBytes();
                const out = await addBackgroundTintToPdf(bytes, bgHex, bgOpacity);
                const title = `${name.replace(/\.pdf$/i, "")} (Tinted)`;
                await onSaveGeneratedPdf(title, out, "Dockyard BG Tint");
                downloadBlob(bytesToBlob(out, "application/pdf"), `${title}.pdf`);
                setResultMsg(`Added background tint layer (${formatBytes(out.byteLength)}).`);
                return { outputName: `${title}.pdf`, outputBytes: out.byteLength };
              })} className="btn-primary btn-press">Apply Background Tint</button>
            </div>
          )}

          {cap.actionId === "textOverlay" && (
            <div className="space-y-3">
              <textarea value={overlayText} onChange={(e) => setOverlayText(e.target.value)} rows={3} className="sw-input w-full rounded-[10px] border border-[var(--border-hairline)] bg-[var(--bg-card)] px-3 py-2 text-[var(--text-ink)]" />
              <div className="grid grid-cols-2 gap-3 sm:grid-cols-4">
                <label className="block text-xs text-[var(--text-body)]">Page #<input type="number" min={1} value={overlayPage} onChange={(e) => setOverlayPage(Number(e.target.value))} className="sw-input font-mono-tabular mt-1 w-full rounded-[10px] border border-[var(--border-hairline)] bg-[var(--bg-card)] px-3 py-2 text-[var(--text-ink)]" /></label>
                <label className="block text-xs text-[var(--text-body)]">X (pt)<input type="number" value={overlayX} onChange={(e) => setOverlayX(Number(e.target.value))} className="sw-input font-mono-tabular mt-1 w-full rounded-[10px] border border-[var(--border-hairline)] bg-[var(--bg-card)] px-3 py-2 text-[var(--text-ink)]" /></label>
                <label className="block text-xs text-[var(--text-body)]">Y (pt)<input type="number" value={overlayY} onChange={(e) => setOverlayY(Number(e.target.value))} className="sw-input font-mono-tabular mt-1 w-full rounded-[10px] border border-[var(--border-hairline)] bg-[var(--bg-card)] px-3 py-2 text-[var(--text-ink)]" /></label>
                <label className="block text-xs text-[var(--text-body)]">Font Size<input type="number" min={8} max={48} value={overlaySize} onChange={(e) => setOverlaySize(Number(e.target.value))} className="sw-input font-mono-tabular mt-1 w-full rounded-[10px] border border-[var(--border-hairline)] bg-[var(--bg-card)] px-3 py-2 text-[var(--text-ink)]" /></label>
              </div>
              <label className="flex items-center gap-2 text-xs text-[var(--text-body)]"><input type="checkbox" checked={overlayBox} onChange={(e) => setOverlayBox(e.target.checked)} className="h-4 w-4 accent-[var(--primary)]" />Draw parchment backing card</label>
              <button type="button" disabled={busy} onClick={() => void runWithJob(cap, ["pdf"], async () => {
                const { name, bytes } = await readSingleBytes();
                const out = await addTextOverlayBox(bytes, overlayPage - 1, overlayText, { x: overlayX, y: overlayY, fontSize: overlaySize, withBox: overlayBox });
                const title = `${name.replace(/\.pdf$/i, "")} (Overlay)`;
                await onSaveGeneratedPdf(title, out, "Dockyard Text Overlay");
                downloadBlob(bytesToBlob(out, "application/pdf"), `${title}.pdf`);
                setResultMsg(`Added text overlay layer on page ${overlayPage}. Original underlying text stream was untouched.`);
                return { outputName: `${title}.pdf`, outputBytes: out.byteLength };
              })} className="btn-primary btn-press">Add Text Box Overlay</button>
            </div>
          )}

          {cap.actionId === "stripAnnots" && (
            <button type="button" disabled={busy} onClick={() => void runWithJob(cap, ["pdf"], async () => {
              const { name, bytes } = await readSingleBytes();
              const res = await removeAllAnnotationsFromPdf(bytes);
              const title = `${name.replace(/\.pdf$/i, "")} (No Annots)`;
              await onSaveGeneratedPdf(title, res.bytes, "Dockyard Strip Annots");
              downloadBlob(bytesToBlob(res.bytes, "application/pdf"), `${title}.pdf`);
              setResultMsg(`Removed ${res.removedCount} annotation dictionary entry(ies).`);
              return { outputName: `${title}.pdf`, outputBytes: res.bytes.byteLength };
            })} className="btn-primary btn-press">Remove All Annotations</button>
          )}

          {/* ── AcroForms ── */}
          {cap.actionId === "sampleForm" && (
            <button type="button" disabled={busy} onClick={() => void runWithJob(cap, ["sample"], async () => {
              const out = await createSampleAcroFormPdf();
              await onSaveGeneratedPdf("Interactive Form Sample", out, "Dockyard Sample Form");
              downloadBlob(bytesToBlob(out, "application/pdf"), "swadhyay_interactive_form_sample.pdf");
              setResultMsg(`Generated interactive AcroForm PDF (${formatBytes(out.byteLength)}). Open "Fill & Save Interactive AcroForm" to edit it!`);
              return { outputName: "swadhyay_interactive_form_sample.pdf", outputBytes: out.byteLength, validationSummary: "4 AcroForm fields" };
            })} className="btn-primary btn-press">Create Sample AcroForm PDF</button>
          )}

          {(cap.actionId === "inspectForms" || cap.actionId === "fillForms") && (
            <div className="space-y-3">
              <button type="button" disabled={busy} onClick={() => void runWithJob(cap, ["pdf"], async () => {
                const { bytes } = await readSingleBytes();
                const res = await inspectAcroForms(bytes);
                setFormInspection(res);
                const init: Record<string, string | boolean> = {};
                for (const f of res.fields) {
                  init[f.name] = f.type === "checkbox" ? Boolean(f.checked) : f.value;
                }
                setFormValues(init);
                setResultMsg(res.hasAcroForm ? `Found ${res.fields.length} AcroForm field(s).` : "No AcroForm dictionary found in this PDF.");
                return { validationSummary: `${res.fields.length} fields` };
              })} className="btn-secondary">Inspect Form Fields</button>

              {formInspection && (
                <div className="space-y-3 rounded-[10px] border border-[var(--border-hairline)] p-4">
                  {formInspection.warnings.map((w, i) => (
                    <div key={i} className="rounded bg-[var(--status-warning-soft)] px-3 py-2 text-xs text-[var(--status-warning)]">{w}</div>
                  ))}
                  {formInspection.fields.length === 0 ? (
                    <p className="text-xs text-[var(--text-muted)]">No editable AcroForm fields detected. Try generating a sample form first.</p>
                  ) : (
                    <div className="space-y-3">
                      {formInspection.fields.map((f) => (
                        <div key={f.name} className="flex flex-col gap-1 border-b border-[var(--border-hairline)] pb-2.5 text-xs">
                          <div className="flex items-center justify-between">
                            <span className="font-mono-tabular font-semibold text-[var(--text-ink)]">{f.name}</span>
                            <span className="text-[var(--text-muted)]">{f.type}{f.required ? " · required" : ""}{f.readOnly ? " · read-only" : ""}</span>
                          </div>
                          {cap.actionId === "fillForms" && !f.readOnly && f.type === "text" && (
                            <input value={String(formValues[f.name] ?? "")} onChange={(e) => setFormValues((v) => ({ ...v, [f.name]: e.target.value }))} className="sw-input rounded-lg border border-[var(--border-hairline)] bg-[var(--bg-card)] px-3 py-1.5 text-[var(--text-ink)]" />
                          )}
                          {cap.actionId === "fillForms" && !f.readOnly && f.type === "checkbox" && (
                            <label className="flex items-center gap-2"><input type="checkbox" checked={Boolean(formValues[f.name])} onChange={(e) => setFormValues((v) => ({ ...v, [f.name]: e.target.checked }))} className="h-4 w-4 accent-[var(--primary)]" />Checked</label>
                          )}
                          {cap.actionId === "fillForms" && !f.readOnly && (f.type === "dropdown" || f.type === "radio") && f.options && (
                            <select value={String(formValues[f.name] ?? "")} onChange={(e) => setFormValues((v) => ({ ...v, [f.name]: e.target.value }))} className="sw-input rounded-lg border border-[var(--border-hairline)] bg-[var(--bg-card)] px-3 py-1.5 text-[var(--text-ink)]">
                              {f.options.map((opt) => <option key={opt} value={opt}>{opt}</option>)}
                            </select>
                          )}
                          {cap.actionId === "inspectForms" && (
                            <div className="text-[var(--text-body)]">Value: <span className="font-mono-tabular">{f.value || "(empty)"}</span></div>
                          )}
                        </div>
                      ))}
                      {cap.actionId === "fillForms" && (
                        <button type="button" disabled={busy} onClick={() => void runWithJob(cap, ["pdf"], async () => {
                          const { name, bytes } = await readSingleBytes();
                          const res = await fillAcroFormFields(bytes, formValues);
                          const title = `${name.replace(/\.pdf$/i, "")} (Filled)`;
                          await onSaveGeneratedPdf(title, res.bytes, "Dockyard Fill Form");
                          downloadBlob(bytesToBlob(res.bytes, "application/pdf"), `${title}.pdf`);
                          setResultMsg(`Updated ${res.updatedCount} field(s) and saved filled PDF.`);
                          return { outputName: `${title}.pdf`, outputBytes: res.bytes.byteLength };
                        })} className="btn-primary btn-press">Save Filled PDF</button>
                      )}
                    </div>
                  )}
                </div>
              )}
            </div>
          )}

          {cap.actionId === "flattenForms" && (
            <div className="space-y-3">
              <p className="text-xs text-[var(--status-warning)]">Flattening makes interactive form fields permanently non-editable in the exported copy (your original remains untouched).</p>
              <button type="button" disabled={busy} onClick={() => void runWithJob(cap, ["pdf"], async () => {
                const { name, bytes } = await readSingleBytes();
                const out = await flattenAcroForms(bytes);
                const title = `${name.replace(/\.pdf$/i, "")} (Flattened)`;
                await onSaveGeneratedPdf(title, out, "Dockyard Flatten Form");
                downloadBlob(bytesToBlob(out, "application/pdf"), `${title}.pdf`);
                setResultMsg(`Flattened AcroForm fields (${formatBytes(out.byteLength)}).`);
                return { outputName: `${title}.pdf`, outputBytes: out.byteLength };
              })} className="btn-primary btn-press">Flatten Form Fields</button>
            </div>
          )}

          {/* ── Security, Sanitize, True Redaction, Signatures ── */}
          {(cap.actionId === "inspectSecurity" || cap.actionId === "inspectSignatures") && (
            <div className="space-y-3">
              <button type="button" disabled={busy} onClick={() => void runWithJob(cap, ["pdf"], async () => {
                const { bytes } = await readSingleBytes();
                const report = await inspectPdfSecurityAndSignatures(bytes);
                setSecReport(report);
                setResultMsg(`Inspection complete: ${report.securityTokens.length} token type(s), ${report.signatureSummary.sigDictCount} signature dict(s).`);
              })} className="btn-primary btn-press">Run Inspection</button>

              {secReport && (
                <div className="space-y-3 rounded-[10px] border border-[var(--border-hairline)] p-4 text-xs">
                  <div className="font-semibold text-[var(--text-ink)]">Digital Signature Status: {secReport.signatureSummary.cryptographicVerificationStatus}</div>
                  <p className="text-[var(--text-body)]">{secReport.signatureSummary.note}</p>
                  <div className="divide-y divide-[var(--border-hairline)]">
                    {secReport.securityTokens.length === 0 ? (
                      <div className="py-2 text-[var(--status-grounded)]">No risky action/JS tokens detected.</div>
                    ) : (
                      secReport.securityTokens.map((t) => (
                        <div key={t.token} className="flex items-center justify-between gap-3 py-2">
                          <div>
                            <span className="font-mono-tabular font-semibold text-[var(--text-ink)]">{t.token}</span>
                            <span className="ml-2 text-[var(--text-muted)]">{t.description}</span>
                          </div>
                          <span className={`font-mono-tabular font-semibold ${t.severity === "high" ? "text-[var(--status-error)]" : t.severity === "warning" ? "text-[var(--status-warning)]" : "text-[var(--text-muted)]"}`}>
                            {t.severity.toUpperCase()} ×{t.count}
                          </span>
                        </div>
                      ))
                    )}
                  </div>
                </div>
              )}
            </div>
          )}

          {cap.actionId === "sanitize" && (
            <button type="button" disabled={busy} onClick={() => void runWithJob(cap, ["pdf"], async () => {
              const { name, bytes } = await readSingleBytes();
              const res = await sanitizePdf(bytes);
              const title = `${name.replace(/\.pdf$/i, "")} (Sanitized)`;
              await onSaveGeneratedPdf(title, res.bytes, "Dockyard Sanitize");
              downloadBlob(bytesToBlob(res.bytes, "application/pdf"), `${title}.pdf`);
              setResultMsg(`Sanitized copy built (${res.beforeFindings.length} token type(s) before → ${res.afterFindings.length} after).`);
              return { outputName: `${title}.pdf`, outputBytes: res.bytes.byteLength };
            })} className="btn-primary btn-press">Sanitize &amp; Rebuild Clean PDF</button>
          )}

          {cap.actionId === "redact" && (
            <div className="space-y-4">
              <div className="flex flex-wrap items-center gap-2">
                <button type="button" onClick={() => void loadRedactionPreview(redactPageIdx)} className="btn-secondary">Load Page Preview</button>
                {redactPageCount > 1 && (
                  <>
                    <button type="button" disabled={redactPageIdx <= 0} onClick={() => void loadRedactionPreview(redactPageIdx - 1)} className="btn-secondary">Prev Page</button>
                    <span className="font-mono-tabular text-xs text-[var(--text-muted)]">Page {redactPageIdx + 1} / {redactPageCount}</span>
                    <button type="button" disabled={redactPageIdx >= redactPageCount - 1} onClick={() => void loadRedactionPreview(redactPageIdx + 1)} className="btn-secondary">Next Page</button>
                  </>
                )}
                {redactBoxes.length > 0 && (
                  <button type="button" onClick={() => setRedactBoxes([])} className="btn-secondary text-[var(--status-error)]">Clear Boxes ({redactBoxes.length})</button>
                )}
              </div>

              {redactPreviewUrl && (
                <div className="space-y-2">
                  <p className="text-xs text-[var(--text-muted)]">Click and drag across the page preview to draw black redaction regions:</p>
                  <div
                    ref={redactImgWrapRef}
                    onPointerDown={(e) => {
                      const pt = getRelPointer(e);
                      (e.currentTarget as HTMLDivElement).setPointerCapture(e.pointerId);
                      setRedactDraft({ startX: pt.x, startY: pt.y, currX: pt.x, currY: pt.y });
                    }}
                    onPointerMove={(e) => {
                      if (!redactDraft) return;
                      const pt = getRelPointer(e);
                      setRedactDraft((d) => (d ? { ...d, currX: pt.x, currY: pt.y } : null));
                    }}
                    onPointerUp={finishRedactionDrag}
                    className="relative mx-auto max-w-[520px] select-none overflow-hidden rounded-[10px] border border-[var(--border-strong)] bg-white touch-none cursor-crosshair"
                  >
                    <img src={redactPreviewUrl} alt="PDF page redaction preview" draggable={false} className="block w-full pointer-events-none" />
                    {redactBoxes
                      .filter((b) => b.pageIndex === redactPageIdx)
                      .map((b, i) => (
                        <div
                          key={i}
                          style={{
                            left: `${b.x * 100}%`,
                            top: `${b.y * 100}%`,
                            width: `${b.w * 100}%`,
                            height: `${b.h * 100}%`,
                          }}
                          className="absolute bg-black/95 ring-1 ring-[var(--status-error)]"
                        />
                      ))}
                    {redactDraft && (
                      <div
                        style={{
                          left: `${Math.min(redactDraft.startX, redactDraft.currX) * 100}%`,
                          top: `${Math.min(redactDraft.startY, redactDraft.currY) * 100}%`,
                          width: `${Math.abs(redactDraft.currX - redactDraft.startX) * 100}%`,
                          height: `${Math.abs(redactDraft.currY - redactDraft.startY) * 100}%`,
                        }}
                        className="absolute border-2 border-[var(--status-error)] bg-black/60"
                      />
                    )}
                  </div>
                </div>
              )}

              <label className="flex items-start gap-2 rounded-[10px] border border-[var(--status-error)]/30 bg-[var(--status-error-soft)] p-3 text-xs text-[var(--status-error)]">
                <input type="checkbox" checked={redactConfirmed} onChange={(e) => setRedactConfirmed(e.target.checked)} className="mt-0.5 h-4 w-4 accent-[var(--status-error)]" />
                <span>I understand targeted pages will be permanently rasterized with underlying text/OCR/objects erased and metadata stripped on the exported copy.</span>
              </label>

              <button type="button" disabled={busy || redactBoxes.length === 0 || !redactConfirmed} onClick={() => void runWithJob(cap, ["pdf"], async () => {
                const { name, bytes } = await readSingleBytes();
                const res = await redactPdfPagesTruly(bytes, redactBoxes, (c, t) => setProgressText(`Redacting page ${c}/${t}…`));
                const title = `${name.replace(/\.pdf$/i, "")} (Redacted)`;
                await onSaveGeneratedPdf(title, res.bytes, "Dockyard True Redaction");
                downloadBlob(bytesToBlob(res.bytes, "application/pdf"), `${title}.pdf`);
                setResultMsg(
                  `Redacted page(s) ${res.redactedPages.join(", ")}. Post-redaction text check: ${
                    res.verifiedZeroTextOnRedactedPages ? "VERIFIED zero extractable text remaining." : "WARNING — inspect output manually."
                  }`
                );
                return { outputName: `${title}.pdf`, outputBytes: res.bytes.byteLength, validationSummary: res.verifiedZeroTextOnRedactedPages ? "Zero text verified" : "Manual review advised" };
              })} className="btn-primary btn-press">Apply Irreversible Redaction</button>
            </div>
          )}

          {/* ── Optimization & Repair ── */}
          {cap.actionId === "compress" && (
            <div className="space-y-3">
              <div className="grid gap-3 sm:grid-cols-2">
                <label className="block text-xs text-[var(--text-body)]">JPEG Quality ({Math.round(compQuality * 100)}%)<input type="range" min={0.25} max={0.9} step={0.05} value={compQuality} onChange={(e) => setCompQuality(Number(e.target.value))} className="mt-1 w-full accent-[var(--primary)]" /></label>
                <label className="block text-xs text-[var(--text-body)]">Render Scale ({compScale.toFixed(2)}×)<input type="range" min={0.75} max={2} step={0.05} value={compScale} onChange={(e) => setCompScale(Number(e.target.value))} className="mt-1 w-full accent-[var(--primary)]" /></label>
              </div>
              <label className="flex items-center gap-2 text-xs text-[var(--text-body)]"><input type="checkbox" checked={compGray} onChange={(e) => setCompGray(e.target.checked)} className="h-4 w-4 accent-[var(--primary)]" />Convert to grayscale</label>
              <button type="button" disabled={busy} onClick={() => void runWithJob(cap, ["pdf"], async () => {
                const { name, bytes } = await readSingleBytes();
                const res = await compressPdf(bytes, { scale: compScale, jpegQuality: compQuality, grayscale: compGray }, (c, t) => setProgressText(`Compressing page ${c}/${t}…`));
                if (res.keptOriginal) {
                  setResultMsg(`Output was not smaller than original (${formatBytes(res.originalBytes)}). Kept original bytes.`);
                  return { validationSummary: "Kept original (already optimal)" };
                }
                const title = `${name.replace(/\.pdf$/i, "")} (Compressed)`;
                await onSaveGeneratedPdf(title, res.bytes, "Dockyard Compress");
                downloadBlob(bytesToBlob(res.bytes, "application/pdf"), `${title}.pdf`);
                setResultMsg(`Compressed ${formatBytes(res.originalBytes)} → ${formatBytes(res.compressedBytes)} (-${res.savedPercent}%).`);
                return { outputName: `${title}.pdf`, outputBytes: res.compressedBytes, validationSummary: `Saved ${res.savedPercent}%` };
              })} className="btn-primary btn-press">Compress PDF</button>
            </div>
          )}

          {cap.actionId === "removeBlankPages" && (
            <div className="space-y-3">
              <label className="block max-w-xs text-xs text-[var(--text-body)]">
                Blank sensitivity threshold ({(blankThreshold * 100).toFixed(2)}% dark pixels)
                <input type="range" min={0.0005} max={0.02} step={0.0005} value={blankThreshold} onChange={(e) => setBlankThreshold(Number(e.target.value))} className="mt-1 w-full accent-[var(--primary)]" />
              </label>
              <button type="button" disabled={busy} onClick={() => void runWithJob(cap, ["pdf"], async () => {
                const { name, bytes } = await readSingleBytes();
                const res = await detectAndRemoveBlankPages(bytes, blankThreshold, true);
                if (res.blankPages.length === 0) {
                  setResultMsg(`No blank pages detected (${res.keptPages} pages checked).`);
                  return { validationSummary: "0 blank pages" };
                }
                const title = `${name.replace(/\.pdf$/i, "")} (No Blank Pages)`;
                await onSaveGeneratedPdf(title, res.bytes, "Dockyard Blank Remover");
                downloadBlob(bytesToBlob(res.bytes, "application/pdf"), `${title}.pdf`);
                setResultMsg(`Removed blank page(s): ${res.blankPages.join(", ")}. Kept ${res.keptPages} page(s).`);
                return { outputName: `${title}.pdf`, outputBytes: res.bytes.byteLength };
              })} className="btn-primary btn-press">Detect &amp; Remove Blank Pages</button>
            </div>
          )}

          {cap.actionId === "repair" && (
            <button type="button" disabled={busy} onClick={() => void runWithJob(cap, ["pdf"], async () => {
              const { name, bytes } = await readSingleBytes();
              const res = await repairRebuildPdf(bytes);
              const title = `${name.replace(/\.pdf$/i, "")} (Rebuilt)`;
              await onSaveGeneratedPdf(title, res.bytes, "Dockyard Repair");
              downloadBlob(bytesToBlob(res.bytes, "application/pdf"), `${title}.pdf`);
              setResultMsg(`Recovered ${res.recoveredPages} page(s), skipped ${res.skippedPages}. ${res.warnings.join(" ")}`);
              return { outputName: `${title}.pdf`, outputBytes: res.bytes.byteLength, warnings: res.warnings };
            })} className="btn-primary btn-press">Repair &amp; Rebuild PDF</button>
          )}

          {cap.actionId === "validate" && (
            <div className="space-y-3">
              <button type="button" disabled={busy} onClick={() => void runWithJob(cap, ["pdf"], async () => {
                const { bytes } = await readSingleBytes();
                const v = await validatePdfStructure(bytes);
                setValidationResult(v);
                setResultMsg(v.valid ? `Valid PDF v${v.headerVersion} (${v.pageCount} pages, ${v.firstPageSize}).` : `Invalid PDF: ${v.errors.join(" ")}`);
                return { validationSummary: v.valid ? `Valid v${v.headerVersion}` : "Invalid" };
              })} className="btn-primary btn-press">Validate Structure</button>
              {validationResult && (
                <pre className="font-mono-tabular overflow-x-auto rounded-[10px] border border-[var(--border-hairline)] bg-[var(--bg-sunken)] p-4 text-xs text-[var(--text-ink)]">
                  {JSON.stringify(validationResult, null, 2)}
                </pre>
              )}
            </div>
          )}

          {cap.actionId === "invertColors" && (
            <button type="button" disabled={busy} onClick={() => void runWithJob(cap, ["pdf"], async () => {
              const { name, bytes } = await readSingleBytes();
              const out = await invertPdfColors(bytes, (c, t) => setProgressText(`Inverting page ${c}/${t}…`));
              const title = `${name.replace(/\.pdf$/i, "")} (Inverted)`;
              await onSaveGeneratedPdf(title, out, "Dockyard Invert Colors");
              downloadBlob(bytesToBlob(out, "application/pdf"), `${title}.pdf`);
              setResultMsg(`Created night-inverted reading copy (${formatBytes(out.byteLength)}).`);
              return { outputName: `${title}.pdf`, outputBytes: out.byteLength };
            })} className="btn-primary btn-press">Create Inverted Night Copy</button>
          )}

          {/* ── Structure, Metadata, Attachments, Accessibility, Compare ── */}
          {cap.actionId === "inspectStructure" && (
            <div className="space-y-3">
              <button type="button" disabled={busy} onClick={() => void runWithJob(cap, ["pdf"], async () => {
                const { bytes } = await readSingleBytes();
                const report = await inspectPdfFullStructure(bytes);
                setFullInspection(report);
                setResultMsg(`Inspected ${report.validation.pageCount} page(s), ${report.bookmarks.length} bookmark(s), ${report.attachments.length} attachment(s).`);
              })} className="btn-primary btn-press">Inspect Complete Structure</button>
              {fullInspection && (
                <div className="space-y-4 rounded-[10px] border border-[var(--border-hairline)] p-4 text-xs">
                  <div className="grid gap-3 sm:grid-cols-4">
                    <div><div className="text-[var(--text-muted)]">PDF Version</div><div className="font-mono-tabular font-semibold text-[var(--text-ink)]">v{fullInspection.validation.headerVersion}</div></div>
                    <div><div className="text-[var(--text-muted)]">Pages</div><div className="font-mono-tabular font-semibold text-[var(--text-ink)]">{fullInspection.validation.pageCount}</div></div>
                    <div><div className="text-[var(--text-muted)]">Bookmarks</div><div className="font-mono-tabular font-semibold text-[var(--text-ink)]">{fullInspection.bookmarks.length}</div></div>
                    <div><div className="text-[var(--text-muted)]">External Links</div><div className="font-mono-tabular font-semibold text-[var(--text-ink)]">{fullInspection.externalLinkCount}</div></div>
                  </div>
                  {fullInspection.bookmarks.length > 0 && (
                    <div>
                      <div className="mb-1 font-semibold text-[var(--text-ink)]">Outline / Bookmarks</div>
                      <ul className="space-y-0.5 text-[var(--text-body)]">
                        {fullInspection.bookmarks.slice(0, 40).map((b, i) => (
                          <li key={i} style={{ paddingLeft: `${b.depth * 14}px` }}>• {b.title} {b.pageIndex >= 0 ? `(p.${b.pageIndex + 1})` : ""}</li>
                        ))}
                      </ul>
                    </div>
                  )}
                  <pre className="font-mono-tabular max-h-64 overflow-auto rounded bg-[var(--bg-sunken)] p-3 text-[11px]">{JSON.stringify(fullInspection, null, 2)}</pre>
                </div>
              )}
            </div>
          )}

          {cap.actionId === "metadata" && (
            <div className="space-y-3">
              <div className="flex flex-wrap gap-2">
                <button type="button" onClick={() => void runWithJob(cap, ["pdf"], async () => {
                  const { bytes } = await readSingleBytes();
                  setMetaInfo(await readPdfMetadata(bytes));
                })} className="btn-secondary">Read Metadata</button>
                <button type="button" onClick={() => void runWithJob(cap, ["pdf"], async () => {
                  const { name, bytes } = await readSingleBytes();
                  const out = await stripPdfMetadata(bytes);
                  const title = `${name.replace(/\.pdf$/i, "")} (No Metadata)`;
                  await onSaveGeneratedPdf(title, out, "Dockyard Metadata");
                  downloadBlob(bytesToBlob(out, "application/pdf"), `${title}.pdf`);
                  setMetaInfo(await readPdfMetadata(out));
                  setResultMsg("All standard Info metadata fields stripped.");
                  return { outputName: `${title}.pdf`, outputBytes: out.byteLength };
                })} className="btn-secondary text-[var(--status-error)]">Strip All Metadata</button>
              </div>
              {metaInfo && (
                <div className="space-y-3">
                  <div className="grid gap-2.5 sm:grid-cols-2">
                    {(["title", "author", "subject", "keywords", "creator", "producer"] as const).map((k) => (
                      <label key={k} className="block text-xs capitalize text-[var(--text-body)]">{k}<input value={metaInfo[k]} onChange={(e) => setMetaInfo((m) => (m ? { ...m, [k]: e.target.value } : m))} className="sw-input mt-1 w-full rounded-[10px] border border-[var(--border-hairline)] bg-[var(--bg-card)] px-3 py-1.5 text-[var(--text-ink)]" /></label>
                    ))}
                  </div>
                  <button type="button" disabled={busy} onClick={() => void runWithJob(cap, ["pdf"], async () => {
                    const { name, bytes } = await readSingleBytes();
                    const out = await updatePdfMetadata(bytes, metaInfo);
                    const title = `${name.replace(/\.pdf$/i, "")} (Metadata Updated)`;
                    await onSaveGeneratedPdf(title, out, "Dockyard Metadata");
                    downloadBlob(bytesToBlob(out, "application/pdf"), `${title}.pdf`);
                    setResultMsg("Updated metadata saved to new copy.");
                    return { outputName: `${title}.pdf`, outputBytes: out.byteLength };
                  })} className="btn-primary btn-press">Save Updated Metadata</button>
                </div>
              )}
            </div>
          )}

          {cap.actionId === "addAttachment" && (
            <div className="space-y-3">
              <input type="file" onChange={(e) => setSecondaryFile(e.target.files?.[0] ?? null)} className="block w-full text-xs text-[var(--text-muted)]" />
              <input value={attachDesc} onChange={(e) => setAttachDesc(e.target.value)} placeholder="Attachment description" className="sw-input w-full max-w-md rounded-[10px] border border-[var(--border-hairline)] bg-[var(--bg-card)] px-3 py-2 text-[var(--text-ink)]" />
              <button type="button" disabled={busy || !secondaryFile} onClick={() => void runWithJob(cap, ["pdf", secondaryFile?.name || "attachment"], async () => {
                const { name, bytes } = await readSingleBytes();
                const fileBytes = new Uint8Array(await secondaryFile!.arrayBuffer());
                const out = await addEmbeddedAttachment(bytes, secondaryFile!.name, fileBytes, { mimeType: secondaryFile!.type, description: attachDesc });
                const title = `${name.replace(/\.pdf$/i, "")} (With Attachment)`;
                await onSaveGeneratedPdf(title, out, "Dockyard Attachment");
                downloadBlob(bytesToBlob(out, "application/pdf"), `${title}.pdf`);
                setResultMsg(`Embedded "${secondaryFile!.name}" (${formatBytes(fileBytes.byteLength)}) inside PDF.`);
                return { outputName: `${title}.pdf`, outputBytes: out.byteLength };
              })} className="btn-primary btn-press">Embed File into PDF</button>
            </div>
          )}

          {cap.actionId === "extractAttachments" && (
            <div className="space-y-3">
              <button type="button" disabled={busy} onClick={() => void runWithJob(cap, ["pdf"], async () => {
                const { bytes } = await readSingleBytes();
                const list = await inspectEmbeddedAttachments(bytes);
                setAttachmentsList(list);
                setResultMsg(list.length ? `Found ${list.length} embedded file(s).` : "No embedded files found in this PDF.");
              })} className="btn-primary btn-press">List Embedded Attachments</button>
              {attachmentsList.length > 0 && (
                <div className="divide-y divide-[var(--border-hairline)] rounded-[10px] border border-[var(--border-hairline)]">
                  {attachmentsList.map((a, i) => (
                    <div key={i} className="flex items-center justify-between gap-3 px-4 py-3 text-xs">
                      <div className="min-w-0">
                        <div className="truncate font-semibold text-[var(--text-ink)]">{a.name}</div>
                        <div className="text-[var(--text-muted)]">{a.mimeType} · {formatBytes(a.sizeBytes)}{a.description ? ` · ${a.description}` : ""}</div>
                      </div>
                      <button type="button" onClick={() => downloadBlob(bytesToBlob(a.data, a.mimeType), sanitizeFilename(a.name))} className="btn-secondary shrink-0">
                        <Download className="h-3.5 w-3.5" />Extract
                      </button>
                    </div>
                  ))}
                </div>
              )}
            </div>
          )}

          {cap.actionId === "accessibility" && (
            <div className="space-y-3">
              <button type="button" disabled={busy} onClick={() => void runWithJob(cap, ["pdf"], async () => {
                const { bytes } = await readSingleBytes();
                const r = await analyzePdfAccessibility(bytes);
                setAccReport(r);
                setResultMsg(`Static accessibility score: ${r.scorePercent}% (${r.issues.length} issue(s)).`);
              })} className="btn-primary btn-press">Analyze Accessibility Structure</button>
              {accReport && (
                <div className="space-y-2 rounded-[10px] border border-[var(--border-hairline)] p-4 text-xs">
                  <div className="font-mono-tabular text-lg font-semibold text-[var(--text-ink)]">{accReport.scorePercent}% Baseline Structure Score</div>
                  <div className="text-[var(--text-muted)]">{accReport.note}</div>
                  {accReport.issues.length > 0 ? (
                    <ul className="list-disc pl-5 text-[var(--status-warning)]">{accReport.issues.map((x, i) => <li key={i}>{x}</li>)}</ul>
                  ) : (
                    <div className="text-[var(--status-grounded)]">All 4 baseline structural markers (/MarkInfo, /StructTreeRoot, /Lang, /Title) are present.</div>
                  )}
                </div>
              )}
            </div>
          )}

          {cap.actionId === "compare" && (
            <div className="space-y-3">
              <div className="grid gap-3 sm:grid-cols-2">
                <label className="block text-xs text-[var(--text-body)]">PDF A<select value={singleId || allPdfs[0]?.id || ""} onChange={(e) => setSingleId(e.target.value)} className="sw-input mt-1 w-full rounded-[10px] border border-[var(--border-hairline)] bg-[var(--bg-card)] px-3 py-2 text-[var(--text-ink)]">{allPdfs.map((d) => <option key={d.id} value={d.id}>{d.title}</option>)}</select></label>
                <label className="block text-xs text-[var(--text-body)]">PDF B<select value={secondId || allPdfs[1]?.id || allPdfs[0]?.id || ""} onChange={(e) => setSecondId(e.target.value)} className="sw-input mt-1 w-full rounded-[10px] border border-[var(--border-hairline)] bg-[var(--bg-card)] px-3 py-2 text-[var(--text-ink)]">{allPdfs.map((d) => <option key={d.id} value={d.id}>{d.title}</option>)}</select></label>
              </div>
              <button type="button" disabled={busy || allPdfs.length === 0} onClick={() => void runWithJob(cap, ["A.pdf", "B.pdf"], async () => {
                const a = await readSingleBytes();
                const b = await readSecondBytes();
                const res = await compareTwoPdfs(a.bytes, b.bytes);
                setCompareOut(res);
                setResultMsg(`${res.differentPages.length} differing page(s) found.`);
              })} className="btn-primary btn-press">Compare PDFs</button>
              {compareOut && (
                <pre className="font-mono-tabular rounded-[10px] border border-[var(--border-hairline)] bg-[var(--bg-sunken)] p-4 text-xs text-[var(--text-ink)]">{JSON.stringify(compareOut, null, 2)}</pre>
              )}
            </div>
          )}

          {/* Feedback Area */}
          {progressText && (
            <div role="status" className="flex items-center gap-2 rounded-[10px] border border-[var(--border-hairline)] bg-[var(--bg-sunken)] px-4 py-2.5 text-xs text-[var(--text-body)]">
              <span className="sw-spinner-ring" aria-hidden="true" />
              <span>{progressText}</span>
            </div>
          )}
          {resultMsg && (
            <div role="status" className="flex items-start gap-2 rounded-[10px] border border-[var(--status-grounded)]/30 bg-[var(--status-grounded-soft)] px-4 py-3 text-xs text-[var(--status-grounded)]">
              <CheckCircle2 className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
              <span>{resultMsg}</span>
            </div>
          )}
          {errorMsg && (
            <div role="alert" className="flex items-start gap-2 rounded-[10px] border border-[var(--status-error)]/30 bg-[var(--status-error-soft)] px-4 py-3 text-xs text-[var(--status-error)]">
              <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
              <span>{errorMsg}</span>
            </div>
          )}
          {textOutput && (
            <pre className="font-mono-tabular max-h-72 overflow-auto whitespace-pre-wrap rounded-[10px] border border-[var(--border-hairline)] bg-[var(--bg-sunken)] p-4 text-xs text-[var(--text-ink)]">
              {textOutput}
            </pre>
          )}
        </div>
      </div>
    );
  };

  if (activeCap) return renderToolRunner(activeCap);

  return (
    <div className="space-y-8">
      {/* Header */}
      <div className="flex flex-wrap items-end justify-between gap-4">
        <div className="space-y-1.5">
          <div className="flex items-center gap-2 text-xs font-medium text-[var(--text-muted)]">
            <Anchor className="h-3.5 w-3.5 text-[var(--primary)]" aria-hidden="true" />
            <span>{lang === "bn" ? "ইউনিফায়েড পিডিএফ প্ল্যাটফর্ম" : "Unified PDF Platform"}</span>
            <span aria-hidden="true">·</span>
            <span>Local-First</span>
          </div>
          <h1 className="font-display text-3xl font-semibold text-[var(--text-ink)] sm:text-4xl">
            {lang === "bn" ? "ডকইয়ার্ড" : "Dockyard"}
          </h1>
          <p className="max-w-[66ch] text-sm leading-[1.7] text-[var(--text-body)]">
            {lang === "bn"
              ? "সাতটি ওপেন-সোর্স পিডিএফ প্রকল্পের (Stirling PDF, BentoPDF, PdfCraft, PDFCraft Browser, Okular, LibreOffice, PDFsam) যাচাইকৃত ও লাইসেন্স-নিরাপদ সক্ষমতা একক কর্মশালায়।"
              : "Every audited, license-safe capability across Stirling PDF, BentoPDF, PdfCraft (Rust & Browser), Okular, LibreOffice, and PDFsam Basic — unified in one privacy-first local workspace."}
          </p>
        </div>

        <div className="flex flex-wrap gap-2">
          {(
            [
              { id: "catalog", label: lang === "bn" ? "টুল ক্যাটালগ" : "Tools" },
              { id: "jobs", label: `${lang === "bn" ? "জব ইতিহাস" : "Jobs"} (${jobs.length})` },
              { id: "licenses", label: lang === "bn" ? "লাইসেন্স ম্যাট্রিক্স" : "Licenses" },
            ] as const
          ).map((t) => (
            <button
              key={t.id}
              type="button"
              onClick={() => setTab(t.id)}
              className={`min-h-[40px] rounded-[10px] border px-4 text-xs font-medium transition-colors ${
                tab === t.id
                  ? "border-[var(--primary)] bg-[var(--primary-soft)] text-[var(--primary)]"
                  : "border-[var(--border-hairline)] bg-[var(--bg-card)] text-[var(--text-body)] hover:bg-[var(--bg-hover)]"
              }`}
            >
              {t.label}
            </button>
          ))}
        </div>
      </div>

      {/* Honest Metrics Strip */}
      <section aria-label="Dockyard registry status" className="grid grid-cols-2 gap-5 border-y border-[var(--border-hairline)] py-6 lg:grid-cols-4">
        <div>
          <div className="text-xs text-[var(--text-muted)]">Registry Capabilities</div>
          <div className="font-mono-tabular mt-1 text-2xl font-semibold text-[var(--text-ink)]">{stats.total}</div>
          <div className="text-xs text-[var(--text-muted)]">12 deduplicated categories</div>
        </div>
        <div>
          <div className="text-xs text-[var(--text-muted)]">Verified / Tested</div>
          <div className="font-mono-tabular mt-1 text-2xl font-semibold text-[var(--status-grounded)]">{stats.verified + stats.tested}</div>
          <div className="text-xs text-[var(--text-muted)]">+{stats.implemented} implemented</div>
        </div>
        <div>
          <div className="text-xs text-[var(--text-muted)]">100% Offline Ready</div>
          <div className="font-mono-tabular mt-1 text-2xl font-semibold text-[var(--text-ink)]">{stats.offlineReady}</div>
          <div className="text-xs text-[var(--text-muted)]">Zero silent uploads</div>
        </div>
        <div>
          <div className="text-xs text-[var(--text-muted)]">Optional / External</div>
          <div className="font-mono-tabular mt-1 text-2xl font-semibold text-[var(--text-muted)]">{stats.optionalOrUnavailable}</div>
          <div className="text-xs text-[var(--text-muted)]">Honest non-browser flags</div>
        </div>
      </section>

      {tab === "catalog" && (
        <div className="space-y-6">
          {/* Search & Category Filters */}
          <div className="space-y-3">
            <div className="workspace-surface flex items-center gap-2.5 rounded-[10px] px-3.5 py-2.5">
              <Search className="h-4 w-4 shrink-0 text-[var(--text-muted)]" aria-hidden="true" />
              <input
                type="search"
                value={query}
                onChange={(e) => setQuery(e.target.value)}
                placeholder={lang === "bn" ? "টুল খুঁজুন (যেমন: redact, booklet, form, OCR)…" : "Search Dockyard (e.g. redact, booklet, Bates, AcroForm, OCR, CSV)…"}
                className="sw-input w-full bg-transparent text-[var(--text-ink)] placeholder:text-[var(--text-muted)] focus:outline-none"
              />
              {query && (
                <button type="button" onClick={() => setQuery("")} aria-label="Clear search" className="text-[var(--text-muted)] hover:text-[var(--text-ink)]">
                  <X className="h-4 w-4" />
                </button>
              )}
            </div>

            <div className="flex flex-wrap gap-1.5">
              <button
                type="button"
                onClick={() => setCategoryFilter("all")}
                className={`min-h-[36px] rounded-[10px] border px-3 text-xs font-medium transition-colors ${categoryFilter === "all" ? "border-[var(--primary)] bg-[var(--primary-soft)] text-[var(--primary)]" : "border-[var(--border-hairline)] text-[var(--text-body)] hover:bg-[var(--bg-hover)]"}`}
              >
                All ({DOCKYARD_CAPABILITIES.length})
              </button>
              <button
                type="button"
                onClick={() => setCategoryFilter("favorites")}
                className={`inline-flex min-h-[36px] items-center gap-1 rounded-[10px] border px-3 text-xs font-medium transition-colors ${categoryFilter === "favorites" ? "border-[var(--primary)] bg-[var(--primary-soft)] text-[var(--primary)]" : "border-[var(--border-hairline)] text-[var(--text-body)] hover:bg-[var(--bg-hover)]"}`}
              >
                <Star className="h-3 w-3" />Pinned ({favs.length})
              </button>
              {DOCKYARD_CATEGORIES.map((c) => (
                <button
                  key={c.id}
                  type="button"
                  onClick={() => setCategoryFilter(c.id)}
                  className={`min-h-[36px] rounded-[10px] border px-3 text-xs font-medium transition-colors ${categoryFilter === c.id ? "border-[var(--primary)] bg-[var(--primary-soft)] text-[var(--primary)]" : "border-[var(--border-hairline)] text-[var(--text-body)] hover:bg-[var(--bg-hover)]"}`}
                >
                  <span className="font-mono-tabular mr-1 opacity-70">{c.index}</span>
                  {lang === "bn" ? c.labelBn : c.labelEn}
                </button>
              ))}
            </div>
          </div>

          {/* Recently Used */}
          {recentCaps.length > 0 && !query && categoryFilter === "all" && (
            <div className="flex flex-wrap items-center gap-2 text-xs">
              <span className="inline-flex items-center gap-1 text-[var(--text-muted)]">
                <Clock className="h-3.5 w-3.5" />Recent:
              </span>
              {recentCaps.map((rc) => (
                <button
                  key={rc.id}
                  type="button"
                  onClick={() => openCapability(rc)}
                  className="rounded-[10px] border border-[var(--border-hairline)] bg-[var(--bg-sunken)] px-2.5 py-1 text-[var(--text-ink)] hover:border-[var(--primary)]"
                >
                  {lang === "bn" ? rc.nameBn : rc.name}
                </button>
              ))}
            </div>
          )}

          {/* Capability Grid */}
          {filteredCaps.length === 0 ? (
            <div className="workspace-surface rounded-[14px] p-10 text-center text-sm text-[var(--text-muted)]">
              No Dockyard capabilities match “{query}”.
            </div>
          ) : (
            <div className="grid gap-4 md:grid-cols-2 lg:grid-cols-3">
              {filteredCaps.map((cap) => {
                const st = statusMeta(cap.implementationStatus);
                const isDedicated = cap.actionId.startsWith("open-");
                const isFav = favs.includes(cap.id);
                return (
                  <div
                    key={cap.id}
                    className="workspace-surface flex h-full flex-col justify-between rounded-[14px] p-5 transition-colors hover:border-[var(--border-strong)]"
                  >
                    <div>
                      <div className="flex items-start justify-between gap-2">
                        <span className="font-mono-tabular text-[11px] text-[var(--text-muted)]">{cap.id}</span>
                        <div className="flex items-center gap-1.5">
                          <span className={`rounded px-2 py-0.5 text-[11px] font-medium ${st.toneClass}`}>{st.label}</span>
                          <button
                            type="button"
                            onClick={() => toggleFav(cap.id)}
                            aria-label={isFav ? `Unpin ${cap.name}` : `Pin ${cap.name}`}
                            className="p-1 text-[var(--text-muted)] hover:text-[var(--accent-gold)]"
                          >
                            <Star className={`h-3.5 w-3.5 ${isFav ? "fill-[var(--accent-gold)] text-[var(--accent-gold)]" : ""}`} />
                          </button>
                        </div>
                      </div>
                      <h3 className="font-display mt-2.5 text-lg font-semibold leading-snug text-[var(--text-ink)]">
                        {lang === "bn" ? cap.nameBn : cap.name}
                      </h3>
                      <p className="mt-1.5 text-xs leading-[1.6] text-[var(--text-body)]">{cap.description}</p>
                    </div>

                    <div className="mt-4 flex items-center justify-between gap-2 border-t border-[var(--border-hairline)] pt-3 text-xs">
                      <span className="truncate text-[var(--text-muted)]" title={cap.processingEngine}>
                        {cap.sourceRepository}
                      </span>
                      <button
                        type="button"
                        onClick={() => openCapability(cap)}
                        className="inline-flex shrink-0 items-center gap-1 font-medium text-[var(--primary)] hover:underline"
                      >
                        <span>
                          {cap.actionId === "info-only"
                            ? "Details"
                            : isDedicated
                              ? "Open View"
                              : "Launch Tool"}
                        </span>
                        {isDedicated ? <ExternalLink className="h-3 w-3" /> : <ArrowRight className="h-3 w-3" />}
                      </button>
                    </div>
                  </div>
                );
              })}
            </div>
          )}
        </div>
      )}

      {tab === "jobs" && (
        <div className="workspace-surface rounded-[14px] p-5 space-y-4">
          <div className="flex items-center justify-between border-b border-[var(--border-hairline)] pb-3">
            <div className="flex items-center gap-2">
              <History className="h-4 w-4 text-[var(--primary)]" />
              <h2 className="font-display text-2xl font-semibold text-[var(--text-ink)]">Processing Job History</h2>
            </div>
            {jobs.length > 0 && (
              <button type="button" onClick={() => setJobs([])} className="btn-secondary text-xs">
                <Trash2 className="h-3.5 w-3.5" />Clear Log
              </button>
            )}
          </div>
          {jobs.length === 0 ? (
            <p className="py-6 text-center text-sm text-[var(--text-muted)]">No PDF operations run yet. Zero document contents or passwords are ever logged.</p>
          ) : (
            <div className="divide-y divide-[var(--border-hairline)] text-xs">
              {jobs.map((j) => (
                <div key={j.jobId} className="flex flex-wrap items-center justify-between gap-2 py-3">
                  <div className="space-y-0.5">
                    <div className="font-semibold text-[var(--text-ink)]">{j.operationName} <span className="font-mono-tabular font-normal text-[var(--text-muted)]">({j.operationId})</span></div>
                    <div className="text-[var(--text-muted)]">{j.engineId}{j.outputName ? ` → ${j.outputName}` : ""}{j.validationSummary ? ` · ${j.validationSummary}` : ""}</div>
                    {j.errorMessage && <div className="text-[var(--status-error)]">{j.errorMessage}</div>}
                  </div>
                  <div className="flex items-center gap-3 font-mono-tabular">
                    <span className={j.status === "completed" ? "text-[var(--status-grounded)]" : j.status === "failed" ? "text-[var(--status-error)]" : "text-[var(--status-warning)]"}>
                      {j.status.toUpperCase()}
                    </span>
                    {j.durationMs !== undefined && <span className="text-[var(--text-muted)]">{j.durationMs}ms</span>}
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>
      )}

      {tab === "licenses" && (
        <div className="workspace-surface overflow-x-auto rounded-[14px] p-5 space-y-4">
          <div className="flex items-center gap-2 border-b border-[var(--border-hairline)] pb-3">
            <ShieldCheck className="h-4 w-4 text-[var(--status-grounded)]" />
            <h2 className="font-display text-2xl font-semibold text-[var(--text-ink)]">Upstream Source &amp; License Gate</h2>
          </div>
          <p className="text-xs leading-[1.65] text-[var(--text-body)]">
            No AGPL-3.0 or GPL-2.0 source code has been copied into Swadhyay. Every browser operation executes via MIT, Apache-2.0, or BSD-2-Clause libraries. External binaries (LibreOffice, qpdf, PKCS#12 signing engines) are strictly separated as optional dependencies.
          </p>
          <table className="w-full min-w-[680px] text-left text-xs">
            <thead>
              <tr className="border-b border-[var(--border-hairline)] text-[var(--text-muted)]">
                <th className="py-2 pr-4 font-medium">Project</th>
                <th className="py-2 pr-4 font-medium">Baseline License</th>
                <th className="py-2 pr-4 font-medium">Integration Mode</th>
                <th className="py-2 font-medium">Notes</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-[var(--border-hairline)]">
              {UPSTREAM_LICENSE_MATRIX.map((r) => (
                <tr key={r.project}>
                  <td className="py-3 pr-4 font-semibold text-[var(--text-ink)]">{r.project}</td>
                  <td className="py-3 pr-4 text-[var(--text-body)]">{r.baselineLicense}</td>
                  <td className="py-3 pr-4 text-[var(--primary)]">{r.integrationMode}</td>
                  <td className="py-3 text-[var(--text-muted)]">{r.notes}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  );
};
