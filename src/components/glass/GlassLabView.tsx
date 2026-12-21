import React, { useState } from "react";
import {
  Anchor,
  BookOpen,
  FileText,
  FolderOpen,
  Home,
  Minus,
  Plus,
  Search,
  Settings,
  SlidersHorizontal,
  Sparkles,
  X,
  ZoomIn,
} from "lucide-react";
import type { GlassPreset } from "../../types/workspace";
import { GlassLensFilterDefs } from "./GlassLensFilterDefs";

type ScenarioId =
  | "drawer-color"
  | "drawer-white"
  | "drawer-dark"
  | "library-cards"
  | "floating-nav"
  | "dockyard-controls"
  | "pdf-white"
  | "pdf-dark"
  | "scripture-reader"
  | "settings-panels";

interface ScenarioMeta {
  id: ScenarioId;
  index: string;
  title: string;
  focus: string;
}

const SCENARIOS: ScenarioMeta[] = [
  { id: "drawer-color", index: "01", title: "Navigation Drawer — Colorful", focus: "Color transmission, curved-edge lensing & Fresnel rim" },
  { id: "drawer-white", index: "02", title: "Navigation Drawer — White Paper", focus: "Mineral-slate hairline & inner bevel (no white-on-white wash)" },
  { id: "drawer-dark", index: "03", title: "Navigation Drawer — Deep Obsidian", focus: "Translucent crystal depth (no opaque grey slab)" },
  { id: "library-cards", index: "04", title: "Library Cards", focus: "Soft Glass layering with legible Sanskrit & Bengali metadata" },
  { id: "floating-nav", index: "05", title: "Floating Navigation Island", focus: "Capsule meniscus rim, contact shadow & active pill lift" },
  { id: "dockyard-controls", index: "06", title: "Dockyard Floating Controls", focus: "Search capsule, action chips & press compression" },
  { id: "pdf-white", index: "07", title: "PDF Toolbar — White Page", focus: "Crisp unblurred page pixels beneath CLEAR_MEDIA bar" },
  { id: "pdf-dark", index: "08", title: "PDF Toolbar — Dark / Night Page", focus: "High-transparency obsidian bar with crisp light ink" },
  { id: "scripture-reader", index: "09", title: "Scripture Reader Controls", focus: "Zero blur on Devanagari/Bengali verses; optical chrome above" },
  { id: "settings-panels", index: "10", title: "Settings Panels & Toggles", focus: "Calm Soft Glass grouping with crisp control contrast" },
];

type ModeColumn = "classic" | "light-glass" | "dark-glass";

const COLUMN_META: Array<{ id: ModeColumn; label: string; hint: string }> = [
  { id: "classic", label: "Classic (Default Off)", hint: "Solid editorial surfaces" },
  { id: "light-glass", label: "Light Liquid Glass", hint: "Mineral-slate rim · low tint" },
  { id: "dark-glass", label: "Dark Liquid Glass", hint: "Obsidian crystal · cool Fresnel" },
];

function updateGlare(e: React.PointerEvent<HTMLElement>) {
  const r = e.currentTarget.getBoundingClientRect();
  if (r.width <= 0 || r.height <= 0) return;
  e.currentTarget.style.setProperty("--lg-mx", `${(((e.clientX - r.left) / r.width) * 100).toFixed(1)}%`);
  e.currentTarget.style.setProperty("--lg-my", `${(((e.clientY - r.top) / r.height) * 100).toFixed(1)}%`);
}

function backdropClass(scenario: ScenarioId, col: ModeColumn): string {
  if (scenario === "drawer-color") {
    return col === "dark-glass"
      ? "bg-gradient-to-br from-[#5a220e] via-[#1c3252] to-[#1a4a3c]"
      : "bg-gradient-to-br from-[#f0a57c] via-[#d7e3f7] to-[#b8e2d0]";
  }
  if (scenario === "drawer-white" || scenario === "pdf-white") {
    return "bg-white text-[#1c1a16]";
  }
  if (scenario === "drawer-dark" || scenario === "pdf-dark") {
    return "bg-[#0e1015] text-[#f4f0e8]";
  }
  if (col === "dark-glass") {
    return "bg-[radial-gradient(circle_at_20%_20%,#3c1f14,transparent_55%),radial-gradient(circle_at_85%_75%,#1c2e4d,transparent_58%),#121110] text-[#f4f0e8]";
  }
  return "bg-[radial-gradient(circle_at_18%_18%,rgba(220,136,84,0.34),transparent_55%),radial-gradient(circle_at_85%_75%,rgba(86,134,196,0.28),transparent_58%),#faf8f3] text-[#1c1a16]";
}

function renderScenarioContent(scenario: ScenarioId, col: ModeColumn) {
  const isClassic = col === "classic";
  const isDark = col === "dark-glass";

  const surfaceBase = (kind: "chrome" | "clear" | "sheet" | "soft") => {
    if (isClassic) {
      return "bg-[#faf8f3] border border-[#e2dacb] text-[#1c1a16] shadow-sm";
    }
    const textCls = isDark ? "text-[#f4f0e8]" : "text-[#1c1a16]";
    if (kind === "clear") return `lg-clear-media lg-lens-clear ${textCls}`;
    if (kind === "sheet") return `lg-menu-sheet lg-lens-sheet ${textCls}`;
    if (kind === "soft") return `lg-soft-glass ${textCls}`;
    return `lg-surface lg-lens-chrome ${textCls}`;
  };

  const decor = !isClassic ? (
    <>
      <span aria-hidden="true" className="lg-specular-layer" />
      <span aria-hidden="true" className="lg-prism-ring" />
    </>
  ) : null;

  const isDrawer = scenario === "drawer-color" || scenario === "drawer-white" || scenario === "drawer-dark";

  if (isDrawer) {
    const behindText =
      scenario === "drawer-dark"
        ? "text-[#e7ecf6]/75"
        : scenario === "drawer-white"
          ? "text-[#2c3038]/75"
          : isDark
            ? "text-white/85"
            : "text-[#1e2430]/85";
    return (
      <div className="relative h-[172px] overflow-hidden p-3">
        {/* Crisp reference lines behind the drawer so transmission & refraction are obvious */}
        <div className={`space-y-1.5 text-[10px] font-medium leading-relaxed ${behindText}`} aria-hidden="true">
          <div className="flex items-center gap-2">
            <span className="h-3.5 w-3.5 rounded-full bg-[#b44c1e]" />
            <span>Bhagavad Gita · Chapter 2 · Verse 47</span>
          </div>
          <div className="flex items-center gap-2">
            <span className="h-3.5 w-3.5 rounded-full bg-[#1f6e4a]" />
            <span>Valmiki Ramayana · Bala Kanda</span>
          </div>
          <div className="h-2.5 w-4/5 rounded-full bg-current opacity-20" />
          <div className="flex gap-1.5 pt-1">
            <span className="h-7 w-12 rounded-md bg-[#c96f32]/85" />
            <span className="h-7 w-12 rounded-md bg-[#3c7ab8]/85" />
            <span className="h-7 w-12 rounded-md bg-[#2f8b6d]/85" />
          </div>
          <p className="pt-1 font-scripture text-[11px]" translate="no">कर्मण्येवाधिकारस्ते मा फलेषु कदाचन</p>
        </div>

        {/* Translucent floating drawer sheet */}
        <div
          onPointerMove={updateGlare}
          className={`absolute inset-y-2.5 left-2.5 flex w-[62%] flex-col rounded-[18px] p-2.5 ${surfaceBase("sheet")}`}
        >
          {decor}
          <div className="relative z-[2] flex h-full flex-col justify-between">
            <div className="flex items-center justify-between border-b border-current/15 pb-1.5">
              <span className="font-display text-sm font-semibold">Swadhyay</span>
              <span className="text-[9px] opacity-65">Menu</span>
            </div>
            <div className="space-y-1 py-1 text-[10px] font-medium">
              <div className="flex items-center gap-1.5 rounded-lg bg-[#b44c1e]/15 px-2 py-1 text-[#d46028]">
                <Home className="h-3 w-3" /> Home
              </div>
              <div className="flex items-center gap-1.5 px-2 py-0.5 opacity-85">
                <Anchor className="h-3 w-3" /> Dockyard
              </div>
              <div className="flex items-center gap-1.5 px-2 py-0.5 opacity-85">
                <BookOpen className="h-3 w-3" /> Scriptures
              </div>
              <div className="flex items-center gap-1.5 px-2 py-0.5 opacity-85">
                <Settings className="h-3 w-3" /> Settings
              </div>
            </div>
          </div>
        </div>
      </div>
    );
  }

  if (scenario === "library-cards") {
    return (
      <div className="relative h-[172px] overflow-hidden p-3">
        <div className="grid grid-cols-2 gap-2.5 pt-2">
          {[
            { title: "রামায়ণ সারসংক্ষেপ", sub: "17,802 shlokas", dot: "bg-[#b44c1e]" },
            { title: "Rigveda Index", sub: "20,380 mantras", dot: "bg-[#2f7f62]" },
          ].map((c) => (
            <div
              key={c.title}
              onPointerMove={updateGlare}
              className={`rounded-[16px] p-3 ${surfaceBase("soft")}`}
            >
              {decor}
              <div className="relative z-[2] space-y-2">
                <span className={`inline-block h-2.5 w-2.5 rounded-full ${c.dot}`} />
                <div className="text-[11px] font-semibold leading-snug">{c.title}</div>
                <div className="font-mono-tabular text-[9px] opacity-70">{c.sub}</div>
              </div>
            </div>
          ))}
        </div>
        <div className="mt-2.5 flex items-center justify-between px-1 text-[10px] opacity-75">
          <span>Sorted by recent</span>
          <span className="font-mono-tabular">2 shown</span>
        </div>
      </div>
    );
  }

  if (scenario === "floating-nav") {
    return (
      <div className="relative flex h-[172px] flex-col justify-end overflow-hidden p-3">
        <div className="absolute inset-x-3 top-3 space-y-2 opacity-75" aria-hidden="true">
          <div className="grid grid-cols-3 gap-2">
            <div className="h-14 rounded-lg bg-[#d46f3b]/70" />
            <div className="h-14 rounded-lg bg-[#3c7eb8]/70" />
            <div className="h-14 rounded-lg bg-[#409675]/70" />
          </div>
          <p className="text-[10px] font-medium">Scrolling manuscript content passes directly behind the floating dock.</p>
          <div className="h-10 rounded-lg bg-gradient-to-r from-[#b44c1e]/45 via-[#d4a24c]/45 to-[#3e7cb1]/45" />
        </div>
        <div
          onPointerMove={updateGlare}
          className={`relative z-10 flex items-center justify-around rounded-full px-2 py-1.5 ${
            isClassic
              ? "border border-[#e2dacb] bg-[#faf8f3] text-[#1c1a16] shadow-sm"
              : `lg-floating-island lg-lens-chrome ${isDark ? "text-[#f4f0e8]" : "text-[#1c1a16]"}`
          }`}
        >
          {decor}
          {[
            { label: "Home", Icon: Home, active: true },
            { label: "Dock", Icon: Anchor, active: false },
            { label: "Files", Icon: FolderOpen, active: false },
            { label: "Read", Icon: BookOpen, active: false },
          ].map(({ label, Icon, active }) => (
            <div
              key={label}
              className={`relative z-[2] flex flex-col items-center gap-0.5 rounded-full px-2.5 py-1 text-[9px] font-medium ${
                active ? "bg-[#b44c1e]/18 text-[#e06a32]" : "opacity-80"
              }`}
            >
              <Icon className="h-3.5 w-3.5" />
              <span>{label}</span>
            </div>
          ))}
        </div>
      </div>
    );
  }

  if (scenario === "dockyard-controls") {
    return (
      <div className="relative flex h-[172px] flex-col justify-between overflow-hidden p-3">
        <div className="space-y-2">
          <div
            onPointerMove={updateGlare}
            className={`flex items-center gap-2 rounded-full px-3 py-1.5 text-[10px] ${surfaceBase("chrome")}`}
          >
            {decor}
            <Search className="relative z-[2] h-3.5 w-3.5 opacity-70" />
            <span className="relative z-[2] opacity-75">Search PDF, DWG, OCR…</span>
          </div>
          <div className="flex flex-wrap gap-1.5 pt-1">
            {["Merge PDF", "OCR Scan", "Compress", "Sign"].map((chip, idx) => (
              <span
                key={chip}
                className={`lg-press inline-flex items-center rounded-full px-2.5 py-1 text-[10px] font-medium ${
                  isClassic
                    ? "border border-[#e2dacb] bg-white text-[#1c1a16]"
                    : idx === 0
                      ? "bg-[#b44c1e] text-white shadow-sm"
                      : `lg-control ${isDark ? "text-[#f4f0e8]" : "text-[#1c1a16]"}`
                }`}
              >
                {chip}
              </span>
            ))}
          </div>
        </div>
        <div className={`rounded-[14px] p-2.5 text-[10px] ${surfaceBase("soft")}`}>
          {decor}
          <div className="relative z-[2] flex items-center justify-between">
            <span className="font-semibold">Recent Dockyard Queue</span>
            <span className="font-mono-tabular opacity-70">3 files</span>
          </div>
        </div>
      </div>
    );
  }

  if (scenario === "pdf-white" || scenario === "pdf-dark") {
    const pageText = scenario === "pdf-dark" ? "text-[#ece8df]" : "text-[#1c1a16]";
    const barText = scenario === "pdf-dark" && !isClassic ? "text-[#f4f0e8]" : isClassic ? "text-[#1c1a16]" : isDark ? "text-[#f4f0e8]" : "text-[#1c1a16]";
    return (
      <div className={`relative flex h-[172px] flex-col justify-between overflow-hidden p-3 ${pageText}`}>
        {/* Crisp unblurred PDF text underneath */}
        <div className="space-y-1 pt-9 text-[10px] leading-[1.55]" translate="no">
          <div className="font-display text-xs font-semibold">Isha Upanishad — Page 1</div>
          <p className="font-scripture">ঈশাবাস্যমিদং সর্বং যৎ কিঞ্চ জগত্যাং জগৎ।</p>
          <p className="opacity-85">All this — whatever moves in this moving world — is enveloped by the Divine.</p>
          <p className="font-mono-tabular text-[9px] opacity-65">PDF pixels stay 100% sharp below floating CLEAR_MEDIA bar.</p>
        </div>

        {/* Top floating CLEAR_MEDIA PDF bar */}
        <div
          onPointerMove={updateGlare}
          className={`absolute inset-x-2.5 top-2.5 flex items-center justify-between rounded-full px-2.5 py-1 text-[10px] ${
            isClassic ? "border border-[#e2dacb] bg-[#faf8f3] text-[#1c1a16] shadow-sm" : `lg-clear-media lg-lens-clear ${barText}`
          }`}
        >
          {decor}
          <span className="relative z-[2] flex items-center gap-1 font-semibold">
            <FileText className="h-3 w-3" /> 1 / 12
          </span>
          <span className="relative z-[2] flex items-center gap-1.5 opacity-90">
            <Minus className="h-3 w-3" />
            <ZoomIn className="h-3 w-3" />
            <Plus className="h-3 w-3" />
          </span>
        </div>

        {/* Bottom floating CLEAR_MEDIA PDF capsule */}
        <div
          onPointerMove={updateGlare}
          className={`relative flex items-center justify-around rounded-full px-2 py-1 text-[9px] font-medium ${
            isClassic ? "border border-[#e2dacb] bg-[#faf8f3] text-[#1c1a16] shadow-sm" : `lg-clear-media lg-lens-clear ${barText}`
          }`}
        >
          {decor}
          {["Thumbs", "Draw", "Note", "Search"].map((t) => (
            <span key={t} className="relative z-[2] px-1.5">
              {t}
            </span>
          ))}
        </div>
      </div>
    );
  }

  if (scenario === "scripture-reader") {
    return (
      <div className="relative flex h-[172px] flex-col justify-between overflow-hidden p-3">
        <div
          onPointerMove={updateGlare}
          className={`flex items-center justify-between rounded-full px-3 py-1 text-[10px] ${surfaceBase("clear")}`}
        >
          {decor}
          <span className="relative z-[2] font-semibold">Bhagavad Gita 2.47</span>
          <span className="relative z-[2] flex items-center gap-1 font-mono-tabular text-[9px] opacity-80">
            <span>A−</span>
            <span>A+</span>
          </span>
        </div>

        <div className="space-y-1.5 px-1 pt-2" translate="no">
          <p className="font-scripture text-[13px] font-medium leading-[1.65]">
            कर्मण्येवाधिकारस्ते मा फलेषु कदाचन।
          </p>
          <p className="font-scripture text-[12px] leading-[1.6] opacity-90">
            কর্মণ্যেবাধিকারস্তে মা ফলেষু কদাচন।
          </p>
          <p className="text-[10px] leading-[1.5] opacity-75">
            Zero blur on scripture typography — optical glass stays strictly on floating controls.
          </p>
        </div>
      </div>
    );
  }

  // settings-panels
  return (
    <div className="relative flex h-[172px] flex-col justify-center gap-2 overflow-hidden p-3">
      <div onPointerMove={updateGlare} className={`rounded-[16px] p-3 ${surfaceBase("soft")}`}>
        {decor}
        <div className="relative z-[2] flex items-center justify-between gap-2">
          <div>
            <div className="flex items-center gap-1.5 text-[11px] font-semibold">
              <SlidersHorizontal className="h-3.5 w-3.5" />
              Liquid Glass Optics
            </div>
            <div className="mt-0.5 text-[9px] opacity-75">Opt-in default OFF · adaptive fallback</div>
          </div>
          <span
            className={`inline-flex h-5 w-9 items-center rounded-full px-0.5 ${
              isClassic ? "bg-[#cfc4b0] justify-start" : "bg-[#b44c1e] justify-end"
            }`}
          >
            <span className="h-4 w-4 rounded-full bg-white shadow" />
          </span>
        </div>
      </div>
      <div onPointerMove={updateGlare} className={`rounded-[14px] p-2.5 text-[10px] ${surfaceBase("chrome")}`}>
        {decor}
        <div className="relative z-[2] flex items-center justify-between">
          <span className="font-medium">Optical Preset</span>
          <span className="font-mono-tabular text-[9px] opacity-80">Standard / Crystal / Frosted</span>
        </div>
      </div>
    </div>
  );
}

export const GlassLabView: React.FC<{ onClose: () => void }> = ({ onClose }) => {
  const [labPreset, setLabPreset] = useState<Exclude<GlassPreset, "lite">>("default");

  return (
    <div
      className="fixed inset-0 z-50 flex flex-col bg-[var(--bg-canvas)] text-[var(--text-body)]"
      role="dialog"
      aria-modal="true"
      aria-label="Liquid Glass Optical Verification Lab"
    >
      <GlassLensFilterDefs enabled />

      {/* Top lab bar */}
      <header className="flex flex-wrap items-center justify-between gap-3 border-b border-[var(--border-hairline)] bg-[var(--bg-surface-solid)] px-4 py-3 lg:px-8">
        <div className="min-w-0">
          <div className="flex items-center gap-2">
            <Sparkles className="h-4 w-4 text-[var(--primary)]" />
            <h1 className="font-display text-xl font-semibold text-[var(--text-ink)] sm:text-2xl">
              Optical Glass Verification Lab
            </h1>
          </div>
          <p className="mt-0.5 text-xs text-[var(--text-muted)]">
            Side-by-side matrix comparing Classic (Off), Light Liquid Glass, and Dark Liquid Glass across all 10 scenarios. Move pointer over surfaces to inspect specular tracking.
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <div className="inline-flex rounded-full border border-[var(--border-hairline)] bg-[var(--bg-sunken)] p-1 text-xs">
            {(["default", "crystal", "frosted"] as const).map((p) => (
              <button
                key={p}
                type="button"
                onClick={() => setLabPreset(p)}
                className={`rounded-full px-3 py-1 font-medium capitalize transition ${
                  labPreset === p
                    ? "bg-[var(--primary)] text-[var(--on-primary)]"
                    : "text-[var(--text-body)] hover:text-[var(--text-ink)]"
                }`}
              >
                {p === "default" ? "Standard" : p}
              </button>
            ))}
          </div>
          <button
            type="button"
            onClick={onClose}
            className="btn-secondary inline-flex items-center gap-1.5"
          >
            <X className="h-4 w-4" />
            <span>Close Lab</span>
          </button>
        </div>
      </header>

      {/* Scrollable 10-scenario matrix */}
      <div className="flex-1 overflow-y-auto px-4 py-6 lg:px-8">
        <div className="mx-auto max-w-[1320px] space-y-8">
          {SCENARIOS.map((sc) => (
            <section
              key={sc.id}
              className="space-y-3 rounded-[16px] border border-[var(--border-hairline)] bg-[var(--bg-card)] p-4 sm:p-5"
            >
              <div className="flex flex-wrap items-baseline justify-between gap-2 border-b border-[var(--border-hairline)] pb-2.5">
                <div className="flex items-baseline gap-2.5">
                  <span className="font-mono-tabular text-xs font-semibold text-[var(--primary)]">
                    {sc.index}
                  </span>
                  <h2 className="font-display text-lg font-semibold text-[var(--text-ink)] sm:text-xl">
                    {sc.title}
                  </h2>
                </div>
                <p className="text-xs text-[var(--text-muted)]">{sc.focus}</p>
              </div>

              <div className="grid gap-3 md:grid-cols-3">
                {COLUMN_META.map((col) => {
                  const scopeAttrs =
                    col.id === "dark-glass"
                      ? { "data-theme": "dark", "data-glass": labPreset, "data-glass-fx": "on" }
                      : col.id === "light-glass"
                        ? { "data-theme": "light", "data-glass": labPreset, "data-glass-fx": "on" }
                        : { "data-theme": "light", "data-glass": "lite", "data-glass-fx": "off" };

                  return (
                    <div key={col.id} className="space-y-1.5">
                      <div className="flex items-baseline justify-between px-0.5 text-[11px]">
                        <span className="font-semibold text-[var(--text-ink)]">{col.label}</span>
                        <span className="text-[10px] text-[var(--text-muted)]">{col.hint}</span>
                      </div>
                      <div
                        {...scopeAttrs}
                        className={`overflow-hidden rounded-[14px] border border-[var(--border-hairline)] ${
                          col.id === "dark-glass" ? "dark lg-lab-force-lens" : col.id === "light-glass" ? "lg-lab-force-lens" : ""
                        } ${backdropClass(sc.id, col.id)}`}
                      >
                        {renderScenarioContent(sc.id, col.id)}
                      </div>
                    </div>
                  );
                })}
              </div>
            </section>
          ))}
        </div>
      </div>
    </div>
  );
};
