import { memo } from "react";
import { ChevronRight, Download, ShieldCheck, TriangleAlert } from "lucide-react";
import { addAuditEntry } from "@/features/audit/model/auditActions";
import { downloadCSV } from "@/features/pipelines/api/PipelineWorkspaceApi";
import { anomalyAmountLabel, anomalySupplierLabel, friendlyType, scoreToneClass, typeColor, typeToneClass } from "./anomalyViewUtils";

const AnomalyRow = memo(function AnomalyRow({ anomaly, isSelected, onClick }) {
  const score = anomaly.score || 0;
  const color = typeColor(anomaly.anomalyType);
  const typeTone = typeToneClass(anomaly.anomalyType);
  const scoreTone = scoreToneClass(score);
  let recordTypeLabel = anomaly.recordType;
  if (anomaly.recordType === "INVOICE") recordTypeLabel = "Facture";
  else if (anomaly.recordType === "COMMANDE") recordTypeLabel = "Commande";

  return (
    <button type="button" className={`anm-row ${scoreTone}${isSelected ? " selected" : ""}`} onClick={onClick}>
      <div className={`anm-row-icon ${typeTone}`}>
        <TriangleAlert size={15} color={color} strokeWidth={2.5} />
      </div>
      <div className="anm-row-content">
        <div className="anm-row-supplier">{anomalySupplierLabel(anomaly)}</div>
        <div className="anm-row-meta">
          {anomaly.recordType && (
            <span className="anm-type-tag" style={{ background: "rgba(100,116,139,.12)", color: "#475569" }}>
              {recordTypeLabel}
            </span>
          )}
          <span className={`anm-type-tag ${typeTone}`}>{friendlyType(anomaly.anomalyType)}</span>
          <span className="anm-meta-dot">·</span>
          <span className="anm-row-amount">{anomalyAmountLabel(anomaly)}</span>
          {(anomaly.documentDate || anomaly.detectedAt || anomaly.detectionDate) && (
            <>
              <span className="anm-meta-dot">·</span>
              <span className="anm-row-date">{(() => {
                const raw = anomaly.documentDate || anomaly.detectedAt || anomaly.detectionDate;
                const date = new Date(raw);
                return Number.isNaN(date.getTime()) ? String(raw) : date.toLocaleDateString("fr-FR");
              })()}</span>
            </>
          )}
        </div>
      </div>
      <div className={`anm-score-badge ${scoreTone}`}>
        <span className="anm-score-num">{(score * 100).toFixed(0)}%</span>
        <span className="anm-score-label">Score</span>
      </div>
      <ChevronRight size={13} color="rgba(100,116,139,.45)" />
    </button>
  );
});

function EmptyList() {
  return (
    <div className="anm-empty">
      <div className="anm-empty-icon anm-empty-icon-success">
        <ShieldCheck size={26} color="#34d399" strokeWidth={2} />
      </div>
      <div>
        <div className="anm-empty-title">Aucune anomalie détectée</div>
        <div className="anm-empty-sub">Votre pipeline est sain. Les anomalies apparaîtront ici dès leur détection.</div>
      </div>
    </div>
  );
}

export function AnomalyList({ anomalies, onSelect, selected, tenantName }) {
  return (
    <div className="anm-list-col">
      <div className="anm-list-header">
        <span className="anm-list-title">
          <TriangleAlert size={12} color="#fb7185" />
          Anomalies
          <span className="anm-count-badge">{anomalies.length}</span>
        </span>
        <button
          className="anm-csv-btn"
          onClick={() => {
            downloadCSV(
              anomalies.map((anomaly) => ({
                id: anomaly.id,
                groupe: anomalySupplierLabel(anomaly),
                montant: anomaly.actualAmount || anomaly.amount,
                type: anomaly.anomalyType,
                score: anomaly.score,
                date: anomaly.detectedAt || anomaly.detectionDate,
              })),
              `anomalies-${tenantName || "global"}-${new Date().toISOString().slice(0, 10)}.csv`,
            );
            addAuditEntry("Export CSV", `Anomalies — ${anomalies.length} lignes exportées`);
          }}
        >
          <Download size={11} />
          CSV
        </button>
      </div>
      {anomalies.length === 0 ? (
        <EmptyList />
      ) : (
        <div className="anm-list-stack">
          {anomalies.map((anomaly) => (
            <AnomalyRow key={anomaly.id} anomaly={anomaly} isSelected={selected?.id === anomaly.id} onClick={() => onSelect(anomaly)} />
          ))}
        </div>
      )}
    </div>
  );
}
