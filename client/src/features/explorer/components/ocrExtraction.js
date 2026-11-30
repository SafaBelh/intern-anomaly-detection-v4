// Document field extraction behind the Explorer OCR intake.
// CURRENT implementation is a deterministic SIMULATION (no OCR engine): values are
// derived from the file bytes so the same file always "reads" the same. Swap the body
// of extractDocumentFields for a real OCR call (backend endpoint or tesseract.js)
// without touching the modal — the contract below is the seam.
//
// Contract: (file, context) -> Promise<{ fields: [{ key, label, value, confidence, target }] }>
//   target = { kind: "amount" | "date" | "status" | "sourceKey" | "dim" | "extra", column? , alias? }

async function fileFingerprint(file) {
  const bytes = new Uint8Array(await file.slice(0, 4096).arrayBuffer());
  let h = 2166136261;
  for (const b of bytes) {
    h ^= b;
    h = Math.imul(h, 16777619);
  }
  h ^= file.size;
  return h >>> 0;
}

const pick = (seed, list) => list[seed % list.length];

export const EXTRACTION_STEPS = [
  "Lecture du document",
  "Détection de la mise en page",
  "Extraction des montants et dates",
  "Rapprochement des champs du pipeline",
];

export async function extractDocumentFields(file, { dimensionFields = [], statusHints = [] } = {}) {
  const seed = await fileFingerprint(file);

  const amount = (500 + (seed % 9500)) + (seed % 100) / 100;
  const daysAgo = seed % 45;
  const date = new Date(Date.now() - daysAgo * 86400000).toISOString().slice(0, 10);
  const stem = file.name.replace(/\.[^.]+$/, "").replace(/[_-]+/g, " ").trim();
  const reference = `${stem.slice(0, 18).toUpperCase() || "DOC"}-${String(seed).slice(0, 4)}`;
  const status = statusHints.length ? pick(seed, statusHints) : "";

  const fields = [
    { key: "amount", label: "Montant", value: amount.toFixed(2), confidence: 0.97, target: { kind: "amount" } },
    { key: "date", label: "Date", value: date, confidence: 0.94, target: { kind: "date" } },
    { key: "sourceKey", label: "Référence", value: reference, confidence: 0.88, target: { kind: "sourceKey" } },
  ];
  if (status) {
    fields.push({ key: "status", label: "Statut", value: status, confidence: 0.81, target: { kind: "status" } });
  }
  const supplierField = dimensionFields.find((f) => /fourn|suppl|tie/i.test(`${f.label} ${f.sourceColumn}`));
  if (supplierField && stem) {
    const supplier = stem.split(" ")[0];
    fields.push({
      key: `dim:${supplierField.sourceColumn}`,
      label: supplierField.label,
      value: supplier.charAt(0).toUpperCase() + supplier.slice(1),
      confidence: 0.72,
      target: { kind: "dim", column: supplierField.sourceColumn },
    });
  }
  return { fields };
}
