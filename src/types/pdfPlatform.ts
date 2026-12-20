export type PdfCapabilityCategory =
  | "conversion"
  | "organization"
  | "editing"
  | "annotations"
  | "forms"
  | "security"
  | "signatures"
  | "ocr"
  | "optimization"
  | "structure"
  | "viewer"
  | "automation";

export type CapabilityStatus =
  | "verified"
  | "tested"
  | "implemented"
  | "experimental"
  | "requires_optional_dependency"
  | "blocked_by_license"
  | "platform_unavailable"
  | "planned";

export type UpstreamProject =
  | "Stirling-PDF"
  | "BentoPDF"
  | "PdfCraft-Rust"
  | "PDFCraft-Browser"
  | "Okular"
  | "LibreOffice-Core"
  | "PDFsam-Basic"
  | "Swadhyay-Native";

export type ImplementationMethod =
  | "pdf-lib-native"
  | "pdfjs-dist-native"
  | "canvas-pipeline"
  | "tesseract-wasm"
  | "mammoth-jszip"
  | "browser-workflow"
  | "dedicated-view"
  | "external-optional"
  | "clean-room-spec";

export type DockyardActionId =
  | "merge"
  | "mix"
  | "split"
  | "splitN"
  | "splitOddEven"
  | "splitBookmarks"
  | "insertPages"
  | "organize"
  | "crop"
  | "resizePages"
  | "nup"
  | "booklet"
  | "bates"
  | "pageNumbers"
  | "img2pdf"
  | "txt2pdf"
  | "md2pdf"
  | "csv2pdf"
  | "docx2pdf"
  | "pdf2img"
  | "pdf2grayImg"
  | "pdf2txt"
  | "pdf2json"
  | "pdf2html"
  | "pdf2csvTables"
  | "imgWatermark"
  | "textWatermark"
  | "bgTint"
  | "textOverlay"
  | "stripAnnots"
  | "inspectForms"
  | "fillForms"
  | "flattenForms"
  | "sampleForm"
  | "inspectSecurity"
  | "sanitize"
  | "redact"
  | "inspectSignatures"
  | "compress"
  | "removeBlankPages"
  | "repair"
  | "validate"
  | "invertColors"
  | "inspectStructure"
  | "metadata"
  | "addAttachment"
  | "extractAttachments"
  | "accessibility"
  | "compare"
  | "batchJob"
  | "open-reader"
  | "open-pdf-tools"
  | "open-scanner"
  | "open-workflows"
  | "open-document"
  | "open-spreadsheet"
  | "open-presentation"
  | "open-image-tools"
  | "open-archive-tools"
  | "info-only";

export interface PdfCapability {
  id: string;
  name: string;
  nameBn: string;
  category: PdfCapabilityCategory;
  description: string;
  inputFormats: string[];
  outputFormats: string[];
  processingEngine: string;
  engineAdapter: ImplementationMethod;
  sourceRepository: UpstreamProject;
  sourceLicense: string;
  offlineSupport: boolean;
  requiresNetwork: boolean;
  requiresUserConsent: boolean;
  securityLevel: "standard" | "high" | "critical";
  performanceClass: "instant" | "moderate" | "heavy";
  actionId: DockyardActionId;
  implementationStatus: CapabilityStatus;
  dependencyRequirements: string;
  fidelityNote: string;
  knownLimitations: string;
}

export interface PdfValidationResult {
  valid: boolean;
  headerVersion: string;
  pageCount: number;
  fileSizeBytes: number;
  firstPageSize: string;
  warnings: string[];
  errors: string[];
}

export interface AcroFormFieldInfo {
  name: string;
  type: "text" | "checkbox" | "dropdown" | "radio" | "optionlist" | "button" | "signature" | "unknown";
  value: string;
  checked?: boolean;
  options?: string[];
  readOnly: boolean;
  required: boolean;
}

export interface AcroFormInspectionResult {
  hasAcroForm: boolean;
  hasXfa: boolean;
  fields: AcroFormFieldInfo[];
  warnings: string[];
}

export interface EmbeddedAttachmentInfo {
  name: string;
  sizeBytes: number;
  description: string;
  mimeType: string;
}

export interface PdfBookmarkNode {
  title: string;
  pageIndex: number; // -1 if unresolved
  depth: number;
}

export interface PdfFullInspectionResult {
  validation: PdfValidationResult;
  metadata: {
    title: string;
    author: string;
    subject: string;
    keywords: string;
    creator: string;
    producer: string;
    creationDate: string;
    modificationDate: string;
  };
  pages: Array<{
    index: number;
    widthPt: number;
    heightPt: number;
    rotationDeg: number;
    orientation: "portrait" | "landscape" | "square";
    annotationCount: number;
  }>;
  bookmarks: PdfBookmarkNode[];
  attachments: EmbeddedAttachmentInfo[];
  securityTokens: Array<{
    token: string;
    severity: "info" | "warning" | "high";
    count: number;
    description: string;
  }>;
  signatureSummary: {
    hasSignatureFields: boolean;
    sigDictCount: number;
    byteRangeCount: number;
    subFilters: string[];
    cryptographicVerificationStatus: "not_signed" | "present_unverified";
    note: string;
  };
  accessibility: {
    isTagged: boolean;
    hasStructTree: boolean;
    hasLanguageTag: boolean;
    language: string;
    hasTitle: boolean;
    scorePercent: number;
    issues: string[];
    note: string;
  };
  forms: AcroFormInspectionResult;
  fontNamesSample: string[];
  externalLinkCount: number;
}

export interface PdfJobRecord {
  jobId: string;
  operationId: string;
  operationName: string;
  inputNames: string[];
  outputName?: string;
  outputBytes?: number;
  engineId: string;
  status: "running" | "completed" | "failed" | "cancelled";
  startedAt: number;
  finishedAt?: number;
  durationMs?: number;
  errorMessage?: string;
  warnings: string[];
  validationSummary?: string;
}
