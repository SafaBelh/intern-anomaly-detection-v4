// Premium manual-document modal for the Explorer: manual form entry PLUS an OCR-style
// intake (drop an image/PDF, animated extraction, form auto-filled). Extraction goes
// through ocrExtraction.js — currently simulated, swappable for a real OCR.

import { useEffect, useRef, useState } from "react";
import {
  CheckCircle2,
  FileText,
  Loader2,
  PenLine,
  ScanLine,
  Sparkles,
  UploadCloud,
  X,
} from "lucide-react";
import { EXTRACTION_STEPS, extractDocumentFields } from "./ocrExtraction";
import styles from "./ManualDocumentModal.module.css";

const cx = (...cls) => cls.filter(Boolean).join(" ");

function PremiumField({ label, type = "text", value, onChange, placeholder, options, glow }) {
  return (
    <label className={cx(styles.field, glow && styles.fieldGlow)}>
      <span className={styles.fieldLabel}>{label}</span>
      <input
        className={styles.fieldInput}
        type={type}
        value={value ?? ""}
        onChange={(e) => onChange(e.target.value)}
        placeholder={placeholder}
        list={options?.length ? `dl-${label}` : undefined}
      />
      {options?.length > 0 && (
        <datalist id={`dl-${label}`}>
          {options.map((o) => <option key={o} value={o} />)}
        </datalist>
      )}
    </label>
  );
}

export function ManualDocumentModal({
  recordTypeOption,
  isFeminine,
  selectedPipeline,
  selPipeline,
  addForm,
  setAddForm,
  dimensionFields,
  extraInputDefs,
  extraInputLabel,
  commandeLinkAlias,
  statusHints,
  groupCols,
  dimValue,
  setDim,
  aliasValue,
  setAlias,
  checkScore,
  checkResult,
  setCheckResult,
  checking,
  scorePct,
  addError,
  addSaving,
  onClose,
  onSubmit,
}) {
  const [mode, setMode] = useState("manual");
  const [dragOver, setDragOver] = useState(false);
  const [file, setFile] = useState(null);
  const [previewUrl, setPreviewUrl] = useState(null);
  const [scanStep, setScanStep] = useState(-1);
  const [extracted, setExtracted] = useState(null);
  const [glowKeys, setGlowKeys] = useState(new Set());
  const fileInputRef = useRef(null);
  const timersRef = useRef([]);

  useEffect(() => () => {
    timersRef.current.forEach(clearTimeout);
    if (previewUrl) URL.revokeObjectURL(previewUrl);
  }, [previewUrl]);

  const scanning = scanStep >= 0 && scanStep < EXTRACTION_STEPS.length;

  const resetScan = () => {
    timersRef.current.forEach(clearTimeout);
    timersRef.current = [];
    if (previewUrl) URL.revokeObjectURL(previewUrl);
    setFile(null);
    setPreviewUrl(null);
    setScanStep(-1);
    setExtracted(null);
    setGlowKeys(new Set());
  };

  const applyField = (field) => {
    const t = field.target;
    if (t.kind === "amount") setAddForm((f) => ({ ...f, amount: field.value }));
    else if (t.kind === "date") setAddForm((f) => ({ ...f, date: field.value }));
    else if (t.kind === "status") setAddForm((f) => ({ ...f, sourceStatus: field.value }));
    else if (t.kind === "sourceKey") setAddForm((f) => ({ ...f, sourceKey: field.value }));
    else if (t.kind === "dim") setDim(t.column, field.value);
    else if (t.kind === "extra") setAlias(t.alias, field.value);
    setCheckResult(null);
  };

  const scheduleFieldReveal = (field, i) => {
    timersRef.current.push(setTimeout(() => {
      applyField(field);
      setGlowKeys((prev) => new Set([...prev, field.key]));
    }, 280 * i));
  };

  const startExtraction = async (picked) => {
    resetScan();
    setFile(picked);
    if (picked.type.startsWith("image/")) setPreviewUrl(URL.createObjectURL(picked));
    setScanStep(0);
    const result = await extractDocumentFields(picked, { dimensionFields, statusHints });
    EXTRACTION_STEPS.forEach((_, i) => {
      timersRef.current.push(setTimeout(() => setScanStep(i + 1), 650 * (i + 1)));
    });
    const totalDelay = 650 * EXTRACTION_STEPS.length + 250;
    timersRef.current.push(setTimeout(() => {
      setExtracted(result.fields);
      result.fields.forEach((field) => scheduleFieldReveal(field));
    }, totalDelay));
  };

  const onFilePicked = (picked) => {
    if (!picked) return;
    if (!picked.type.startsWith("image/") && picked.type !== "application/pdf") return;
    startExtraction(picked);
  };

  const glowFor = (key) => glowKeys.has(key);

  const formFields = (
    <div className={styles.formGrid}>
      <PremiumField label="Montant (€)" type="number" value={addForm.amount} glow={glowFor("amount")}
        onChange={(v) => { setAddForm((f) => ({ ...f, amount: v })); setCheckResult(null); }} placeholder="0.00" />
      <PremiumField label="Date" type="date" value={addForm.date} glow={glowFor("date")}
        onChange={(v) => { setAddForm((f) => ({ ...f, date: v })); setCheckResult(null); }} />
      <PremiumField label="Statut" value={addForm.sourceStatus} options={statusHints} glow={glowFor("status")}
        onChange={(v) => { setAddForm((f) => ({ ...f, sourceStatus: v })); setCheckResult(null); }}
        placeholder={statusHints.length ? statusHints.join(" / ") : "Statut source"} />
      {dimensionFields.map((field) => (
        <PremiumField key={field.sourceColumn} label={field.label} value={dimValue(field.sourceColumn)}
          glow={glowFor(`dim:${field.sourceColumn}`)}
          onChange={(v) => setDim(field.sourceColumn, v)} placeholder={`Dimension : ${field.label}`} />
      ))}
      {extraInputDefs.map((def) => (
        <PremiumField key={def.alias} label={extraInputLabel(def.alias)} value={aliasValue(def.alias)}
          onChange={(v) => setAlias(def.alias, v)}
          placeholder={def.alias === commandeLinkAlias ? "Clé source de la commande (optionnel)" : `Champ : ${def.alias}`} />
      ))}
      <PremiumField label="Référence / Clé source" value={addForm.sourceKey} glow={glowFor("sourceKey")}
        onChange={(v) => { setAddForm((f) => ({ ...f, sourceKey: v })); setCheckResult(null); }} placeholder="ex: FAC-2025-001" />
    </div>
  );

  return (
    <div className={styles.overlay}>
      <button type="button" className={styles.overlayBackdrop} aria-label="Fermer" onClick={onClose} disabled={addSaving} />
      <dialog open className={styles.modal}>
        <div className={styles.header}>
          <div className={styles.headerIcon}><Sparkles size={17} /></div>
          <div className={styles.headerText}>
            <div className={styles.title}>
              {isFeminine ? "Nouvelle" : "Nouveau"} {recordTypeOption.singular}
            </div>
            <div className={styles.subtitle}>
              Pipeline <span className={styles.pipelineChip}>{selectedPipeline?.name || selPipeline}</span>
            </div>
          </div>
          <button type="button" className={styles.closeBtn} onClick={onClose} disabled={addSaving}>
            <X size={16} />
          </button>
        </div>

        <div className={styles.modeSwitch}>
          <button type="button" className={cx(styles.modeBtn, mode === "manual" && styles.modeBtnActive)}
            onClick={() => setMode("manual")}>
            <PenLine size={13} /> Saisie manuelle
          </button>
          <button type="button" className={cx(styles.modeBtn, mode === "ocr" && styles.modeBtnActive)}
            onClick={() => setMode("ocr")}>
            <ScanLine size={13} /> Scanner un document
          </button>
        </div>

        <div className={styles.body}>
          {mode === "ocr" && (
            <div className={styles.ocrZone}>
              {!file && (
                <button
                  type="button"
                  className={cx(styles.dropzone, dragOver && styles.dropzoneActive)}
                  aria-label="Déposez une facture ici ou cliquez pour parcourir"
                  onDragOver={(e) => { e.preventDefault(); setDragOver(true); }}
                  onDragLeave={() => setDragOver(false)}
                  onDrop={(e) => { e.preventDefault(); setDragOver(false); onFilePicked(e.dataTransfer.files?.[0]); }}
                  onClick={() => fileInputRef.current?.click()}
                >
                  <div className={styles.dropIcon}><UploadCloud size={26} /></div>
                  <div className={styles.dropTitle}>Déposez une facture ici</div>
                  <div className={styles.dropHint}>Image (PNG, JPG) ou PDF — ou cliquez pour parcourir</div>
                  <input ref={fileInputRef} type="file" accept="image/*,application/pdf" hidden
                    onChange={(e) => onFilePicked(e.target.files?.[0])} />
                </button>
              )}

              {file && (
                <div className={styles.scanRow}>
                  <div className={styles.docCard}>
                    {previewUrl
                      ? <img src={previewUrl} alt={file.name} className={styles.docPreview} />
                      : <div className={styles.pdfPreview}><FileText size={34} /><span>PDF</span></div>}
                    {scanning && <div className={styles.scanBeam} />}
                    <div className={styles.docName}>{file.name}</div>
                    <button type="button" className={styles.docReset} onClick={resetScan}>
                      <X size={11} /> changer
                    </button>
                  </div>

                  <div className={styles.scanSteps}>
                    {EXTRACTION_STEPS.map((step, i) => {
                      const done = scanStep > i;
                      const active = scanStep === i;
                      let stepIcon = <span className={styles.stepDot} />;
                      if (done) stepIcon = <CheckCircle2 size={13} />;
                      else if (active) stepIcon = <Loader2 size={13} className={styles.spin} />;
                      return (
                        <div key={step} className={cx(styles.scanStep, done && styles.scanStepDone, active && styles.scanStepActive)}>
                          {stepIcon}
                          {step}{active ? "…" : ""}
                        </div>
                      );
                    })}
                    {extracted && (
                      <div className={styles.extractedList}>
                        {extracted.map((field, i) => (
                          <div key={field.key} className={styles.extractedChip} style={{ animationDelay: `${i * 0.28}s` }}>
                            <span className={styles.extractedLabel}>{field.label}</span>
                            <span className={styles.extractedValue}>{field.value}</span>
                            <span className={styles.confidence}>{Math.round(field.confidence * 100)} %</span>
                          </div>
                        ))}
                        <div className={styles.extractedNote}>
                          Champs reportés dans le formulaire — vérifiez et complétez les dimensions avant d'enregistrer.
                        </div>
                      </div>
                    )}
                  </div>
                </div>
              )}
            </div>
          )}

          {(mode === "manual" || extracted) && formFields}

          {groupCols.length === 0 && (
            <div className={styles.hint}>Ce pipeline ne définit aucune dimension de série : le document créera une nouvelle série.</div>
          )}

          {addError && <div className={styles.error}>{addError}</div>}

          {(mode === "manual" || extracted) && (
            <div className={styles.scoreSection}>
              <button type="button" className={styles.scoreBtn} onClick={checkScore} disabled={checking || !addForm.amount}>
                {checking ? <Loader2 size={13} className={styles.spin} /> : <ScanLine size={13} />}
                {checking ? "Analyse…" : "Vérifier le score (détection)"}
              </button>
              {checkResult && (() => {
                const aType = checkResult.anomaly_type ?? checkResult.anomalyType;
                const mu = checkResult.reference_mu ?? checkResult.referenceMu;
                const min = checkResult.min_acceptable ?? checkResult.minAcceptable;
                const max = checkResult.max_acceptable ?? checkResult.maxAcceptable;
                const seasonal = checkResult.seasonal;
                const noSeries = scorePct(checkResult.score) === 0 && !aType && mu == null && max == null;
                const isAnomaly = scorePct(checkResult.score) > 0;
                if (noSeries) {
                  return (
                    <div className={cx(styles.result, styles.resultNeutral)}>
                      <div className={styles.resultTitle}>Aucune série ne correspond</div>
                      <div className={styles.resultText}>Ce document créerait une nouvelle série pour ce pipeline. Vérifiez les dimensions saisies si vous attendiez un rattachement.</div>
                    </div>
                  );
                }
                return (
                  <div className={cx(styles.result, isAnomaly ? styles.resultAnomaly : styles.resultOk)}>
                    <div className={styles.resultTitle}>
                      {isAnomaly ? `Anomalie détectée · score ${scorePct(checkResult.score).toFixed(0)}%` : "Document normal"}
                    </div>
                    {aType && <div className={styles.resultMeta}>Type : {aType}</div>}
                    {checkResult.explanation && <div className={styles.resultText}>{checkResult.explanation}</div>}
                    {(mu != null || max != null) && (
                      <div className={styles.resultMono}>
                        μ réf : {mu == null ? "—" : Number(mu).toLocaleString("fr-FR")}{seasonal ? " (moy. du mois · saisonnalité)" : ""} · plage : [{min == null ? "—" : Number(min).toLocaleString("fr-FR")} – {max == null ? "—" : Number(max).toLocaleString("fr-FR")}]
                      </div>
                    )}
                    <div className={styles.resultFootnote}>Vous pouvez enregistrer dans les deux cas. Une alerte sera créée automatiquement si le document est anormal.</div>
                  </div>
                );
              })()}
            </div>
          )}
        </div>

        <div className={styles.footer}>
          <button type="button" className={styles.cancelBtn} onClick={onClose} disabled={addSaving}>Annuler</button>
          <button type="button" className={styles.saveBtn} onClick={onSubmit} disabled={addSaving || (mode === "ocr" && !extracted)}>
            {addSaving ? <Loader2 size={13} className={styles.spin} /> : <CheckCircle2 size={13} />}
            {addSaving ? "Ajout…" : "Enregistrer"}
          </button>
        </div>
      </dialog>
    </div>
  );
}
