import { AlertCircle, CheckCircle2, RefreshCw, Sparkles, X } from "lucide-react";
import {
  PIPELINE_DEFS,
  PIPELINE_RECORD_TYPE_OPTIONS,
  normalizePipelineRecordType,
} from "@/constants/integrationWizard";
import { getPipelineGroupByErrors } from "@/features/integrations/model/PipelineValidation";
import { INTEGRATION_COLORS } from "@/features/integrations/utils/theme";
import styles from "./WizardSteps.module.css";

function groupByErrorMessage(error) {
  if (error.type === "unmapped") return `${error.label}: champ(s) de regroupement non mappé(s) (${error.fields.join(", ")})`;
  if (error.type === "supplier") return `${error.label}: fournisseur requis`;
  if (error.type === "tenant") return `${error.label}: colonne tenant requise`;
  if (error.type === "sourceKey") return `${error.label}: clé source requise`;
  return `${error.label}: regroupement requis`;
}

function recordTypeLabel(value) {
  return PIPELINE_RECORD_TYPE_OPTIONS.find((option) => option.value === value)?.label || value;
}

function pipelineEntries(data) {
  const customPipelines = data.customPipelines || [];
  return [
    ...["facture", "commande"].map((key) => ({ key, label: PIPELINE_DEFS[key].label })),
    ...customPipelines.map((cp) => ({ key: cp.id, label: cp.label })),
  ];
}

function pipelineRecordTypeRows(data) {
  const pipelines = data.pipelines || {};
  return pipelineEntries(data)
    .filter(({ key }) => pipelines[key]?.enabled !== false)
    .map(({ key, label }) => {
      const fallback = key === "facture" || key === "commande" ? "INVOICE" : "OTHER";
      const recordType = normalizePipelineRecordType(pipelines[key]?.recordType, key, fallback);
      return `${label}: ${recordTypeLabel(recordType)}`;
    });
}

function enabledPipelineLabels(data) {
  const pipelines = data.pipelines || {};
  return pipelineEntries(data)
    .filter(({ key }) => pipelines[key]?.enabled !== false)
    .map(({ label }) => label);
}

function connectionDetail(data) {
  if (data.connectionType === "csv") return `${(data.csvFiles || []).length} fichier(s) CSV`;
  if (data.connectionType === "api") return `${(data.apiResources || []).length} ressource(s) API`;
  return data.jdbcUrl || "—";
}

function authDetail(data) {
  if (!data.authType || data.authType === "NONE") return "Aucune (connexion directe)";
  const publicKeyStatus = (data.publicKey || "").includes("BEGIN") ? "présente" : "absente";
  return `${data.authType} · ${data.algorithm || "RS256"} · clé ${publicKeyStatus}`;
}

function validationDetailFor({ adapterOnly, groupByErrors, isValid }) {
  if (isValid) return "Toutes les étapes critiques sont complètes.";
  if (groupByErrors.length > 0) return groupByErrors.map(groupByErrorMessage).join(" · ");
  return adapterOnly ? "Vérifiez le nom du connecteur." : "Vérifiez le nom et la sélection de tables.";
}

function summaryRows({ adapterOnly, data, enabledPl, pipelineRecordTypes, tenants }) {
  const linkedTenantsCount = tenants.filter((t) => t.platformTenantId).length;
  const isolatedTenantsCount = tenants.filter((t) => t.storageMode === "isolated").length;
  const linkedTenantsText = linkedTenantsCount > 0 ? " · " + linkedTenantsCount + " lié(s)" : "";
  const isolatedTenantsText = isolatedTenantsCount > 0 ? " · " + isolatedTenantsCount + " DB isolée(s)" : "";
  return [
    ["Nom", data.name || "—"],
    ["Type", data.connectorType || "—"],
    ["Auth", authDetail(data)],
    ["Connexion", `${(data.connectionType || "jdbc").toUpperCase()} · ${connectionDetail(data)}`],
    ["Tables", adapterOnly ? "Adaptateur SQL (pas de sélection de tables)" : (data.selectedTables || []).length + " table(s)"],
    ["Pipelines", enabledPl.join(" · ") || "—"],
    ["Types documents", pipelineRecordTypes.join(" · ") || "—"],
    ["Tenants", `${tenants.length} tenant(s)${linkedTenantsText}${isolatedTenantsText}`],
    ["Tenants actifs", `${tenants.filter((t) => t.active).length} / ${tenants.length}`],
    ["Données test", data.generatedData && Object.keys(data.generatedData).length > 0 ? "✓ Générées" : "Non générées"],
    ["Budget", data.budgetTemplate?.budgetSource?.table || data.budgetFormula?.length > 0 ? "✓ Configuré" : "Non configuré"],
  ];
}

export function SummaryStep({ data, onSave, onDelete, initialData }) {
  const tenants = data.tenants || [];
  const pipelines = data.pipelines || {};
  const pipelineRecordTypes = pipelineRecordTypeRows(data);
  const enabledPl = enabledPipelineLabels(data);

  const groupByErrors = getPipelineGroupByErrors(data);
  const enabledConfigs = Object.values(pipelines || {}).filter((pl) => pl && pl.enabled !== false);
  const adapterOnly =
    enabledConfigs.length > 0 &&
    enabledConfigs.every((pl) => pl.adapterSql && String(pl.adapterSql).trim());
  const isValid =
    data.name && (adapterOnly || (data.selectedTables || []).length > 0) && groupByErrors.length === 0;
  const validationDetail = validationDetailFor({ adapterOnly, groupByErrors, isValid });
  const rows = summaryRows({ adapterOnly, data, enabledPl, pipelineRecordTypes, tenants });

  return (
    <div className={styles.summaryStack}>
      <div
        style={{
          display: "flex",
          alignItems: "center",
          gap: 14,
          padding: "14px 18px",
          borderRadius: 14,
          background: isValid ? INTEGRATION_COLORS.successLight : INTEGRATION_COLORS.warningLight,
          border: `1px solid ${isValid ? INTEGRATION_COLORS.successBorder : "rgba(245,158,11,.3)"}`,
        }}
      >
        <div
          style={{
            width: 40,
            height: 40,
            borderRadius: 12,
            background: isValid ? "rgba(34,197,94,.15)" : "rgba(245,158,11,.15)",
            display: "flex",
            alignItems: "center",
            justifyContent: "center",
            flexShrink: 0,
          }}
        >
          {isValid ? (
            <CheckCircle2 size={22} color={INTEGRATION_COLORS.success} />
          ) : (
            <AlertCircle size={22} color={INTEGRATION_COLORS.warning} />
          )}
        </div>
        <div>
          <div style={{ fontSize: 14, fontWeight: 700, color: isValid ? "#15803d" : "#92400e" }}>
            {isValid ? "Connecteur prêt à créer" : "Configuration incomplète"}
          </div>
          <div style={{ fontSize: 11, color: isValid ? "#16a34a" : "#b45309", marginTop: 2 }}>
            {validationDetail}
          </div>
        </div>
      </div>

      <div style={{ background: "#fff", border: `1px solid ${INTEGRATION_COLORS.g200}`, borderRadius: 14, overflow: "hidden" }}>
        {rows.map(([k, v], i) => (
          <div
            key={k}
            style={{
              display: "flex",
              padding: "10px 16px",
              borderBottom: i < rows.length - 1 ? `1px solid ${INTEGRATION_COLORS.g100}` : "none",
              background: i % 2 === 0 ? "transparent" : "rgba(248,247,245,.4)",
            }}
          >
            <span style={{ fontSize: 11, color: INTEGRATION_COLORS.g400, flex: "0 0 160px" }}>
              {k}
            </span>
            <span
              style={{
                fontSize: 11,
                color: String(v).startsWith("✓")
                  ? INTEGRATION_COLORS.success
                  : INTEGRATION_COLORS.g900,
                fontWeight: 600,
              }}
            >
              {String(v)}
            </span>
          </div>
        ))}
      </div>

      <div style={{ display: "flex", gap: 10 }}>
        <button
          className="btn btn-primary"
          onClick={onSave}
          disabled={!isValid}
          style={{ flex: 1, justifyContent: "center", fontSize: 13, padding: 10 }}
        >
          {initialData?.id ? (
            <>
              <RefreshCw size={14} /> Enregistrer
            </>
          ) : (
            <>
              <Sparkles size={14} /> Créer le connecteur
            </>
          )}
        </button>
        {initialData?.id && onDelete && (
          <button className="btn btn-danger" onClick={onDelete}>
            <X size={14} /> Supprimer
          </button>
        )}
      </div>
    </div>
  );
}
