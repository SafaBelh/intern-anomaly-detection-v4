import { Link } from "react-router-dom";
import { Activity, Check, ExternalLink, MousePointerClick, ShieldCheck, X } from "lucide-react";
import { CartesianGrid, ReferenceArea, ReferenceLine, ResponsiveContainer, Scatter, ScatterChart, Tooltip, XAxis, YAxis } from "recharts";
import { anomalyAmountLabel, anomalySupplierLabel, scoreToneClass } from "./anomalyViewUtils";

function DetailCell({ label, value, accentClass }) {
  const valueClassName = ["anm-cell-value", accentClass].filter(Boolean).join(" ");
  return (
    <div className="anm-detail-cell">
      <span className="anm-cell-label">{label}</span>
      <span className={valueClassName}>{value}</span>
    </div>
  );
}

function EmptyDetail() {
  return (
    <div className="anm-empty anm-empty-detail">
      <div className="anm-empty-icon anm-empty-icon-neutral">
        <MousePointerClick size={22} color="#6b7280" strokeWidth={1.8} />
      </div>
      <div>
        <div className="anm-empty-title anm-empty-title-small">Sélectionnez une anomalie</div>
        <div className="anm-empty-sub">Le détail et le graphique s'afficheront ici</div>
      </div>
    </div>
  );
}

function seriesTargetFor(anomaly) {
  if (!anomaly?.seriesId) return null;
  const params = new URLSearchParams({ seriesId: anomaly.seriesId });
  if (anomaly.pipelineId) params.set("pipelineId", anomaly.pipelineId);
  if (anomaly.tenantId) params.set("tenantId", anomaly.tenantId);
  return {
    pathname: "/series",
    search: `?${params.toString()}`,
  };
}

export function AnomalyDetailPanel({ chartData, handleFeedback, madResult, minInvoiceCount, selected, setSelected }) {
  const seriesTarget = seriesTargetFor(selected);

  return (
    <div className="anm-detail-col">
      {selected && madResult ? (
        <>
          <div className={`anm-detail-card ${scoreToneClass(selected.score || 0)}`}>
            <div className="anm-detail-header">
              <div>
                <div className="anm-detail-eyebrow">Groupe</div>
                <div className="anm-detail-supplier">{anomalySupplierLabel(selected)}</div>
                {seriesTarget && (
                  <Link
                    className="anm-series-link"
                    to={seriesTarget}
                    state={{
                      openSeries: {
                        seriesId: selected.seriesId,
                        pipelineId: selected.pipelineId,
                        tenantId: selected.tenantId,
                      },
                    }}
                  >
                    Voir la série liée
                    <ExternalLink size={12} />
                  </Link>
                )}
              </div>
              <button className="anm-close" onClick={() => setSelected(null)}>
                <X size={14} />
              </button>
            </div>
            <div className="anm-detail-grid">
              <DetailCell label="Identifiant" value={selected.id} />
              <DetailCell label={selected.anomalyType === "MISSING" ? "Événement détecté" : "Montant détecté"} value={anomalyAmountLabel(selected)} />
              <DetailCell label="Score" value={`${((selected.score || 0) * 100).toFixed(0)}%`} accentClass={scoreToneClass(selected.score || 0)} />
              <DetailCell label="Médiane référence" value={`${madResult.median.toFixed(2)} €`} />
              <DetailCell label="Écart habituel" value={madResult.mad.toFixed(2)} />
              <DetailCell label="Minimum factures" value={`${minInvoiceCount} fact.`} accentClass="anm-text-blue" />
            </div>
          </div>
          <div className="anm-chart-card">
            <div className="anm-chart-title">
              <Activity size={12} />
              Répartition des montants — zone habituelle
            </div>
            <ResponsiveContainer width="100%" height={200}>
              <ScatterChart margin={{ top: 6, right: 8, bottom: 0, left: 0 }}>
                <CartesianGrid strokeDasharray="3 3" stroke="rgba(100,116,139,.16)" />
                <XAxis dataKey="index" tick={{ fontSize: 10, fill: "#6b7280" }} axisLine={false} tickLine={false} />
                <YAxis tick={{ fontSize: 10, fill: "#6b7280" }} axisLine={false} tickLine={false} />
                <Tooltip formatter={(value) => [`${Number(value).toFixed(2)} €`, "Montant"]} />
                <ReferenceArea y1={madResult.lowerBound} y2={madResult.upperBound} fill="#fb7185" fillOpacity={0.05} />
                <ReferenceLine y={madResult.median} stroke="#fb7185" strokeDasharray="5 5" strokeWidth={1.5} />
                <ReferenceLine y={madResult.upperBound} stroke="#fbbf24" strokeDasharray="3 3" strokeWidth={1} />
                <ReferenceLine y={madResult.lowerBound} stroke="#fbbf24" strokeDasharray="3 3" strokeWidth={1} />
                <Scatter dataKey="montant" data={chartData.filter((point) => !point.isAnomaly)} fill="#fb7185" fillOpacity={0.6} />
                <Scatter dataKey="montant" data={chartData.filter((point) => point.isAnomaly)} fill="#fbbf24" shape="diamond" />
              </ScatterChart>
            </ResponsiveContainer>
          </div>
          <div className="anm-actions-card">
            <div className="anm-actions-copy">
              <span className="anm-actions-label">Décision</span>
              <span className="anm-actions-subtitle">Validez le signal pour améliorer le seuil IA.</span>
            </div>
            <button className="anm-action-btn anm-action-confirm" onClick={() => handleFeedback(selected.id, "confirmed")}>
              <span className="anm-action-icon"><Check size={14} strokeWidth={3} /></span>
              <span>
                <span className="anm-action-title">Confirmer</span>
                <span className="anm-action-sub">Anomalie réelle</span>
              </span>
            </button>
            <button className="anm-action-btn anm-action-fp" onClick={() => handleFeedback(selected.id, "false_positive")}>
              <span className="anm-action-icon"><ShieldCheck size={14} strokeWidth={2.5} /></span>
              <span>
                <span className="anm-action-title">Faux positif</span>
                <span className="anm-action-sub">Seuil à ajuster</span>
              </span>
            </button>
            <div className="anm-shortcuts">
              <span className="anm-kbd">F</span>
              <span className="anm-shortcut-label">confirmer</span>
              <span className="anm-divider" />
              <span className="anm-kbd">D</span>
              <span className="anm-shortcut-label">rejeter</span>
            </div>
          </div>
        </>
      ) : (
        <EmptyDetail />
      )}
    </div>
  );
}
