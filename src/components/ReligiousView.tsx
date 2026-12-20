import React, { useCallback, useEffect, useMemo, useRef, useState } from "react";
import { AlertCircle, Check, Copy, RotateCcw, Search, ShieldCheck } from "lucide-react";
import {
  DATABASE_GATE_ROWS,
  RELIGIOUS_CORPORA,
  SAMPLE_STUDY_PASSAGES,
} from "../data/religiousCatalog";
import { parseGitaRefs, verifyClaims } from "../engines/scriptureVerifier";

type CorpusFilter = "all" | "veda" | "ramayana";

interface BridgeResult {
  id: string;
  corpus: "veda" | "ramayana" | "gita" | "upanishad";
  sourceId: string;
  reference: string;
  shloka: string;
  answerBn: string;
  meaningEn: string;
}

declare global {
  interface Window {
    AgentBridge?: {
      retrieve?: (query: string, corpus?: string) => string | Promise<string>;
    };
  }
}

const PREVIEW_RESULTS: BridgeResult[] = [
  {
    id: "V1",
    corpus: "veda",
    sourceId: "core.db:rigveda:1.1.1",
    reference: "ঋগ্বেদ ১.১.১ · Rigveda 1.1.1",
    shloka: "अग्निमीळे पुरोहितं यज्ञस्य देवमृत्विजम्।\nहोतारं रत्नधातमम्॥",
    answerBn:
      "ঋগ্বেদের প্রথম মন্ত্রে অগ্নিকে যজ্ঞের পুরোহিত, দীপ্তিমান দেবতা, ঋত্বিক, হোতা ও রত্নধারণকারী হিসেবে স্তুতি করা হয়েছে।",
    meaningEn:
      "I praise Agni, the priest of the sacrifice, the radiant deity, the minister, the invoker, and the bestower of treasure.",
  },
  {
    id: "R1",
    corpus: "ramayana",
    sourceId: "ramayana_core.db:balakanda:1.1",
    reference: "বালকাণ্ড ১.১ · Valmiki Ramayana 1.1.1",
    shloka: "तपःस्वाध्यायनिरतं तपस्वी वाग्विदां वरम्।\nनारदं परिपप्रच्छ वाल्मीकिर्मुनिपुङ्गवम्॥",
    answerBn:
      "তপস্যা ও স্বাধ্যায়-নিরত মহর্ষি বাল্মীকি বাক্যবিশারদ শ্রেষ্ঠ মুনি নারদকে ধর্ম ও গুণসম্পন্ন আদর্শ পুরুষের বিষয়ে প্রশ্ন করলেন।",
    meaningEn:
      "The ascetic Valmiki inquired of Narada, the foremost among sages eloquent in speech, devoted to austerity and scriptural study.",
  },
  {
    id: "G2.47",
    corpus: "gita",
    sourceId: "core.db:gita:2.47",
    reference: "শ্রীমদ্ভগবদ্গীতা ২.৪৭ · Bhagavad Gita 2.47",
    shloka: "कर्मण्येवाधिकारस्ते मा फलेषु कदाचन।\nमा कर्मफलहेतुर्भूर्मा ते सङ्गोऽस्त्वकर्मणि॥",
    answerBn:
      "কর্মণ্যেবাধিকারস্তে মা ফলেষু কদাচন—এই শ্লোকে নিষ্কাম কর্মের শিক্ষা দেওয়া হয়েছে: মানুষের অধিকার কেবল কর্মে, কর্মফলে নয়।",
    meaningEn:
      "You have a right to action alone, never to its fruits. Let not the fruit of action be your motive, nor let there be attachment to inaction.",
  },
  {
    id: "U1",
    corpus: "upanishad",
    sourceId: "core.db:isha:1",
    reference: "ঈশোপনিষদ ১ · Isha Upanishad 1",
    shloka: "ঈশাবাস্যমিদং সর্বং যৎ কিঞ্চ জগত্যাং জগৎ।\nতেন ত্যক্তেন ভুঞ্জীথা মা গৃধঃ কস্য স্বিদ্ধনম্॥",
    answerBn:
      "এই জগতে যা কিছু গতিশীল, সবই ঈশ্বরের দ্বারা পরিব্যাপ্ত। তাই ত্যাগের মধ্য দিয়ে ভোগ করো এবং অন্যের ধনে লোভ করো না।",
    meaningEn:
      "All this—whatever moves in this moving universe—is enveloped by the Divine. Enjoy through renunciation; do not covet anyone’s wealth.",
  },
];

const SpinnerSvg: React.FC = () => (
  <svg
    className="h-4 w-4 shrink-0"
    viewBox="0 0 24 24"
    fill="none"
    aria-hidden="true"
  >
    <circle
      cx="12"
      cy="12"
      r="9"
      stroke="currentColor"
      strokeOpacity="0.28"
      strokeWidth="2.5"
    />
    <g className="sw-spinner-ring">
      <path
        d="M12 3a9 9 0 0 1 9 9"
        stroke="currentColor"
        strokeWidth="2.5"
        strokeLinecap="round"
      />
    </g>
  </svg>
);

export const ReligiousView: React.FC = () => {
  // Corpus filter synced with URL query parameter
  const [corpus, setCorpus] = useState<CorpusFilter>(() => {
    if (typeof window === "undefined") return "all";
    const param = new URLSearchParams(window.location.search).get("corpus");
    return param === "veda" || param === "ramayana" ? param : "all";
  });

  useEffect(() => {
    if (typeof window === "undefined") return;
    const url = new URL(window.location.href);
    if (corpus === "all") {
      url.searchParams.delete("corpus");
    } else {
      url.searchParams.set("corpus", corpus);
    }
    window.history.replaceState({}, "", url.toString());
  }, [corpus]);

  // Shastra-Sahayak Grounded Query State
  const [searchQuery, setSearchQuery] = useState("কর্ম");
  const [validationError, setValidationError] = useState<string | null>(null);
  const [isSearching, setIsSearching] = useState(false);
  const [showSpinner, setShowSpinner] = useState(false);
  const [searchError, setSearchError] = useState<string | null>(null);
  const [results, setResults] = useState<BridgeResult[]>(PREVIEW_RESULTS);
  const [hasSearched, setHasSearched] = useState(false);
  const [copiedId, setCopiedId] = useState<string | null>(null);
  const [liveMessage, setLiveMessage] = useState("");
  const inputRef = useRef<HTMLTextAreaElement | null>(null);

  const hasNativeBridge = typeof window !== "undefined" && Boolean(window.AgentBridge?.retrieve);

  // Claim Verifier State (real core.js port)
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
    () =>
      verifyClaims(
        [{ text: claimText, cites: citeId ? [citeId] : [], quote: quoteText }],
        passagesById,
        question
      ),
    [claimText, citeId, quoteText, passagesById, question]
  );

  const runRetrieval = useCallback(
    async (rawQuery: string, selectedCorpus: CorpusFilter) => {
      const cleaned = rawQuery.trim();
      if (!cleaned) {
        setValidationError("অনুগ্রহ করে একটি প্রশ্ন, শব্দ বা শ্লোকের রেফারেন্স লিখুন।");
        inputRef.current?.focus();
        return;
      }

      setValidationError(null);
      setSearchError(null);
      setIsSearching(true);
      setHasSearched(true);
      const startedAt = Date.now();
      const delayTimer = window.setTimeout(() => setShowSpinner(true), 180);

      try {
        let matched: BridgeResult[] = [];
        if (window.AgentBridge?.retrieve) {
          const payload = await window.AgentBridge.retrieve(cleaned, selectedCorpus);
          const parsed = JSON.parse(payload) as BridgeResult[];
          matched = Array.isArray(parsed) ? parsed : [];
        } else {
          // Graceful browser preview fallback (no API keys, read-only sample corpus)
          const q = cleaned.toLowerCase();
          matched = PREVIEW_RESULTS.filter((item) => {
            const corpusOk =
              selectedCorpus === "all" ||
              (selectedCorpus === "veda" &&
                (item.corpus === "veda" || item.corpus === "gita" || item.corpus === "upanishad")) ||
              (selectedCorpus === "ramayana" && item.corpus === "ramayana");
            if (!corpusOk) return false;
            return (
              item.reference.toLowerCase().includes(q) ||
              item.answerBn.toLowerCase().includes(q) ||
              item.meaningEn.toLowerCase().includes(q) ||
              item.shloka.toLowerCase().includes(q) ||
              item.sourceId.toLowerCase().includes(q) ||
              q === "বেদ" ||
              q === "রামায়ণ" ||
              q === "রামায়ণ" ||
              q === "শাস্ত্র"
            );
          });
        }

        // Enforce 350ms minimum duration when spinner became visible to avoid flicker
        const elapsed = Date.now() - startedAt;
        if (elapsed < 380) {
          await new Promise((resolve) => window.setTimeout(resolve, 380 - elapsed));
        }

        setResults(matched);
        setLiveMessage(
          matched.length > 0
            ? `${matched.length}টি যাচাইকৃত উৎস পাওয়া গেছে।`
            : "এই অনুসন্ধানে কোনো নমুনা শ্লোক পাওয়া যায়নি।"
        );
      } catch (err) {
        setSearchError(
          err instanceof Error
            ? err.message
            : "অনুসন্ধান সম্পন্ন করা যায়নি। পুনরায় চেষ্টা করুন।"
        );
        setLiveMessage("অনুসন্ধানে ত্রুটি ঘটেছে।");
      } finally {
        window.clearTimeout(delayTimer);
        setShowSpinner(false);
        setIsSearching(false);
      }
    },
    []
  );

  const handleCopyShloka = useCallback(async (item: BridgeResult) => {
    const content = `${item.shloka}\n— ${item.reference} (${item.sourceId})`;
    try {
      await navigator.clipboard.writeText(content);
    } catch {
      const helper = document.createElement("textarea");
      helper.value = content;
      document.body.appendChild(helper);
      helper.select();
      document.execCommand("copy");
      document.body.removeChild(helper);
    }
    setCopiedId(item.id);
    setLiveMessage(`${item.reference} অনুলিপি করা হয়েছে।`);
    window.setTimeout(() => {
      setCopiedId((curr) => (curr === item.id ? null : curr));
    }, 2200);
  }, []);

  const visibleDefaultResults = useMemo(() => {
    if (hasSearched) return results;
    return PREVIEW_RESULTS.filter((item) => {
      if (corpus === "all") return true;
      if (corpus === "veda") return item.corpus !== "ramayana";
      return item.corpus === "ramayana";
    });
  }, [hasSearched, results, corpus]);

  return (
    <div className="space-y-12">
      {/* Page Title & Live Region */}
      <header className="space-y-3 border-b border-[var(--border-hairline)] pb-6">
        <div className="flex flex-wrap items-center gap-2 text-xs text-[var(--text-muted)]">
          <span translate="no">স্বাধ্যায় · শাস্ত্র-সহায়ক</span>
          <span aria-hidden="true">·</span>
          <span className="font-mono-tabular" translate="no">
            {hasNativeBridge ? "AgentBridge connected" : "Preview sample mode"}
          </span>
        </div>
        <h1 className="font-display text-3xl font-semibold tracking-tight text-[var(--text-ink)] sm:text-4xl">
          Scriptures &amp; Grounded Agent
        </h1>
        <p className="max-w-[68ch] text-base leading-[1.7] text-[var(--text-body)]">
          Read verified Vedic and Ramayana sample passages, run deterministic citation checks, and inspect the protected Release&nbsp;v1 database counts.
          No API keys are embedded in this client.
        </p>
        <div className="sr-only" aria-live="polite" aria-atomic="true">
          {liveMessage}
        </div>
      </header>

      {/* Shastra-Sahayak Grounded Query Studio */}
      <section aria-labelledby="agent-heading" className="workspace-surface rounded-[14px] p-6 sm:p-8">
        <div className="flex flex-wrap items-baseline justify-between gap-3 border-b border-[var(--border-hairline)] pb-5">
          <div>
            <h2 id="agent-heading" className="font-display text-2xl font-semibold text-[var(--text-ink)]">
              শাস্ত্র-সহায়ক অনুসন্ধান
            </h2>
            <p className="mt-1 text-sm text-[var(--text-muted)]">
              Search curated sample entries from{" "}
              <span className="font-mono-tabular" translate="no">core.db</span> (4&nbsp;Vedas, 20,380&nbsp;mantras) and{" "}
              <span className="font-mono-tabular" translate="no">ramayana_core.db</span> (6&nbsp;Kandas, 17,802&nbsp;shlokas).
            </p>
          </div>

          {/* Corpus Filter Segmented Control */}
          <div
            role="radiogroup"
            aria-label="Filter corpus"
            className="inline-flex items-center gap-1 rounded-[10px] border border-[var(--border-hairline)] bg-[var(--bg-sunken)] p-1"
          >
            {(
              [
                { id: "all", label: "উভয়" },
                { id: "veda", label: "বেদ ও গীতা" },
                { id: "ramayana", label: "রামায়ণ" },
              ] as const
            ).map((opt) => {
              const active = corpus === opt.id;
              return (
                <button
                  key={opt.id}
                  type="button"
                  role="radio"
                  aria-checked={active}
                  onClick={() => {
                    setCorpus(opt.id);
                    setHasSearched(false);
                  }}
                  className={`min-h-[38px] whitespace-nowrap rounded-[7px] px-3.5 text-sm font-medium transition-colors sm:min-h-[32px] sm:text-xs ${
                    active
                      ? "bg-[var(--bg-card)] text-[var(--primary)] shadow-xs"
                      : "text-[var(--text-muted)] hover:text-[var(--text-ink)]"
                  }`}
                >
                  {opt.label}
                </button>
              );
            })}
          </div>
        </div>

        {/* Query Form */}
        <form
          className="mt-6 space-y-3"
          noValidate
          onSubmit={(e) => {
            e.preventDefault();
            void runRetrieval(searchQuery, corpus);
          }}
        >
          <div className="flex flex-wrap items-baseline justify-between gap-2">
            <label
              htmlFor="shastra-query"
              className="text-sm font-medium text-[var(--text-ink)]"
            >
              আপনার প্রশ্ন বা অনুসন্ধান শব্দ
            </label>
            <span className="text-xs text-[var(--text-muted)]">
              Cmd/Ctrl + Enter দিয়ে অনুসন্ধান করুন
            </span>
          </div>

          <div className="flex flex-col gap-3 sm:flex-row sm:items-start">
            <div className="min-w-0 flex-1">
              <textarea
                id="shastra-query"
                ref={inputRef}
                rows={2}
                value={searchQuery}
                onChange={(e) => {
                  setSearchQuery(e.target.value);
                  if (validationError) setValidationError(null);
                }}
                onKeyDown={(e) => {
                  if ((e.metaKey || e.ctrlKey) && e.key === "Enter") {
                    e.preventDefault();
                    void runRetrieval(searchQuery, corpus);
                  }
                }}
                placeholder="যেমন: কর্ম, অগ্নি, বাল্মীকি, Gita 2.47…"
                aria-invalid={Boolean(validationError)}
                aria-describedby={validationError ? "shastra-query-error" : undefined}
                className="sw-input resize-y"
              />
              {validationError && (
                <p
                  id="shastra-query-error"
                  role="alert"
                  className="mt-1.5 flex items-center gap-1.5 text-sm text-[var(--status-error)]"
                >
                  <AlertCircle className="h-4 w-4 shrink-0" aria-hidden="true" />
                  <span>{validationError}</span>
                </p>
              )}
            </div>

            <div className="flex shrink-0 items-center gap-2">
              <button
                type="submit"
                disabled={isSearching}
                className="btn-primary btn-press w-full sm:w-auto"
              >
                {showSpinner ? (
                  <SpinnerSvg />
                ) : (
                  <Search className="h-4 w-4" aria-hidden="true" />
                )}
                <span>{isSearching ? "খোঁজা হচ্ছে…" : "মন্ত্র খুঁজুন"}</span>
              </button>
              {hasSearched && (
                <button
                  type="button"
                  onClick={() => {
                    setSearchQuery("");
                    setHasSearched(false);
                    setValidationError(null);
                    setSearchError(null);
                    setResults(PREVIEW_RESULTS);
                    inputRef.current?.focus();
                  }}
                  className="btn-secondary btn-press min-w-[44px] px-3"
                  aria-label="Reset search"
                >
                  <RotateCcw className="h-4 w-4" aria-hidden="true" />
                </button>
              )}
            </div>
          </div>
        </form>

        {/* Grounded Results Area (Hairline-separated, ZERO nested card-in-card boxes) */}
        <div className="mt-8 border-t border-[var(--border-hairline)] pt-6">
          {isSearching ? (
            <div className="space-y-6" aria-busy="true" aria-label="Loading scripture passages">
              {[0, 1].map((idx) => (
                <div key={idx} className="space-y-3 border-b border-[var(--border-hairline)] pb-6 last:border-b-0">
                  <div className="h-4 w-48 animate-pulse rounded bg-[var(--bg-sunken)]" />
                  <div className="h-14 w-full animate-pulse rounded bg-[var(--bg-sunken)]" />
                  <div className="h-4 w-3/4 animate-pulse rounded bg-[var(--bg-sunken)]" />
                </div>
              ))}
            </div>
          ) : searchError ? (
            <div
              role="alert"
              className="flex flex-col items-start justify-between gap-4 rounded-[10px] bg-[var(--status-error-soft)] p-5 sm:flex-row sm:items-center"
            >
              <div className="text-sm text-[var(--status-error)]">{searchError}</div>
              <button
                type="button"
                onClick={() => void runRetrieval(searchQuery, corpus)}
                className="btn-secondary btn-press"
              >
                পুনরায় চেষ্টা করুন
              </button>
            </div>
          ) : visibleDefaultResults.length === 0 ? (
            <div className="py-10 text-center">
              <p className="text-base font-medium text-[var(--text-ink)]">
                এই অনুসন্ধানে কোনো নমুনা শ্লোক পাওয়া যায়নি।
              </p>
              <p className="mt-1.5 text-sm text-[var(--text-muted)]">
                চেষ্টা করুন: “কর্ম”, “অগ্নি”, “বাল্মীকি”, “Gita 2.47”, বা ফিল্টার পরিবর্তন করে “উভয়” নির্বাচন করুন।
              </p>
            </div>
          ) : (
            <div className="divide-y divide-[var(--border-hairline)]">
              {visibleDefaultResults.map((item) => {
                const isCopied = copiedId === item.id;
                return (
                  <article key={item.id} className="py-6 first:pt-0 last:pb-0">
                    <div className="flex flex-wrap items-start justify-between gap-3">
                      <div className="space-y-1">
                        <div className="text-sm font-medium text-[var(--text-ink)]">
                          {item.reference}
                        </div>
                        <div
                          className="font-mono-tabular text-xs text-[var(--text-muted)]"
                          translate="no"
                        >
                          {item.sourceId}
                        </div>
                      </div>
                      <button
                        type="button"
                        onClick={() => void handleCopyShloka(item)}
                        className="inline-flex min-h-[44px] items-center gap-1.5 rounded-[8px] px-3 text-xs font-medium text-[var(--text-body)] transition-colors hover:bg-[var(--bg-sunken)] hover:text-[var(--text-ink)] sm:min-h-[34px]"
                        aria-label={`Copy shloka from ${item.reference}`}
                      >
                        {isCopied ? (
                          <>
                            <Check className="h-4 w-4 text-[var(--status-grounded)]" aria-hidden="true" />
                            <span className="text-[var(--status-grounded)]">অনুলিপি হয়েছে</span>
                          </>
                        ) : (
                          <>
                            <Copy className="h-4 w-4" aria-hidden="true" />
                            <span>শ্লোক অনুলিপি</span>
                          </>
                        )}
                      </button>
                    </div>

                    <blockquote
                      className="font-scripture mt-4 whitespace-pre-line rounded-[10px] bg-[var(--bg-sunken)] px-5 py-4 text-xl sm:text-[22px]"
                      translate="no"
                    >
                      {item.shloka}
                    </blockquote>

                    <p className="mt-4 max-w-[68ch] text-base leading-[1.75] text-[var(--text-ink)]">
                      {item.answerBn}
                    </p>
                    <p className="mt-1.5 max-w-[68ch] text-sm leading-[1.65] text-[var(--text-muted)]">
                      {item.meaningEn}
                    </p>
                  </article>
                );
              })}
            </div>
          )}
        </div>
      </section>

      {/* Preserved Corpora Directory (single-elevation hairline grid) */}
      <section aria-labelledby="corpora-heading" className="space-y-5">
        <div className="flex flex-wrap items-baseline justify-between gap-2">
          <h2 id="corpora-heading" className="font-display text-2xl font-semibold text-[var(--text-ink)] sm:text-3xl">
            Protected Corpora Architecture
          </h2>
          <span className="text-xs text-[var(--text-muted)]">
            Android Kotlin · Room SQLite · Rust UniFFI
          </span>
        </div>

        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
          {RELIGIOUS_CORPORA.map((c) => (
            <div key={c.id} className="workspace-surface flex flex-col justify-between rounded-[14px] p-5">
              <div>
                <div className="text-xs text-[var(--text-muted)]" translate="no">
                  {c.subtitle}
                </div>
                <h3 className="font-display mt-1.5 text-xl font-semibold text-[var(--text-ink)]">
                  {c.title}
                </h3>
                <div className="font-mono-tabular mt-2 text-xs font-medium text-[var(--primary)]">
                  {c.countSummary}
                </div>
                <p className="mt-3 text-sm leading-[1.65] text-[var(--text-body)]">
                  {c.notes}
                </p>
              </div>
              <div
                className="font-mono-tabular mt-4 truncate border-t border-[var(--border-hairline)] pt-3 text-xs text-[var(--text-muted)]"
                translate="no"
              >
                {c.androidPath}
              </div>
            </div>
          ))}
        </div>
      </section>

      {/* Database Integrity Gate */}
      <section aria-labelledby="db-gate-heading" className="workspace-surface overflow-hidden rounded-[14px] p-6">
        <div className="flex flex-wrap items-center justify-between gap-3 border-b border-[var(--border-hairline)] pb-4">
          <div className="flex items-center gap-2.5">
            <ShieldCheck className="h-5 w-5 shrink-0 text-[var(--status-grounded)]" aria-hidden="true" />
            <h2 id="db-gate-heading" className="font-display text-2xl font-semibold text-[var(--text-ink)]">
              Database Integrity Gate (Release v1)
            </h2>
          </div>
          <span className="font-mono-tabular text-xs text-[var(--text-muted)]">
            Read-only · Zero mock replacement
          </span>
        </div>

        <div className="mt-2 overflow-x-auto">
          <table className="w-full min-w-[600px] border-collapse text-left text-sm">
            <thead>
              <tr className="border-b border-[var(--border-hairline)] text-xs text-[var(--text-muted)]">
                <th scope="col" className="py-3 pr-4 font-medium">Database</th>
                <th scope="col" className="py-3 pr-4 font-medium">Table</th>
                <th scope="col" className="py-3 pr-4 text-right font-medium">Expected</th>
                <th scope="col" className="py-3 pr-4 text-right font-medium">Verified v1</th>
                <th scope="col" className="py-3 font-medium">Role</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-[var(--border-hairline)]">
              {DATABASE_GATE_ROWS.map((r) => (
                <tr key={`${r.database}-${r.table}`} className="transition-colors hover:bg-[var(--bg-sunken)]/60">
                  <td className="font-mono-tabular py-3 pr-4 text-xs font-medium text-[var(--text-ink)]" translate="no">
                    {r.database}
                  </td>
                  <td className="font-mono-tabular py-3 pr-4 text-xs text-[var(--text-body)]" translate="no">
                    {r.table}
                  </td>
                  <td className="font-mono-tabular py-3 pr-4 text-right text-xs text-[var(--text-body)]">
                    {r.expectedCount.toLocaleString()}
                  </td>
                  <td className="font-mono-tabular py-3 pr-4 text-right text-xs font-medium text-[var(--status-grounded)]">
                    {r.verifiedReleaseV1.toLocaleString()}
                  </td>
                  <td className="py-3 text-sm text-[var(--text-body)]">{r.role}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </section>

      {/* Interactive Claim Verifier Lab (real core.js port) */}
      <section aria-labelledby="verifier-heading" className="workspace-surface rounded-[14px] p-6 sm:p-8">
        <div className="border-b border-[var(--border-hairline)] pb-4">
          <h2 id="verifier-heading" className="font-display text-2xl font-semibold text-[var(--text-ink)]">
            Deterministic Claim Verifier
          </h2>
          <p className="mt-1 max-w-[68ch] text-sm text-[var(--text-body)]">
            Live offline port of{" "}
            <code className="font-mono-tabular text-xs" translate="no">app/src/main/assets/agent/core.js</code>{" "}
            checking citation IDs, normalized verbatim quotes, and numeric tokens against sample passages.
          </p>
        </div>

        <div className="mt-6 grid gap-4 sm:grid-cols-2">
          <div>
            <label htmlFor="verifier-question" className="block text-sm font-medium text-[var(--text-ink)]">
              User Question (Bengali/Latin Gita ref parser)
            </label>
            <input
              id="verifier-question"
              value={question}
              onChange={(e) => setQuestion(e.target.value)}
              className="sw-input mt-1.5"
            />
          </div>
          <div>
            <label htmlFor="verifier-cite" className="block text-sm font-medium text-[var(--text-ink)]">
              Cited Sample Passage
            </label>
            <select
              id="verifier-cite"
              value={citeId}
              onChange={(e) => setCiteId(e.target.value)}
              className="sw-input mt-1.5"
            >
              {SAMPLE_STUDY_PASSAGES.map((p) => (
                <option key={p.id} value={p.id}>
                  [{p.id}] {p.label}
                </option>
              ))}
              <option value="INVALID">INVALID (test drop)</option>
            </select>
          </div>
          <div>
            <label htmlFor="verifier-claim" className="block text-sm font-medium text-[var(--text-ink)]">
              Candidate Claim
            </label>
            <input
              id="verifier-claim"
              value={claimText}
              onChange={(e) => setClaimText(e.target.value)}
              className="sw-input mt-1.5"
            />
          </div>
          <div>
            <label htmlFor="verifier-quote" className="block text-sm font-medium text-[var(--text-ink)]">
              Verbatim Quote (checked normalized)
            </label>
            <input
              id="verifier-quote"
              value={quoteText}
              onChange={(e) => setQuoteText(e.target.value)}
              className="sw-input mt-1.5"
            />
          </div>
        </div>

        {/* Hairline result strip (zero nested cards) */}
        <div className="mt-6 grid gap-5 border-t border-[var(--border-hairline)] pt-5 sm:grid-cols-2">
          <div>
            <div className="text-xs font-medium text-[var(--text-muted)]">Parsed Gita References</div>
            <div className="font-mono-tabular mt-1.5 text-sm text-[var(--text-ink)]">
              {parsedRefs.length === 0
                ? "None detected"
                : parsedRefs.map((r) => `Chapter ${r.chapter}, Verse ${r.verse}`).join(" · ")}
            </div>
          </div>
          <div aria-live="polite">
            <div className="text-xs font-medium text-[var(--text-muted)]">Verification Verdict</div>
            {verifyResult.verified.length > 0 ? (
              <div className="mt-1.5 text-sm font-medium text-[var(--status-grounded)]">
                PASS — Citation, verbatim quote, and numeric tokens verified.
              </div>
            ) : (
              <div className="mt-1.5 text-sm font-medium text-[var(--status-error)]">
                DROPPED — Reason: {verifyResult.dropped.map((d) => d.reason).join(", ")}
              </div>
            )}
          </div>
        </div>
      </section>
    </div>
  );
};
