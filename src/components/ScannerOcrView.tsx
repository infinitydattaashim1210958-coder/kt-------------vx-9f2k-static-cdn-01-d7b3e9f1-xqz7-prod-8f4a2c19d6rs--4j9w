import React, { useRef, useState } from "react";
import { Camera, Download, FileText, NotebookPen, RotateCw, ScanText, Trash2, Upload } from "lucide-react";
import { processImageBlob } from "../engines/imageEngine";
import { OCR_LANGUAGES, runClientOcr } from "../engines/ocrEngine";
import { bytesToBlob, imagesToPdf, unicodeTextToPdf } from "../engines/pdfEngine";
import { downloadBlob } from "../engines/securityGuards";

interface ScanPage {
  id: string;
  name: string;
  dataUrl: string;
  blob: Blob;
}

interface ScannerOcrViewProps {
  onSavePdfToLibrary: (title: string, bytes: Uint8Array, sourceLabel: string) => Promise<void>;
  onSendToNotes: (title: string, body: string) => void;
}

export const ScannerOcrView: React.FC<ScannerOcrViewProps> = ({
  onSavePdfToLibrary,
  onSendToNotes,
}) => {
  const fileRef = useRef<HTMLInputElement | null>(null);
  const videoRef = useRef<HTMLVideoElement | null>(null);
  const streamRef = useRef<MediaStream | null>(null);

  const [pages, setPages] = useState<ScanPage[]>([]);
  const [cameraActive, setCameraActive] = useState(false);
  const [filterGray, setFilterGray] = useState(false);
  const [filterBw, setFilterBw] = useState(false);
  const [brightness, setBrightness] = useState(0);
  const [contrast, setContrast] = useState(15);

  // OCR state
  const [lang, setLang] = useState("eng");
  const [ocrBusy, setOcrBusy] = useState(false);
  const [ocrProgress, setOcrProgress] = useState("");
  const [ocrResult, setOcrResult] = useState("");
  const [ocrConfidence, setOcrConfidence] = useState<number | null>(null);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);

  const startCamera = async () => {
    setErrorMsg(null);
    try {
      const stream = await navigator.mediaDevices.getUserMedia({ video: { facingMode: "environment" } });
      streamRef.current = stream;
      setCameraActive(true);
      window.setTimeout(() => {
        if (videoRef.current) videoRef.current.srcObject = stream;
      }, 50);
    } catch {
      setErrorMsg("Camera unavailable or permission denied. Upload photos instead.");
    }
  };

  const stopCamera = () => {
    streamRef.current?.getTracks().forEach((t) => t.stop());
    streamRef.current = null;
    setCameraActive(false);
  };

  const captureFrame = async () => {
    const v = videoRef.current;
    if (!v) return;
    const c = document.createElement("canvas");
    c.width = v.videoWidth || 1280;
    c.height = v.videoHeight || 720;
    const ctx = c.getContext("2d");
    if (!ctx) return;
    ctx.drawImage(v, 0, 0, c.width, c.height);
    const blob = await new Promise<Blob>((resolve, reject) =>
      c.toBlob((b) => (b ? resolve(b) : reject(new Error("Capture failed"))), "image/jpeg", 0.9)
    );
    const processed = await processImageBlob(blob, {
      grayscale: filterGray,
      blackAndWhite: filterBw,
      brightness,
      contrast,
      format: "image/jpeg",
    });
    setPages((prev) => [
      ...prev,
      { id: `scan_${Date.now()}`, name: `Scan_${prev.length + 1}.jpg`, dataUrl: processed.dataUrl, blob: processed.blob },
    ]);
  };

  const handleUploadImages = async (files: FileList) => {
    setErrorMsg(null);
    for (const f of Array.from(files)) {
      const processed = await processImageBlob(f, {
        grayscale: filterGray,
        blackAndWhite: filterBw,
        brightness,
        contrast,
        format: "image/jpeg",
      });
      setPages((prev) => [
        ...prev,
        { id: `scan_${Date.now()}_${Math.random().toString(36).slice(2, 6)}`, name: f.name, dataUrl: processed.dataUrl, blob: processed.blob },
      ]);
    }
  };

  const rotatePage = async (id: string) => {
    const target = pages.find((p) => p.id === id);
    if (!target) return;
    const next = await processImageBlob(target.blob, { rotateDeg: 90, format: "image/jpeg" });
    setPages((prev) => prev.map((p) => (p.id === id ? { ...p, blob: next.blob, dataUrl: next.dataUrl } : p)));
  };

  const exportScanPdf = async () => {
    if (pages.length === 0) return;
    const items = await Promise.all(
      pages.map(async (p) => ({
        name: p.name,
        bytes: new Uint8Array(await p.blob.arrayBuffer()),
        mimeType: "image/jpeg",
      }))
    );
    const pdf = await imagesToPdf(items, { grayscale: filterGray || filterBw });
    const title = `Scanned Document (${pages.length}p)`;
    await onSavePdfToLibrary(title, pdf, "Document Scanner");
    downloadBlob(bytesToBlob(pdf, "application/pdf"), `${title}.pdf`);
  };

  const runOcrOnPages = async () => {
    if (pages.length === 0) return;
    setOcrBusy(true);
    setErrorMsg(null);
    setOcrResult("");
    setOcrConfidence(null);
    try {
      const texts: string[] = [];
      let sumConf = 0;
      for (let i = 0; i < pages.length; i++) {
        setOcrProgress(`Page ${i + 1}/${pages.length}: loading engine…`);
        const res = await runClientOcr(pages[i].blob, lang, (status, pct) =>
          setOcrProgress(`Page ${i + 1}/${pages.length} — ${status} (${pct}%)`)
        );
        texts.push(pages.length > 1 ? `--- Page ${i + 1} ---\n${res.text}` : res.text);
        sumConf += res.confidence;
      }
      setOcrResult(texts.join("\n\n"));
      setOcrConfidence(Math.round((sumConf / pages.length) * 10) / 10);
      setOcrProgress("Done.");
    } catch (e) {
      setErrorMsg(`OCR failed: ${e instanceof Error ? e.message : "Could not load OCR language model. Check internet for first-time download."}`);
      setOcrProgress("");
    } finally {
      setOcrBusy(false);
    }
  };

  return (
    <div className="space-y-5">
      <div>
        <h1 className="font-display text-3xl font-semibold text-[var(--text-ink)]">Scanner &amp; OCR</h1>
        <p className="mt-1 text-xs text-[var(--text-body)]">
          Capture or upload document pages, enhance contrast/B&amp;W, export multi-page PDFs, or run client-side WASM OCR via <code className="font-mono-tabular">tesseract.js</code> (Apache-2.0). First use per language downloads the model once and caches it locally; images never leave your device.
        </p>
      </div>

      {/* Controls */}
      <div className="workspace-surface flex flex-wrap items-center gap-3 rounded-[10px] p-4 text-xs">
        <button type="button" onClick={() => (cameraActive ? stopCamera() : void startCamera())} className="btn-press flex items-center gap-1.5 rounded-lg bg-[var(--primary)] px-3.5 py-2 font-medium text-[var(--on-primary)]">
          <Camera className="h-3.5 w-3.5" /> {cameraActive ? "Stop Camera" : "Start Camera"}
        </button>
        {cameraActive && (
          <button type="button" onClick={() => void captureFrame()} className="rounded-lg bg-[var(--status-grounded)] px-3.5 py-2 font-medium text-white">
            Capture Page
          </button>
        )}
        <button type="button" onClick={() => fileRef.current?.click()} className="flex items-center gap-1.5 rounded-lg border border-[var(--border-strong)] px-3.5 py-2 font-medium">
          <Upload className="h-3.5 w-3.5" /> Upload Photos
        </button>
        <input ref={fileRef} type="file" accept="image/*" multiple className="hidden" onChange={(e) => e.target.files && void handleUploadImages(e.target.files)} />

        <label className="flex items-center gap-1.5"><input type="checkbox" checked={filterGray} onChange={(e) => setFilterGray(e.target.checked)} /> Grayscale</label>
        <label className="flex items-center gap-1.5"><input type="checkbox" checked={filterBw} onChange={(e) => setFilterBw(e.target.checked)} /> B&amp;W Scan</label>
        <label className="flex items-center gap-1.5">Bright <input type="range" min={-50} max={50} value={brightness} onChange={(e) => setBrightness(Number(e.target.value))} className="w-20 accent-[var(--primary)]" /></label>
        <label className="flex items-center gap-1.5">Contrast <input type="range" min={-30} max={70} value={contrast} onChange={(e) => setContrast(Number(e.target.value))} className="w-20 accent-[var(--primary)]" /></label>
      </div>

      {cameraActive && (
        <div className="overflow-hidden rounded-[14px] border border-[var(--border-hairline)] bg-black">
          <video ref={videoRef} autoPlay playsInline className="mx-auto max-h-80 w-full object-contain" />
        </div>
      )}

      {errorMsg && <div className="rounded-lg border border-[var(--status-error)]/30 bg-[var(--status-error-soft)] px-3 py-2 text-xs text-[var(--status-error)]">{errorMsg}</div>}

      {/* Scan Queue */}
      {pages.length > 0 && (
        <div className="space-y-3">
          <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
            {pages.map((p, i) => (
              <div key={p.id} className="workspace-surface rounded-[10px] p-2.5">
                <img src={p.dataUrl} alt={p.name} className="h-44 w-full rounded-lg bg-[var(--bg-card)] object-contain" />
                <div className="mt-2 flex items-center justify-between text-xs">
                  <span className="font-mono-tabular truncate text-[var(--text-body)]">Page {i + 1}</span>
                  <div className="flex gap-1">
                    <button type="button" onClick={() => void rotatePage(p.id)} aria-label="Rotate scan" className="rounded p-1 hover:bg-[var(--bg-hover)]"><RotateCw className="h-3.5 w-3.5" /></button>
                    <button type="button" onClick={() => setPages((prev) => prev.filter((x) => x.id !== p.id))} aria-label="Delete scan" className="rounded p-1 text-[var(--status-error)] hover:bg-[var(--status-error-soft)]"><Trash2 className="h-3.5 w-3.5" /></button>
                  </div>
                </div>
              </div>
            ))}
          </div>

          <div className="workspace-surface flex flex-wrap items-center gap-3 rounded-[10px] p-4 text-xs">
            <select value={lang} onChange={(e) => setLang(e.target.value)} aria-label="OCR Language" className="rounded-lg border border-[var(--border-hairline)] bg-[var(--bg-card)] px-3 py-2 text-[var(--text-ink)]">
              {OCR_LANGUAGES.map((l) => (
                <option key={l.code} value={l.code}>{l.label} — {l.script}</option>
              ))}
            </select>
            <button type="button" disabled={ocrBusy} onClick={() => void runOcrOnPages()} className="btn-press flex items-center gap-1.5 rounded-lg bg-[var(--status-grounded)] px-4 py-2 font-medium text-white disabled:opacity-50">
              <ScanText className="h-3.5 w-3.5" /> {ocrBusy ? "Running OCR…" : "Run OCR"}
            </button>
            <button type="button" onClick={() => void exportScanPdf()} className="btn-press flex items-center gap-1.5 rounded-lg bg-[var(--primary)] px-4 py-2 font-medium text-[var(--on-primary)]">
              <Download className="h-3.5 w-3.5" /> Export Scanned PDF
            </button>
            {ocrProgress && <span className="font-mono-tabular text-[var(--primary)]">{ocrProgress}</span>}
          </div>
        </div>
      )}

      {/* OCR Output */}
      {ocrResult && (
        <div className="workspace-surface space-y-3 rounded-[14px] p-5">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <div className="text-sm font-semibold text-[var(--text-ink)]">
              Extracted Text {ocrConfidence !== null && <span className="font-mono-tabular ml-2 text-xs font-normal text-[var(--text-muted)]">Confidence: {ocrConfidence}%</span>}
            </div>
            <div className="flex gap-2 text-xs">
              <button type="button" onClick={() => onSendToNotes("OCR Scan Note", ocrResult)} className="flex items-center gap-1 rounded-lg border border-[var(--border-strong)] px-3 py-1.5">
                <NotebookPen className="h-3.5 w-3.5" /> Save to Notes
              </button>
              <button
                type="button"
                onClick={async () => {
                  const bytes = await unicodeTextToPdf("OCR Extracted Document", ocrResult);
                  await onSavePdfToLibrary("OCR Text PDF", bytes, "OCR Export");
                  downloadBlob(bytesToBlob(bytes, "application/pdf"), "ocr_text.pdf");
                }}
                className="flex items-center gap-1 rounded-lg bg-[var(--primary)] px-3 py-1.5 font-medium text-[var(--on-primary)]"
              >
                <FileText className="h-3.5 w-3.5" /> Export Text PDF
              </button>
            </div>
          </div>
          <textarea value={ocrResult} onChange={(e) => setOcrResult(e.target.value)} rows={8} className="w-full rounded-[10px] border border-[var(--border-hairline)] bg-[var(--bg-card)] p-3 text-xs leading-relaxed text-[var(--text-ink)]" />
        </div>
      )}
    </div>
  );
};
