import React, { useMemo, useRef, useState } from "react";
import { Download, Plus, Trash2, Upload } from "lucide-react";
import type { SpreadsheetWorkbook } from "../types/workspace";
import {
  colIndexToLetter,
  evaluateCell,
  parseCsv,
  serializeCsv,
} from "../engines/officeEngine";
import { bytesToBlob, unicodeTextToPdf } from "../engines/pdfEngine";
import { downloadBlob } from "../engines/securityGuards";

interface SpreadsheetViewProps {
  workbook: SpreadsheetWorkbook;
  onChangeWorkbook: (next: SpreadsheetWorkbook) => void;
  onSavePdfToLibrary: (title: string, bytes: Uint8Array, sourceLabel: string) => Promise<void>;
}

export const SpreadsheetView: React.FC<SpreadsheetViewProps> = ({
  workbook,
  onChangeWorkbook,
  onSavePdfToLibrary,
}) => {
  const fileRef = useRef<HTMLInputElement | null>(null);
  const [selected, setSelected] = useState("A1");
  const [status, setStatus] = useState<string | null>(null);

  const sheet = useMemo(
    () => workbook.sheets.find((s) => s.id === workbook.activeSheetId) ?? workbook.sheets[0],
    [workbook]
  );

  const updateCell = (ref: string, raw: string) => {
    const nextSheets = workbook.sheets.map((s) =>
      s.id === sheet.id
        ? { ...s, cells: raw === "" ? Object.fromEntries(Object.entries(s.cells).filter(([k]) => k !== ref)) : { ...s.cells, [ref]: raw } }
        : s
    );
    onChangeWorkbook({ ...workbook, sheets: nextSheets, updatedAt: Date.now() });
  };

  const addSheet = () => {
    const id = `sheet_${Date.now()}`;
    onChangeWorkbook({
      ...workbook,
      sheets: [...workbook.sheets, { id, name: `Sheet ${workbook.sheets.length + 1}`, rows: 16, cols: 8, cells: {} }],
      activeSheetId: id,
      updatedAt: Date.now(),
    });
  };

  const addRow = () => {
    const nextSheets = workbook.sheets.map((s) => (s.id === sheet.id ? { ...s, rows: s.rows + 1 } : s));
    onChangeWorkbook({ ...workbook, sheets: nextSheets, updatedAt: Date.now() });
  };

  const addCol = () => {
    const nextSheets = workbook.sheets.map((s) => (s.id === sheet.id ? { ...s, cols: Math.min(20, s.cols + 1) } : s));
    onChangeWorkbook({ ...workbook, sheets: nextSheets, updatedAt: Date.now() });
  };

  const exportCsv = () => {
    const rows: string[][] = [];
    for (let r = 0; r < sheet.rows; r++) {
      const line: string[] = [];
      for (let c = 0; c < sheet.cols; c++) {
        const ref = `${colIndexToLetter(c)}${r + 1}`;
        line.push(String(evaluateCell(ref, sheet.cells)));
      }
      rows.push(line);
    }
    downloadBlob(new Blob([serializeCsv(rows)], { type: "text/csv;charset=utf-8" }), `${workbook.title}_${sheet.name}.csv`);
    setStatus("Exported evaluated sheet values to CSV.");
  };

  const importCsvFile = async (file: File) => {
    const parsed = parseCsv(await file.text());
    const cells: Record<string, string> = {};
    parsed.forEach((row, r) => {
      row.forEach((val, c) => {
        if (val !== "") cells[`${colIndexToLetter(c)}${r + 1}`] = val;
      });
    });
    const nextSheets = workbook.sheets.map((s) =>
      s.id === sheet.id
        ? { ...s, rows: Math.max(16, parsed.length + 2), cols: Math.max(8, ...parsed.map((r) => r.length)), cells }
        : s
    );
    onChangeWorkbook({ ...workbook, title: file.name.replace(/\.csv$/i, ""), sheets: nextSheets, updatedAt: Date.now() });
    setStatus(`Imported ${parsed.length} rows from ${file.name}.`);
  };

  const exportPdf = async () => {
    const lines: string[] = [];
    for (let r = 0; r < sheet.rows; r++) {
      const rowVals = Array.from({ length: sheet.cols }, (_, c) => String(evaluateCell(`${colIndexToLetter(c)}${r + 1}`, sheet.cells)));
      if (rowVals.some((v) => v.trim() !== "")) {
        lines.push(rowVals.join("  |  "));
      }
    }
    const bytes = await unicodeTextToPdf(`${workbook.title} — ${sheet.name}`, lines.join("\n"));
    await onSavePdfToLibrary(`${workbook.title} (${sheet.name})`, bytes, "Spreadsheet Export");
    downloadBlob(bytesToBlob(bytes, "application/pdf"), `${workbook.title}_${sheet.name}.pdf`);
    setStatus("Exported spreadsheet PDF.");
  };

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-end justify-between gap-3">
        <div>
          <h1 className="font-display text-3xl font-semibold text-[var(--text-ink)]">Spreadsheet Studio</h1>
          <p className="mt-1 text-xs text-[var(--text-body)]">
            Zero-<code className="font-mono-tabular">eval</code> recursive-descent formula engine: SUM, AVERAGE, MIN, MAX, COUNT, COUNTA, IF, AND, OR, NOT, SUMIF, COUNTIF, VLOOKUP, CONCAT, LEFT, RIGHT, MID, LEN, ROUND, ABS, TODAY.
          </p>
        </div>
        <div className="flex flex-wrap gap-2">
          <button type="button" onClick={() => fileRef.current?.click()} className="flex items-center gap-1.5 rounded-lg border border-[var(--border-strong)] px-3 py-1.5 text-xs"><Upload className="h-3.5 w-3.5" /> Import CSV</button>
          <input ref={fileRef} type="file" accept=".csv,.tsv" className="hidden" onChange={(e) => e.target.files?.[0] && void importCsvFile(e.target.files[0])} />
          <button type="button" onClick={exportCsv} className="rounded-lg border border-[var(--border-strong)] px-3 py-1.5 text-xs">Export CSV</button>
          <button type="button" onClick={() => void exportPdf()} className="btn-press flex items-center gap-1.5 rounded-lg bg-[var(--primary)] px-3 py-1.5 text-xs font-medium text-[var(--on-primary)]"><Download className="h-3.5 w-3.5" /> PDF</button>
        </div>
      </div>

      {/* Formula Bar & Workbook Controls */}
      <div className="workspace-surface flex flex-wrap items-center gap-2 rounded-[10px] p-2.5 text-xs">
        <span className="font-mono-tabular rounded-md bg-[var(--bg-sunken)] px-2.5 py-1.5 font-semibold text-[var(--text-ink)]">{selected}</span>
        <span className="font-mono-tabular text-[var(--text-muted)]">fx</span>
        <input
          value={sheet.cells[selected] ?? ""}
          onChange={(e) => updateCell(selected, e.target.value)}
          placeholder="Enter value or formula like =SUM(B2:B5)"
          aria-label="Formula bar"
          className="font-mono-tabular min-w-[200px] flex-1 rounded-lg border border-[var(--border-hairline)] bg-[var(--bg-card)] px-3 py-1.5 text-xs text-[var(--text-ink)] focus:border-[var(--primary)] focus:outline-none"
        />
        <button type="button" onClick={addRow} className="rounded-md border border-[var(--border-hairline)] px-2.5 py-1.5">+ Row</button>
        <button type="button" onClick={addCol} className="rounded-md border border-[var(--border-hairline)] px-2.5 py-1.5">+ Col</button>
        <button type="button" onClick={() => updateCell(selected, "")} aria-label="Clear selected cell" className="rounded-md border border-[var(--border-hairline)] p-1.5 text-[var(--status-error)]"><Trash2 className="h-3.5 w-3.5" /></button>
      </div>

      {/* Grid */}
      <div className="workspace-surface overflow-auto rounded-[10px]">
        <table className="w-full border-collapse text-xs">
          <thead>
            <tr className="bg-[var(--bg-sunken)]/90 text-[var(--text-muted)]/80">
              <th className="w-10 border-b border-r border-[var(--border-hairline)] px-2 py-1.5" />
              {Array.from({ length: sheet.cols }, (_, c) => (
                <th key={c} className="font-mono-tabular min-w-[110px] border-b border-r border-[var(--border-hairline)] px-2 py-1.5 font-semibold">
                  {colIndexToLetter(c)}
                </th>
              ))}
            </tr>
          </thead>
          <tbody>
            {Array.from({ length: sheet.rows }, (_, r) => (
              <tr key={r}>
                <td className="font-mono-tabular border-b border-r border-[var(--border-hairline)] bg-[var(--bg-sunken)] px-2 py-1 text-center text-[var(--text-muted)] dark:bg-[var(--bg-card)]/60">
                  {r + 1}
                </td>
                {Array.from({ length: sheet.cols }, (_, c) => {
                  const ref = `${colIndexToLetter(c)}${r + 1}`;
                  const isSel = selected === ref;
                  const evaluated = evaluateCell(ref, sheet.cells);
                  const isErr = typeof evaluated === "string" && evaluated.startsWith("#");
                  return (
                    <td
                      key={ref}
                      onClick={() => setSelected(ref)}
                      className={`border-b border-r border-[var(--border-hairline)] p-0 ${isSel ? "ring-2 ring-inset ring-[var(--primary)]" : ""}`}
                    >
                      <input
                        value={isSel ? (sheet.cells[ref] ?? "") : String(evaluated)}
                        onFocus={() => setSelected(ref)}
                        onChange={(e) => updateCell(ref, e.target.value)}
                        aria-label={`Cell ${ref}`}
                        className={`font-mono-tabular w-full bg-transparent px-2 py-1.5 text-xs focus:outline-none ${
                          isErr
                            ? "font-semibold text-[var(--status-error)]"
                            : typeof evaluated === "number" && !isSel
                            ? "text-right text-[var(--text-ink)]"
                            : "text-[var(--text-ink)]"
                        }`}
                      />
                    </td>
                  );
                })}
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      {/* Sheet Tabs */}
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div className="flex flex-wrap items-center gap-1.5">
          {workbook.sheets.map((s) => (
            <button
              key={s.id}
              type="button"
              onClick={() => onChangeWorkbook({ ...workbook, activeSheetId: s.id })}
              className={`rounded-lg border px-3 py-1.5 text-xs font-medium ${
                s.id === sheet.id
                  ? "border-[var(--primary)] bg-[var(--primary-soft)] text-[var(--primary)]"
                  : "border-[var(--border-hairline)] text-[var(--text-muted)]"
              }`}
            >
              {s.name}
            </button>
          ))}
          <button type="button" onClick={addSheet} className="flex items-center gap-1 rounded-lg border border-dashed border-[var(--border-strong)] px-2.5 py-1.5 text-xs text-[var(--text-muted)]">
            <Plus className="h-3 w-3" /> Sheet
          </button>
        </div>
        {status && <span className="text-xs text-[var(--primary)]">{status}</span>}
      </div>
    </div>
  );
};
