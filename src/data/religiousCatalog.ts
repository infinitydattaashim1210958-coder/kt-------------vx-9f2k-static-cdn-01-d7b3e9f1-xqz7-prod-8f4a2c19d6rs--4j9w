import type { EvidencePassage } from "../engines/scriptureVerifier";

export interface DatabaseGateRow {
  database: string;
  table: string;
  expectedCount: number;
  verifiedReleaseV1: number;
  role: string;
}

/** Verified exact counts from DATABASE_AUDIT.md (GitHub DB Release v1). */
export const DATABASE_GATE_ROWS: DatabaseGateRow[] = [
  { database: "core.db", table: "vedas", expectedCount: 4, verifiedReleaseV1: 4, role: "Rig, Yajur, Sama, Atharva metadata" },
  { database: "core.db", table: "mantras", expectedCount: 20380, verifiedReleaseV1: 20380, role: "Sanskrit mantras, swara, devata, rishi, chhanda" },
  { database: "core.db", table: "scholars", expectedCount: 115, verifiedReleaseV1: 115, role: "Bhashya scholar pack registry" },
  { database: "core.db", table: "bhashya_presence", expectedCount: 195046, verifiedReleaseV1: 195046, role: "Mantra-to-scholar availability index" },
  { database: "core.db", table: "search_index (FTS5)", expectedCount: 20380, verifiedReleaseV1: 20380, role: "unicode61 full-text index" },
  { database: "ramayana_core.db", table: "kandas", expectedCount: 6, verifiedReleaseV1: 6, role: "Valmiki Ramayana kandas (Uttarakanda excluded)" },
  { database: "ramayana_core.db", table: "sargas", expectedCount: 534, verifiedReleaseV1: 534, role: "Sarga chapter records" },
  { database: "ramayana_core.db", table: "shlokas", expectedCount: 17802, verifiedReleaseV1: 17802, role: "Sanskrit shlokas + FTS5 index" },
];

export interface CorpusCardInfo {
  id: string;
  title: string;
  subtitle: string;
  androidPath: string;
  countSummary: string;
  notes: string;
}

export const RELIGIOUS_CORPORA: CorpusCardInfo[] = [
  {
    id: "vedas",
    title: "Four Vedas",
    subtitle: "ঋগ্বেদ · যজুর্বেদ · সামবেদ · অথর্ববেদ",
    androidPath: "ReaderActivity.kt · CoreDatabase.kt · scripture/vedas.rs",
    countSummary: "4 Vedas · 20,380 Mantras · 115 Scholar packs",
    notes: "Swara marks, devata, rishi, chhanda, and on-demand bhashya packs preserved untouched.",
  },
  {
    id: "ramayana",
    title: "Valmiki Ramayana",
    subtitle: "বাল্মীকি রামায়ণ",
    androidPath: "RamayanaActivity.kt · RamayanaCoreDatabase.kt · scripture/ramayana.rs",
    countSummary: "6 Kandas · 534 Sargas · 17,802 Shlokas",
    notes: "Full FTS5 unicode61 search and kanda/sarga navigation preserved untouched.",
  },
  {
    id: "gita",
    title: "Srimad Bhagavad Gita",
    subtitle: "শ্রীমদ্ভগবদ্গীতা",
    androidPath: "GitaActivity.kt · GitaManifest.kt · GitaBhashyaRepository.kt",
    countSummary: "18 Chapters · 20 Scholar commentary packs",
    notes: "Core verse pack + transliteration + classical scholar commentaries.",
  },
  {
    id: "mahabharata",
    title: "Mahabharata (Kaliprasanna Singha)",
    subtitle: "মহাভারত — কালীপ্রসন্ন সিংহ",
    androidPath: "MahabharataActivity.kt · MahabharataManifest.kt",
    countSummary: "18 Parba on-demand SQLite packs",
    notes: "Bengali prose translation with legacy ID resolver migrated to Rust.",
  },
  {
    id: "library",
    title: "Digital Library & Rabindra Works",
    subtitle: "ডিজিটাল লাইব্রেরি ও রবীন্দ্র রচনাবলী",
    androidPath: "LibraryActivity.kt · FootnoteMarkerInserter.kt · MasterDatabase.kt",
    countSummary: "DB books + HTML books + highlights/bookmarks (DB v3)",
    notes: "Bengali superscript footnote marker insertion verified in Rust & Kotlin.",
  },
  {
    id: "agent",
    title: "শাস্ত্র-সহায়ক (Grounded AI Agent)",
    subtitle: "Puter.js User-Pays · On-Device Evidence",
    androidPath: "AgentActivity.kt · GroundedRetriever.kt · assets/agent/core.js",
    countSummary: "Zero API keys in repo · Deterministic claim verifier",
    notes: "Verifies citations, verbatim quotes, and numeric tokens against retrieved passages before display.",
  },
];

/** Small curated classical passages strictly for demonstrating the real core.js claim verifier in browser. */
export const SAMPLE_STUDY_PASSAGES: EvidencePassage[] = [
  {
    id: "V1",
    source: "veda",
    label: "Rigveda 1.1.1 (Sample)",
    text: "अग्निमीळे पुरोहितं यज्ञस्य देवमृत्विजम्। होतारं रत्नधातमम्॥",
  },
  {
    id: "G2.47",
    source: "gita",
    label: "Bhagavad Gita 2.47 (Sample)",
    text: "कर्मण्येवाधिकारस्ते मा फलेषु कदाचन। मा कर्मफलहेतुर्भूर्मा ते सङ्गोऽस्त्वकर्मणि॥\nকর্মণ্যেবাধিকারস্তে মা ফলেষু কদাচন।",
  },
  {
    id: "U1",
    source: "upanishad",
    label: "Isha Upanishad 1 (Sample)",
    text: "ঈশাবাস্যমিদং সর্বং যৎ কিঞ্চ জগত্যাং জগৎ। তেন ত্যক্তেন ভুঞ্জীথা মা গৃধঃ কস্য স্বিদ্ধনম্॥",
  },
];
