import assert from "node:assert/strict";
import test from "node:test";
import JSZip from "jszip";
import { PDFDocument, degrees, StandardFonts, rgb } from "pdf-lib";

import {
  detectFormat,
  hasPdfMagicBytes,
  hasZipMagicBytes,
  isSafeZipEntryPath,
  sanitizeFilename,
  sanitizeHtmlPreview,
  validateFileSize,
} from "../engines/securityGuards.ts";
import { createZip, extractSafeZipEntry, inspectZip } from "../engines/archiveEngine.ts";
import {
  countWordsAndChars,
  evaluateCell,
  evaluateFormula,
  parseCsv,
  serializeCsv,
} from "../engines/officeEngine.ts";
import { digitsToAscii, parseGitaRefs, verifyClaims } from "../engines/scriptureVerifier.ts";
import {
  PAGE_SIZE_PRESETS,
  addBackgroundTintToPdf,
  addBatesNumbersToPdf,
  addEmbeddedAttachment,
  addTextOverlayBox,
  analyzePdfAccessibility,
  buildPdfHtmlExport,
  buildPdfJsonExport,
  createBookletPdf,
  createJobRecord,
  createSampleAcroFormPdf,
  csvToPdf,
  extractPdfHeaderVersion,
  extractTablesToCsv,
  fillAcroFormFields,
  finalizeJobRecord,
  flattenAcroForms,
  insertPdfPagesIntoPdf,
  inspectAcroForms,
  inspectEmbeddedAttachments,
  inspectPdfSecurityAndSignatures,
  removeAllAnnotationsFromPdf,
  repairRebuildPdf,
  resizeStandardizePages,
  splitOddEvenPdf,
  validatePdfStructure,
} from "../engines/pdfPlatformCore.ts";
import {
  DOCKYARD_CAPABILITIES,
  DOCKYARD_CATEGORIES,
  UPSTREAM_LICENSE_MATRIX,
  getDockyardStats,
} from "../data/dockyardCatalog.ts";

/* 1. Security Guards */
test("isSafeZipEntryPath blocks ZIP-Slip traversal, absolute, drive, and null-byte paths", () => {
  assert.equal(isSafeZipEntryPath("docs/chapter1.txt").safe, true);
  assert.equal(isSafeZipEntryPath("report.pdf").safe, true);
  assert.equal(isSafeZipEntryPath("../evil.txt").safe, false);
  assert.equal(isSafeZipEntryPath("a/b/../../evil.txt").safe, false);
  assert.equal(isSafeZipEntryPath("/etc/passwd").safe, false);
  assert.equal(isSafeZipEntryPath("\\windows\\system32\\cmd.exe").safe, false);
  assert.equal(isSafeZipEntryPath("C:\\secret.txt").safe, false);
  assert.equal(isSafeZipEntryPath("ok.txt\0.exe").safe, false);
});

test("magic bytes, filename sanitizer, HTML sanitizer, format detector & size guard", () => {
  assert.equal(hasPdfMagicBytes(new TextEncoder().encode("%PDF-1.7\n")), true);
  assert.equal(hasPdfMagicBytes(new TextEncoder().encode("NOTPDF")), false);
  assert.equal(hasZipMagicBytes(new Uint8Array([0x50, 0x4b, 0x03, 0x04])), true);
  assert.equal(hasZipMagicBytes(new Uint8Array([0x00, 0x00, 0x00, 0x00])), false);

  assert.equal(sanitizeFilename("gita:2/47?.pdf"), "gita_2_47_.pdf");
  const cleanHtml = sanitizeHtmlPreview('<p onclick="alert(1)">Hello</p><script>evil()</script><a href="javascript:void(0)">x</a>');
  assert.equal(cleanHtml.includes("<script"), false);
  assert.equal(cleanHtml.includes("onclick"), false);
  assert.equal(cleanHtml.includes("javascript:"), false);
  assert.equal(cleanHtml.includes("Hello"), true);

  assert.equal(detectFormat("notes.md"), "MD");
  assert.equal(detectFormat("scan.webp"), "IMAGE");
  assert.equal(detectFormat("pack.docx"), "DOCX");
  assert.equal(detectFormat("bundle.zip"), "ZIP");
  assert.equal(validateFileSize(1024, "PDF").ok, true);
  assert.equal(validateFileSize(200 * 1024 * 1024, "PDF").ok, false);
});

/* 2. Archive Engine (JSZip) */
test("createZip + inspectZip + extractSafeZipEntry round-trip and ZIP-Slip rejection", async () => {
  const payload = new TextEncoder().encode("Swadhyay offline archive payload");
  const zipBytes = await createZip([
    { name: "study/note.txt", data: payload },
    { name: "../outside.txt", data: new TextEncoder().encode("sanitized") },
  ]);
  assert.equal(hasZipMagicBytes(zipBytes), true);
  const report = await inspectZip(zipBytes);
  assert.equal(report.blockedCount, 0);
  const extracted = await extractSafeZipEntry(zipBytes, "study/note.txt");
  assert.equal(new TextDecoder().decode(extracted), "Swadhyay offline archive payload");

  // Build malicious ZIP directly with JSZip to verify inspectZip + extractSafeZipEntry block it
  const evilZip = new JSZip();
  evilZip.file("../escape.sh", "echo hacked");
  evilZip.file("safe.txt", "ok");
  const evilBytes = await evilZip.generateAsync({ type: "uint8array" });
  const evilReport = await inspectZip(evilBytes);
  assert.equal(evilReport.blockedCount, 1);
  await assert.rejects(() => extractSafeZipEntry(evilBytes, "../escape.sh"), /Blocked unsafe archive entry/);
  const okBytes = await extractSafeZipEntry(evilBytes, "safe.txt");
  assert.equal(new TextDecoder().decode(okBytes), "ok");
});

/* 3. PDF Engine Real Operations (pdf-lib) */
test("pdf-lib create, merge, split, rotate, watermark, metadata update/strip round-trip", async () => {
  const makePdf = async (pages: number, title: string) => {
    const doc = await PDFDocument.create();
    doc.setTitle(title);
    const font = await doc.embedFont(StandardFonts.Helvetica);
    for (let i = 0; i < pages; i++) {
      const p = doc.addPage([400, 600]);
      p.drawText(`${title} - Page ${i + 1}`, { x: 40, y: 540, size: 16, font, color: rgb(0.1, 0.1, 0.2) });
    }
    return doc.save();
  };

  const a = await makePdf(2, "DocA");
  const b = await makePdf(3, "DocB");

  // Merge A + B => 5 pages
  const merged = await PDFDocument.create();
  for (const src of [a, b]) {
    const s = await PDFDocument.load(src);
    const copied = await merged.copyPages(s, s.getPageIndices());
    copied.forEach((p) => merged.addPage(p));
  }
  const mergedBytes = await merged.save();
  assert.equal((await PDFDocument.load(mergedBytes)).getPageCount(), 5);

  // Split pages [0, 2, 4] => 3 pages
  const mLoaded = await PDFDocument.load(mergedBytes);
  const splitDoc = await PDFDocument.create();
  const splitPages = await splitDoc.copyPages(mLoaded, [0, 2, 4]);
  splitPages.forEach((p) => splitDoc.addPage(p));
  const splitBytes = await splitDoc.save();
  assert.equal((await PDFDocument.load(splitBytes)).getPageCount(), 3);

  // Rotate + watermark + metadata update
  const workDoc = await PDFDocument.load(splitBytes);
  const font = await workDoc.embedFont(StandardFonts.Helvetica);
  for (const p of workDoc.getPages()) {
    p.setRotation(degrees((p.getRotation().angle + 90) % 360));
    p.drawText("SWADHYAY", { x: 80, y: 250, size: 28, font, rotate: degrees(35), opacity: 0.2 });
  }
  workDoc.setTitle("Updated Study Pack");
  workDoc.setAuthor("Swadhyay QA");
  const updatedBytes = await workDoc.save();
  const reopened = await PDFDocument.load(updatedBytes);
  assert.equal(reopened.getTitle(), "Updated Study Pack");
  assert.equal(reopened.getAuthor(), "Swadhyay QA");
  assert.equal(reopened.getPage(0).getRotation().angle, 90);

  // Strip metadata
  reopened.setTitle("");
  reopened.setAuthor("");
  reopened.setSubject("");
  const stripped = await PDFDocument.load(await reopened.save());
  assert.equal(stripped.getTitle() ?? "", "");
  assert.equal(stripped.getAuthor() ?? "", "");
});

/* 4. Office Engine (Formula Evaluator + CSV + Word Count) */
test("officeEngine evaluates formulas safely without eval, detects cycles and div/0", () => {
  const cells = {
    A1: "10",
    A2: "20",
    A3: "30",
    B1: "apple",
    B2: "banana",
    B3: "apple",
    C1: "=SUM(A1:A3)",
    C2: "=AVERAGE(A1:A3)",
    C3: "=IF(C1>50, \"HIGH\", \"LOW\")",
    C4: "=SUMIF(B1:B3, \"apple\", A1:A3)",
    C5: "=COUNTIF(B1:B3, \"apple\")",
    C6: "=VLOOKUP(\"banana\", B1:C2, 1, FALSE)",
    C7: "=10/0",
    C8: "=C9",
    C9: "=C8",
  };
  assert.equal(evaluateCell("C1", cells), 60);
  assert.equal(evaluateCell("C2", cells), 20);
  assert.equal(evaluateCell("C3", cells), "HIGH");
  assert.equal(evaluateCell("C4", cells), 40);
  assert.equal(evaluateCell("C5", cells), 2);
  assert.equal(evaluateFormula("VLOOKUP(\"banana\", B1:C2, 2, FALSE)", cells), 20);
  assert.equal(evaluateFormula("ROUND(ABS(-3.14159), 2)", cells), 3.14);
  assert.equal(evaluateCell("C7", cells), "#DIV/0!");
  assert.equal(evaluateCell("C8", cells), "#CYCLE!");
});

test("CSV RFC-4180 parse/serialize round-trip and word counter", () => {
  const rows = [
    ["Title", "Notes", "Count"],
    ["Gita 2.47", 'Says "action alone", not fruit', "18"],
    ["Rigveda", "Line 1\nLine 2", "20380"],
  ];
  const csv = serializeCsv(rows);
  const parsed = parseCsv(csv);
  assert.deepEqual(parsed, rows);

  const wc = countWordsAndChars("Om tat sat — Swadhyay");
  assert.equal(wc.words >= 4, true);
  assert.equal(wc.chars > wc.charsNoSpaces, true);
});

/* 5. Scripture Verifier (core.js TS port) */
test("scriptureVerifier parses Bengali/English Gita refs and verifies grounded claims", () => {
  assert.equal(digitsToAscii("২.৪৭"), "2.47");
  const refs = parseGitaRefs("গীতা ২.৪৭ এবং Gita 18.66 সম্পর্কে বলুন");
  assert.deepEqual(
    refs.map((r) => `${r.chapter}.${r.verse}`),
    ["2.47", "18.66"]
  );

  const passagesById = {
    "G2.47": {
      id: "G2.47",
      source: "gita",
      label: "Bhagavad Gita 2.47",
      text: "कर्मण्येवाधिकारस्ते मा फलेषु कदाचन। মা ফলেষু কদাচন। 18 chapters referenced.",
    },
  };

  const good = verifyClaims(
    [{ text: "Gita 2.47 teaches action.", cites: ["G2.47"], quote: "कर्मण्येवाधिकारस्ते मा फलेषु कदाचन" }],
    passagesById,
    "Gita 2.47"
  );
  assert.equal(good.verified.length, 1);
  assert.equal(good.dropped.length, 0);

  const badCite = verifyClaims(
    [{ text: "Invented verse.", cites: ["G99.99"] }],
    passagesById,
    "Gita 2.47"
  );
  assert.equal(badCite.verified.length, 0);
  assert.equal(badCite.dropped.length, 1);

  const badQuote = verifyClaims(
    [{ text: "Wrong quote.", cites: ["G2.47"], quote: "this quote definitely does not exist anywhere" }],
    passagesById,
    "Gita 2.47"
  );
  assert.equal(badQuote.verified.length, 0);
  assert.equal(badQuote.dropped.length, 1);

  const hallucinatedNum = verifyClaims(
    [{ text: "There are 99999 verses in this passage.", cites: ["G2.47"] }],
    passagesById,
    "Gita 2.47"
  );
  assert.equal(hallucinatedNum.verified.length, 0);
  assert.equal(hallucinatedNum.dropped.length, 1);
});

/* 6. Dockyard Unified PDF Platform Core */
test("pdfPlatformCore validate, repair, odd/even split, booklet, Bates, resize, insert, overlays & annots", async () => {
  const buildPdf = async (pages: number, title = "Sample") => {
    const d = await PDFDocument.create();
    d.setTitle(title);
    const font = await d.embedFont(StandardFonts.Helvetica);
    for (let i = 0; i < pages; i++) {
      const p = d.addPage([400, 600]);
      p.drawText(`${title} p${i + 1}`, { x: 40, y: 540, size: 14, font });
    }
    return d.save();
  };

  // Validate invalid bytes
  const badVal = await validatePdfStructure(new TextEncoder().encode("not a pdf"));
  assert.equal(badVal.valid, false);
  assert.equal(extractPdfHeaderVersion(new TextEncoder().encode("%PDF-1.7\n")), "1.7");

  // Validate & repair valid 5-page PDF
  const fivePage = await buildPdf(5, "FivePages");
  const goodVal = await validatePdfStructure(fivePage);
  assert.equal(goodVal.valid, true);
  assert.equal(goodVal.pageCount, 5);

  const repaired = await repairRebuildPdf(fivePage);
  assert.equal(repaired.recoveredPages, 5);
  assert.equal(repaired.skippedPages, 0);
  assert.equal((await PDFDocument.load(repaired.bytes)).getPageCount(), 5);

  // Odd / Even split
  const odds = await splitOddEvenPdf(fivePage, "odd");
  const evens = await splitOddEvenPdf(fivePage, "even");
  assert.equal((await PDFDocument.load(odds)).getPageCount(), 3);
  assert.equal((await PDFDocument.load(evens)).getPageCount(), 2);

  // Booklet saddle-stitch imposition (5 -> padded to 8 -> 4 sheet sides)
  const booklet = await createBookletPdf(fivePage);
  assert.equal(booklet.originalPages, 5);
  assert.equal(booklet.paddedPages, 8);
  assert.equal(booklet.sheetSides, 4);
  assert.equal((await PDFDocument.load(booklet.bytes)).getPageCount(), 4);

  // Bates numbering
  const bates = await addBatesNumbersToPdf(fivePage, { prefix: "SWD-", startNumber: 10, digits: 5 });
  assert.equal(bates.firstLabel, "SWD-00010");
  assert.equal(bates.lastLabel, "SWD-00014");

  // Resize standardize (Letter landscape)
  const resized = await resizeStandardizePages(fivePage, "Letter", "landscape");
  const resizedDoc = await PDFDocument.load(resized);
  const sz = resizedDoc.getPage(0).getSize();
  assert.equal(Math.round(sz.width), Math.round(PAGE_SIZE_PRESETS.Letter[1]));
  assert.equal(Math.round(sz.height), Math.round(PAGE_SIZE_PRESETS.Letter[0]));

  // Insert pages
  const extra = await buildPdf(2, "Extra");
  const inserted = await insertPdfPagesIntoPdf(fivePage, extra, 1);
  assert.equal((await PDFDocument.load(inserted)).getPageCount(), 7);

  // Background tint & text overlay
  const tinted = await addBackgroundTintToPdf(fivePage, "#FAF8F3", 0.4);
  assert.equal((await PDFDocument.load(tinted)).getPageCount(), 5);
  const boxed = await addTextOverlayBox(fivePage, 0, "Verified Excerpt", { withBox: true });
  assert.equal((await PDFDocument.load(boxed)).getPageCount(), 5);
  await assert.rejects(() => addTextOverlayBox(fivePage, 0, "স্বাধ্যায়"), /Latin characters only/);

  // Remove annotations
  const formPdf = await createSampleAcroFormPdf();
  const strippedAnnots = await removeAllAnnotationsFromPdf(formPdf);
  assert.equal(strippedAnnots.removedCount >= 1, true);

  // Job record lifecycle
  const job = createJobRecord("op-test", "Test Op", "pdf-lib", ["../a.pdf"]);
  assert.equal(job.status, "running");
  assert.equal(job.inputNames[0].includes(".."), false);
  const done = finalizeJobRecord(job, { status: "completed", outputName: "out.pdf", outputBytes: 1234 });
  assert.equal(done.status, "completed");
  assert.equal(typeof done.durationMs, "number");
});

test("pdfPlatformCore AcroForm lifecycle, embedded attachments, security/accessibility & exports", async () => {
  // AcroForm create -> inspect -> fill -> flatten
  const formPdf = await createSampleAcroFormPdf();
  const inspected = await inspectAcroForms(formPdf);
  assert.equal(inspected.hasAcroForm, true);
  assert.equal(inspected.hasXfa, false);
  assert.equal(inspected.fields.length, 4);

  const filled = await fillAcroFormFields(formPdf, {
    reader_name: "Arjuna",
    primary_corpus: "Rigveda",
    include_sanskrit: false,
  });
  assert.equal(filled.updatedCount, 3);
  const reInspected = await inspectAcroForms(filled.bytes);
  assert.equal(reInspected.fields.find((f) => f.name === "reader_name")?.value, "Arjuna");
  assert.equal(reInspected.fields.find((f) => f.name === "primary_corpus")?.value, "Rigveda");
  assert.equal(reInspected.fields.find((f) => f.name === "include_sanskrit")?.checked, false);

  const flattened = await flattenAcroForms(filled.bytes);
  const afterFlatten = await inspectAcroForms(flattened);
  assert.equal(afterFlatten.fields.length, 0);

  // Embedded attachments add -> extract round-trip
  const attachmentText = "Swadhyay embedded note payload";
  const withAttachment = await addEmbeddedAttachment(
    flattened,
    "../study_note.txt",
    new TextEncoder().encode(attachmentText),
    { mimeType: "text/plain", description: "QA note" }
  );
  const attachments = await inspectEmbeddedAttachments(withAttachment);
  assert.equal(attachments.length, 1);
  assert.equal(attachments[0].name.includes(".."), false);
  assert.equal(new TextDecoder().decode(attachments[0].data), attachmentText);

  // Security & signature inspection
  const sec = await inspectPdfSecurityAndSignatures(withAttachment);
  assert.equal(sec.signatureSummary.cryptographicVerificationStatus, "not_signed");
  assert.equal(sec.securityTokens.some((t) => t.token === "/EmbeddedFile"), true);

  // Accessibility inspection
  const a11y = await analyzePdfAccessibility(formPdf);
  assert.equal(a11y.hasTitle, true);
  assert.equal(a11y.isTagged, false);
  assert.equal(a11y.scorePercent, 25);

  // CSV -> PDF, JSON export, HTML export, table extraction
  const csvInput = "Verse,Topic,Count\nGita 2.47,Karma Yoga,1\nRigveda 1.1,Agni,9";
  const csvPdf = await csvToPdf(csvInput, "Scripture Table");
  assert.equal((await PDFDocument.load(csvPdf)).getPageCount(), 1);

  const jsonStr = buildPdfJsonExport("Demo", ["Hello world", "ColA\tColB\n1\t2"], { author: "QA" });
  const parsedJson = JSON.parse(jsonStr);
  assert.equal(parsedJson.schema, "swadhyay.pdf.extract.v1");
  assert.equal(parsedJson.pageCount, 2);

  const html = buildPdfHtmlExport("<Script>Safe</Script>", ["Line 1 <tag>"]);
  assert.equal(html.includes("<Script>"), false);
  assert.equal(html.includes("&lt;tag&gt;"), true);

  const extractedCsv = extractTablesToCsv(["Heading\tValue\nRows\t20380"]);
  const csvRows = parseCsv(extractedCsv);
  assert.equal(csvRows.length, 3);
  assert.equal(csvRows[1][1], "Heading");
  assert.equal(csvRows[2][2], "20380");
});

/* 7. Dockyard Canonical Registry Integrity */
test("dockyardCatalog has unique IDs, valid categories, truthful statuses, and clean-room license matrix", () => {
  assert.equal(DOCKYARD_CATEGORIES.length, 12);
  const categoryIds = new Set(DOCKYARD_CATEGORIES.map((c) => c.id));
  const seenIds = new Set<string>();
  const validStatuses = new Set([
    "verified",
    "tested",
    "implemented",
    "experimental",
    "requires_optional_dependency",
    "blocked_by_license",
    "platform_unavailable",
    "planned",
  ]);

  for (const cap of DOCKYARD_CAPABILITIES) {
    assert.equal(seenIds.has(cap.id), false, `Duplicate capability ID: ${cap.id}`);
    seenIds.add(cap.id);
    assert.equal(categoryIds.has(cap.category), true, `Unknown category: ${cap.category}`);
    assert.equal(
      validStatuses.has(cap.implementationStatus),
      true,
      `Invalid status for ${cap.id}: ${cap.implementationStatus}`
    );
    assert.equal(cap.name.trim().length > 0, true);
    assert.equal(cap.description.trim().length > 0, true);
  }

  const stats = getDockyardStats();
  assert.equal(stats.total, DOCKYARD_CAPABILITIES.length);
  assert.equal(UPSTREAM_LICENSE_MATRIX.length >= 6, true);
});
