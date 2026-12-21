import React, { useRef, useState } from "react";
import { Check, RotateCcw, X } from "lucide-react";
import { PdfSpace, ShelfDoc, buildSimplePdfBlob, downloadBlob } from "../lib/pdfUtils";

export function CreatePdfModal({
  onClose,
  onCreate,
}: {
  onClose: () => void;
  onCreate: (title: string, body: string, downloadNow: boolean) => void;
}) {
  const [title, setTitle] = useState("");
  const [body, setBody] = useState("");

  const submit = (dl: boolean) => {
    const t = title.trim() || "Untitled PDF";
    const b = body.trim() || "Created inside Swadhyay Liquid Glass PDF Library.";
    if (dl) {
      downloadBlob(buildSimplePdfBlob(t, b), `${t.replace(/[^\w\-]+/g, "_")}.pdf`);
    }
    onCreate(t, b, dl);
    onClose();
  };

  return (
    <div className="fixed inset-0 z-[70] flex items-center justify-center bg-slate-900/20 p-4 backdrop-blur-sm">
      <div className="glass-dock w-full max-w-lg rounded-3xl p-6">
        <div className="flex items-center justify-between">
          <h3 className="font-display text-2xl font-semibold text-[#0F172A]">Create PDF</h3>
          <button type="button" onClick={onClose} className="rounded-full p-2 text-[#526071] hover:bg-slate-900/[0.06]">
            <X className="h-4 w-4" />
          </button>
        </div>
        <div className="mt-4 space-y-3">
          <input
            value={title}
            onChange={(e) => setTitle(e.target.value)}
            placeholder="Document title"
            className="w-full rounded-xl border border-slate-900/12 bg-white px-3.5 py-2.5 text-sm text-[#0F172A] focus:border-[#0A84FF] focus:outline-none"
          />
          <textarea
            value={body}
            onChange={(e) => setBody(e.target.value)}
            rows={7}
            placeholder="Write or paste text, shlokas, or study notes…"
            className="w-full rounded-xl border border-slate-900/12 bg-white px-3.5 py-2.5 text-sm text-[#0F172A] focus:border-[#0A84FF] focus:outline-none"
          />
        </div>
        <div className="mt-5 flex justify-end gap-2">
          <button
            type="button"
            onClick={() => submit(true)}
            className="glass-press rounded-xl border border-slate-900/12 bg-white px-4 py-2.5 text-xs font-semibold text-[#0F172A]"
          >
            Save &amp; Download PDF
          </button>
          <button
            type="button"
            onClick={() => submit(false)}
            className="glass-press rounded-xl bg-[#0A84FF] px-4 py-2.5 text-xs font-semibold text-white"
          >
            Add to Library
          </button>
        </div>
      </div>
    </div>
  );
}

export function SignaturePadModal({
  onClose,
  onSave,
}: {
  onClose: () => void;
  onSave: (dataUrl: string) => void;
}) {
  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const drawingRef = useRef(false);

  const getPos = (e: React.PointerEvent<HTMLCanvasElement>) => {
    const r = e.currentTarget.getBoundingClientRect();
    return {
      x: (e.clientX - r.left) * (e.currentTarget.width / r.width),
      y: (e.clientY - r.top) * (e.currentTarget.height / r.height),
    };
  };

  const down = (e: React.PointerEvent<HTMLCanvasElement>) => {
    const ctx = canvasRef.current?.getContext("2d");
    if (!ctx) return;
    drawingRef.current = true;
    const { x, y } = getPos(e);
    ctx.strokeStyle = "#0F172A";
    ctx.lineWidth = 4;
    ctx.lineCap = "round";
    ctx.lineJoin = "round";
    ctx.beginPath();
    ctx.moveTo(x, y);
  };

  const move = (e: React.PointerEvent<HTMLCanvasElement>) => {
    if (!drawingRef.current) return;
    const ctx = canvasRef.current?.getContext("2d");
    if (!ctx) return;
    const { x, y } = getPos(e);
    ctx.lineTo(x, y);
    ctx.stroke();
  };

  const up = () => {
    drawingRef.current = false;
  };

  const clear = () => {
    const c = canvasRef.current;
    c?.getContext("2d")?.clearRect(0, 0, c.width, c.height);
  };

  return (
    <div className="fixed inset-0 z-[70] flex items-center justify-center bg-slate-900/20 p-4 backdrop-blur-sm">
      <div className="glass-dock w-full max-w-md rounded-3xl p-6">
        <div className="flex items-center justify-between">
          <h3 className="font-display text-2xl font-semibold text-[#0F172A]">Fill &amp; Sign</h3>
          <button type="button" onClick={onClose} className="rounded-full p-2 text-[#526071]">
            <X className="h-4 w-4" />
          </button>
        </div>
        <p className="mt-1 text-xs text-[#526071]">Draw your signature once and stamp it on any page.</p>
        <div className="mt-4 overflow-hidden rounded-2xl border border-slate-900/12 bg-white">
          <canvas
            ref={canvasRef}
            width={600}
            height={220}
            onPointerDown={down}
            onPointerMove={move}
            onPointerUp={up}
            onPointerLeave={up}
            className="h-44 w-full cursor-crosshair touch-none"
          />
        </div>
        <div className="mt-4 flex items-center justify-between">
          <button
            type="button"
            onClick={clear}
            className="flex items-center gap-1.5 rounded-xl px-3 py-2 text-xs font-medium text-[#526071]"
          >
            <RotateCcw className="h-3.5 w-3.5" />
            Clear
          </button>
          <button
            type="button"
            onClick={() => {
              if (canvasRef.current) onSave(canvasRef.current.toDataURL("image/png"));
              onClose();
            }}
            className="rounded-xl bg-[#0A84FF] px-5 py-2.5 text-xs font-semibold text-white"
          >
            Save Signature
          </button>
        </div>
      </div>
    </div>
  );
}

export function CombineFilesModal({
  docs,
  onClose,
  onCombine,
}: {
  docs: ShelfDoc[];
  onClose: () => void;
  onCombine: (selectedIds: string[], title: string) => void;
}) {
  const [selected, setSelected] = useState<string[]>([]);
  const [title, setTitle] = useState("Combined Study Pack");

  const toggle = (id: string) =>
    setSelected((prev) => (prev.includes(id) ? prev.filter((x) => x !== id) : [...prev, id]));

  return (
    <div className="fixed inset-0 z-[70] flex items-center justify-center bg-slate-900/20 p-4 backdrop-blur-sm">
      <div className="glass-dock flex max-h-[82vh] w-full max-w-md flex-col rounded-3xl p-6">
        <div className="flex items-center justify-between">
          <h3 className="font-display text-2xl font-semibold text-[#0F172A]">Combine files</h3>
          <button type="button" onClick={onClose} className="rounded-full p-2 text-[#526071]">
            <X className="h-4 w-4" />
          </button>
        </div>
        <input
          value={title}
          onChange={(e) => setTitle(e.target.value)}
          placeholder="Output file name"
          className="mt-3 w-full rounded-xl border border-slate-900/12 bg-white px-3.5 py-2 text-sm text-[#0F172A]"
        />
        <div className="mt-3 flex-1 space-y-2 overflow-y-auto">
          {docs.map((d) => {
            const on = selected.includes(d.id);
            return (
              <button
                key={d.id}
                type="button"
                onClick={() => toggle(d.id)}
                className={`flex w-full items-center justify-between rounded-2xl border px-3.5 py-2.5 text-left text-sm ${
                  on ? "border-[#0A84FF] bg-[#0A84FF]/10 text-[#0B2E59]" : "border-slate-900/[0.08] bg-white/80 text-[#0F172A]"
                }`}
              >
                <span className="truncate">{d.title}</span>
                {on && <Check className="h-4 w-4 text-[#0A84FF] shrink-0" />}
              </button>
            );
          })}
        </div>
        <button
          type="button"
          disabled={selected.length < 2}
          onClick={() => {
            onCombine(selected, title.trim() || "Combined Document");
            onClose();
          }}
          className="mt-4 w-full rounded-xl bg-[#0A84FF] px-4 py-2.5 text-xs font-semibold text-white disabled:opacity-40"
        >
          Combine {selected.length} files
        </button>
      </div>
    </div>
  );
}

export function FlashcardsModal({
  cards,
  onClose,
}: {
  cards: Array<{ front: string; back: string }>;
  onClose: () => void;
}) {
  const [idx, setIdx] = useState(0);
  const [flipped, setFlipped] = useState(false);
  const card = cards[idx];

  return (
    <div className="fixed inset-0 z-[70] flex items-center justify-center bg-slate-900/20 p-4 backdrop-blur-sm">
      <div className="glass-dock w-full max-w-md rounded-3xl p-6">
        <div className="flex items-center justify-between">
          <h3 className="font-display text-2xl font-semibold text-[#0F172A]">Study Flashcards</h3>
          <button type="button" onClick={onClose} className="rounded-full p-2 text-[#526071]">
            <X className="h-4 w-4" />
          </button>
        </div>
        {!card ? (
          <p className="mt-6 text-sm text-[#526071]">Add notes or bookmarks inside any book to generate flashcards.</p>
        ) : (
          <>
            <button
              type="button"
              onClick={() => setFlipped((v) => !v)}
              className="glass-press mt-4 flex min-h-[190px] w-full flex-col items-center justify-center rounded-2xl border border-slate-900/10 bg-white p-6 text-center shadow-sm"
            >
              <span className="text-[11px] font-medium uppercase tracking-wider text-[#0070E0]">
                {flipped ? "Answer / Excerpt" : "Prompt"}
              </span>
              <p className="mt-3 whitespace-pre-wrap font-display text-xl font-semibold text-[#0F172A]">
                {flipped ? card.back : card.front}
              </p>
              <span className="mt-4 text-xs text-[#7A8699]">Tap to flip</span>
            </button>
            <div className="mt-4 flex items-center justify-between">
              <button
                type="button"
                onClick={() => {
                  setFlipped(false);
                  setIdx((i) => (i - 1 + cards.length) % cards.length);
                }}
                className="rounded-xl bg-white px-4 py-2 text-xs font-medium text-[#0F172A] border border-slate-900/10"
              >
                Prev
              </button>
              <span className="font-mono-tabular text-xs text-[#526071]">
                {idx + 1} / {cards.length}
              </span>
              <button
                type="button"
                onClick={() => {
                  setFlipped(false);
                  setIdx((i) => (i + 1) % cards.length);
                }}
                className="rounded-xl bg-[#0A84FF] px-4 py-2 text-xs font-semibold text-white"
              >
                Next
              </button>
            </div>
          </>
        )}
      </div>
    </div>
  );
}

export function AddToSpaceModal({
  doc,
  spaces,
  onClose,
  onAssign,
}: {
  doc: ShelfDoc;
  spaces: PdfSpace[];
  onClose: () => void;
  onAssign: (spaceId: string) => void;
}) {
  return (
    <div className="fixed inset-0 z-[70] flex items-center justify-center bg-slate-900/20 p-4 backdrop-blur-sm">
      <div className="glass-dock w-full max-w-sm rounded-3xl p-6">
        <div className="flex items-center justify-between">
          <h3 className="font-display text-2xl font-semibold text-[#0F172A]">Add to PDF Space</h3>
          <button type="button" onClick={onClose} className="rounded-full p-2 text-[#526071]">
            <X className="h-4 w-4" />
          </button>
        </div>
        <div className="mt-4 space-y-2">
          {spaces.map((s) => (
            <button
              key={s.id}
              type="button"
              onClick={() => {
                onAssign(s.id);
                onClose();
              }}
              className="flex w-full items-center justify-between rounded-2xl border border-slate-900/[0.08] bg-white/85 px-4 py-3 text-sm font-medium text-[#0F172A]"
            >
              <span>{s.name}</span>
              {doc.spaceId === s.id && <Check className="h-4 w-4 text-[#0A84FF]" />}
            </button>
          ))}
        </div>
      </div>
    </div>
  );
}

export function PasswordModal({
  mode,
  title,
  onClose,
  onSubmit,
}: {
  mode: "set" | "unlock";
  title: string;
  onClose: () => void;
  onSubmit: (pw: string) => void;
}) {
  const [pw, setPw] = useState("");
  return (
    <div className="fixed inset-0 z-[70] flex items-center justify-center bg-slate-900/20 p-4 backdrop-blur-sm">
      <div className="glass-dock w-full max-w-sm rounded-3xl p-6">
        <h3 className="font-display text-2xl font-semibold text-[#0F172A]">
          {mode === "set" ? "Set password" : "Unlock document"}
        </h3>
        <p className="mt-1 truncate text-xs text-[#526071]">{title}</p>
        <input
          type="password"
          value={pw}
          onChange={(e) => setPw(e.target.value)}
          placeholder={mode === "set" ? "New password (leave blank to clear)" : "Enter password"}
          autoFocus
          className="mt-4 w-full rounded-xl border border-slate-900/12 bg-white px-3.5 py-2.5 text-sm text-[#0F172A] focus:border-[#0A84FF] focus:outline-none"
        />
        <div className="mt-4 flex justify-end gap-2">
          <button type="button" onClick={onClose} className="rounded-xl px-4 py-2 text-xs text-[#526071]">
            Cancel
          </button>
          <button
            type="button"
            onClick={() => {
              onSubmit(pw);
              onClose();
            }}
            className="rounded-xl bg-[#0A84FF] px-4 py-2 text-xs font-semibold text-white"
          >
            {mode === "set" ? "Save" : "Unlock"}
          </button>
        </div>
      </div>
    </div>
  );
}
