import { useRef, useState } from "react";
import { AlertTriangle, CheckCircle2, Download, FileText, Upload, Wand2 } from "lucide-react";
import { COLORS } from "@/constants/colors";
import { pipelineTemplateString, processPipelineImport } from "./pipelinePresetImport";

// Standalone-pipeline import assistant — the pipelines-side counterpart of the ERP connector
// assistant: download a template, fill it, import it, and the create form opens fully pre-filled.
// Rendered inside the "Importer un JSON" modal in PipelinesView.
export function PipelineImportAssistant({ onAutofill }) {
  const [result, setResult] = useState(null);
  const [fileName, setFileName] = useState("");
  const fileRef = useRef(null);

  const downloadTemplate = () => {
    const blob = new Blob([pipelineTemplateString()], { type: "application/json" });
    const url = URL.createObjectURL(blob);
    const anchor = document.createElement("a");
    anchor.href = url;
    anchor.download = "pipeline-standalone-template.json";
    document.body.appendChild(anchor);
    anchor.click();
    anchor.remove();
    URL.revokeObjectURL(url);
  };

  const onPickFile = async (event) => {
    const file = event.target.files?.[0];
    if (event.target) event.target.value = "";
    if (!file) return;
    setFileName(file.name);
    let text = "";
    try {
      text = await file.text();
    } catch {
      setResult({ ok: false, stage: "parse", parseError: "Impossible de lire le fichier.", errors: [], warnings: [] });
      return;
    }
    setResult(processPipelineImport(text));
  };

  const rowStyle = { display: "flex", alignItems: "center", gap: 8, fontSize: 12, padding: "5px 0" };

  return (
    <div style={{ display: "flex", flexDirection: "column", gap: 14, padding: "4px 2px" }}>
      <p style={{ fontSize: 12.5, color: COLORS.grey600, margin: 0, lineHeight: 1.5 }}>
        Importez un JSON de pipeline déjà rempli (connexion, requête SQL de l'adaptateur, rôles,
        regroupement, tolérances). Je le vérifie, puis j'ouvre le formulaire de création pré-rempli.
      </p>

      <div style={{ display: "flex", gap: 8, flexWrap: "wrap" }}>
        <button className="btn-ghost" onClick={downloadTemplate}>
          <Download size={14} /> Télécharger le modèle
        </button>
        <button className="btn-primary" onClick={() => fileRef.current?.click()}>
          <Upload size={14} /> Importer un JSON
        </button>
        {fileName && (
          <span style={{ ...rowStyle, color: COLORS.grey500 }}>
            <FileText size={13} /> {fileName}
          </span>
        )}
      </div>

      <input
        ref={fileRef}
        type="file"
        accept=".json,.jsonc,application/json"
        style={{ display: "none" }}
        onChange={onPickFile}
      />

      {result && (
        <div className="glass-card-sm" style={{ padding: "12px 14px", display: "flex", flexDirection: "column", gap: 4 }}>
          {result.stage === "parse" ? (
            <div style={{ ...rowStyle, color: COLORS.red }}>
              <AlertTriangle size={14} /> JSON invalide : {result.parseError}
            </div>
          ) : (
            <>
              {result.errors.map((e) => (
                <div key={e.field} style={{ ...rowStyle, color: COLORS.red }}>
                  <AlertTriangle size={14} /> <strong>{e.field}</strong> — {e.message}
                </div>
              ))}
              {result.warnings.map((w) => (
                <div key={w.field} style={{ ...rowStyle, color: COLORS.warning }}>
                  <AlertTriangle size={14} /> <strong>{w.field}</strong> — {w.message}
                </div>
              ))}
              {result.ok && (
                <>
                  <div style={{ ...rowStyle, color: COLORS.success, fontWeight: 600 }}>
                    <CheckCircle2 size={14} /> Configuration valide — « {result.summary.name} » ·{" "}
                    {result.summary.connType.toUpperCase()} · {result.summary.groupBy.length} dimension(s)
                  </div>
                  <button
                    className="btn-primary"
                    style={{ marginTop: 8, alignSelf: "flex-start" }}
                    onClick={() => onAutofill(result.config)}
                  >
                    <Wand2 size={14} /> Créer le pipeline pré-rempli
                  </button>
                </>
              )}
            </>
          )}
        </div>
      )}
    </div>
  );
}
