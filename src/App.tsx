import { useMemo, useState } from "react";
import parityRaw from "../MIGRATION_PARITY_MATRIX.md?raw";
import archRaw from "../RUST_ARCHITECTURE.md?raw";
import dbAuditRaw from "../DATABASE_AUDIT.md?raw";
import testReportRaw from "../BASELINE_TEST_REPORT.md?raw";
import benchmarkRaw from "../PERFORMANCE_BENCHMARK.md?raw";
import migrationReportRaw from "../RUST_MIGRATION_REPORT.md?raw";

interface ParityRow {
  index: string;
  feature: string;
  original: string;
  target: string;
  status: string;
  evidence: string;
  limitations: string;
}

type DocTab =
  | "matrix"
  | "architecture"
  | "database"
  | "tests"
  | "benchmarks"
  | "report";

function parseParityMatrix(md: string): ParityRow[] {
  const rows: ParityRow[] = [];
  for (const line of md.split("\n")) {
    if (!line.startsWith("| ")) continue;
    const cols = line
      .split("|")
      .slice(1, -1)
      .map((c) => c.trim());
    if (cols.length !== 7) continue;
    if (cols[0] === "#" || cols[0].startsWith("---") || cols[0] === "Status") {
      continue;
    }
    const clean = (value: string) =>
      value.replace(/\*\*/g, "").replace(/`/g, "").trim();
    rows.push({
      index: clean(cols[0]),
      feature: clean(cols[1]),
      original: clean(cols[2]),
      target: clean(cols[3]),
      status: clean(cols[4]),
      evidence: clean(cols[5]),
      limitations: clean(cols[6]),
    });
  }
  return rows;
}

const CORPUS_FACTS = [
  {
    label: "Core Vedas (core.db)",
    value: "4 Vedas · 20,380 Mantras",
    detail: "115 scholars · 381 fields · 195,046 bhashya presence rows · FTS5 unicode61",
  },
  {
    label: "Valmiki Ramayana (ramayana_core.db)",
    value: "6 Kandas · 17,802 Shlokas",
    detail: "534 sargas · shlokas_fts FTS5 index · Release v1 SHA-256 verified",
  },
  {
    label: "Unified Rust Core (swadhyay_core)",
    value: "UniFFI 0.28.3 · rusqlite 0.32.1",
    detail: "Read-only bundled SQLite, Search, GroundedRetriever, Claim Verifier, Migration",
  },
  {
    label: "Android Hybrid Target",
    value: "minSdk 24 · compileSdk 34",
    detail: "arm64-v8a · armeabi-v7a · x86_64 · 16 KB ELF page alignment configured",
  },
];

const DOC_TABS: Array<{ id: DocTab; label: string; title: string; content: string }> = [
  {
    id: "architecture",
    label: "Architecture",
    title: "Kotlin + Rust Hybrid Architecture",
    content: archRaw,
  },
  {
    id: "database",
    label: "Database Audit",
    title: "Verified Release v1 Schemas & Counts",
    content: dbAuditRaw,
  },
  {
    id: "tests",
    label: "Test Baseline",
    title: "Repairs, Checks & CI Verification",
    content: testReportRaw,
  },
  {
    id: "benchmarks",
    label: "Benchmarks",
    title: "Performance & APK Size Protocol",
    content: benchmarkRaw,
  },
  {
    id: "report",
    label: "Migration Report",
    title: "Final Migration & Rollback Report",
    content: migrationReportRaw,
  },
];

export default function App() {
  const parityRows = useMemo(() => parseParityMatrix(parityRaw), []);
  const [activeView, setActiveView] = useState<DocTab>("matrix");
  const [statusFilter, setStatusFilter] = useState<string>("ALL");
  const [searchQuery, setSearchQuery] = useState<string>("");
  const [copiedCmd, setCopiedCmd] = useState<boolean>(false);

  const statusOptions = useMemo(() => {
    const counts = new Map<string, number>();
    for (const r of parityRows) {
      counts.set(r.status, (counts.get(r.status) ?? 0) + 1);
    }
    return ["ALL", ...Array.from(counts.keys())];
  }, [parityRows]);

  const filteredRows = useMemo(() => {
    const q = searchQuery.trim().toLowerCase();
    return parityRows.filter((row) => {
      if (statusFilter !== "ALL" && row.status !== statusFilter) return false;
      if (!q) return true;
      return (
        row.feature.toLowerCase().includes(q) ||
        row.original.toLowerCase().includes(q) ||
        row.target.toLowerCase().includes(q) ||
        row.evidence.toLowerCase().includes(q)
      );
    });
  }, [parityRows, statusFilter, searchQuery]);

  const activeDoc = DOC_TABS.find((t) => t.id === activeView);

  const handleCopyBuildCommand = async () => {
    const cmd = "./rust/build_android.sh && ./gradlew :app:testDevDebugUnitTest :app:assembleDevDebug";
    try {
      await navigator.clipboard.writeText(cmd);
      setCopiedCmd(true);
      window.setTimeout(() => setCopiedCmd(false), 2000);
    } catch {
      setCopiedCmd(false);
    }
  };

  return (
    <div className="min-h-screen bg-[#07080A] text-[#EDE6D6]">
      {/* Top Bar: strict 3-zone editorial header */}
      <header className="border-b border-[#D4A24C]/20 bg-[#07080A]">
        <div className="mx-auto flex max-w-6xl items-center justify-between gap-8 px-6 py-4">
          <a
            href="#overview"
            onClick={(e) => {
              e.preventDefault();
              setActiveView("matrix");
            }}
            className="font-display text-2xl font-semibold tracking-wide text-[#F0C26A] whitespace-nowrap shrink-0"
          >
            Swadhyay · স্বাধ্যায়
          </a>

          <nav
            aria-label="Primary sections"
            className="hidden md:flex items-center gap-6 text-sm text-[#8D92A0]"
          >
            <button
              type="button"
              onClick={() => setActiveView("matrix")}
              className={`whitespace-nowrap shrink-0 transition-colors hover:text-[#EDE6D6] ${
                activeView === "matrix" ? "text-[#F0C26A] underline underline-offset-4" : ""
              }`}
            >
              Parity Matrix
            </button>
            <button
              type="button"
              onClick={() => setActiveView("architecture")}
              className={`whitespace-nowrap shrink-0 transition-colors hover:text-[#EDE6D6] ${
                activeView === "architecture" ? "text-[#F0C26A] underline underline-offset-4" : ""
              }`}
            >
              Architecture
            </button>
            <button
              type="button"
              onClick={() => setActiveView("database")}
              className={`whitespace-nowrap shrink-0 transition-colors hover:text-[#EDE6D6] ${
                activeView === "database" ? "text-[#F0C26A] underline underline-offset-4" : ""
              }`}
            >
              Databases
            </button>
            <button
              type="button"
              onClick={() => setActiveView("tests")}
              className={`whitespace-nowrap shrink-0 transition-colors hover:text-[#EDE6D6] ${
                activeView === "tests" ? "text-[#F0C26A] underline underline-offset-4" : ""
              }`}
            >
              Test Baseline
            </button>
            <button
              type="button"
              onClick={() => setActiveView("report")}
              className={`whitespace-nowrap shrink-0 transition-colors hover:text-[#EDE6D6] ${
                activeView === "report" ? "text-[#F0C26A] underline underline-offset-4" : ""
              }`}
            >
              Migration Report
            </button>
          </nav>

          <button
            type="button"
            onClick={handleCopyBuildCommand}
            className="whitespace-nowrap shrink-0 rounded-lg border border-[#D4A24C]/40 bg-[#14110E] px-4 py-2 text-xs font-medium text-[#F0C26A] transition-colors hover:bg-[#1C1712] focus-visible:outline-2 focus-visible:outline-[#F0C26A]"
          >
            {copiedCmd ? "Copied CI Command" : "Copy CI Command"}
          </button>
        </div>
      </header>

      <main className="mx-auto max-w-6xl px-6 py-10">
        {/* Editorial Hero Banner */}
        <section id="overview" className="border-b border-[#D4A24C]/15 pb-8">
          <p className="text-xs uppercase tracking-widest text-[#8D92A0]">
            Android Application Archive · com.kyronix.swadhyaa · Kotlin + Rust UniFFI
          </p>
          <h1 className="mt-3 max-w-3xl font-display text-4xl font-semibold leading-tight text-[#EDE6D6] sm:text-5xl text-balance">
            Illuminated Scripture Reader &amp; Rust Core Migration Archive
          </h1>
          <p className="mt-4 max-w-2xl text-base leading-relaxed text-[#8D92A0]">
            Companion repository browser for the Swadhyay Android Kotlin + Rust hybrid workspace.
            Inspect the verified Release v1 SQLite corpora, UniFFI 0.28.3 bridge layout, feature
            parity matrix, and CI/NDK build gate directly from repository records.
          </p>

          {/* 4-column verified repository facts strip */}
          <div className="mt-8 grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
            {CORPUS_FACTS.map((fact) => (
              <div
                key={fact.label}
                className="rounded-xl border border-[#D4A24C]/20 bg-[#14110E]/80 p-5"
              >
                <div className="text-xs text-[#8D92A0]">{fact.label}</div>
                <div className="mt-2 font-display text-xl font-semibold text-[#F0C26A]">
                  {fact.value}
                </div>
                <div className="mt-2 text-xs leading-relaxed text-[#8D92A0]">{fact.detail}</div>
              </div>
            ))}
          </div>
        </section>

        {/* Mobile/Tablet section selector */}
        <section className="mt-6 flex flex-wrap items-center gap-2 border-b border-[#D4A24C]/15 pb-6">
          <button
            type="button"
            onClick={() => setActiveView("matrix")}
            className={`whitespace-nowrap shrink-0 rounded-lg px-3.5 py-2 text-xs font-medium transition-colors ${
              activeView === "matrix"
                ? "bg-[#D4A24C] text-[#07080A]"
                : "bg-[#14110E] text-[#8D92A0] hover:text-[#EDE6D6]"
            }`}
          >
            Parity Matrix ({parityRows.length})
          </button>
          {DOC_TABS.map((tab) => (
            <button
              key={tab.id}
              type="button"
              onClick={() => setActiveView(tab.id)}
              className={`whitespace-nowrap shrink-0 rounded-lg px-3.5 py-2 text-xs font-medium transition-colors ${
                activeView === tab.id
                  ? "bg-[#D4A24C] text-[#07080A]"
                  : "bg-[#14110E] text-[#8D92A0] hover:text-[#EDE6D6]"
              }`}
            >
              {tab.label}
            </button>
          ))}
        </section>

        {/* Main Content Area */}
        {activeView === "matrix" ? (
          <section className="mt-8" aria-label="Migration parity matrix">
            <div className="flex flex-col gap-4 sm:flex-row sm:items-end sm:justify-between">
              <div>
                <h2 className="font-display text-3xl font-semibold text-[#EDE6D6]">
                  Feature Parity Matrix
                </h2>
                <p className="mt-1 text-sm text-[#8D92A0]">
                  All {parityRows.length} tracked features parsed live from MIGRATION_PARITY_MATRIX.md
                </p>
              </div>

              <div className="flex flex-wrap items-center gap-2">
                <input
                  type="search"
                  value={searchQuery}
                  onChange={(e) => setSearchQuery(e.target.value)}
                  placeholder="Filter features or files..."
                  aria-label="Filter features or files"
                  className="w-60 rounded-lg border border-[#D4A24C]/25 bg-[#14110E] px-3 py-2 text-xs text-[#EDE6D6] placeholder:text-[#5A5F6C] focus:border-[#D4A24C] focus:outline-none"
                />
              </div>
            </div>

            <div className="mt-4 flex flex-wrap gap-2">
              {statusOptions.map((st) => (
                <button
                  key={st}
                  type="button"
                  onClick={() => setStatusFilter(st)}
                  className={`whitespace-nowrap shrink-0 rounded-lg border px-3 py-1.5 text-xs transition-colors ${
                    statusFilter === st
                      ? "border-[#D4A24C] bg-[#1C1712] text-[#F0C26A]"
                      : "border-[#D4A24C]/15 bg-[#14110E] text-[#8D92A0] hover:text-[#EDE6D6]"
                  }`}
                >
                  {st}
                </button>
              ))}
            </div>

            <div className="mt-6 overflow-x-auto rounded-xl border border-[#D4A24C]/20 bg-[#14110E]/70">
              <table className="w-full border-collapse text-left text-sm">
                <thead>
                  <tr className="border-b border-[#D4A24C]/20 text-xs uppercase tracking-wider text-[#8D92A0]">
                    <th className="px-4 py-3 font-medium">#</th>
                    <th className="px-4 py-3 font-medium">Feature</th>
                    <th className="px-4 py-3 font-medium">Target Split</th>
                    <th className="px-4 py-3 font-medium">Status</th>
                    <th className="px-4 py-3 font-medium">Evidence &amp; Limitations</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-[#D4A24C]/10">
                  {filteredRows.length === 0 ? (
                    <tr>
                      <td colSpan={5} className="px-4 py-8 text-center text-sm text-[#8D92A0]">
                        No features match the selected filter.
                      </td>
                    </tr>
                  ) : (
                    filteredRows.map((row) => (
                      <tr key={row.index} className="align-top hover:bg-[#1C1712]/60">
                        <td className="font-mono-tabular px-4 py-4 text-xs text-[#8D92A0]">
                          {row.index}
                        </td>
                        <td className="px-4 py-4">
                          <div className="font-medium text-[#EDE6D6]">{row.feature}</div>
                          <div className="mt-1 text-xs text-[#8D92A0]">{row.original}</div>
                        </td>
                        <td className="px-4 py-4 text-xs leading-relaxed text-[#EDE6D6]/90">
                          {row.target}
                        </td>
                        <td className="font-mono-tabular whitespace-nowrap px-4 py-4 text-xs font-medium text-[#F0C26A]">
                          {row.status}
                        </td>
                        <td className="px-4 py-4 text-xs leading-relaxed text-[#8D92A0]">
                          <div className="text-[#EDE6D6]/90">{row.evidence}</div>
                          <div className="mt-1.5">{row.limitations}</div>
                        </td>
                      </tr>
                    ))
                  )}
                </tbody>
              </table>
            </div>
          </section>
        ) : (
          <section className="mt-8" aria-label={activeDoc?.title}>
            <div className="flex flex-col gap-2 border-b border-[#D4A24C]/15 pb-4">
              <div className="text-xs uppercase tracking-widest text-[#8D92A0]">
                Repository Document
              </div>
              <h2 className="font-display text-3xl font-semibold text-[#EDE6D6]">
                {activeDoc?.title}
              </h2>
            </div>

            <pre className="mt-6 overflow-x-auto whitespace-pre-wrap rounded-xl border border-[#D4A24C]/20 bg-[#14110E]/80 p-6 font-mono-tabular text-xs leading-relaxed text-[#EDE6D6]/90">
              {activeDoc?.content}
            </pre>
          </section>
        )}
      </main>

      <footer className="mt-12 border-t border-[#D4A24C]/15 py-6 text-center text-xs text-[#8D92A0]">
        <span>Swadhyay (স্বাধ্যায়)</span>
        <span aria-hidden="true" className="mx-2">
          ·
        </span>
        <span>Android Kotlin + Rust UniFFI Hybrid Workspace</span>
      </footer>
    </div>
  );
}
