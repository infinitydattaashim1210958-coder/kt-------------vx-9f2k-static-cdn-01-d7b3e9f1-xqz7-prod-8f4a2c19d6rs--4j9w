/**
 * Direct TypeScript port of the pure deterministic claim verification and
 * scripture reference parsing logic from `app/src/main/assets/agent/core.js`.
 * Zero external network calls, zero LLM dependency, 100% deterministic.
 */

const BN_DIGITS = "০১২৩৪৫৬৭৮৯";
const DV_DIGITS = "०१२३४५६७८९";

export function digitsToAscii(s: string): string {
  return String(s)
    .replace(/[০-৯]/g, (c) => String(BN_DIGITS.indexOf(c)))
    .replace(/[०-९]/g, (c) => String(DV_DIGITS.indexOf(c)));
}

export function normForMatch(s: string): string {
  return String(s ?? "")
    .normalize("NFC")
    .replace(/[\s\u200b-\u200d\u2060\ufeff]+/g, "")
    .replace(/[।॥|"'“”‘’«»‹›(){}\[\]<>.,;:!?\-–—…·•*_~`]/g, "")
    .toLowerCase();
}

export function numberTokens(s: string): string[] {
  return digitsToAscii(s).match(/\d+(?:[.:]\d+)*/g) ?? [];
}

export interface GitaRef {
  chapter: number;
  verse: number;
}

export function parseGitaRefs(question: string): GitaRef[] {
  const q = digitsToAscii(question);
  const refs: GitaRef[] = [];
  const re1 = /(?:গীতা|গীতার|gita|geeta)\s*(\d{1,2})\s*[.:\-]\s*(\d{1,3})/gi;
  let m: RegExpExecArray | null;
  while ((m = re1.exec(q)) !== null) {
    refs.push({ chapter: Number(m[1]), verse: Number(m[2]) });
  }
  const re2 =
    /(?:গীতা|গীতার|gita|geeta)[^\d]{0,12}(\d{1,2})\s*(?:অধ্যায়|chapter)[^\d]{0,12}(\d{1,3})\s*(?:শ্লোক|verse)/gi;
  while ((m = re2.exec(q)) !== null) {
    refs.push({ chapter: Number(m[1]), verse: Number(m[2]) });
  }
  const seen = new Set<string>();
  return refs.filter((r) => {
    const k = `${r.chapter}:${r.verse}`;
    if (seen.has(k) || r.chapter < 1 || r.chapter > 18) return false;
    seen.add(k);
    return true;
  });
}

export interface EvidencePassage {
  id: string;
  source: string;
  label: string;
  text: string;
}

export interface ClaimInput {
  text: string;
  cites: string[];
  quote?: string;
}

export interface DroppedClaim {
  text: string;
  reason: string;
}

export function verifyClaims(
  claims: ClaimInput[],
  passagesById: Record<string, EvidencePassage>,
  question = ""
): { verified: ClaimInput[]; dropped: DroppedClaim[] } {
  const verified: ClaimInput[] = [];
  const dropped: DroppedClaim[] = [];
  const qNums = numberTokens(question);

  for (const c of claims) {
    const text = (c.text ?? "").trim();
    if (!text) {
      dropped.push({ text: "", reason: "empty" });
      continue;
    }
    const cites = Array.from(new Set((c.cites ?? []).map(String).filter((id) => Boolean(passagesById[id]))));
    if (cites.length === 0) {
      dropped.push({ text, reason: "no_valid_citation" });
      continue;
    }
    const evidence = cites.map((id) => `${passagesById[id].text} ${passagesById[id].label}`).join(" ");
    const evNorm = normForMatch(evidence);
    const quote = (c.quote ?? "").trim();
    if (quote) {
      const qn = normForMatch(quote);
      if (qn.length < 2 || !evNorm.includes(qn)) {
        dropped.push({ text, reason: "quote_not_in_passage" });
        continue;
      }
    }
    const evNums = numberTokens(evidence);
    const bad = numberTokens(text).filter((n) => !evNums.includes(n) && !qNums.includes(n));
    if (bad.length > 0) {
      dropped.push({ text, reason: `number_not_in_evidence:${bad.join(",")}` });
      continue;
    }
    verified.push({ text, cites, quote });
  }

  return { verified, dropped };
}
