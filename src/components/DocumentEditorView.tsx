import React, { useMemo, useRef, useState } from "react";
import {
  AlignCenter,
  AlignLeft,
  AlignRight,
  Bold,
  Download,
  Italic,
  List,
  ListOrdered,
  Redo2,
  Strikethrough,
  Table,
  Underline,
  Undo2,
  Upload,
} from "lucide-react";
import type { WriterDocument } from "../types/workspace";
import { countWordsAndChars, importDocx } from "../engines/officeEngine";
import { bytesToBlob, unicodeTextToPdf } from "../engines/pdfEngine";
import { downloadBlob, sanitizeHtmlPreview } from "../engines/securityGuards";

interface DocumentEditorViewProps {
  doc: WriterDocument;
  onChangeDoc: (next: WriterDocument) => void;
  onSavePdfToLibrary: (title: string, bytes: Uint8Array, sourceLabel: string) => Promise<void>;
}

export const DocumentEditorView: React.FC<DocumentEditorViewProps> = ({
  doc,
  onChangeDoc,
  onSavePdfToLibrary,
}) => {
  const editorRef = useRef<HTMLDivElement | null>(null);
  const fileRef = useRef<HTMLInputElement | null>(null);
  const [findText, setFindText] = useState("");
  const [replaceText, setReplaceText] = useState("");
  const [status, setStatus] = useState<string | null>(null);

  const plainText = useMemo(() => {
    const tmp = doc.html.replace(/<br\s*\/?>/gi, "\n").replace(/<\/(p|div|li|h[1-6]|tr)>/gi, "\n").replace(/<[^>]+>/g, "");
    return tmp.replace(/&nbsp;/g, " ").replace(/&amp;/g, "&").replace(/&lt;/g, "<").replace(/&gt;/g, ">");
  }, [doc.html]);

  const counts = useMemo(() => countWordsAndChars(plainText), [plainText]);

  const exec = (cmd: string, value?: string) => {
    document.execCommand(cmd, false, value);
    if (editorRef.current) {
      onChangeDoc({ ...doc, html: editorRef.current.innerHTML, updatedAt: Date.now() });
    }
  };

  const handleImport = async (file: File) => {
    setStatus(null);
    const ext = file.name.split(".").pop()?.toLowerCase() ?? "";
    try {
      let html = "";
      if (ext === "docx") {
        const res = await importDocx(new Uint8Array(await file.arrayBuffer()));
        html = sanitizeHtmlPreview(res.html);
      } else if (ext === "html" || ext === "htm") {
        html = sanitizeHtmlPreview(await file.text());
      } else {
        const text = await file.text();
        html = text
          .split(/\r?\n/)
          .map((l) => `<p>${l.replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;") || "<br>"}</p>`)
          .join("");
      }
      const next = { ...doc, title: file.name.replace(/\.[^.]+$/, ""), html, updatedAt: Date.now() };
      onChangeDoc(next);
      if (editorRef.current) editorRef.current.innerHTML = html;
      setStatus(`Imported ${file.name}.`);
    } catch (e) {
      setStatus(`Import failed: ${e instanceof Error ? e.message : "Unsupported file"}`);
    }
  };

  const handleReplaceAll = () => {
    if (!findText) return;
    const escaped = findText.replace(/[.*+?^${}()|[\]\\]/g, "\\$&");
    const nextHtml = doc.html.replace(new RegExp(escaped, "g"), replaceText);
    onChangeDoc({ ...doc, html: nextHtml, updatedAt: Date.now() });
    if (editorRef.current) editorRef.current.innerHTML = nextHtml;
    setStatus(`Replaced occurrences of "${findText}".`);
  };

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-end justify-between gap-3">
        <div>
          <h1 className="font-display text-3xl font-semibold text-slate-900 dark:text-slate-100">Document Studio</h1>
          <p className="mt-1 text-xs text-slate-600 dark:text-slate-400">
            Unicode-safe rich text editor (English, বাংলা, সংস্কৃতम्, RTL Arabic). Supports TXT/MD/HTML/DOCX import and TXT/MD/HTML/PDF export.
          </p>
        </div>
        <div className="flex flex-wrap gap-2">
          <button type="button" onClick={() => fileRef.current?.click()} className="btn-press flex items-center gap-1.5 rounded-lg border border-slate-300 px-3 py-1.5 text-xs font-medium dark:border-slate-700">
            <Upload className="h-3.5 w-3.5" /> Import
          </button>
          <input ref={fileRef} type="file" accept=".txt,.md,.html,.htm,.docx" className="hidden" onChange={(e) => e.target.files?.[0] && void handleImport(e.target.files[0])} />
          <button type="button" onClick={() => downloadBlob(new Blob([plainText], { type: "text/plain;charset=utf-8" }), `${doc.title || "document"}.txt`)} className="rounded-lg border border-slate-300 px-3 py-1.5 text-xs dark:border-slate-700">TXT</button>
          <button type="button" onClick={() => downloadBlob(new Blob([`<!doctype html><html><head><meta charset="utf-8"><title>${doc.title}</title></head><body dir="${doc.rtl ? "rtl" : "ltr"}">${sanitizeHtmlPreview(doc.html)}</body></html>`], { type: "text/html;charset=utf-8" }), `${doc.title || "document"}.html`)} className="rounded-lg border border-slate-300 px-3 py-1.5 text-xs dark:border-slate-700">HTML</button>
          <button
            type="button"
            onClick={async () => {
              const bytes = await unicodeTextToPdf(doc.title, plainText);
              await onSavePdfToLibrary(doc.title || "Document", bytes, "Document Studio");
              downloadBlob(bytesToBlob(bytes, "application/pdf"), `${doc.title || "document"}.pdf`);
              setStatus("Exported Unicode-safe PDF to library and downloaded.");
            }}
            className="btn-press flex items-center gap-1.5 rounded-lg bg-[#0A84FF] px-3 py-1.5 text-xs font-medium text-white"
          >
            <Download className="h-3.5 w-3.5" /> Export PDF
          </button>
        </div>
      </div>

      {/* Document Meta + Toolbar */}
      <div className="workspace-surface space-y-2 rounded-xl p-3">
        <div className="flex flex-wrap items-center gap-2">
          <input
            value={doc.title}
            onChange={(e) => onChangeDoc({ ...doc, title: e.target.value, updatedAt: Date.now() })}
            placeholder="Document title"
            className="min-w-[200px] flex-1 rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-sm font-medium text-slate-900 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-100"
          />
          <select
            value={doc.fontFamily}
            onChange={(e) => onChangeDoc({ ...doc, fontFamily: e.target.value })}
            aria-label="Font family"
            className="rounded-lg border border-slate-200 bg-white px-2.5 py-1.5 text-xs text-slate-900 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-100"
          >
            <option value="Lora, 'Hind Siliguri', serif">Lora / Hind Siliguri</option>
            <option value="'Cormorant Garamond', 'Hind Siliguri', serif">Cormorant Garamond</option>
            <option value="'IBM Plex Mono', monospace">IBM Plex Mono</option>
          </select>
          <button
            type="button"
            onClick={() => onChangeDoc({ ...doc, rtl: !doc.rtl })}
            className={`rounded-lg border px-2.5 py-1.5 text-xs ${doc.rtl ? "border-[#0A84FF] bg-sky-50 text-[#0A84FF] dark:bg-sky-950/40" : "border-slate-200 dark:border-slate-700"}`}
          >
            {doc.rtl ? "RTL" : "LTR"}
          </button>
        </div>

        <div className="flex flex-wrap items-center gap-1 border-t border-slate-200 pt-2 dark:border-slate-800">
          <button type="button" onClick={() => exec("undo")} aria-label="Undo" className="rounded p-1.5 hover:bg-slate-100 dark:hover:bg-slate-800"><Undo2 className="h-3.5 w-3.5" /></button>
          <button type="button" onClick={() => exec("redo")} aria-label="Redo" className="rounded p-1.5 hover:bg-slate-100 dark:hover:bg-slate-800"><Redo2 className="h-3.5 w-3.5" /></button>
          <button type="button" onClick={() => exec("bold")} aria-label="Bold" className="rounded p-1.5 hover:bg-slate-100 dark:hover:bg-slate-800"><Bold className="h-3.5 w-3.5" /></button>
          <button type="button" onClick={() => exec("italic")} aria-label="Italic" className="rounded p-1.5 hover:bg-slate-100 dark:hover:bg-slate-800"><Italic className="h-3.5 w-3.5" /></button>
          <button type="button" onClick={() => exec("underline")} aria-label="Underline" className="rounded p-1.5 hover:bg-slate-100 dark:hover:bg-slate-800"><Underline className="h-3.5 w-3.5" /></button>
          <button type="button" onClick={() => exec("strikeThrough")} aria-label="Strikethrough" className="rounded p-1.5 hover:bg-slate-100 dark:hover:bg-slate-800"><Strikethrough className="h-3.5 w-3.5" /></button>
          <button type="button" onClick={() => exec("formatBlock", "H2")} className="rounded px-2 py-1 text-xs font-semibold hover:bg-slate-100 dark:hover:bg-slate-800">H2</button>
          <button type="button" onClick={() => exec("formatBlock", "P")} className="rounded px-2 py-1 text-xs hover:bg-slate-100 dark:hover:bg-slate-800">P</button>
          <button type="button" onClick={() => exec("justifyLeft")} aria-label="Align left" className="rounded p-1.5 hover:bg-slate-100 dark:hover:bg-slate-800"><AlignLeft className="h-3.5 w-3.5" /></button>
          <button type="button" onClick={() => exec("justifyCenter")} aria-label="Align center" className="rounded p-1.5 hover:bg-slate-100 dark:hover:bg-slate-800"><AlignCenter className="h-3.5 w-3.5" /></button>
          <button type="button" onClick={() => exec("justifyRight")} aria-label="Align right" className="rounded p-1.5 hover:bg-slate-100 dark:hover:bg-slate-800"><AlignRight className="h-3.5 w-3.5" /></button>
          <button type="button" onClick={() => exec("insertUnorderedList")} aria-label="Bullet list" className="rounded p-1.5 hover:bg-slate-100 dark:hover:bg-slate-800"><List className="h-3.5 w-3.5" /></button>
          <button type="button" onClick={() => exec("insertOrderedList")} aria-label="Numbered list" className="rounded p-1.5 hover:bg-slate-100 dark:hover:bg-slate-800"><ListOrdered className="h-3.5 w-3.5" /></button>
          <button type="button" onClick={() => exec("insertHTML", '<table border="1" style="border-collapse:collapse;width:100%;margin:8px 0"><tr><td style="padding:6px">Col 1</td><td style="padding:6px">Col 2</td></tr><tr><td style="padding:6px">Value 1</td><td style="padding:6px">Value 2</td></tr></table>')} aria-label="Insert table" className="rounded p-1.5 hover:bg-slate-100 dark:hover:bg-slate-800"><Table className="h-3.5 w-3.5" /></button>
          <input type="color" aria-label="Text color" onChange={(e) => exec("foreColor", e.target.value)} className="h-6 w-6 cursor-pointer rounded border border-slate-300 bg-transparent p-0.5 dark:border-slate-700" />
          <div className="ml-auto flex items-center gap-1.5">
            <input value={findText} onChange={(e) => setFindText(e.target.value)} placeholder="Find" className="w-24 rounded border border-slate-200 bg-white px-2 py-1 text-xs text-slate-900 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-100" />
            <input value={replaceText} onChange={(e) => setReplaceText(e.target.value)} placeholder="Replace" className="w-24 rounded border border-slate-200 bg-white px-2 py-1 text-xs text-slate-900 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-100" />
            <button type="button" onClick={handleReplaceAll} className="rounded border border-slate-300 px-2 py-1 text-xs dark:border-slate-700">Replace</button>
          </div>
        </div>
      </div>

      {/* Editable Page Canvas */}
      <div className="flex justify-center rounded-2xl border border-slate-200 bg-slate-100 p-4 dark:border-slate-800 dark:bg-[#0D1117] sm:p-8">
        <div
          ref={editorRef}
          contentEditable
          suppressContentEditableWarning
          dir={doc.rtl ? "rtl" : "ltr"}
          onInput={(e) => onChangeDoc({ ...doc, html: e.currentTarget.innerHTML, updatedAt: Date.now() })}
          dangerouslySetInnerHTML={{ __html: sanitizeHtmlPreview(doc.html) }}
          className="min-h-[54vh] w-full max-w-[820px] rounded-xl border border-slate-200 bg-white p-8 text-[15px] leading-relaxed text-slate-900 shadow-sm focus:outline-none dark:border-slate-700 dark:bg-slate-900 dark:text-slate-100"
          style={{ fontFamily: doc.fontFamily }}
        />
      </div>

      <div className="flex flex-wrap items-center justify-between gap-2 text-xs text-slate-500 dark:text-slate-400">
        <span className="font-mono-tabular">
          {counts.words.toLocaleString()} words · {counts.chars.toLocaleString()} characters · {counts.charsNoSpaces.toLocaleString()} without spaces
        </span>
        {status && <span className="text-[#0A84FF]">{status}</span>}
      </div>
    </div>
  );
};
