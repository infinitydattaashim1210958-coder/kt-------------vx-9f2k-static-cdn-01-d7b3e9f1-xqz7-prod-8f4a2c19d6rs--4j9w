import { createWorker } from "tesseract.js";

export interface OcrLanguage {
  code: string;
  label: string;
  script: string;
}

export const OCR_LANGUAGES: OcrLanguage[] = [
  { code: "eng", label: "English", script: "Latin" },
  { code: "ben", label: "Bengali (বাংলা)", script: "Bengali" },
  { code: "san", label: "Sanskrit (संस्कृतम्)", script: "Devanagari" },
  { code: "hin", label: "Hindi (हिन्दी)", script: "Devanagari" },
  { code: "ara", label: "Arabic (العربية)", script: "Arabic (RTL)" },
];

export async function runClientOcr(
  image: Blob | HTMLCanvasElement | string,
  langCode: string,
  onProgress?: (status: string, progress: number) => void
): Promise<{ text: string; confidence: number }> {
  const worker = await createWorker(langCode, undefined, {
    logger: (m) => {
      if (typeof m.progress === "number") {
        onProgress?.(m.status || "recognizing", Math.round(m.progress * 100));
      }
    },
  });
  try {
    const res = await worker.recognize(image);
    return {
      text: (res.data.text ?? "").trim(),
      confidence: Math.round((res.data.confidence ?? 0) * 10) / 10,
    };
  } finally {
    await worker.terminate();
  }
}
