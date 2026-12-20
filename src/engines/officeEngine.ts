import mammoth from "mammoth";
import JSZip from "jszip";

// ── Column / Cell coordinate helpers ──────────────────────────────────────────

export function colIndexToLetter(index: number): string {
  let n = index;
  let out = "";
  while (n >= 0) {
    out = String.fromCharCode((n % 26) + 65) + out;
    n = Math.floor(n / 26) - 1;
  }
  return out;
}

export function letterToColIndex(letters: string): number {
  let n = 0;
  for (const ch of letters.toUpperCase()) {
    n = n * 26 + (ch.charCodeAt(0) - 64);
  }
  return n - 1;
}

export function parseCellRef(ref: string): { col: number; row: number } | null {
  const m = ref.trim().toUpperCase().match(/^\$?([A-Z]+)\$?(\d+)$/);
  if (!m) return null;
  return { col: letterToColIndex(m[1]), row: Number(m[2]) - 1 };
}

export function expandRange(startRef: string, endRef: string): string[] {
  const a = parseCellRef(startRef);
  const b = parseCellRef(endRef);
  if (!a || !b) return [];
  const c0 = Math.min(a.col, b.col);
  const c1 = Math.max(a.col, b.col);
  const r0 = Math.min(a.row, b.row);
  const r1 = Math.max(a.row, b.row);
  const out: string[] = [];
  for (let r = r0; r <= r1; r++) {
    for (let c = c0; c <= c1; c++) {
      out.push(`${colIndexToLetter(c)}${r + 1}`);
    }
  }
  return out;
}

// ── Zero-eval Spreadsheet Formula Engine ───────────────────────────────────────

type Val = number | string | boolean;

function toNum(v: Val): number {
  if (typeof v === "number") return Number.isFinite(v) ? v : 0;
  if (typeof v === "boolean") return v ? 1 : 0;
  const cleaned = String(v).trim();
  if (!cleaned) return 0;
  const n = Number(cleaned);
  return Number.isFinite(n) ? n : NaN;
}

function toBool(v: Val): boolean {
  if (typeof v === "boolean") return v;
  if (typeof v === "number") return v !== 0;
  return String(v).trim().toUpperCase() === "TRUE" || (String(v).trim() !== "" && String(v).trim() !== "0");
}

function isNumericValue(v: Val): boolean {
  if (typeof v === "number") return Number.isFinite(v);
  if (typeof v === "string" && v.trim() !== "") return Number.isFinite(Number(v.trim()));
  return false;
}

function matchesCriterion(val: Val, criterion: Val): boolean {
  const cs = String(criterion).trim();
  const op = cs.match(/^(>=|<=|<>|!=|>|<|=)(.*)$/);
  if (op) {
    const rhsRaw = op[2].trim();
    const nL = toNum(val);
    const nR = Number(rhsRaw);
    if (Number.isFinite(nL) && Number.isFinite(nR) && rhsRaw !== "") {
      switch (op[1]) {
        case ">": return nL > nR;
        case "<": return nL < nR;
        case ">=": return nL >= nR;
        case "<=": return nL <= nR;
        case "=": return nL === nR;
        case "<>":
        case "!=": return nL !== nR;
      }
    }
    const sL = String(val).toLowerCase();
    const sR = rhsRaw.toLowerCase();
    return op[1] === "<>" || op[1] === "!=" ? sL !== sR : sL === sR;
  }
  return String(val).toLowerCase() === cs.toLowerCase();
}

export function evaluateCell(
  ref: string,
  cells: Record<string, string>,
  visiting: Set<string> = new Set()
): Val {
  const key = ref.toUpperCase();
  const raw = cells[key] ?? "";
  if (!raw.startsWith("=")) {
    const trimmed = raw.trim();
    if (trimmed === "") return "";
    const n = Number(trimmed);
    return Number.isFinite(n) && !/^0\d+/.test(trimmed) ? n : raw;
  }
  if (visiting.has(key)) return "#CYCLE!";
  visiting.add(key);
  try {
    return evaluateFormula(raw.slice(1), cells, visiting);
  } catch (e) {
    return e instanceof Error && e.message.startsWith("#") ? e.message : "#ERR!";
  } finally {
    visiting.delete(key);
  }
}

interface Token {
  type: "num" | "str" | "id" | "op" | "paren" | "comma" | "colon";
  value: string;
}

function tokenizeFormula(expr: string): Token[] {
  const tokens: Token[] = [];
  let i = 0;
  while (i < expr.length) {
    const ch = expr[i];
    if (/\s/.test(ch)) {
      i++;
      continue;
    }
    if (ch === '"') {
      let s = "";
      i++;
      while (i < expr.length) {
        if (expr[i] === '"' && expr[i + 1] === '"') {
          s += '"';
          i += 2;
        } else if (expr[i] === '"') {
          i++;
          break;
        } else {
          s += expr[i++];
        }
      }
      tokens.push({ type: "str", value: s });
      continue;
    }
    if (/[0-9.]/.test(ch)) {
      let s = "";
      while (i < expr.length && /[0-9.]/.test(expr[i])) s += expr[i++];
      tokens.push({ type: "num", value: s });
      continue;
    }
    if (/[A-Za-z_$]/.test(ch)) {
      let s = "";
      while (i < expr.length && /[A-Za-z0-9_$]/.test(expr[i])) s += expr[i++];
      tokens.push({ type: "id", value: s });
      continue;
    }
    const two = expr.slice(i, i + 2);
    if (["<=", ">=", "<>", "!="].includes(two)) {
      tokens.push({ type: "op", value: two });
      i += 2;
      continue;
    }
    if (["+", "-", "*", "/", "^", "=", "<", ">", "&"].includes(ch)) {
      tokens.push({ type: "op", value: ch });
      i++;
      continue;
    }
    if (ch === "(" || ch === ")") {
      tokens.push({ type: "paren", value: ch });
      i++;
      continue;
    }
    if (ch === ",") {
      tokens.push({ type: "comma", value: "," });
      i++;
      continue;
    }
    if (ch === ":") {
      tokens.push({ type: "colon", value: ":" });
      i++;
      continue;
    }
    throw new Error("#SYNTAX!");
  }
  return tokens;
}

export function evaluateFormula(
  expr: string,
  cells: Record<string, string>,
  visiting: Set<string> = new Set()
): Val {
  const tokens = tokenizeFormula(expr);
  let pos = 0;

  const peek = () => tokens[pos];
  const eat = () => tokens[pos++];

  const evalRangeOrExpr = (): Val | Val[] => {
    if (
      peek()?.type === "id" &&
      tokens[pos + 1]?.type === "colon" &&
      tokens[pos + 2]?.type === "id"
    ) {
      const start = eat().value;
      eat(); // :
      const end = eat().value;
      return expandRange(start, end).map((r) => evaluateCell(r, cells, new Set(visiting)));
    }
    return parseComparison();
  };

  const evalRangeRefs = (): string[] => {
    if (
      peek()?.type === "id" &&
      tokens[pos + 1]?.type === "colon" &&
      tokens[pos + 2]?.type === "id"
    ) {
      const start = eat().value;
      eat();
      const end = eat().value;
      return expandRange(start, end);
    }
    throw new Error("#RANGE!");
  };

  const parseComparison = (): Val => {
    let left = parseAddSub();
    while (peek()?.type === "op" && ["=", "<", ">", "<=", ">=", "<>", "!="].includes(peek().value)) {
      const op = eat().value;
      const right = parseAddSub();
      const nL = toNum(left);
      const nR = toNum(right);
      const numeric = Number.isFinite(nL) && Number.isFinite(nR) && left !== "" && right !== "";
      switch (op) {
        case "=": left = numeric ? nL === nR : String(left).toLowerCase() === String(right).toLowerCase(); break;
        case "<>":
        case "!=": left = numeric ? nL !== nR : String(left).toLowerCase() !== String(right).toLowerCase(); break;
        case "<": left = numeric ? nL < nR : String(left) < String(right); break;
        case ">": left = numeric ? nL > nR : String(left) > String(right); break;
        case "<=": left = numeric ? nL <= nR : String(left) <= String(right); break;
        case ">=": left = numeric ? nL >= nR : String(left) >= String(right); break;
      }
    }
    return left;
  };

  const parseAddSub = (): Val => {
    let left = parseMulDiv();
    while (peek()?.type === "op" && ["+", "-", "&"].includes(peek().value)) {
      const op = eat().value;
      const right = parseMulDiv();
      if (op === "&") left = `${left}${right}`;
      else if (op === "+") left = (toNum(left) || 0) + (toNum(right) || 0);
      else left = (toNum(left) || 0) - (toNum(right) || 0);
    }
    return left;
  };

  const parseMulDiv = (): Val => {
    let left = parsePower();
    while (peek()?.type === "op" && ["*", "/"].includes(peek().value)) {
      const op = eat().value;
      const right = parsePower();
      if (op === "*") left = (toNum(left) || 0) * (toNum(right) || 0);
      else {
        const d = toNum(right);
        if (d === 0) throw new Error("#DIV/0!");
        left = (toNum(left) || 0) / d;
      }
    }
    return left;
  };

  const parsePower = (): Val => {
    let left = parseUnary();
    if (peek()?.type === "op" && peek().value === "^") {
      eat();
      const right = parsePower();
      left = Math.pow(toNum(left) || 0, toNum(right) || 0);
    }
    return left;
  };

  const parseUnary = (): Val => {
    if (peek()?.type === "op" && peek().value === "-") {
      eat();
      return -(toNum(parseUnary()) || 0);
    }
    if (peek()?.type === "op" && peek().value === "+") {
      eat();
      return toNum(parseUnary()) || 0;
    }
    return parsePrimary();
  };

  const flattenNums = (args: Array<Val | Val[]>): number[] => {
    const nums: number[] = [];
    for (const a of args) {
      const list = Array.isArray(a) ? a : [a];
      for (const v of list) {
        if (isNumericValue(v)) nums.push(Number(v));
      }
    }
    return nums;
  };

  const flattenAll = (args: Array<Val | Val[]>): Val[] => {
    const out: Val[] = [];
    for (const a of args) {
      if (Array.isArray(a)) out.push(...a);
      else out.push(a);
    }
    return out;
  };

  const parsePrimary = (): Val => {
    const t = peek();
    if (!t) throw new Error("#SYNTAX!");
    if (t.type === "num") {
      eat();
      return Number(t.value);
    }
    if (t.type === "str") {
      eat();
      return t.value;
    }
    if (t.type === "paren" && t.value === "(") {
      eat();
      const v = parseComparison();
      if (peek()?.value !== ")") throw new Error("#SYNTAX!");
      eat();
      return v;
    }
    if (t.type === "id") {
      const upper = t.value.toUpperCase();
      if (upper === "TRUE") { eat(); return true; }
      if (upper === "FALSE") { eat(); return false; }

      // Function call
      if (tokens[pos + 1]?.type === "paren" && tokens[pos + 1]?.value === "(") {
        eat(); // fn name
        eat(); // (
        if (upper === "VLOOKUP") {
          const lookup = parseComparison();
          if (peek()?.type === "comma") eat();
          const refs = evalRangeRefs();
          if (peek()?.type === "comma") eat();
          const colIdx = Math.floor(toNum(parseComparison()));
          if (peek()?.type === "comma") eat();
          const approx = peek()?.value !== ")" ? toBool(parseComparison()) : true;
          if (peek()?.value === ")") eat();
          const parsed = refs.map((r) => parseCellRef(r)!);
          const minR = Math.min(...parsed.map((p) => p.row));
          const maxR = Math.max(...parsed.map((p) => p.row));
          const minC = Math.min(...parsed.map((p) => p.col));
          const targetCol = minC + colIdx - 1;
          for (let r = minR; r <= maxR; r++) {
            const first = evaluateCell(`${colIndexToLetter(minC)}${r + 1}`, cells, new Set(visiting));
            const hit = approx
              ? String(first).toLowerCase() === String(lookup).toLowerCase()
              : String(first) === String(lookup);
            if (hit) {
              return evaluateCell(`${colIndexToLetter(targetCol)}${r + 1}`, cells, new Set(visiting));
            }
          }
          return "#N/A";
        }

        const args: Array<Val | Val[]> = [];
        while (peek() && peek().value !== ")") {
          args.push(evalRangeOrExpr());
          if (peek()?.type === "comma") eat();
        }
        if (peek()?.value !== ")") throw new Error("#SYNTAX!");
        eat();

        switch (upper) {
          case "SUM":
            return flattenNums(args).reduce((s, x) => s + x, 0);
          case "AVERAGE": {
            const n = flattenNums(args);
            return n.length ? n.reduce((s, x) => s + x, 0) / n.length : 0;
          }
          case "MIN": {
            const n = flattenNums(args);
            return n.length ? Math.min(...n) : 0;
          }
          case "MAX": {
            const n = flattenNums(args);
            return n.length ? Math.max(...n) : 0;
          }
          case "COUNT":
            return flattenNums(args).length;
          case "COUNTA":
            return flattenAll(args).filter((v) => String(v).trim() !== "").length;
          case "IF": {
            const cond = Array.isArray(args[0]) ? false : toBool(args[0] ?? false);
            return cond ? ((args[1] as Val) ?? "") : ((args[2] as Val) ?? "");
          }
          case "AND":
            return flattenAll(args).every(toBool);
          case "OR":
            return flattenAll(args).some(toBool);
          case "NOT":
            return !toBool((args[0] as Val) ?? false);
          case "SUMIF": {
            const range = Array.isArray(args[0]) ? args[0] : [args[0]];
            const crit = (args[1] as Val) ?? "";
            const sumRange = args[2] ? (Array.isArray(args[2]) ? args[2] : [args[2]]) : range;
            return range.reduce<number>((acc, v, idx) => {
              if (matchesCriterion(v, crit)) {
                const sv = sumRange[idx];
                if (sv !== undefined && isNumericValue(sv)) return acc + Number(sv);
              }
              return acc;
            }, 0);
          }
          case "COUNTIF": {
            const range = Array.isArray(args[0]) ? args[0] : [args[0]];
            const crit = (args[1] as Val) ?? "";
            return range.filter((v) => matchesCriterion(v, crit)).length;
          }
          case "CONCAT":
            return flattenAll(args).map(String).join("");
          case "LEFT":
            return String(args[0] ?? "").slice(0, Math.max(0, Math.floor(toNum((args[1] as Val) ?? 1))));
          case "RIGHT": {
            const s = String(args[0] ?? "");
            const n = Math.max(0, Math.floor(toNum((args[1] as Val) ?? 1)));
            return n === 0 ? "" : s.slice(-n);
          }
          case "MID": {
            const s = String(args[0] ?? "");
            const start = Math.max(1, Math.floor(toNum((args[1] as Val) ?? 1))) - 1;
            const len = Math.max(0, Math.floor(toNum((args[2] as Val) ?? 0)));
            return s.slice(start, start + len);
          }
          case "LEN":
            return String(args[0] ?? "").length;
          case "ROUND": {
            const num = toNum((args[0] as Val) ?? 0);
            const digits = Math.floor(toNum((args[1] as Val) ?? 0));
            const f = Math.pow(10, digits);
            return Math.round(num * f) / f;
          }
          case "ABS":
            return Math.abs(toNum((args[0] as Val) ?? 0));
          case "TODAY":
            return new Date().toISOString().slice(0, 10);
          case "NOW":
            return new Date().toISOString().replace("T", " ").slice(0, 16);
          default:
            throw new Error(`#NAME?`);
        }
      }

      // Single cell reference
      eat();
      if (parseCellRef(t.value)) {
        return evaluateCell(t.value, cells, new Set(visiting));
      }
      throw new Error("#NAME?");
    }
    throw new Error("#SYNTAX!");
  };

  return parseComparison();
}

// ── RFC-4180 CSV parser & serializer ──────────────────────────────────────────

export function parseCsv(text: string): string[][] {
  const rows: string[][] = [];
  let row: string[] = [];
  let cell = "";
  let inQuotes = false;

  for (let i = 0; i < text.length; i++) {
    const ch = text[i];
    if (inQuotes) {
      if (ch === '"' && text[i + 1] === '"') {
        cell += '"';
        i++;
      } else if (ch === '"') {
        inQuotes = false;
      } else {
        cell += ch;
      }
    } else if (ch === '"') {
      inQuotes = true;
    } else if (ch === ",") {
      row.push(cell);
      cell = "";
    } else if (ch === "\n") {
      row.push(cell);
      rows.push(row);
      row = [];
      cell = "";
    } else if (ch !== "\r") {
      cell += ch;
    }
  }
  if (cell.length > 0 || row.length > 0) {
    row.push(cell);
    rows.push(row);
  }
  return rows;
}

export function serializeCsv(rows: string[][]): string {
  return rows
    .map((r) =>
      r
        .map((c) => {
          const s = String(c ?? "");
          return /[",\n\r]/.test(s) ? `"${s.replace(/"/g, '""')}"` : s;
        })
        .join(",")
    )
    .join("\n");
}

// ── DOCX import (mammoth BSD-2-Clause + JSZip fallback) ───────────────────────

export async function importDocx(bytes: Uint8Array): Promise<{ html: string; text: string }> {
  const ab = bytes.buffer.slice(bytes.byteOffset, bytes.byteOffset + bytes.byteLength) as ArrayBuffer;
  try {
    const [htmlRes, txtRes] = await Promise.all([
      mammoth.convertToHtml({ arrayBuffer: ab }),
      mammoth.extractRawText({ arrayBuffer: ab }),
    ]);
    return { html: htmlRes.value, text: txtRes.value };
  } catch {
    // Fallback XML extraction mirroring ArtefactPdfEngine.extractDocxText
    const zip = await JSZip.loadAsync(bytes);
    const docXml = await zip.file("word/document.xml")?.async("string");
    if (!docXml) throw new Error("Not a valid DOCX archive (missing word/document.xml).");
    const stripped = docXml
      .replace(/<\/w:p>/g, "\n\n")
      .replace(/<w:br\/>/g, "\n")
      .replace(/<w:tab\/>/g, "\t")
      .replace(/<[^>]+>/g, "")
      .trim();
    const safeHtml = stripped
      .split(/\n{2,}/)
      .map((p) => `<p>${p.replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;")}</p>`)
      .join("");
    return { html: safeHtml, text: stripped };
  }
}

export function countWordsAndChars(text: string): { words: number; chars: number; charsNoSpaces: number } {
  const clean = text.trim();
  const words = clean ? clean.split(/\s+/).filter(Boolean).length : 0;
  return {
    words,
    chars: text.length,
    charsNoSpaces: text.replace(/\s+/g, "").length,
  };
}
