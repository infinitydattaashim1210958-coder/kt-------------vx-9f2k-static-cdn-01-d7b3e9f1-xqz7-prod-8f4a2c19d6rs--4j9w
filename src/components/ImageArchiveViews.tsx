import React, { useState } from "react";
import { Download, FileArchive, Image as ImageIcon, ShieldAlert, ShieldCheck, Upload } from "lucide-react";
import { processImageBlob } from "../engines/imageEngine";
import { createZip, extractSafeZipEntry, inspectZip, type ZipInspectionResult } from "../engines/archiveEngine";
import { bytesToBlob, imagesToPdf } from "../engines/pdfEngine";
import { downloadBlob, formatBytes, hasZipMagicBytes } from "../engines/securityGuards";

interface ImageToolsViewProps {
  onSavePdfToLibrary: (title: string, bytes: Uint8Array, sourceLabel: string) => Promise<void>;
}

export const ImageToolsView: React.FC<ImageToolsViewProps> = ({ onSavePdfToLibrary }) => {
  const [srcFile, setSrcFile] = useState<File | null>(null);
  const [rotateDeg, setRotateDeg] = useState<0 | 90 | 180 | 270>(0);
  const [flipH, setFlipH] = useState(false);
  const [flipV, setFlipV] = useState(false);
  const [grayscale, setGrayscale] = useState(false);
  const [blackAndWhite, setBlackAndWhite] = useState(false);
  const [maxWidth, setMaxWidth] = useState(0);
  const [format, setFormat] = useState<"image/jpeg" | "image/png" | "image/webp">("image/webp");
  const [quality, setQuality] = useState(0.84);
  const [result, setResult] = useState<{ dataUrl: string; blob: Blob; width: number; height: number } | null>(null);
  const [error, setError] = useState<string | null>(null);

  const run = async () => {
    if (!srcFile) return;
    setError(null);
    try {
      const res = await processImageBlob(srcFile, {
        rotateDeg,
        flipH,
        flipV,
        grayscale,
        blackAndWhite,
        maxWidth: maxWidth > 0 ? maxWidth : undefined,
        format,
        quality,
      });
      setResult(res);
    } catch (e) {
      setError(e instanceof Error ? e.message : "Image processing failed.");
    }
  };

  const ext = format.split("/")[1];

  return (
    <div className="space-y-5">
      <div>
        <h1 className="font-display text-3xl font-semibold text-[var(--text-ink)]">Image Tools</h1>
        <p className="mt-1 text-xs text-[var(--text-body)]">
          Offline HTML5 Canvas resize, rotate, flip, grayscale/B&amp;W, format conversion (JPEG/PNG/WebP), compression with exact size comparison, and Image → PDF.
        </p>
      </div>

      <div className="workspace-surface space-y-4 rounded-[14px] p-5 text-xs">
        <input
          type="file"
          accept="image/*"
          onChange={(e) => {
            setSrcFile(e.target.files?.[0] ?? null);
            setResult(null);
          }}
          className="block w-full text-xs"
        />

        <div className="grid gap-3 sm:grid-cols-3">
          <label className="block">
            Rotate
            <select value={rotateDeg} onChange={(e) => setRotateDeg(Number(e.target.value) as typeof rotateDeg)} className="mt-1 w-full rounded-lg border border-[var(--border-hairline)] bg-[var(--bg-card)] px-2.5 py-1.5 text-[var(--text-ink)]">
              <option value={0}>0°</option>
              <option value={90}>90°</option>
              <option value={180}>180°</option>
              <option value={270}>270°</option>
            </select>
          </label>
          <label className="block">
            Output Format
            <select value={format} onChange={(e) => setFormat(e.target.value as typeof format)} className="mt-1 w-full rounded-lg border border-[var(--border-hairline)] bg-[var(--bg-card)] px-2.5 py-1.5 text-[var(--text-ink)]">
              <option value="image/webp">WebP</option>
              <option value="image/jpeg">JPEG</option>
              <option value="image/png">PNG (Lossless)</option>
            </select>
          </label>
          <label className="block">
            Max Width px (0 = original)
            <input type="number" min={0} max={8000} value={maxWidth} onChange={(e) => setMaxWidth(Math.max(0, Number(e.target.value)))} className="font-mono-tabular mt-1 w-full rounded-lg border border-[var(--border-hairline)] bg-[var(--bg-card)] px-2.5 py-1.5 text-[var(--text-ink)]" />
          </label>
        </div>

        <div className="flex flex-wrap items-center gap-4">
          <label className="flex items-center gap-1.5"><input type="checkbox" checked={flipH} onChange={(e) => setFlipH(e.target.checked)} /> Flip H</label>
          <label className="flex items-center gap-1.5"><input type="checkbox" checked={flipV} onChange={(e) => setFlipV(e.target.checked)} /> Flip V</label>
          <label className="flex items-center gap-1.5"><input type="checkbox" checked={grayscale} onChange={(e) => setGrayscale(e.target.checked)} /> Grayscale</label>
          <label className="flex items-center gap-1.5"><input type="checkbox" checked={blackAndWhite} onChange={(e) => setBlackAndWhite(e.target.checked)} /> B&amp;W Scan</label>
          <label className="flex items-center gap-2">Quality {Math.round(quality * 100)}% <input type="range" min={0.15} max={1} step={0.05} value={quality} onChange={(e) => setQuality(Number(e.target.value))} className="w-24 accent-[var(--primary)]" /></label>
        </div>

        <button type="button" disabled={!srcFile} onClick={() => void run()} className="btn-press flex items-center gap-1.5 rounded-lg bg-[var(--primary)] px-4 py-2 font-medium text-[var(--on-primary)] disabled:opacity-50">
          <ImageIcon className="h-3.5 w-3.5" /> Process Image
        </button>

        {error && <div className="text-[var(--status-error)]">{error}</div>}
      </div>

      {result && srcFile && (
        <div className="workspace-surface space-y-3 rounded-[14px] p-5">
          <div className="flex flex-wrap items-center justify-between gap-2 text-xs">
            <span className="font-mono-tabular text-[var(--text-body)]">
              {formatBytes(srcFile.size)} → {formatBytes(result.blob.size)} · {result.width}×{result.height}px
            </span>
            <div className="flex gap-2">
              <button type="button" onClick={() => downloadBlob(result.blob, `${srcFile.name.replace(/\.[^.]+$/, "")}.${ext}`)} className="flex items-center gap-1 rounded-lg bg-[var(--primary)] px-3 py-1.5 font-medium text-[var(--on-primary)]">
                <Download className="h-3.5 w-3.5" /> Download {ext.toUpperCase()}
              </button>
              <button
                type="button"
                onClick={async () => {
                  const pdf = await imagesToPdf([{ name: srcFile.name, bytes: new Uint8Array(await result.blob.arrayBuffer()), mimeType: result.blob.type }]);
                  await onSavePdfToLibrary(srcFile.name.replace(/\.[^.]+$/, ""), pdf, "Image to PDF");
                  downloadBlob(bytesToBlob(pdf, "application/pdf"), `${srcFile.name.replace(/\.[^.]+$/, "")}.pdf`);
                }}
                className="rounded-lg border border-[var(--border-strong)] px-3 py-1.5"
              >
                Save as PDF
              </button>
            </div>
          </div>
          <img src={result.dataUrl} alt="Processed preview" className="mx-auto max-h-96 rounded-lg border border-[var(--border-hairline)] bg-[var(--bg-card)] object-contain" />
        </div>
      )}
    </div>
  );
};

export const ArchiveToolsView: React.FC = () => {
  const [packFiles, setPackFiles] = useState<File[]>([]);
  const [zipBytes, setZipBytes] = useState<Uint8Array | null>(null);
  const [zipName, setZipName] = useState("");
  const [report, setReport] = useState<ZipInspectionResult | null>(null);
  const [status, setStatus] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  const handleCreateZip = async () => {
    if (packFiles.length === 0) return;
    setError(null);
    const items = await Promise.all(
      packFiles.map(async (f) => ({ name: f.name, data: new Uint8Array(await f.arrayBuffer()) }))
    );
    const out = await createZip(items);
    downloadBlob(bytesToBlob(out, "application/zip"), "swadhyay_archive.zip");
    setStatus(`Created ZIP with ${items.length} file(s) (${formatBytes(out.byteLength)}).`);
  };

  const handleInspectZip = async (file: File) => {
    setError(null);
    setStatus(null);
    setReport(null);
    const bytes = new Uint8Array(await file.arrayBuffer());
    if (!hasZipMagicBytes(bytes)) {
      setError("File does not have valid ZIP magic bytes (PK). RAR/7z are not supported without dedicated native engines.");
      return;
    }
    try {
      const res = await inspectZip(bytes);
      setZipBytes(bytes);
      setZipName(file.name);
      setReport(res);
    } catch (e) {
      setError(e instanceof Error ? e.message : "Failed to inspect archive.");
    }
  };

  const handleExtractEntry = async (entryName: string) => {
    if (!zipBytes) return;
    setError(null);
    try {
      const data = await extractSafeZipEntry(zipBytes, entryName);
      const leaf = entryName.split("/").pop() || "extracted.bin";
      downloadBlob(bytesToBlob(data, "application/octet-stream"), leaf);
      setStatus(`Safely extracted "${leaf}" (${formatBytes(data.byteLength)}).`);
    } catch (e) {
      setError(e instanceof Error ? e.message : "Blocked unsafe extraction.");
    }
  };

  return (
    <div className="space-y-5">
      <div>
        <h1 className="font-display text-3xl font-semibold text-[var(--text-ink)]">Archive Tools (ZIP)</h1>
        <p className="mt-1 text-xs text-[var(--text-body)]">
          Powered by JSZip (MIT) with active <strong>ZIP-Slip path traversal</strong> blocking and <strong>decompression bomb</strong> limits (max 500 entries, 64 MB/entry, 150 MB total). RAR/7z intentionally unadvertised.
        </p>
      </div>

      <div className="grid gap-5 lg:grid-cols-2">
        <div className="workspace-surface space-y-3 rounded-[14px] p-5 text-xs">
          <div className="flex items-center gap-2 font-display text-2xl font-semibold text-[var(--text-ink)]">
            <FileArchive className="h-5 w-5 text-[var(--primary)]" /> Create ZIP
          </div>
          <input type="file" multiple onChange={(e) => setPackFiles(Array.from(e.target.files ?? []))} className="block w-full text-xs" />
          <div className="text-[var(--text-muted)]">{packFiles.length} file(s) selected</div>
          <button type="button" disabled={packFiles.length === 0} onClick={() => void handleCreateZip()} className="btn-press rounded-lg bg-[var(--primary)] px-4 py-2 font-medium text-[var(--on-primary)] disabled:opacity-50">
            Build &amp; Download ZIP
          </button>
        </div>

        <div className="workspace-surface space-y-3 rounded-[14px] p-5 text-xs">
          <div className="flex items-center gap-2 font-display text-2xl font-semibold text-[var(--text-ink)]">
            <Upload className="h-5 w-5 text-[var(--status-grounded)]" /> Inspect &amp; Safely Extract
          </div>
          <input type="file" accept=".zip" onChange={(e) => e.target.files?.[0] && void handleInspectZip(e.target.files[0])} className="block w-full text-xs" />
          <p className="text-[var(--text-muted)]">Every entry is checked for <code className="font-mono-tabular">..</code>, absolute paths, drive letters, and suspicious compression ratios before extraction.</p>
        </div>
      </div>

      {error && <div className="rounded-lg border border-[var(--status-error)]/30 bg-[var(--status-error-soft)] px-3 py-2 text-xs text-[var(--status-error)]">{error}</div>}
      {status && <div className="rounded-lg border border-[var(--status-grounded)]/30 bg-[var(--status-grounded-soft)] px-3 py-2 text-xs text-[var(--status-grounded)]">{status}</div>}

      {report && (
        <div className="workspace-surface overflow-x-auto rounded-[14px] p-5 text-xs">
          <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
            <span className="font-semibold text-[var(--text-ink)]">{zipName} — {report.entries.length} entries</span>
            <span className="font-mono-tabular text-[var(--text-muted)]">
              {report.blockedCount > 0 ? `${report.blockedCount} BLOCKED` : "0 blocked"} · {formatBytes(report.totalCompressed)} compressed
            </span>
          </div>
          {report.warnings.length > 0 && (
            <div className="mb-3 rounded-lg border border-[var(--status-warning)]/30 bg-[var(--status-warning-soft)] p-2.5 text-[var(--status-warning)]">
              {report.warnings.join(" · ")}
            </div>
          )}
          <table className="w-full border-collapse text-left">
            <thead>
              <tr className="border-b border-[var(--border-hairline)] text-[var(--text-muted)]">
                <th className="py-2 pr-3">Entry</th>
                <th className="py-2 pr-3">Security</th>
                <th className="py-2 text-right">Action</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-[var(--border-hairline)]">
              {report.entries.map((e) => (
                <tr key={e.name}>
                  <td className="font-mono-tabular py-2 pr-3 text-[var(--text-body)]">{e.name}</td>
                  <td className="py-2 pr-3">
                    {e.safe ? (
                      <span className="inline-flex items-center gap-1 text-[var(--status-grounded)]"><ShieldCheck className="h-3.5 w-3.5" /> Safe</span>
                    ) : (
                      <span className="inline-flex items-center gap-1 text-[var(--status-error)]"><ShieldAlert className="h-3.5 w-3.5" /> Blocked: {e.warning}</span>
                    )}
                  </td>
                  <td className="py-2 text-right">
                    {!e.isDir && e.safe && (
                      <button type="button" onClick={() => void handleExtractEntry(e.name)} className="rounded border border-[var(--border-strong)] px-2 py-1 hover:bg-[var(--bg-sunken)]">
                        Extract
                      </button>
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  );
};
