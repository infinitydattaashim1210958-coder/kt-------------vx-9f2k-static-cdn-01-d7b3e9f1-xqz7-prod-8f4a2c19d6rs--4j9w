import React, { useEffect, useMemo, useState } from "react";
import {
  Archive,
  BookOpen,
  Check,
  CheckSquare,
  Download,
  FileText,
  FolderPlus,
  Globe,
  HardDrive,
  Pin,
  Plus,
  Search,
  Sparkles,
  Star,
  Trash2,
  Upload,
} from "lucide-react";
import type {
  AppLang,
  AppTheme,
  DeskNote,
  DocFormat,
  GlassPreset,
  OpenBookItem,
  TodoItem,
  WorkspaceDoc,
  WorkspaceShelf,
} from "../types/workspace";
import { createZip } from "../engines/archiveEngine";
import { bytesToBlob, unicodeTextToPdf } from "../engines/pdfEngine";
import { getDocBlob, getStorageEstimate } from "../engines/storageEngine";
import { downloadBlob, formatBytes, sanitizeFilename } from "../engines/securityGuards";
import {
  detectGlassCapabilitiesAsync,
  getGlassCapabilities,
  type GlassCapabilities,
} from "../engines/glass/GlassCapabilities";
import { LiquidGlassSwitch } from "./glass/LiquidGlass";
import { GlassLabView } from "./glass/GlassLabView";

// Raw markdown report imports (7 new governance reports + 6 original repo reports)
import auditReportMd from "../../AUDIT_REPORT.md?raw";
import architectureMd from "../../ARCHITECTURE.md?raw";
import featureMatrixMd from "../../FEATURE_IMPLEMENTATION_MATRIX.md?raw";
import licenseReportMd from "../../DEPENDENCY_LICENSE_REPORT.md?raw";
import securityReportMd from "../../SECURITY_REPORT.md?raw";
import testReportMd from "../../TEST_REPORT.md?raw";
import releaseVerifMd from "../../RELEASE_VERIFICATION.md?raw";
import parityMatrixMd from "../../MIGRATION_PARITY_MATRIX.md?raw";
import rustArchMd from "../../RUST_ARCHITECTURE.md?raw";
import dbAuditMd from "../../DATABASE_AUDIT.md?raw";
import baselineTestMd from "../../BASELINE_TEST_REPORT.md?raw";
import perfBenchMd from "../../PERFORMANCE_BENCHMARK.md?raw";
import rustMigMd from "../../RUST_MIGRATION_REPORT.md?raw";

/* ============================================================================
   1. Notes & Reading Desk View
   ============================================================================ */

interface NotesDeskViewProps {
  notes: DeskNote[];
  todos: TodoItem[];
  docs: WorkspaceDoc[];
  onChangeNotes: (next: DeskNote[]) => void;
  onChangeTodos: (next: TodoItem[]) => void;
  onSavePdfToLibrary: (title: string, bytes: Uint8Array, sourceLabel: string) => Promise<void>;
  onOpenDoc: (doc: WorkspaceDoc) => void;
}

export const NotesDeskView: React.FC<NotesDeskViewProps> = ({
  notes,
  todos,
  docs,
  onChangeNotes,
  onChangeTodos,
  onSavePdfToLibrary,
  onOpenDoc,
}) => {
  const [query, setQuery] = useState("");
  const [catFilter, setCatFilter] = useState("ALL");
  const [activeId, setActiveId] = useState<string>(notes[0]?.id ?? "");
  const [newTodoText, setNewTodoText] = useState("");
  const [newTodoList, setNewTodoList] = useState("Reading Desk");
  const [status, setStatus] = useState<string | null>(null);

  const categories = useMemo(() => {
    const s = new Set<string>(["Study", "Shloka Notes", "Meeting", "Research"]);
    for (const n of notes) if (n.category) s.add(n.category);
    return Array.from(s);
  }, [notes]);

  const filteredNotes = useMemo(() => {
    const q = query.trim().toLowerCase();
    return [...notes]
      .filter((n) => catFilter === "ALL" || n.category === catFilter)
      .filter(
        (n) =>
          !q ||
          n.title.toLowerCase().includes(q) ||
          n.body.toLowerCase().includes(q) ||
          n.tags.some((t) => t.toLowerCase().includes(q))
      )
      .sort((a, b) => Number(b.pinned) - Number(a.pinned) || b.updatedAt - a.updatedAt);
  }, [notes, query, catFilter]);

  const activeNote = notes.find((n) => n.id === activeId) ?? filteredNotes[0] ?? null;

  const createNote = () => {
    const id = `note_${Date.now()}`;
    const item: DeskNote = {
      id,
      title: "Untitled Note",
      body: "",
      category: "Study",
      tags: [],
      pinned: false,
      favorite: false,
      updatedAt: Date.now(),
    };
    onChangeNotes([item, ...notes]);
    setActiveId(id);
  };

  const updateNote = (id: string, patch: Partial<DeskNote>) => {
    onChangeNotes(notes.map((n) => (n.id === id ? { ...n, ...patch, updatedAt: Date.now() } : n)));
  };

  const deleteNote = (id: string) => {
    const next = notes.filter((n) => n.id !== id);
    onChangeNotes(next);
    if (activeId === id) setActiveId(next[0]?.id ?? "");
  };

  const exportNotePdf = async (note: DeskNote) => {
    const bytes = await unicodeTextToPdf(`${note.title}\n\n${note.body}`, note.title);
    await onSavePdfToLibrary(note.title || "Note", bytes, "Notes Desk");
    downloadBlob(bytesToBlob(bytes, "application/pdf"), `${sanitizeFilename(note.title)}.pdf`);
    setStatus(`Exported "${note.title}" to PDF and saved to library.`);
  };

  const addTodo = (e: React.FormEvent) => {
    e.preventDefault();
    const text = newTodoText.trim();
    if (!text) return;
    onChangeTodos([
      { id: `todo_${Date.now()}`, listName: newTodoList.trim() || "General", text, done: false, createdAt: Date.now() },
      ...todos,
    ]);
    setNewTodoText("");
  };

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="font-display text-3xl font-semibold text-[var(--text-ink)]">Notes &amp; Reading Desk</h1>
          <p className="mt-1 text-xs text-[var(--text-body)]">
            Local-first study notes linked to documents, plus categorized checklists. Export any note to Markdown, TXT, or Unicode PDF.
          </p>
        </div>
        <button
          type="button"
          onClick={createNote}
          className="btn-press inline-flex items-center gap-1.5 whitespace-nowrap shrink-0 rounded-lg bg-[var(--primary)] px-3.5 py-2 text-xs font-medium text-[var(--on-primary)]"
        >
          <Plus className="h-3.5 w-3.5" /> New Note
        </button>
      </div>

      {status && (
        <div className="rounded-lg border border-[var(--status-grounded)]/30 bg-[var(--status-grounded-soft)] px-3 py-2 text-xs text-[var(--status-grounded)]">
          {status}
        </div>
      )}

      <div className="grid gap-5 lg:grid-cols-12">
        {/* Left: Note List */}
        <div className="workspace-surface space-y-3 rounded-[14px] p-4 lg:col-span-4">
          <div className="relative">
            <Search className="pointer-events-none absolute left-2.5 top-2.5 h-3.5 w-3.5 text-[var(--text-muted)]" />
            <input
              value={query}
              onChange={(e) => setQuery(e.target.value)}
              placeholder="Search notes or tags..."
              className="w-full rounded-lg border border-[var(--border-hairline)] bg-[var(--bg-card)] py-2 pl-8 pr-3 text-xs text-[var(--text-ink)]"
            />
          </div>
          <div className="flex flex-wrap gap-1.5">
            {["ALL", ...categories].map((c) => (
              <button
                key={c}
                type="button"
                onClick={() => setCatFilter(c)}
                className={`whitespace-nowrap shrink-0 rounded-md px-2 py-1 text-[11px] font-medium ${
                  catFilter === c
                    ? "bg-[var(--primary)] text-[var(--on-primary)] hover:bg-[var(--primary-hover)]"
                    : "bg-[var(--bg-sunken)] text-[var(--text-muted)] hover:bg-[var(--bg-sunken)]"
                }`}
              >
                {c}
              </button>
            ))}
          </div>
          <div className="max-h-[420px] space-y-1.5 overflow-y-auto pr-1">
            {filteredNotes.length === 0 ? (
              <div className="py-8 text-center text-xs text-[var(--text-muted)]">No notes match this filter.</div>
            ) : (
              filteredNotes.map((n) => (
                <button
                  key={n.id}
                  type="button"
                  onClick={() => setActiveId(n.id)}
                  className={`w-full rounded-[10px] border p-3 text-left transition ${
                    activeNote?.id === n.id
                      ? "border-[var(--primary)]/60 bg-[var(--primary-soft)]"
                      : "border-transparent hover:bg-[var(--bg-hover)]"
                  }`}
                >
                  <div className="flex items-center justify-between gap-2">
                    <span className="truncate text-xs font-semibold text-[var(--text-ink)]">{n.title || "Untitled"}</span>
                    <span className="flex shrink-0 items-center gap-1 text-[var(--text-muted)]">
                      {n.pinned && <Pin className="h-3 w-3 text-[var(--primary)]" />}
                      {n.favorite && <Star className="h-3 w-3 fill-[var(--accent-gold)] text-[var(--accent-gold)]" />}
                    </span>
                  </div>
                  <p className="mt-1 line-clamp-2 text-[11px] text-[var(--text-muted)]">
                    {n.body || "Empty note"}
                  </p>
                  <div className="mt-1.5 flex items-center justify-between text-[10px] text-[var(--text-muted)]">
                    <span>{n.category}</span>
                    <span className="font-mono-tabular">{new Date(n.updatedAt).toLocaleDateString()}</span>
                  </div>
                </button>
              ))
            )}
          </div>
        </div>

        {/* Center/Right: Note Editor */}
        <div className="workspace-surface flex flex-col gap-3 rounded-[14px] p-5 lg:col-span-8">
          {activeNote ? (
            <>
              <div className="flex flex-wrap items-center gap-2">
                <input
                  value={activeNote.title}
                  onChange={(e) => updateNote(activeNote.id, { title: e.target.value })}
                  className="min-w-[180px] flex-1 rounded-lg border border-[var(--border-hairline)] bg-[var(--bg-card)] px-3 py-2 text-sm font-semibold text-[var(--text-ink)]"
                  placeholder="Note title"
                />
                <button
                  type="button"
                  title="Pin note"
                  onClick={() => updateNote(activeNote.id, { pinned: !activeNote.pinned })}
                  className={`rounded-lg border px-2.5 py-2 text-xs ${
                    activeNote.pinned
                      ? "border-[var(--primary)] bg-[var(--primary-soft)] text-[var(--primary)]"
                      : "border-[var(--border-hairline)] text-[var(--text-muted)]"
                  }`}
                >
                  <Pin className="h-3.5 w-3.5" />
                </button>
                <button
                  type="button"
                  title="Favorite"
                  onClick={() => updateNote(activeNote.id, { favorite: !activeNote.favorite })}
                  className={`rounded-lg border px-2.5 py-2 text-xs ${
                    activeNote.favorite
                      ? "border-[var(--accent-gold)] bg-[var(--status-warning-soft)] text-[var(--accent-gold)]"
                      : "border-[var(--border-hairline)] text-[var(--text-muted)]"
                  }`}
                >
                  <Star className={`h-3.5 w-3.5 ${activeNote.favorite ? "fill-[var(--accent-gold)]" : ""}`} />
                </button>
                <button
                  type="button"
                  title="Delete note"
                  onClick={() => deleteNote(activeNote.id)}
                  className="rounded-lg border border-[var(--border-hairline)] px-2.5 py-2 text-xs text-[var(--status-error)] hover:bg-[var(--status-error-soft)]"
                >
                  <Trash2 className="h-3.5 w-3.5" />
                </button>
              </div>

              <div className="grid gap-2 sm:grid-cols-3">
                <select
                  value={activeNote.category}
                  onChange={(e) => updateNote(activeNote.id, { category: e.target.value })}
                  className="rounded-lg border border-[var(--border-hairline)] bg-[var(--bg-card)] px-2.5 py-1.5 text-xs text-[var(--text-body)]"
                >
                  {categories.map((c) => (
                    <option key={c} value={c}>{c}</option>
                  ))}
                </select>
                <input
                  value={activeNote.tags.join(", ")}
                  onChange={(e) =>
                    updateNote(activeNote.id, {
                      tags: e.target.value.split(",").map((t) => t.trim()).filter(Boolean),
                    })
                  }
                  placeholder="Tags (comma separated)"
                  className="rounded-lg border border-[var(--border-hairline)] bg-[var(--bg-card)] px-2.5 py-1.5 text-xs text-[var(--text-body)]"
                />
                <div className="flex items-center gap-1.5">
                  <select
                    value={activeNote.docId ?? ""}
                    onChange={(e) => updateNote(activeNote.id, { docId: e.target.value || undefined })}
                    className="w-full rounded-lg border border-[var(--border-hairline)] bg-[var(--bg-card)] px-2.5 py-1.5 text-xs text-[var(--text-body)]"
                  >
                    <option value="">Link document...</option>
                    {docs.map((d) => (
                      <option key={d.id} value={d.id}>{d.title}</option>
                    ))}
                  </select>
                  {activeNote.docId && docs.find((d) => d.id === activeNote.docId) && (
                    <button
                      type="button"
                      onClick={() => {
                        const target = docs.find((d) => d.id === activeNote.docId);
                        if (target) onOpenDoc(target);
                      }}
                      className="whitespace-nowrap shrink-0 rounded-lg border border-[var(--border-hairline)] px-2 py-1.5 text-[11px] font-medium hover:bg-[var(--bg-sunken)]"
                    >
                      Open
                    </button>
                  )}
                </div>
              </div>

              <textarea
                value={activeNote.body}
                onChange={(e) => updateNote(activeNote.id, { body: e.target.value })}
                placeholder="Write study notes, Sanskrit/Bengali commentary, citations, or Markdown..."
                rows={13}
                className="w-full flex-1 resize-y rounded-[10px] border border-[var(--border-hairline)] bg-[var(--bg-card)] p-3.5 text-sm leading-relaxed text-[var(--text-ink)]"
              />

              <div className="flex flex-wrap items-center justify-between gap-2 pt-1 text-xs">
                <span className="font-mono-tabular text-[var(--text-muted)]">
                  {activeNote.body.length} chars · Updated {new Date(activeNote.updatedAt).toLocaleString()}
                </span>
                <div className="flex flex-wrap gap-2">
                  <button
                    type="button"
                    onClick={() =>
                      downloadBlob(
                        new Blob([`# ${activeNote.title}\n\n${activeNote.body}`], { type: "text/markdown" }),
                        `${sanitizeFilename(activeNote.title)}.md`
                      )
                    }
                    className="inline-flex items-center gap-1 rounded-lg border border-[var(--border-strong)] px-3 py-1.5 font-medium hover:bg-[var(--bg-sunken)]"
                  >
                    <Download className="h-3.5 w-3.5" /> .md
                  </button>
                  <button
                    type="button"
                    onClick={() =>
                      downloadBlob(
                        new Blob([`${activeNote.title}\n\n${activeNote.body}`], { type: "text/plain" }),
                        `${sanitizeFilename(activeNote.title)}.txt`
                      )
                    }
                    className="inline-flex items-center gap-1 rounded-lg border border-[var(--border-strong)] px-3 py-1.5 font-medium hover:bg-[var(--bg-sunken)]"
                  >
                    <Download className="h-3.5 w-3.5" /> .txt
                  </button>
                  <button
                    type="button"
                    onClick={() => void exportNotePdf(activeNote)}
                    className="inline-flex items-center gap-1 rounded-lg bg-[var(--primary)] px-3 py-1.5 font-medium text-[var(--on-primary)]"
                  >
                    <FileText className="h-3.5 w-3.5" /> Export PDF
                  </button>
                </div>
              </div>
            </>
          ) : (
            <div className="flex h-64 items-center justify-center text-xs text-[var(--text-muted)]">
              Select a note or click &ldquo;New Note&rdquo; to start writing.
            </div>
          )}
        </div>
      </div>

      {/* Reading Checklists */}
      <div className="workspace-surface space-y-4 rounded-[14px] p-5">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <div className="flex items-center gap-2 font-display text-2xl font-semibold text-[var(--text-ink)]">
            <CheckSquare className="h-5 w-5 text-[var(--status-grounded)]" /> Reading &amp; Study Checklists
          </div>
          <span className="font-mono-tabular text-xs text-[var(--text-muted)]">
            {todos.filter((t) => t.done).length} / {todos.length} completed
          </span>
        </div>

        <form onSubmit={addTodo} className="flex flex-wrap gap-2">
          <input
            value={newTodoList}
            onChange={(e) => setNewTodoList(e.target.value)}
            placeholder="List name"
            className="w-40 rounded-[10px] border border-[var(--border-hairline)] bg-[var(--bg-card)] px-3 py-2 text-base sm:text-xs text-[var(--text-ink)]"
          />
          <input
            value={newTodoText}
            onChange={(e) => setNewTodoText(e.target.value)}
            placeholder="Add a reading task (e.g., Finish Gita Chapter 2 notes)..."
            className="min-w-[200px] flex-1 rounded-[10px] border border-[var(--border-hairline)] bg-[var(--bg-card)] px-3 py-2 text-base sm:text-xs text-[var(--text-ink)]"
          />
          <button
            type="submit"
            className="btn-press whitespace-nowrap shrink-0 rounded-lg bg-[var(--status-grounded)] px-4 py-2 text-xs font-medium text-white"
          >
            Add Task
          </button>
        </form>

        <div className="divide-y divide-[var(--border-hairline)]">
          {todos.length === 0 ? (
            <div className="py-4 text-center text-xs text-[var(--text-muted)]">No tasks yet.</div>
          ) : (
            todos.map((item) => (
              <div key={item.id} className="flex items-center justify-between gap-3 py-2.5 text-xs">
                <button
                  type="button"
                  onClick={() =>
                    onChangeTodos(todos.map((t) => (t.id === item.id ? { ...t, done: !t.done } : t)))
                  }
                  className="flex min-w-0 flex-1 items-center gap-2.5 text-left"
                >
                  <span
                    className={`flex h-4 w-4 shrink-0 items-center justify-center rounded border ${
                      item.done
                        ? "border-[var(--status-grounded)] bg-[var(--status-grounded)] text-[#ffffff]"
                        : "border-[var(--border-strong)]"
                    }`}
                  >
                    {item.done && <Check className="h-3 w-3" />}
                  </span>
                  <span className={`truncate ${item.done ? "line-through text-[var(--text-muted)]" : "text-[var(--text-body)]"}`}>
                    {item.text}
                  </span>
                  <span className="shrink-0 text-[10px] text-[var(--text-muted)]">{item.listName}</span>
                </button>
                <button
                  type="button"
                  onClick={() => onChangeTodos(todos.filter((t) => t.id !== item.id))}
                  className="text-[var(--text-muted)] hover:text-[var(--status-error)]"
                  title="Remove task"
                >
                  <Trash2 className="h-3.5 w-3.5" />
                </button>
              </div>
            ))
          )}
        </div>
      </div>
    </div>
  );
};

/* ============================================================================
   2. File Manager & World Books (Gutendex) View
   ============================================================================ */

interface FileManagerViewProps {
  docs: WorkspaceDoc[];
  shelves: WorkspaceShelf[];
  onUploadFiles: (files: FileList) => void;
  onOpenDoc: (doc: WorkspaceDoc) => void;
  onToggleFavorite: (docId: string) => void;
  onRenameDoc: (docId: string, title: string) => void;
  onMoveDocShelf: (docId: string, shelfId: string) => void;
  onDeleteDoc: (docId: string) => void;
  onCreateShelf: (name: string) => void;
  onSaveTextBookToLibrary: (title: string, author: string, text: string, sourceLabel: string) => Promise<void>;
}

export const FileManagerView: React.FC<FileManagerViewProps> = ({
  docs,
  shelves,
  onUploadFiles,
  onOpenDoc,
  onToggleFavorite,
  onRenameDoc,
  onMoveDocShelf,
  onDeleteDoc,
  onCreateShelf,
  onSaveTextBookToLibrary,
}) => {
  const [tab, setTab] = useState<"library" | "world-books">("library");
  const [shelfFilter, setShelfFilter] = useState("ALL");
  const [formatFilter, setFormatFilter] = useState<DocFormat | "ALL">("ALL");
  const [sortBy, setSortBy] = useState<"recent" | "name" | "size">("recent");
  const [query, setQuery] = useState("");
  const [selectedIds, setSelectedIds] = useState<string[]>([]);
  const [newShelfName, setNewShelfName] = useState("");
  const [editingId, setEditingId] = useState<string | null>(null);
  const [editingTitle, setEditingTitle] = useState("");
  const [status, setStatus] = useState<string | null>(null);

  // World Books (Gutendex API)
  const [bookQuery, setBookQuery] = useState("Tagore");
  const [books, setBooks] = useState<OpenBookItem[]>([]);
  const [bookLoading, setBookLoading] = useState(false);
  const [bookError, setBookError] = useState<string | null>(null);
  const [savingBookId, setSavingBookId] = useState<number | null>(null);

  const visibleDocs = useMemo(() => {
    const q = query.trim().toLowerCase();
    return [...docs]
      .filter((d) => {
        if (shelfFilter === "FAVORITES") return d.favorite;
        if (shelfFilter === "ALL") return true;
        return d.shelfId === shelfFilter;
      })
      .filter((d) => formatFilter === "ALL" || d.format === formatFilter)
      .filter(
        (d) =>
          !q ||
          d.title.toLowerCase().includes(q) ||
          d.author.toLowerCase().includes(q) ||
          d.tags.some((t) => t.toLowerCase().includes(q))
      )
      .sort((a, b) => {
        if (sortBy === "name") return a.title.localeCompare(b.title);
        if (sortBy === "size") return b.sizeBytes - a.sizeBytes;
        return b.lastOpenedAt - a.lastOpenedAt;
      });
  }, [docs, shelfFilter, formatFilter, sortBy, query]);

  const toggleSelect = (id: string) => {
    setSelectedIds((prev) => (prev.includes(id) ? prev.filter((x) => x !== id) : [...prev, id]));
  };

  const exportSelectedZip = async () => {
    const chosen = docs.filter((d) => selectedIds.includes(d.id));
    if (chosen.length === 0) return;
    const files: Array<{ name: string; data: Uint8Array }> = [];
    for (const d of chosen) {
      if (d.hasBlob) {
        const blob = await getDocBlob(d.id);
        if (blob) {
          const ext = d.format === "PDF" ? "pdf" : d.format.toLowerCase();
          files.push({
            name: `${sanitizeFilename(d.title)}.${ext}`,
            data: new Uint8Array(await blob.arrayBuffer()),
          });
          continue;
        }
      }
      if (d.textContent) {
        files.push({
          name: `${sanitizeFilename(d.title)}.txt`,
          data: new TextEncoder().encode(d.textContent),
        });
      }
    }
    if (files.length === 0) {
      setStatus("No downloadable binary/text payloads found in selected items.");
      return;
    }
    const zipBytes = await createZip(files);
    downloadBlob(bytesToBlob(zipBytes, "application/zip"), "swadhyay_selected_files.zip");
    setStatus(`Exported ${files.length} file(s) into ZIP (${formatBytes(zipBytes.byteLength)}).`);
  };

  const searchGutendex = async (e?: React.FormEvent) => {
    if (e) e.preventDefault();
    const q = bookQuery.trim();
    if (!q) return;
    setBookLoading(true);
    setBookError(null);
    try {
      const res = await fetch(`https://gutendex.com/books/?search=${encodeURIComponent(q)}`);
      if (!res.ok) throw new Error(`Gutendex returned HTTP ${res.status}`);
      const json = (await res.json()) as {
        results: Array<{
          id: number;
          title: string;
          authors: Array<{ name: string }>;
          languages: string[];
          subjects: string[];
          download_count: number;
          formats: Record<string, string>;
        }>;
      };
      setBooks(
        (json.results ?? []).map((b) => ({
          id: b.id,
          title: b.title,
          authors: (b.authors ?? []).map((a) => a.name),
          languages: b.languages ?? [],
          subjects: (b.subjects ?? []).slice(0, 3),
          downloadCount: b.download_count ?? 0,
          textUrl:
            b.formats["text/plain; charset=utf-8"] ??
            b.formats["text/plain; charset=us-ascii"] ??
            b.formats["text/plain"],
          htmlUrl: b.formats["text/html"],
        }))
      );
    } catch (err) {
      setBookError(err instanceof Error ? err.message : "Failed to search Project Gutenberg catalog.");
    } finally {
      setBookLoading(false);
    }
  };

  const saveBookOffline = async (book: OpenBookItem) => {
    if (!book.textUrl) {
      setBookError("No plain-text edition available for this title.");
      return;
    }
    setSavingBookId(book.id);
    setBookError(null);
    try {
      const res = await fetch(book.textUrl);
      if (!res.ok) throw new Error(`Failed to fetch book text (HTTP ${res.status}). Some mirrors block browser CORS.`);
      const text = await res.text();
      await onSaveTextBookToLibrary(book.title, book.authors.join(", ") || "Unknown", text.slice(0, 400_000), "Project Gutenberg");
      setStatus(`Saved "${book.title}" offline to your library.`);
    } catch (err) {
      setBookError(err instanceof Error ? err.message : "Could not download book due to network/CORS restriction.");
    } finally {
      setSavingBookId(null);
    }
  };

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="font-display text-3xl font-semibold text-[var(--text-ink)]">File Manager &amp; Library</h1>
          <p className="mt-1 text-xs text-[var(--text-body)]">
            Organize uploaded PDFs, documents, images, and starter study files across shelves — or search public-domain World Books.
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <button
            type="button"
            onClick={() => setTab("library")}
            className={`whitespace-nowrap shrink-0 rounded-lg px-3 py-1.5 text-xs font-medium ${
              tab === "library"
                ? "bg-[var(--primary)] text-[var(--on-primary)] hover:bg-[var(--primary-hover)]"
                : "border border-[var(--border-strong)] text-[var(--text-body)]"
            }`}
          >
            Local Shelves ({docs.length})
          </button>
          <button
            type="button"
            onClick={() => {
              setTab("world-books");
              if (books.length === 0) void searchGutendex();
            }}
            className={`inline-flex items-center gap-1 whitespace-nowrap shrink-0 rounded-lg px-3 py-1.5 text-xs font-medium ${
              tab === "world-books"
                ? "bg-[var(--primary)] text-[var(--on-primary)] hover:bg-[var(--primary-hover)]"
                : "border border-[var(--border-strong)] text-[var(--text-body)]"
            }`}
          >
            <Globe className="h-3.5 w-3.5" /> World Books
          </button>
          <label className="btn-press inline-flex cursor-pointer items-center gap-1.5 whitespace-nowrap shrink-0 rounded-lg bg-[var(--status-grounded)] px-3 py-1.5 text-xs font-medium text-white">
            <Upload className="h-3.5 w-3.5" /> Upload
            <input
              type="file"
              multiple
              accept=".pdf,.txt,.md,.html,.docx,.csv,.png,.jpg,.jpeg,.webp,.zip"
              className="hidden"
              onChange={(e) => {
                if (e.target.files?.length) onUploadFiles(e.target.files);
                e.target.value = "";
              }}
            />
          </label>
        </div>
      </div>

      {status && (
        <div className="rounded-lg border border-[var(--status-grounded)]/30 bg-[var(--status-grounded-soft)] px-3 py-2 text-xs text-[var(--status-grounded)]">
          {status}
        </div>
      )}

      {tab === "library" ? (
        <div className="grid gap-5 lg:grid-cols-12">
          {/* Shelves Sidebar */}
          <div className="workspace-surface space-y-3 rounded-[14px] p-4 lg:col-span-3">
            <div className="text-xs font-semibold uppercase tracking-wide text-[var(--text-muted)]">Shelves</div>
            <div className="space-y-1 text-xs">
              <button
                type="button"
                onClick={() => setShelfFilter("ALL")}
                className={`flex w-full items-center justify-between rounded-lg px-2.5 py-2 ${
                  shelfFilter === "ALL" ? "bg-[var(--primary-soft)] font-medium text-[var(--primary)]" : "text-[var(--text-body)] hover:bg-[var(--bg-sunken)]"
                }`}
              >
                <span>All Files</span>
                <span className="font-mono-tabular text-[11px]">{docs.length}</span>
              </button>
              <button
                type="button"
                onClick={() => setShelfFilter("FAVORITES")}
                className={`flex w-full items-center justify-between rounded-lg px-2.5 py-2 ${
                  shelfFilter === "FAVORITES" ? "bg-[var(--primary-soft)] font-medium text-[var(--primary)]" : "text-[var(--text-body)] hover:bg-[var(--bg-sunken)]"
                }`}
              >
                <span>Favorites</span>
                <span className="font-mono-tabular text-[11px]">{docs.filter((d) => d.favorite).length}</span>
              </button>
              {shelves.map((s) => (
                <button
                  key={s.id}
                  type="button"
                  onClick={() => setShelfFilter(s.id)}
                  className={`flex w-full items-center justify-between rounded-lg px-2.5 py-2 ${
                    shelfFilter === s.id ? "bg-[var(--primary-soft)] font-medium text-[var(--primary)]" : "text-[var(--text-body)] hover:bg-[var(--bg-sunken)]"
                  }`}
                >
                  <span className="truncate">{s.name}</span>
                  <span className="font-mono-tabular text-[11px]">{docs.filter((d) => d.shelfId === s.id).length}</span>
                </button>
              ))}
            </div>
            <div className="border-t border-[var(--border-hairline)] pt-3">
              <div className="flex gap-1.5">
                <input
                  value={newShelfName}
                  onChange={(e) => setNewShelfName(e.target.value)}
                  placeholder="New shelf..."
                  className="min-w-0 flex-1 rounded-lg border border-[var(--border-hairline)] bg-[var(--bg-card)] px-2.5 py-1.5 text-xs"
                />
                <button
                  type="button"
                  title="Create shelf"
                  onClick={() => {
                    if (!newShelfName.trim()) return;
                    onCreateShelf(newShelfName.trim());
                    setNewShelfName("");
                  }}
                  className="rounded-lg border border-[var(--border-strong)] px-2 py-1.5 text-xs hover:bg-[var(--bg-sunken)]"
                >
                  <FolderPlus className="h-3.5 w-3.5" />
                </button>
              </div>
            </div>
          </div>

          {/* Main File Table */}
          <div className="workspace-surface space-y-3 rounded-[14px] p-4 lg:col-span-9">
            <div className="flex flex-wrap items-center gap-2">
              <div className="relative min-w-[180px] flex-1">
                <Search className="pointer-events-none absolute left-2.5 top-2.5 h-3.5 w-3.5 text-[var(--text-muted)]" />
                <input
                  value={query}
                  onChange={(e) => setQuery(e.target.value)}
                  placeholder="Filter by title, author, or tag..."
                  className="w-full rounded-lg border border-[var(--border-hairline)] bg-[var(--bg-card)] py-2 pl-8 pr-3 text-xs text-[var(--text-ink)]"
                />
              </div>
              <select
                value={formatFilter}
                onChange={(e) => setFormatFilter(e.target.value as DocFormat | "ALL")}
                className="rounded-lg border border-[var(--border-hairline)] bg-[var(--bg-card)] px-2.5 py-2 text-xs"
              >
                <option value="ALL">All Formats</option>
                <option value="PDF">PDF</option>
                <option value="TXT">TXT</option>
                <option value="MD">MD</option>
                <option value="HTML">HTML</option>
                <option value="DOCX">DOCX</option>
                <option value="CSV">CSV</option>
                <option value="IMAGE">Image</option>
                <option value="ZIP">ZIP</option>
              </select>
              <select
                value={sortBy}
                onChange={(e) => setSortBy(e.target.value as "recent" | "name" | "size")}
                className="rounded-lg border border-[var(--border-hairline)] bg-[var(--bg-card)] px-2.5 py-2 text-xs"
              >
                <option value="recent">Sort: Recent</option>
                <option value="name">Sort: Name</option>
                <option value="size">Sort: Size</option>
              </select>
              {selectedIds.length > 0 && (
                <button
                  type="button"
                  onClick={() => void exportSelectedZip()}
                  className="inline-flex items-center gap-1 whitespace-nowrap shrink-0 rounded-lg bg-[var(--primary)] px-3 py-2 text-xs font-medium text-[var(--on-primary)]"
                >
                  <Archive className="h-3.5 w-3.5" /> Export ZIP ({selectedIds.length})
                </button>
              )}
            </div>

            <div className="overflow-x-auto">
              <table className="w-full border-collapse text-left text-xs">
                <thead>
                  <tr className="border-b border-[var(--border-hairline)] text-[var(--text-muted)]">
                    <th className="w-8 py-2">
                      <input
                        type="checkbox"
                        checked={visibleDocs.length > 0 && selectedIds.length === visibleDocs.length}
                        onChange={(e) =>
                          setSelectedIds(e.target.checked ? visibleDocs.map((d) => d.id) : [])
                        }
                      />
                    </th>
                    <th className="py-2 pr-3">Title</th>
                    <th className="py-2 pr-3">Format</th>
                    <th className="py-2 pr-3">Shelf</th>
                    <th className="py-2 pr-3 text-right">Size</th>
                    <th className="py-2 text-right">Actions</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-[var(--border-hairline)]">
                  {visibleDocs.length === 0 ? (
                    <tr>
                      <td colSpan={6} className="py-10 text-center text-[var(--text-muted)]">
                        No documents match the current view. Upload files to get started.
                      </td>
                    </tr>
                  ) : (
                    visibleDocs.map((d) => (
                      <tr key={d.id} className="hover:bg-[var(--bg-sunken)]/70">
                        <td className="py-2.5">
                          <input
                            type="checkbox"
                            checked={selectedIds.includes(d.id)}
                            onChange={() => toggleSelect(d.id)}
                          />
                        </td>
                        <td className="py-2.5 pr-3">
                          {editingId === d.id ? (
                            <div className="flex items-center gap-1.5">
                              <input
                                value={editingTitle}
                                onChange={(e) => setEditingTitle(e.target.value)}
                                className="rounded border border-[var(--primary)] bg-[var(--bg-card)] px-2 py-1 text-xs"
                                autoFocus
                              />
                              <button
                                type="button"
                                onClick={() => {
                                  if (editingTitle.trim()) onRenameDoc(d.id, editingTitle.trim());
                                  setEditingId(null);
                                }}
                                className="rounded bg-[var(--primary)] px-2 py-1 text-[11px] text-[var(--on-primary)]"
                              >
                                Save
                              </button>
                            </div>
                          ) : (
                            <button
                              type="button"
                              onClick={() => onOpenDoc(d)}
                              className="text-left font-medium text-[var(--text-ink)] hover:text-[var(--primary)]"
                            >
                              <div>{d.title}</div>
                              <div className="text-[11px] font-normal text-[var(--text-muted)]">
                                {d.author} · {d.sourceLabel}
                              </div>
                            </button>
                          )}
                        </td>
                        <td className="font-mono-tabular py-2.5 pr-3 text-[var(--text-body)]">
                          {d.format}
                          {d.pageCount > 1 ? ` (${d.pageCount}p)` : ""}
                        </td>
                        <td className="py-2.5 pr-3">
                          <select
                            value={d.shelfId}
                            onChange={(e) => onMoveDocShelf(d.id, e.target.value)}
                            className="rounded border border-[var(--border-hairline)] bg-transparent px-1.5 py-1 text-[11px]"
                          >
                            {shelves.map((s) => (
                              <option key={s.id} value={s.id}>{s.name}</option>
                            ))}
                          </select>
                        </td>
                        <td className="font-mono-tabular py-2.5 pr-3 text-right text-[var(--text-muted)]">
                          {formatBytes(d.sizeBytes)}
                        </td>
                        <td className="py-2.5 text-right">
                          <div className="inline-flex items-center gap-1">
                            <button
                              type="button"
                              onClick={() => onToggleFavorite(d.id)}
                              className="rounded p-1 hover:bg-[var(--bg-hover)]"
                              title="Toggle favorite"
                            >
                              <Star className={`h-3.5 w-3.5 ${d.favorite ? "fill-[var(--accent-gold)] text-[var(--accent-gold)]" : "text-[var(--text-muted)]"}`} />
                            </button>
                            <button
                              type="button"
                              onClick={() => {
                                setEditingId(d.id);
                                setEditingTitle(d.title);
                              }}
                              className="rounded px-1.5 py-1 text-[11px] text-[var(--text-muted)] hover:bg-[var(--bg-sunken)]/70"
                            >
                              Rename
                            </button>
                            <button
                              type="button"
                              onClick={() => onDeleteDoc(d.id)}
                              className="rounded p-1 text-[var(--status-error)] hover:bg-[var(--status-error-soft)]"
                              title="Delete"
                            >
                              <Trash2 className="h-3.5 w-3.5" />
                            </button>
                          </div>
                        </td>
                      </tr>
                    ))
                  )}
                </tbody>
              </table>
            </div>
          </div>
        </div>
      ) : (
        <div className="workspace-surface space-y-4 rounded-[14px] p-5">
          <form onSubmit={searchGutendex} className="flex flex-wrap items-center gap-2">
            <div className="relative min-w-[200px] flex-1">
              <Search className="pointer-events-none absolute left-2.5 top-2.5 h-3.5 w-3.5 text-[var(--text-muted)]" />
              <input
                value={bookQuery}
                onChange={(e) => setBookQuery(e.target.value)}
                placeholder="Search Project Gutenberg (e.g., Gita, Tagore, Vivekananda, Plato)..."
                className="w-full rounded-lg border border-[var(--border-hairline)] bg-[var(--bg-card)] py-2 pl-8 pr-3 text-xs text-[var(--text-ink)]"
              />
            </div>
            <button
              type="submit"
              disabled={bookLoading}
              className="btn-press rounded-lg bg-[var(--primary)] px-4 py-2 text-xs font-medium text-[var(--on-primary)] disabled:opacity-50"
            >
              {bookLoading ? "Searching..." : "Search Gutendex"}
            </button>
          </form>
          <p className="text-[11px] text-[var(--text-muted)]">
            Queries the public <code className="font-mono-tabular">gutendex.com</code> API on demand (no offline copy of copyrighted books). Save public-domain texts locally when CORS allows.
          </p>
          {bookError && (
            <div className="rounded-lg border border-[var(--status-warning)]/30 bg-[var(--status-warning-soft)] px-3 py-2 text-xs text-[var(--status-warning)]">
              {bookError}
            </div>
          )}
          <div className="grid gap-3 md:grid-cols-2">
            {books.map((b) => (
              <div key={b.id} className="flex flex-col justify-between gap-3 rounded-[10px] border border-[var(--border-hairline)]/80 p-4">
                <div>
                  <div className="flex items-start justify-between gap-2">
                    <h3 className="text-sm font-semibold text-[var(--text-ink)]">{b.title}</h3>
                    <span className="font-mono-tabular shrink-0 text-[10px] text-[var(--text-muted)]">#{b.id}</span>
                  </div>
                  <p className="mt-1 text-xs text-[var(--text-body)]">
                    {b.authors.join(", ") || "Unknown author"}
                  </p>
                  <p className="mt-1 text-[11px] text-[var(--text-muted)]">
                    {b.languages.join(", ").toUpperCase()} · {b.downloadCount.toLocaleString()} downloads
                  </p>
                </div>
                <div className="flex flex-wrap gap-2 text-xs">
                  {b.textUrl && (
                    <button
                      type="button"
                      disabled={savingBookId === b.id}
                      onClick={() => void saveBookOffline(b)}
                      className="inline-flex items-center gap-1 rounded-lg bg-[var(--status-grounded)] px-3 py-1.5 font-medium text-white disabled:opacity-50"
                    >
                      <BookOpen className="h-3.5 w-3.5" />
                      {savingBookId === b.id ? "Saving..." : "Save Offline"}
                    </button>
                  )}
                  {b.htmlUrl && (
                    <a
                      href={b.htmlUrl}
                      target="_blank"
                      rel="noreferrer"
                      className="inline-flex items-center gap-1 rounded-lg border border-[var(--border-strong)] px-3 py-1.5 font-medium text-[var(--text-body)] hover:bg-[var(--bg-sunken)]"
                    >
                      Source HTML
                    </a>
                  )}
                </div>
              </div>
            ))}
          </div>
        </div>
      )}
    </div>
  );
};

/* ============================================================================
   3. Audit & Governance Reports Viewer (all 13 markdown docs)
   ============================================================================ */

const REPORT_DOCS = [
  { id: "audit", group: "Governance", title: "AUDIT_REPORT.md", content: auditReportMd },
  { id: "arch", group: "Governance", title: "ARCHITECTURE.md", content: architectureMd },
  { id: "matrix", group: "Governance", title: "FEATURE_IMPLEMENTATION_MATRIX.md", content: featureMatrixMd },
  { id: "license", group: "Governance", title: "DEPENDENCY_LICENSE_REPORT.md", content: licenseReportMd },
  { id: "security", group: "Governance", title: "SECURITY_REPORT.md", content: securityReportMd },
  { id: "test", group: "Governance", title: "TEST_REPORT.md", content: testReportMd },
  { id: "release", group: "Governance", title: "RELEASE_VERIFICATION.md", content: releaseVerifMd },
  { id: "parity", group: "Original Repo", title: "MIGRATION_PARITY_MATRIX.md", content: parityMatrixMd },
  { id: "db", group: "Original Repo", title: "DATABASE_AUDIT.md", content: dbAuditMd },
  { id: "rust-arch", group: "Original Repo", title: "RUST_ARCHITECTURE.md", content: rustArchMd },
  { id: "rust-mig", group: "Original Repo", title: "RUST_MIGRATION_REPORT.md", content: rustMigMd },
  { id: "baseline", group: "Original Repo", title: "BASELINE_TEST_REPORT.md", content: baselineTestMd },
  { id: "perf", group: "Original Repo", title: "PERFORMANCE_BENCHMARK.md", content: perfBenchMd },
];

export const ReportsView: React.FC = () => {
  const [activeId, setActiveId] = useState(REPORT_DOCS[0].id);
  const active = REPORT_DOCS.find((r) => r.id === activeId) ?? REPORT_DOCS[0];

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="font-display text-3xl font-semibold text-[var(--text-ink)]">Audit &amp; Engineering Reports</h1>
          <p className="mt-1 text-xs text-[var(--text-body)]">
            All 7 governance deliverables plus the 6 original repository audit documents, bundled offline directly from the repo root.
          </p>
        </div>
        <button
          type="button"
          onClick={() => downloadBlob(new Blob([active.content], { type: "text/markdown" }), active.title)}
          className="inline-flex items-center gap-1.5 whitespace-nowrap shrink-0 rounded-lg border border-[var(--border-strong)] px-3 py-1.5 text-xs font-medium hover:bg-[var(--bg-sunken)]"
        >
          <Download className="h-3.5 w-3.5" /> Download {active.title}
        </button>
      </div>

      <div className="grid gap-5 lg:grid-cols-12">
        <div className="workspace-surface space-y-3 rounded-[14px] p-3 lg:col-span-3">
          {(["Governance", "Original Repo"] as const).map((group) => (
            <div key={group} className="space-y-1">
              <div className="px-2 pt-1 text-[10px] font-semibold uppercase tracking-wider text-[var(--text-muted)]">
                {group}
              </div>
              {REPORT_DOCS.filter((r) => r.group === group).map((r) => (
                <button
                  key={r.id}
                  type="button"
                  onClick={() => setActiveId(r.id)}
                  className={`font-mono-tabular block w-full truncate rounded-lg px-2.5 py-2 text-left text-[11px] transition ${
                    active.id === r.id
                      ? "bg-[var(--primary-soft)] font-semibold text-[var(--primary)]"
                      : "text-[var(--text-body)] hover:bg-[var(--bg-sunken)]"
                  }`}
                >
                  {r.title}
                </button>
              ))}
            </div>
          ))}
        </div>
        <div className="workspace-surface overflow-x-auto rounded-[14px] p-5 lg:col-span-9">
          <div className="mb-3 border-b border-[var(--border-hairline)] pb-2 font-mono-tabular text-xs font-semibold text-[var(--text-ink)]">
            /{active.title}
          </div>
          <pre className="whitespace-pre-wrap break-words font-mono text-[12px] leading-relaxed text-[var(--text-body)]">
            {active.content}
          </pre>
        </div>
      </div>
    </div>
  );
};

/* ============================================================================
   4. Settings & Storage View
   ============================================================================ */

interface SettingsViewProps {
  theme: AppTheme;
  glassPreset: GlassPreset;
  glassOptIn?: boolean;
  lang: AppLang;
  docCount: number;
  onChangeTheme: (t: AppTheme) => void;
  onChangeGlass: (g: GlassPreset) => void;
  onChangeGlassOptIn?: (enabled: boolean) => void;
  onChangeLang: (l: AppLang) => void;
  onClearAllCache: () => Promise<void>;
}

export const SettingsView: React.FC<SettingsViewProps> = ({
  theme,
  glassPreset,
  glassOptIn = false,
  lang,
  docCount,
  onChangeTheme,
  onChangeGlass,
  onChangeGlassOptIn,
  onChangeLang,
  onClearAllCache,
}) => {
  const [storage, setStorage] = useState<{ usedBytes: number; quotaBytes: number }>({ usedBytes: 0, quotaBytes: 0 });
  const [confirmClear, setConfirmClear] = useState(false);
  const [status, setStatus] = useState<string | null>(null);
  const [glassCaps, setGlassCaps] = useState<GlassCapabilities>(() => getGlassCapabilities());
  const [labOpen, setLabOpen] = useState(false);

  useEffect(() => {
    void getStorageEstimate().then(setStorage);
  }, [docCount]);

  useEffect(() => {
    let active = true;
    void detectGlassCapabilitiesAsync().then((caps) => {
      if (active) setGlassCaps(caps);
    });
    return () => {
      active = false;
    };
  }, []);

  return (
    <div className="space-y-5">
      <div>
        <h1 className="font-display text-3xl font-semibold text-[var(--text-ink)]">Settings &amp; Storage</h1>
        <p className="mt-1 text-xs text-[var(--text-body)]">
          Customize appearance, glass surface intensity, language, and inspect offline browser storage usage.
        </p>
      </div>

      {status && (
        <div className="rounded-lg border border-[var(--status-grounded)]/30 bg-[var(--status-grounded-soft)] px-3 py-2 text-xs text-[var(--status-grounded)]">
          {status}
        </div>
      )}

      <div className="grid gap-5 md:grid-cols-2">
        <div className="workspace-surface space-y-4 rounded-[14px] p-5 text-xs">
          <div className="font-display text-2xl font-semibold text-[var(--text-ink)]">Appearance</div>
          <div className="space-y-1.5">
            <div className="font-medium text-[var(--text-body)]">Theme</div>
            <div className="flex gap-2">
              {(["light", "dark"] as const).map((t) => (
                <button
                  key={t}
                  type="button"
                  onClick={() => onChangeTheme(t)}
                  className={`rounded-lg px-4 py-2 font-medium capitalize ${
                    theme === t
                      ? "bg-[var(--primary)] text-[var(--on-primary)] hover:bg-[var(--primary-hover)]"
                      : "border border-[var(--border-strong)] text-[var(--text-body)]"
                  }`}
                >
                  {t}
                </button>
              ))}
            </div>
          </div>

          {onChangeGlassOptIn && (
            <div className="space-y-2">
              <LiquidGlassSwitch
                checked={glassOptIn}
                onChange={onChangeGlassOptIn}
                label="Liquid Glass Optics (GPU)"
                description={`Enable optical refraction rims, SDF meniscus lensing, and pointer-reactive specular glare on floating chrome. Keeps classic lightweight UI when off (default OFF). Active capability: ${glassCaps.summary}${glassCaps.reducedMotion ? " · Reduced Motion" : ""}.`}
              />
              <button
                type="button"
                onClick={() => setLabOpen(true)}
                className="btn-secondary w-full justify-center"
              >
                <Sparkles className="h-3.5 w-3.5 text-[var(--primary)]" />
                <span>Open Optical Glass Verification Lab</span>
              </button>
            </div>
          )}

          <div className="space-y-1.5">
            <div className="font-medium text-[var(--text-body)]">Glass Surface Preset</div>
            <div className="grid grid-cols-2 gap-2">
              {(["default", "frosted", "crystal", "lite"] as const).map((g) => (
                <button
                  key={g}
                  type="button"
                  onClick={() => onChangeGlass(g)}
                  className={`rounded-lg px-3 py-2 font-medium capitalize ${
                    glassPreset === g
                      ? "bg-[var(--primary)] text-[var(--on-primary)] hover:bg-[var(--primary-hover)]"
                      : "border border-[var(--border-strong)] text-[var(--text-body)]"
                  }`}
                >
                  {g === "default" ? "Standard" : g === "lite" ? "Ultra Lite" : g}
                </button>
              ))}
            </div>
          </div>

          <div className="space-y-1.5">
            <div className="font-medium text-[var(--text-body)]">Navigation Language</div>
            <div className="flex gap-2">
              <button
                type="button"
                onClick={() => onChangeLang("en")}
                className={`rounded-lg px-4 py-2 font-medium ${
                  lang === "en"
                    ? "bg-[var(--primary)] text-[var(--on-primary)] hover:bg-[var(--primary-hover)]"
                    : "border border-[var(--border-strong)] text-[var(--text-body)]"
                }`}
              >
                English
              </button>
              <button
                type="button"
                onClick={() => onChangeLang("bn")}
                className={`rounded-lg px-4 py-2 font-medium ${
                  lang === "bn"
                    ? "bg-[var(--primary)] text-[var(--on-primary)] hover:bg-[var(--primary-hover)]"
                    : "border border-[var(--border-strong)] text-[var(--text-body)]"
                }`}
              >
                বাংলা
              </button>
            </div>
          </div>
        </div>

        <div className="workspace-surface space-y-4 rounded-[14px] p-5 text-xs">
          <div className="flex items-center gap-2 font-display text-2xl font-semibold text-[var(--text-ink)]">
            <HardDrive className="h-5 w-5 text-[var(--status-grounded)]" /> Offline Storage &amp; Privacy
          </div>
          <div className="space-y-2 rounded-[10px] border border-[var(--border-hairline)]/80 p-3.5">
            <div className="flex justify-between">
              <span className="text-[var(--text-muted)]">Stored Library Items</span>
              <span className="font-mono-tabular font-semibold text-[var(--text-ink)]">{docCount}</span>
            </div>
            <div className="flex justify-between">
              <span className="text-[var(--text-muted)]">Browser Storage Used</span>
              <span className="font-mono-tabular font-semibold text-[var(--text-ink)]">{formatBytes(storage.usedBytes)}</span>
            </div>
            <div className="flex justify-between">
              <span className="text-[var(--text-muted)]">Estimated Quota</span>
              <span className="font-mono-tabular font-semibold text-[var(--text-ink)]">
                {storage.quotaBytes ? formatBytes(storage.quotaBytes) : "Unavailable"}
              </span>
            </div>
          </div>
          <p className="leading-relaxed text-[var(--text-body)]">
            All PDF operations, OCR (Tesseract WASM), document editing, spreadsheets, image transforms, and ZIP archiving execute strictly client-side in your browser. Zero document contents leave your device. Only on-demand World Books (Gutendex) and optional OCR language packs contact the network.
          </p>

          {!confirmClear ? (
            <button
              type="button"
              onClick={() => setConfirmClear(true)}
              className="rounded-lg border border-[var(--status-error)]/40 px-3.5 py-2 font-medium text-[var(--status-error)] hover:bg-[var(--status-error-soft)]"
            >
              Clear Local Blobs &amp; Reset Workspace
            </button>
          ) : (
            <div className="flex flex-wrap items-center gap-2 rounded-lg border border-[var(--status-error)]/40 bg-[var(--status-error-soft)] p-3">
              <span className="text-[var(--status-error)]">Delete all uploaded blobs and reset workspace data?</span>
              <button
                type="button"
                onClick={() => {
                  void onClearAllCache().then(async () => {
                    setConfirmClear(false);
                    setStorage(await getStorageEstimate());
                    setStatus("Local IndexedDB blobs and workspace records cleared.");
                  });
                }}
                className="rounded-lg bg-[var(--status-error)] px-3 py-1.5 font-medium text-white"
              >
                Confirm Reset
              </button>
              <button
                type="button"
                onClick={() => setConfirmClear(false)}
                className="rounded-lg border border-[var(--border-strong)] bg-[var(--bg-card)] px-3 py-1.5 font-medium text-[var(--text-body)]"
              >
                Cancel
              </button>
            </div>
          )}
        </div>
      </div>

      {labOpen && <GlassLabView onClose={() => setLabOpen(false)} />}
    </div>
  );
};
