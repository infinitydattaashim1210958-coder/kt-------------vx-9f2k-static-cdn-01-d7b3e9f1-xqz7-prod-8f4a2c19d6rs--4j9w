export type AppSection =
  | "home"
  | "dockyard"
  | "religious"
  | "reader"
  | "pdf-tools"
  | "document"
  | "spreadsheet"
  | "presentation"
  | "scanner"
  | "image-tools"
  | "archive-tools"
  | "notes"
  | "files"
  | "workflows"
  | "reports"
  | "settings";

export type AppTheme = "light" | "dark";
export type GlassPreset = "default" | "frosted" | "crystal" | "lite";
export type AppLang = "en" | "bn";
export type ReadingTheme = "day" | "sepia" | "night";
export type ReaderViewMode = "continuous" | "single" | "two-page";

export type DocFormat =
  | "PDF"
  | "TXT"
  | "MD"
  | "HTML"
  | "DOCX"
  | "CSV"
  | "IMAGE"
  | "ZIP"
  | "OTHER";

export interface WorkspaceShelf {
  id: string;
  name: string;
  color: string;
  createdAt: number;
}

export interface WorkspaceDoc {
  id: string;
  title: string;
  author: string;
  shelfId: string;
  format: DocFormat;
  mimeType: string;
  sizeBytes: number;
  pageCount: number;
  lastPage: number; // 0-based
  zoom: number;
  rotation: number;
  viewMode: ReaderViewMode;
  favorite: boolean;
  tags: string[];
  sourceLabel: string;
  hasBlob: boolean; // stored in IndexedDB under key = id
  textContent?: string; // for small starter/text documents
  createdAt: number;
  lastOpenedAt: number;
}

export interface PdfBookmark {
  id: string;
  docId: string;
  pageIndex: number;
  label: string;
  createdAt: number;
}

export type AnnotationKind =
  | "pen"
  | "highlighter"
  | "rect"
  | "circle"
  | "line"
  | "arrow"
  | "note"
  | "signature";

export interface NormPoint {
  x: number; // 0..1 relative to page width
  y: number; // 0..1 relative to page height
}

export interface PageAnnotation {
  id: string;
  kind: AnnotationKind;
  color: string;
  opacity: number;
  strokeWidth: number;
  points: NormPoint[]; // ink: path; shape: [start, end]; note/sig: [origin]
  text?: string; // for sticky note
  imageDataUrl?: string; // for signature stamp PNG
  widthRatio?: number; // for signature stamp
}

export interface SavedSignature {
  id: string;
  name: string;
  dataUrl: string;
  createdAt: number;
}

export interface DeskNote {
  id: string;
  docId?: string;
  title: string;
  body: string;
  category: string;
  tags: string[];
  pinned: boolean;
  favorite: boolean;
  updatedAt: number;
}

export interface TodoItem {
  id: string;
  listName: string;
  text: string;
  done: boolean;
  createdAt: number;
}

export interface WriterDocument {
  id: string;
  title: string;
  html: string;
  rtl: boolean;
  fontFamily: string;
  pageSize: "A4" | "Letter";
  updatedAt: number;
}

export interface SpreadsheetSheet {
  id: string;
  name: string;
  rows: number;
  cols: number;
  cells: Record<string, string>; // key e.g. "A1" -> raw value or "=SUM(A1:A5)"
}

export interface SpreadsheetWorkbook {
  id: string;
  title: string;
  sheets: SpreadsheetSheet[];
  activeSheetId: string;
  updatedAt: number;
}

export interface SlideItem {
  id: string;
  title: string;
  body: string;
  notes: string;
  theme: "ivory" | "slate" | "ocean" | "amber" | "forest";
  accentShape: "none" | "bar" | "corner" | "frame";
}

export interface PresentationDeck {
  id: string;
  title: string;
  slides: SlideItem[];
  updatedAt: number;
}

export type WorkflowStepType =
  | "merge"
  | "split"
  | "rotate"
  | "reverse"
  | "watermark"
  | "pageNumbers"
  | "compress"
  | "stripMetadata"
  | "sanitize"
  | "exportImagesZip";

export interface WorkflowStep {
  id: string;
  type: WorkflowStepType;
  params: Record<string, string | number | boolean>;
}

export interface WorkflowDef {
  id: string;
  name: string;
  description: string;
  steps: WorkflowStep[];
  createdAt: number;
}

export interface WorkflowRunRecord {
  id: string;
  workflowId: string;
  workflowName: string;
  inputNames: string[];
  outputName?: string;
  status: "completed" | "failed" | "cancelled";
  log: string[];
  durationMs: number;
  ranAt: number;
}

export interface OpenBookItem {
  id: number;
  title: string;
  authors: string[];
  languages: string[];
  subjects: string[];
  downloadCount: number;
  textUrl?: string;
  htmlUrl?: string;
}

export interface PdfMetadataInfo {
  title: string;
  author: string;
  subject: string;
  keywords: string;
  creator: string;
  producer: string;
  creationDate: string;
  modificationDate: string;
  pageCount: number;
}

export interface PdfSecurityFinding {
  token: string;
  severity: "info" | "warning" | "high";
  count: number;
  description: string;
}
