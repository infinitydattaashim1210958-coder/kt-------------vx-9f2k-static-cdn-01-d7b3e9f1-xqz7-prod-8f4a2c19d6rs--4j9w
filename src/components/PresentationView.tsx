import React, { useEffect, useState } from "react";
import { ArrowDown, ArrowUp, Copy, Download, Play, Plus, Trash2, X } from "lucide-react";
import type { PresentationDeck, SlideItem } from "../types/workspace";
import { bytesToBlob, unicodeTextToPdf } from "../engines/pdfEngine";
import { downloadBlob } from "../engines/securityGuards";

interface PresentationViewProps {
  deck: PresentationDeck;
  onChangeDeck: (next: PresentationDeck) => void;
  onSavePdfToLibrary: (title: string, bytes: Uint8Array, sourceLabel: string) => Promise<void>;
}

const SLIDE_THEME_CLASS: Record<SlideItem["theme"], string> = {
  ivory: "bg-[#FAF8F4] text-[#0F172A]",
  slate: "bg-[#111827] text-[#F1F5F9]",
  ocean: "bg-[#0B3B66] text-[#F0F7FF]",
  amber: "bg-[#FFF6E0] text-[#3B2A07]",
  forest: "bg-[#0F3D36] text-[#EAFBF7]",
};

export const PresentationView: React.FC<PresentationViewProps> = ({
  deck,
  onChangeDeck,
  onSavePdfToLibrary,
}) => {
  const [activeIdx, setActiveIdx] = useState(0);
  const [presenting, setPresenting] = useState(false);
  const [status, setStatus] = useState<string | null>(null);

  const safeIdx = Math.min(activeIdx, Math.max(0, deck.slides.length - 1));
  const slide = deck.slides[safeIdx];

  useEffect(() => {
    if (!presenting) return;
    const onKey = (e: KeyboardEvent) => {
      if (e.key === "Escape") setPresenting(false);
      if (e.key === "ArrowRight" || e.key === " ") setActiveIdx((i) => Math.min(deck.slides.length - 1, i + 1));
      if (e.key === "ArrowLeft") setActiveIdx((i) => Math.max(0, i - 1));
    };
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [presenting, deck.slides.length]);

  const updateSlide = (patch: Partial<SlideItem>) => {
    const nextSlides = deck.slides.map((s, i) => (i === safeIdx ? { ...s, ...patch } : s));
    onChangeDeck({ ...deck, slides: nextSlides, updatedAt: Date.now() });
  };

  const addSlide = () => {
    const item: SlideItem = {
      id: `sl_${Date.now()}`,
      title: `Slide ${deck.slides.length + 1}`,
      body: "Add key points here…",
      notes: "",
      theme: "ivory",
      accentShape: "bar",
    };
    onChangeDeck({ ...deck, slides: [...deck.slides, item], updatedAt: Date.now() });
    setActiveIdx(deck.slides.length);
  };

  const duplicateSlide = () => {
    const copy: SlideItem = { ...slide, id: `sl_${Date.now()}`, title: `${slide.title} (Copy)` };
    const next = [...deck.slides.slice(0, safeIdx + 1), copy, ...deck.slides.slice(safeIdx + 1)];
    onChangeDeck({ ...deck, slides: next, updatedAt: Date.now() });
    setActiveIdx(safeIdx + 1);
  };

  const deleteSlide = () => {
    if (deck.slides.length <= 1) return;
    const next = deck.slides.filter((_, i) => i !== safeIdx);
    onChangeDeck({ ...deck, slides: next, updatedAt: Date.now() });
    setActiveIdx(Math.max(0, safeIdx - 1));
  };

  const moveSlide = (dir: -1 | 1) => {
    const target = safeIdx + dir;
    if (target < 0 || target >= deck.slides.length) return;
    const next = [...deck.slides];
    [next[safeIdx], next[target]] = [next[target], next[safeIdx]];
    onChangeDeck({ ...deck, slides: next, updatedAt: Date.now() });
    setActiveIdx(target);
  };

  const exportPdf = async () => {
    const compiled = deck.slides
      .map((s, i) => `Slide ${i + 1}: ${s.title}\n${s.body}${s.notes ? `\n[Notes: ${s.notes}]` : ""}`)
      .join("\n\n──────────\n\n");
    const bytes = await unicodeTextToPdf(deck.title, compiled);
    await onSavePdfToLibrary(`${deck.title} (Slides)`, bytes, "Presentation Export");
    downloadBlob(bytesToBlob(bytes, "application/pdf"), `${deck.title}.pdf`);
    setStatus("Exported presentation handout PDF.");
  };

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-end justify-between gap-3">
        <div>
          <h1 className="font-display text-3xl font-semibold text-slate-900 dark:text-slate-100">Presentation Studio</h1>
          <p className="mt-1 text-xs text-slate-600 dark:text-slate-400">
            Create editable slide decks with speaker notes, themes, fullscreen slideshow, and PDF export.
          </p>
        </div>
        <div className="flex flex-wrap gap-2">
          <button type="button" onClick={() => setPresenting(true)} className="btn-press flex items-center gap-1.5 rounded-lg bg-[#0D9488] px-3.5 py-2 text-xs font-medium text-white">
            <Play className="h-3.5 w-3.5" /> Slideshow
          </button>
          <button type="button" onClick={() => void exportPdf()} className="btn-press flex items-center gap-1.5 rounded-lg bg-[#0A84FF] px-3.5 py-2 text-xs font-medium text-white">
            <Download className="h-3.5 w-3.5" /> Export PDF
          </button>
        </div>
      </div>

      <div className="grid gap-4 lg:grid-cols-[240px_1fr]">
        {/* Slide Strip */}
        <aside className="workspace-surface flex flex-col gap-2 rounded-xl p-3">
          <input
            value={deck.title}
            onChange={(e) => onChangeDeck({ ...deck, title: e.target.value, updatedAt: Date.now() })}
            aria-label="Deck title"
            className="rounded-lg border border-slate-200 bg-white px-2.5 py-1.5 text-xs font-medium text-slate-900 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-100"
          />
          <button type="button" onClick={addSlide} className="flex items-center justify-center gap-1 rounded-lg border border-dashed border-slate-300 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50 dark:border-slate-700 dark:text-slate-300 dark:hover:bg-slate-800">
            <Plus className="h-3.5 w-3.5" /> New Slide
          </button>
          <div className="max-h-[55vh] space-y-2 overflow-y-auto pr-1">
            {deck.slides.map((s, i) => (
              <button
                key={s.id}
                type="button"
                onClick={() => setActiveIdx(i)}
                className={`w-full overflow-hidden rounded-lg border p-2 text-left ${i === safeIdx ? "border-[#0A84FF]" : "border-slate-200 dark:border-slate-800"} ${SLIDE_THEME_CLASS[s.theme]}`}
              >
                <div className="font-mono-tabular text-[10px] opacity-65">Slide {i + 1}</div>
                <div className="mt-0.5 truncate text-xs font-semibold">{s.title}</div>
              </button>
            ))}
          </div>
        </aside>

        {/* Active Slide Stage + Editor */}
        <div className="space-y-3">
          <div className={`relative aspect-[16/9] w-full overflow-hidden rounded-2xl border border-slate-200 p-8 shadow-sm dark:border-slate-700 sm:p-12 ${SLIDE_THEME_CLASS[slide.theme]}`}>
            {slide.accentShape === "bar" && <div className="absolute inset-x-0 top-0 h-2 bg-[#0A84FF]" />}
            {slide.accentShape === "corner" && <div className="absolute bottom-0 right-0 h-28 w-28 rounded-tl-full bg-[#0A84FF]/20" />}
            {slide.accentShape === "frame" && <div className="pointer-events-none absolute inset-4 rounded-xl border border-current/20" />}
            <input
              value={slide.title}
              onChange={(e) => updateSlide({ title: e.target.value })}
              aria-label="Slide title"
              className="font-display w-full bg-transparent text-3xl font-semibold focus:outline-none sm:text-5xl"
            />
            <textarea
              value={slide.body}
              onChange={(e) => updateSlide({ body: e.target.value })}
              rows={5}
              aria-label="Slide body"
              className="mt-4 w-full resize-none bg-transparent text-sm leading-relaxed opacity-90 focus:outline-none sm:text-lg"
            />
          </div>

          <div className="workspace-surface flex flex-wrap items-center justify-between gap-2 rounded-xl p-3 text-xs">
            <div className="flex flex-wrap items-center gap-2">
              <select value={slide.theme} onChange={(e) => updateSlide({ theme: e.target.value as SlideItem["theme"] })} aria-label="Slide theme" className="rounded-lg border border-slate-200 bg-white px-2.5 py-1.5 text-slate-900 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-100">
                <option value="ivory">Ivory</option>
                <option value="slate">Slate Dark</option>
                <option value="ocean">Ocean</option>
                <option value="amber">Warm Paper</option>
                <option value="forest">Forest</option>
              </select>
              <select value={slide.accentShape} onChange={(e) => updateSlide({ accentShape: e.target.value as SlideItem["accentShape"] })} aria-label="Slide accent shape" className="rounded-lg border border-slate-200 bg-white px-2.5 py-1.5 text-slate-900 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-100">
                <option value="none">Clean</option>
                <option value="bar">Top Bar</option>
                <option value="corner">Corner Arc</option>
                <option value="frame">Inner Frame</option>
              </select>
            </div>
            <div className="flex items-center gap-1">
              <button type="button" onClick={() => moveSlide(-1)} disabled={safeIdx === 0} aria-label="Move slide up" className="rounded p-1.5 hover:bg-slate-100 disabled:opacity-30 dark:hover:bg-slate-800"><ArrowUp className="h-3.5 w-3.5" /></button>
              <button type="button" onClick={() => moveSlide(1)} disabled={safeIdx === deck.slides.length - 1} aria-label="Move slide down" className="rounded p-1.5 hover:bg-slate-100 disabled:opacity-30 dark:hover:bg-slate-800"><ArrowDown className="h-3.5 w-3.5" /></button>
              <button type="button" onClick={duplicateSlide} aria-label="Duplicate slide" className="rounded p-1.5 hover:bg-slate-100 dark:hover:bg-slate-800"><Copy className="h-3.5 w-3.5" /></button>
              <button type="button" onClick={deleteSlide} disabled={deck.slides.length <= 1} aria-label="Delete slide" className="rounded p-1.5 text-red-600 hover:bg-red-50 disabled:opacity-30 dark:hover:bg-red-950/40"><Trash2 className="h-3.5 w-3.5" /></button>
            </div>
          </div>

          <textarea
            value={slide.notes}
            onChange={(e) => updateSlide({ notes: e.target.value })}
            rows={2}
            placeholder="Speaker notes for this slide…"
            className="workspace-surface w-full rounded-xl p-3 text-xs text-slate-900 focus:outline-none dark:text-slate-100"
          />
          {status && <div className="text-xs text-[#0A84FF]">{status}</div>}
        </div>
      </div>

      {/* Fullscreen Slideshow Overlay */}
      {presenting && (
        <div className={`fixed inset-0 z-50 flex flex-col justify-between p-10 ${SLIDE_THEME_CLASS[slide.theme]}`}>
          <div className="flex items-center justify-between text-xs opacity-75">
            <span>{deck.title}</span>
            <button type="button" onClick={() => setPresenting(false)} className="flex items-center gap-1 rounded-lg bg-black/15 px-3 py-1.5">
              <X className="h-3.5 w-3.5" /> Exit (Esc)
            </button>
          </div>
          <div className="mx-auto max-w-4xl text-center">
            <h2 className="font-display text-5xl font-semibold sm:text-6xl">{slide.title}</h2>
            <p className="mt-6 whitespace-pre-wrap text-xl leading-relaxed opacity-90">{slide.body}</p>
          </div>
          <div className="flex items-center justify-between text-xs opacity-75">
            <button type="button" onClick={() => setActiveIdx((i) => Math.max(0, i - 1))} disabled={safeIdx === 0} className="rounded-lg bg-black/15 px-4 py-2 disabled:opacity-30">Previous</button>
            <span className="font-mono-tabular">{safeIdx + 1} / {deck.slides.length}</span>
            <button type="button" onClick={() => setActiveIdx((i) => Math.min(deck.slides.length - 1, i + 1))} disabled={safeIdx === deck.slides.length - 1} className="rounded-lg bg-black/15 px-4 py-2 disabled:opacity-30">Next</button>
          </div>
        </div>
      )}
    </div>
  );
};
