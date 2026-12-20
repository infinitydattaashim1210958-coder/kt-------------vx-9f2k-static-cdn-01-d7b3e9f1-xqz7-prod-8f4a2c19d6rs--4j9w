import React, { useMemo, useState } from "react";
import { BookOpen, ShieldCheck } from "lucide-react";
import {
  DATABASE_GATE_ROWS,
  RELIGIOUS_CORPORA,
  SAMPLE_STUDY_PASSAGES,
} from "../data/religiousCatalog";
import { parseGitaRefs, verifyClaims } from "../engines/scriptureVerifier";

export const ReligiousView: React.FC = () => {
  const [question, setQuestion] = useState("গীতা ২.৪৭ সম্পর্কে বলুন");
  const [claimText, setClaimText] = useState("গীতা ২.৪৭ অনুসারে কর্মেই অধিকার, ফলে নয়।");
  const [citeId, setCiteId] = useState("G2.47");
  const [quoteText, setQuoteText] = useState("कर्मण्येवाधिकारस्ते मा फलेषु कदाचन");

  const passagesById = useMemo(() => {
    const map: Record<string, (typeof SAMPLE_STUDY_PASSAGES)[number]> = {};
    for (const p of SAMPLE_STUDY_PASSAGES) map[p.id] = p;
    return map;
  }, []);

  const parsedRefs = useMemo(() => parseGitaRefs(question), [question]);
  const verifyResult = useMemo(
    () => verifyClaims([{ text: claimText, cites: citeId ? [citeId] : [], quote: quoteText }], passagesById, question),
    [claimText, citeId, quoteText, passagesById, question]
  );

  return (
    <div className="space-y-6">
      <div>
        <h1 className="font-display text-3xl font-semibold text-slate-900 dark:text-slate-100">Religious &amp; Sanskrit Studies</h1>
        <p className="mt-1 text-sm text-slate-600 dark:text-slate-400">
          Swadhyay&apos;s founding core remains fully protected inside the Android Kotlin + Rust UniFFI project. Below is the verified Release v1 database integrity gate and an interactive client-side port of the deterministic <code className="font-mono-tabular">core.js</code> claim verifier.
        </p>
      </div>

      {/* Preserved Corpora */}
      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
        {RELIGIOUS_CORPORA.map((c) => (
          <div key={c.id} className="workspace-surface rounded-xl p-4">
            <div className="flex items-center gap-2 text-xs text-slate-500 dark:text-slate-400">
              <BookOpen className="h-3.5 w-3.5 text-[#B8760A]" />
              <span>{c.subtitle}</span>
            </div>
            <h2 className="mt-2 font-display text-xl font-semibold text-slate-900 dark:text-slate-100">{c.title}</h2>
            <div className="font-mono-tabular mt-1 text-xs font-medium text-[#0A84FF]">{c.countSummary}</div>
            <p className="mt-2 text-xs leading-relaxed text-slate-600 dark:text-slate-400">{c.notes}</p>
            <div className="font-mono-tabular mt-2 truncate text-[11px] text-slate-500 dark:text-slate-500">{c.androidPath}</div>
          </div>
        ))}
      </div>

      {/* Database Integrity Gate */}
      <section className="workspace-surface overflow-x-auto rounded-2xl p-5">
        <div className="flex flex-wrap items-center justify-between gap-2 pb-3">
          <div className="flex items-center gap-2">
            <ShieldCheck className="h-4 w-4 text-emerald-600" />
            <h2 className="font-display text-2xl font-semibold text-slate-900 dark:text-slate-100">Database Integrity Gate (Release v1)</h2>
          </div>
          <span className="font-mono-tabular text-xs text-slate-500 dark:text-slate-400">Read-only · Zero mock replacement</span>
        </div>
        <table className="w-full border-collapse text-left text-xs">
          <thead>
            <tr className="border-b border-slate-200 text-slate-500 dark:border-slate-800 dark:text-slate-400">
              <th className="py-2 pr-4">Database</th>
              <th className="py-2 pr-4">Table</th>
              <th className="py-2 pr-4 text-right">Expected</th>
              <th className="py-2 pr-4 text-right">Verified v1</th>
              <th className="py-2">Role</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-200/70 dark:divide-slate-800/70">
            {DATABASE_GATE_ROWS.map((r) => (
              <tr key={`${r.database}-${r.table}`}>
                <td className="font-mono-tabular py-2.5 pr-4 font-medium text-slate-900 dark:text-slate-100">{r.database}</td>
                <td className="font-mono-tabular py-2.5 pr-4 text-slate-700 dark:text-slate-300">{r.table}</td>
                <td className="font-mono-tabular py-2.5 pr-4 text-right text-slate-700 dark:text-slate-300">{r.expectedCount.toLocaleString()}</td>
                <td className="font-mono-tabular py-2.5 pr-4 text-right font-semibold text-emerald-700 dark:text-emerald-400">{r.verifiedReleaseV1.toLocaleString()}</td>
                <td className="py-2.5 text-slate-600 dark:text-slate-400">{r.role}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </section>

      {/* Interactive Claim Verifier Lab (real core.js port) */}
      <section className="workspace-surface rounded-2xl p-5 space-y-4">
        <div>
          <h2 className="font-display text-2xl font-semibold text-slate-900 dark:text-slate-100">শাস্ত্র-সহায়ক Deterministic Claim Verifier</h2>
          <p className="mt-0.5 text-xs text-slate-600 dark:text-slate-400">
            Live port of <code className="font-mono-tabular">app/src/main/assets/agent/core.js</code> running offline against curated sample passages. Verifies valid citations, verbatim quotes, and numeric tokens — zero hallucinated claims pass.
          </p>
        </div>

        <div className="grid gap-3 sm:grid-cols-2">
          <label className="block text-xs text-slate-600 dark:text-slate-400">
            User Question (tests Bengali/Latin Gita ref parser)
            <input value={question} onChange={(e) => setQuestion(e.target.value)} className="mt-1 w-full rounded-lg border border-slate-200 bg-white px-3 py-2 text-xs text-slate-900 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-100" />
          </label>
          <label className="block text-xs text-slate-600 dark:text-slate-400">
            Cited Sample Passage
            <select value={citeId} onChange={(e) => setCiteId(e.target.value)} className="mt-1 w-full rounded-lg border border-slate-200 bg-white px-3 py-2 text-xs text-slate-900 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-100">
              {SAMPLE_STUDY_PASSAGES.map((p) => (
                <option key={p.id} value={p.id}>[{p.id}] {p.label}</option>
              ))}
              <option value="INVALID">INVALID (test drop)</option>
            </select>
          </label>
          <label className="block text-xs text-slate-600 dark:text-slate-400">
            Candidate Claim
            <input value={claimText} onChange={(e) => setClaimText(e.target.value)} className="mt-1 w-full rounded-lg border border-slate-200 bg-white px-3 py-2 text-xs text-slate-900 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-100" />
          </label>
          <label className="block text-xs text-slate-600 dark:text-slate-400">
            Verbatim Quote (checked normalized)
            <input value={quoteText} onChange={(e) => setQuoteText(e.target.value)} className="mt-1 w-full rounded-lg border border-slate-200 bg-white px-3 py-2 text-xs text-slate-900 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-100" />
          </label>
        </div>

        <div className="grid gap-3 sm:grid-cols-2 text-xs">
          <div className="rounded-xl border border-slate-200 p-3 dark:border-slate-800">
            <div className="font-semibold text-slate-900 dark:text-slate-100">Parsed Gita References</div>
            <div className="font-mono-tabular mt-1 text-slate-600 dark:text-slate-400">
              {parsedRefs.length === 0 ? "None detected" : parsedRefs.map((r) => `Chapter ${r.chapter}, Verse ${r.verse}`).join(" · ")}
            </div>
          </div>
          <div className="rounded-xl border border-slate-200 p-3 dark:border-slate-800">
            <div className="font-semibold text-slate-900 dark:text-slate-100">Verification Verdict</div>
            {verifyResult.verified.length > 0 ? (
              <div className="mt-1 font-medium text-emerald-700 dark:text-emerald-400">
                PASS — Claim passed citation, quote, and numeric checks.
              </div>
            ) : (
              <div className="mt-1 font-medium text-red-700 dark:text-red-400">
                DROPPED — Reason: {verifyResult.dropped.map((d) => d.reason).join(", ")}
              </div>
            )}
          </div>
        </div>
      </section>
    </div>
  );
};
