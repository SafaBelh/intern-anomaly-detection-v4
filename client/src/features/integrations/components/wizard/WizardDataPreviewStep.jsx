import { useState } from "react";
import { CheckCircle2, Database, Layers, RefreshCw, Settings2, Sparkles } from "lucide-react";
import { PIPELINE_DEFS, normalizePipelineRecordType } from "@/constants/integrationWizard";
import {
  previewAdapterSql,
  previewConnectorTable,
  previewUnsavedConnectorTable,
} from "@/features/integrations/api/IntegrationAdminApi";
import { toConnectorApiPayload } from "@/features/integrations/api/connectorApi";
import { InfoBox } from "@/features/integrations/components/wizard/WizardUiPrimitives";
import { INTEGRATION_COLORS } from "@/features/integrations/utils/theme";
import styles from "./WizardSteps.module.css";

export function DataPreviewStep({ data, setData, schema }) {
  const customPipelines = data.customPipelines || [];
  const allTabs = [
    { key: "facture", label: "Factures", Icon: Database, color: PIPELINE_DEFS.facture.color },
    { key: "commande", label: "Commandes", Icon: Layers, color: PIPELINE_DEFS.commande.color },
    ...customPipelines.map((cp) => ({
      key: cp.id,
      label: cp.label,
      Icon: Settings2,
      color: cp.color,
    })),
  ];

  const [activeTab, setActiveTab] = useState("facture");
  const [genData, setGenData] = useState(data.generatedData || {});
  const [loading, setLoading] = useState(false);
  const [previewError, setPreviewError] = useState("");
  const selectedTables = data.selectedTables || [];
  const activeTables = (schema?.tables || []).filter((t) => selectedTables.includes(t.name));
  const pipelines = data.pipelines || {};
  const pl = pipelines[activeTab] || {};
  const plTables = activeTables.filter((t) => (pl.tables || []).includes(t.name));
  const activeRecordType = normalizePipelineRecordType(
    pl.recordType,
    activeTab,
    activeTab === "facture" || activeTab === "commande" ? "INVOICE" : "OTHER",
  );
  let preferredPreviewTable = null;
  if (activeRecordType === "INVOICE") {
    preferredPreviewTable = "factures";
  } else if (activeRecordType === "COMMANDE") {
    preferredPreviewTable = "commandes";
  }
  const previewTable =
    (preferredPreviewTable && plTables.find((t) => t.name === preferredPreviewTable)?.name) ||
    plTables.find((t) => /facture|commande|budget/i.test(t.name))?.name ||
    plTables[0]?.name ||
    activeTables[0]?.name ||
    selectedTables[0] ||
    "";
  const isAdapterPipeline = Boolean(pl.adapterSql && String(pl.adapterSql).trim());

  const generate = async () => {
    if (!isAdapterPipeline && !previewTable) {
      setPreviewError("Sélectionnez au moins une table source dans le pipeline.");
      return;
    }
    setLoading(true);
    setPreviewError("");
    try {
      let rows;
      if (isAdapterPipeline) {
        const res = await previewAdapterSql({
          connector: {
            jdbcUrl: data.jdbcUrl,
            jdbcUsername: data.jdbcUsername,
            jdbcPassword: data.jdbcPassword,
            jdbcDriverClassName: data.jdbcDriverClassName || "org.postgresql.Driver",
            connectionType: "jdbc",
            name: data.name || "preview",
          },
          sql: pl.adapterSql,
          limit: 5,
        });
        if (res?.status === "error") throw new Error(res.message || "Prévisualisation impossible");
        rows = res?.sample || [];
      } else {
        const payload = toConnectorApiPayload(data);
        const res = data.id
          ? await previewConnectorTable(data.id, { table: previewTable, limit: 10 })
          : await previewUnsavedConnectorTable(previewTable, 10, payload);
        if (res?.status === "error") throw new Error(res.message || "Prévisualisation impossible");
        rows = res?.sample || res?.rows || [];
      }
      const next = { ...genData, [activeTab]: rows };
      setGenData(next);
      setData({ ...data, generatedData: next });
      if (!rows.length) {
        const emptyMessage = isAdapterPipeline
          ? "La requête de l'adaptateur ne renvoie aucune ligne."
          : `La table ${previewTable} ne contient aucune ligne à afficher.`;
        setPreviewError(emptyMessage);
      }
    } catch (err) {
      setPreviewError(err.message || "Prévisualisation impossible");
    } finally {
      setLoading(false);
    }
  };
  const activeRows = genData[activeTab] || [];
  let previewButtonSuffix = "";
  if (isAdapterPipeline) {
    previewButtonSuffix = ` (5 documents · ${activeRecordType})`;
  } else if (previewTable) {
    previewButtonSuffix = ` (${previewTable})`;
  }

  return (
    <div className={styles.stepStack}>
      <InfoBox color={INTEGRATION_COLORS.info}>
        Prévisualisez les données réelles par pipeline : pour un pipeline adaptateur SQL,
        l'aperçu montre les 5 premiers documents tels qu'ils seront importés (par type
        d'enregistrement) ; sinon, la table source est prévisualisée.
      </InfoBox>
      <div style={{ display: "flex", gap: 6, flexWrap: "wrap" }}>
        {allTabs.map((t) => (
          <button
            key={t.key}
            onClick={() => setActiveTab(t.key)}
            style={{
              display: "flex",
              alignItems: "center",
              gap: 6,
              padding: "7px 14px",
              borderRadius: 10,
              border: `1.5px solid ${activeTab === t.key ? t.color : "transparent"}`,
              background: activeTab === t.key ? `${t.color}12` : "transparent",
              color: activeTab === t.key ? t.color : INTEGRATION_COLORS.g500,
              cursor: "pointer",
              fontSize: 12,
              fontWeight: 700,
              fontFamily: "'DM Sans',sans-serif",
            }}
          >
            <t.Icon size={13} /> {t.label}
            {genData[t.key] && (
              <span
                style={{
                  fontSize: 9,
                  padding: "1px 5px",
                  borderRadius: 99,
                  background: INTEGRATION_COLORS.successLight,
                  color: "#15803d",
                }}
              >
                <CheckCircle2 size={8} />
              </span>
            )}
          </button>
        ))}
      </div>
      <button
        className="btn btn-primary"
        onClick={generate}
        disabled={loading || (!isAdapterPipeline && !previewTable)}
      >
        {loading ? <RefreshCw size={13} className="spin" /> : <Sparkles size={13} />} Préparer
        aperçu{previewButtonSuffix}
      </button>
      {previewError && (
        <div
          style={{
            padding: "10px 12px",
            borderRadius: 10,
            background: "rgba(217,79,61,.08)",
            border: "1px solid rgba(217,79,61,.22)",
            color: INTEGRATION_COLORS.red,
            fontSize: 12,
          }}
        >
          {previewError}
        </div>
      )}
      {activeRows.length > 0 ? (
        <div style={{ borderRadius: 12, border: `1px solid ${INTEGRATION_COLORS.g200}`, overflow: "hidden" }}>
          <div style={{ overflowX: "auto" }}>
            <table className="gen-table">
              <thead>
                <tr>
                  {Object.keys(activeRows[0]).map((h) => (
                    <th key={h}>{h}</th>
                  ))}
                </tr>
              </thead>
              <tbody>
                {activeRows.map((row) => (
                  <tr key={Object.entries(row).map(([col, value]) => `${col}:${String(value)}`).join("|")}>
                    {Object.entries(row).map(([col, v]) => (
                      <td key={col} title={String(v)}>
                        {String(v)}
                      </td>
                    ))}
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      ) : (
        <div
          style={{
            padding: "3rem",
            textAlign: "center",
            color: INTEGRATION_COLORS.g400,
            background: INTEGRATION_COLORS.g50,
            borderRadius: 12,
            border: `1px dashed ${INTEGRATION_COLORS.g200}`,
          }}
        >
          <Sparkles size={32} style={{ display: "block", margin: "0 auto 12px", opacity: 0.4 }} />
          <p style={{ fontSize: 13 }}>
            Aucune donnée locale générée. Les aperçus doivent venir du serveur.
          </p>
        </div>
      )}
    </div>
  );
}
