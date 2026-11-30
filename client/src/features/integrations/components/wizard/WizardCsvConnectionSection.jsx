import { FileText, X } from "lucide-react";
import { CSV_SOURCE_PRESETS, normalizeTableName } from "@/constants/integrationWizard";
import { INTEGRATION_COLORS } from "@/features/integrations/utils/theme";

export function WizardCsvConnectionSection({ csvFiles, onAddPreset, onParseCsvFiles, onRemoveCsvFile }) {
  return (
    <div style={{ display: "flex", flexDirection: "column", gap: 10 }}>
      <div
        style={{
          padding: "14px",
          borderRadius: 12,
          border: `1.5px dashed ${INTEGRATION_COLORS.g300}`,
          background: "rgba(248,247,245,.65)",
        }}
      >
        <div className="label">Sources CSV de test</div>
        <div
          style={{
            display: "grid",
            gridTemplateColumns: "repeat(3, minmax(0, 1fr))",
            gap: 8,
            marginTop: 8,
          }}
        >
          {CSV_SOURCE_PRESETS.map((preset) => {
            const selected = csvFiles.some((file) => file.name === preset.name);
            return (
              <button
                key={preset.name}
                type="button"
                onClick={() => onAddPreset(preset)}
                style={{
                  textAlign: "left",
                  padding: "10px 12px",
                  borderRadius: 11,
                  cursor: "pointer",
                  background: selected ? "rgba(217,79,61,.08)" : "#fff",
                  border: `1.5px solid ${selected ? INTEGRATION_COLORS.red : INTEGRATION_COLORS.g200}`,
                  fontFamily: "inherit",
                }}
              >
                <div style={{ display: "flex", alignItems: "center", gap: 7, marginBottom: 5 }}>
                  <FileText
                    size={13}
                    color={selected ? INTEGRATION_COLORS.red : INTEGRATION_COLORS.g400}
                  />
                  <span
                    style={{
                      fontSize: 11,
                      fontWeight: 800,
                      color: selected ? INTEGRATION_COLORS.red : INTEGRATION_COLORS.g800,
                    }}
                  >
                    {preset.label}
                  </span>
                </div>
                <div className="mono" style={{ fontSize: 10, color: INTEGRATION_COLORS.g500 }}>
                  {normalizeTableName(preset.tableName)}
                </div>
                <div style={{ fontSize: 10, color: INTEGRATION_COLORS.g400, marginTop: 3 }}>
                  {preset.cols.length} colonnes · {preset.rowCount} lignes
                </div>
              </button>
            );
          })}
        </div>
        <div style={{ fontSize: 10, color: INTEGRATION_COLORS.g400, marginTop: 8 }}>
          Sélectionnez une ou plusieurs sources mock pour tester Facture, Commande et Budget
          sans backend.
        </div>
      </div>
      <div
        style={{
          padding: "14px",
          borderRadius: 12,
          border: `1.5px dashed ${INTEGRATION_COLORS.g300}`,
          background: "rgba(248,247,245,.65)",
        }}
      >
        <label className="label" htmlFor="wizard-csv-files">Importer vos propres fichiers CSV</label>
        <input
          id="wizard-csv-files"
          type="file"
          accept=".csv,text/csv"
          multiple
          onChange={(e) => onParseCsvFiles(e.target.files)}
          className="input"
          style={{ marginTop: 6 }}
        />
        <div style={{ fontSize: 10, color: INTEGRATION_COLORS.g400, marginTop: 6 }}>
          Chaque fichier est traité comme une table importable.
        </div>
      </div>
      {csvFiles.length > 0 && (
        <div style={{ display: "flex", flexDirection: "column", gap: 6 }}>
          {csvFiles.map((file) => (
            <div
              key={file.name}
              style={{
                display: "flex",
                alignItems: "center",
                gap: 10,
                padding: "8px 10px",
                borderRadius: 10,
                border: `1px solid ${INTEGRATION_COLORS.g200}`,
                background: "#fff",
              }}
            >
              <FileText size={13} color={INTEGRATION_COLORS.red} />
              <div style={{ flex: 1, minWidth: 0 }}>
                <div className="mono" style={{ fontSize: 11, fontWeight: 800, color: INTEGRATION_COLORS.g800 }}>
                  {normalizeTableName(file.tableName || file.name)}
                </div>
                <div style={{ fontSize: 10, color: INTEGRATION_COLORS.g400 }}>
                  {file.type ? `${file.type} · ` : ""}
                  {file.name} · {(file.cols || []).length} colonnes · {file.rowCount || 0}{" "}
                  lignes
                </div>
              </div>
              <button
                type="button"
                className="btn btn-ghost"
                onClick={() => onRemoveCsvFile(file.name)}
                style={{ fontSize: 10, padding: "4px 8px" }}
              >
                <X size={11} /> Retirer
              </button>
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
