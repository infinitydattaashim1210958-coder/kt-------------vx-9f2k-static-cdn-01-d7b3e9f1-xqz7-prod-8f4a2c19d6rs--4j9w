// Zero-dependency PDF 1.4 generator and pagination utilities for local offline workflows.

export interface DocComment {
  id: string;
  page: number; // 1-indexed
  text: string;
  createdAt: string;
}

export interface PdfSpace {
  id: string;
  name: string;
  color: "sky" | "sage" | "butter" | "slate";
}

export interface ShelfDoc {
  id: string;
  title: string;
  author: string;
  format: "PDF" | "TXT" | "MD" | "HTML";
  sizeBytes: number;
  sizeLabel: string;
  createdAt: number;
  lastOpenedAt: number;
  lastPage: number; // 1-indexed
  pageCount: number;
  url?: string;
  content?: string;
  favorite?: boolean;
  spaceId?: string;
  bookmarks: number[]; // 1-indexed page numbers
  comments: DocComment[];
  rotations: Record<number, number>; // page -> deg (0, 90, 180, 270)
  deletedPages: number[];
  cropMargin: number; // 0..40 px
  password?: string;
}

export function formatBytes(bytes: number): string {
  if (!bytes || bytes <= 0) return "1 KB";
  if (bytes >= 1024 * 1024) return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
  return `${Math.max(1, Math.round(bytes / 1024))} KB`;
}

export function formatShortDate(ts: number): string {
  const diff = Date.now() - ts;
  if (diff < 60_000) return "Just now";
  if (diff < 3_600_000) return `${Math.floor(diff / 60_000)}m ago`;
  return new Date(ts).toLocaleDateString("en-US", {
    month: "short",
    day: "numeric",
    year: "numeric",
  });
}

export function paginateContent(content: string, charsPerPage = 760): string[] {
  const text = (content || "").trim();
  if (!text) return ["(Blank page — tap Edit PDF or Comment to add notes.)"];
  const paragraphs = text.split(/\n{2,}/);
  const pages: string[] = [];
  let buf = "";

  for (const para of paragraphs) {
    if (buf.length + para.length + 2 <= charsPerPage) {
      buf = buf ? `${buf}\n\n${para}` : para;
    } else {
      if (buf) pages.push(buf);
      if (para.length <= charsPerPage) {
        buf = para;
      } else {
        // Split very long paragraph into chunks
        let idx = 0;
        while (idx < para.length) {
          pages.push(para.slice(idx, idx + charsPerPage));
          idx += charsPerPage;
        }
        buf = "";
      }
    }
  }
  if (buf) pages.push(buf);
  return pages.length ? pages : [text];
}

function pdfEscape(str: string): string {
  // Replace non-ASCII characters with safe ASCII fallback for Helvetica core font
  const safe = str
    .replace(/[^\x20-\x7E]/g, " ")
    .replace(/\\/g, "\\\\")
    .replace(/\(/g, "\\(")
    .replace(/\)/g, "\\)");
  return safe;
}

/**
 * Generates a real valid multi-page PDF 1.4 Blob containing the given title & text lines.
 * ASCII/English lines render natively in Helvetica; Unicode/Bengali documents also display
 * cleanly inside the reader canvas and print-to-PDF preserves full Unicode shaping.
 */
export function buildSimplePdfBlob(title: string, body: string): Blob {
  const rawLines = `${title}\n\n${body}`
    .split(/\r?\n/)
    .flatMap((line) => {
      if (line.length <= 82) return [line];
      const chunks: string[] = [];
      for (let i = 0; i < line.length; i += 82) {
        chunks.push(line.slice(i, i + 82));
      }
      return chunks;
    });

  const linesPerPage = 42;
  const pageChunks: string[][] = [];
  for (let i = 0; i < rawLines.length; i += linesPerPage) {
    pageChunks.push(rawLines.slice(i, i + linesPerPage));
  }
  if (pageChunks.length === 0) pageChunks.push([title || "Document"]);

  const objects: string[] = [];
  const addObj = (bodyStr: string) => {
    objects.push(bodyStr);
    return objects.length;
  };

  // 1: Catalog, 2: Pages, 3: Font
  const catalogId = addObj("");
  const pagesId = addObj("");
  const fontId = addObj("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>");

  const pageIds: number[] = [];
  for (const lines of pageChunks) {
    const streamLines = [
      "BT",
      "/F1 12 Tf",
      "50 760 Td",
      "16 TL",
      ...lines.map((l, idx) => `${idx === 0 ? "" : "T* "}(${pdfEscape(l)}) Tj`),
      "ET",
    ].join("\n");
    const contentId = addObj(`<< /Length ${streamLines.length} >>\nstream\n${streamLines}\nendstream`);
    const pageId = addObj(
      `<< /Type /Page /Parent ${pagesId} 0 R /MediaBox [0 0 612 792] /Resources << /Font << /F1 ${fontId} 0 R >> >> /Contents ${contentId} 0 R >>`
    );
    pageIds.push(pageId);
  }

  objects[catalogId - 1] = `<< /Type /Catalog /Pages ${pagesId} 0 R >>`;
  objects[pagesId - 1] = `<< /Type /Pages /Kids [${pageIds.map((id) => `${id} 0 R`).join(" ")}] /Count ${pageIds.length} >>`;

  let pdf = "%PDF-1.4\n";
  const offsets: number[] = [0];
  objects.forEach((obj, i) => {
    offsets.push(pdf.length);
    pdf += `${i + 1} 0 obj\n${obj}\nendobj\n`;
  });

  const xrefOffset = pdf.length;
  pdf += `xref\n0 ${objects.length + 1}\n`;
  pdf += "0000000000 65535 f \n";
  for (let i = 1; i <= objects.length; i++) {
    pdf += `${String(offsets[i]).padStart(10, "0")} 00000 n \n`;
  }
  pdf += `trailer\n<< /Size ${objects.length + 1} /Root ${catalogId} 0 R >>\nstartxref\n${xrefOffset}\n%%EOF`;

  return new Blob([pdf], { type: "application/pdf" });
}

export function downloadBlob(blob: Blob, filename: string): void {
  const url = URL.createObjectURL(blob);
  const a = document.createElement("a");
  a.href = url;
  a.download = filename;
  document.body.appendChild(a);
  a.click();
  document.body.removeChild(a);
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}
