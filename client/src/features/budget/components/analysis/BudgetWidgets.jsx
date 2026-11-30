import { memo } from "react";
import { AlertTriangle, Brain } from "lucide-react";
import { COLORS } from "@/constants/colors";
import { STATUS_META, formatCurrency } from "@/features/budget/utils/budgetHelpers";
import styles from "./BudgetWidgets.module.css";

const C = COLORS;
const MONO = "'JetBrains Mono',monospace";

function cx(...classes) {
  return classes.filter(Boolean).join(" ");
}

export const Card = memo(function Card({ children, className, style }) {
  return (
    <div className={cx("card", styles.card, className)} style={style}>
      {children}
    </div>
  );
});

export function SectionNum({ n, color }) {
  return (
    <div style={{
      width: 26, height: 26, borderRadius: 8,
      background: color || `linear-gradient(135deg,${C.red},${C.red}dd)`,
      display: "flex", alignItems: "center", justifyContent: "center",
      fontSize: 10, fontWeight: 900, color: "#fff", flexShrink: 0,
      boxShadow: color ? `0 4px 12px ${color}48` : `0 4px 12px ${C.red}48`,
      letterSpacing: "-.5px", fontFamily: MONO,
    }}>{n}</div>
  );
}

export function SectionLabel({ n, children, color }) {
  return (
    <div style={{ display: "flex", alignItems: "center", gap: 10, marginBottom: 16 }}>
      {n !== "" && n != null && <SectionNum n={n} color={color} />}
      <span style={{ fontSize: 9, fontWeight: 800, textTransform: "uppercase", letterSpacing: "0.16em", color: C.grey400 }}>
        {children}
      </span>
      <div style={{ flex: 1, height: 1, background: `linear-gradient(90deg,${C.grey200},transparent)` }} />
    </div>
  );
}

export function StatusPill({ status, children }) {
  const meta = STATUS_META[status] || STATUS_META.normal;
  return (
    <span style={{
      display: "inline-flex", alignItems: "center", gap: 5, padding: "3px 9px",
      borderRadius: 20, fontSize: 10, fontWeight: 700, color: meta.color,
      background: meta.bg, border: `1px solid ${meta.border}`, fontFamily: MONO,
    }}>
      <span style={{ width: 5, height: 5, borderRadius: "50%", background: meta.color, display: "inline-block" }} />
      {children || meta.label}
    </span>
  );
}

export function KpiTile({ label, value, sub, accent = C.grey900, delay = 0 }) {
  return (
    <div style={{
      flex: 1, minWidth: 148,
      background: "rgba(255,255,255,.72)",
      backdropFilter: "blur(18px) saturate(180%)",
      border: "1px solid rgba(255,255,255,.85)",
      borderRadius: 18,
      boxShadow: "0 2px 8px rgba(0,0,0,.04), 0 0 0 1px rgba(0,0,0,.03)",
      padding: "20px 22px",
      display: "flex", flexDirection: "column", gap: 8,
      animation: `fadeSlideUp .45s cubic-bezier(.22,1,.36,1) ${delay}ms both`,
    }}>
      <span style={{ fontSize: 9, fontWeight: 800, textTransform: "uppercase", letterSpacing: "0.12em", color: C.grey400 }}>{label}</span>
      <div style={{ fontFamily: MONO, fontSize: 22, fontWeight: 800, color: accent || C.grey900, letterSpacing: "-0.8px", lineHeight: 1 }}>{value}</div>
      {sub && <div style={{ fontSize: 10, color: C.grey400, lineHeight: 1.3 }}>{sub}</div>}
    </div>
  );
}

// ────────────────── SVG CHARTS — real-vs-expected monthly bars + trend area ──────────────────
/* Budget-overrun / forecast / abnormal-rhythm risk banner from /budget/analysis.
   Each risk carries the no-double-counting fields (factureEnCours / engage /
   disponibleProjete) computed in BudgetView. */
export function BudgetAlertsBanner({ risks = [] }) {
  if (!risks || risks.length === 0) return null;
  const sevMeta = (sev) => {
    if (sev === "CRITIQUE") return { color: C.red, bg: "rgba(217,79,61,.06)", bd: "rgba(217,79,61,.26)" };
    if (sev === "ALERTE") return { color: C.warning, bg: "rgba(245,158,11,.06)", bd: "rgba(245,158,11,.26)" };
    return { color: C.info, bg: "rgba(59,130,246,.05)", bd: "rgba(59,130,246,.2)" };
  };
  return (
    <div style={{ background: "rgba(217,79,61,.05)", border: "1px solid rgba(217,79,61,.22)", borderRadius: 16, padding: "16px 20px", display: "flex", flexDirection: "column", gap: 10 }}>
      <div style={{ display: "flex", alignItems: "center", gap: 10 }}>
        <AlertTriangle size={16} color={C.red} />
        <span style={{ fontSize: 9, fontWeight: 800, textTransform: "uppercase", letterSpacing: "0.14em", color: C.red }}>
          Alertes budgétaires — {risks.length} pointeur{risks.length > 1 ? "s" : ""} à risque de dépassement
        </span>
      </div>
      {risks.map((r, i) => {
        const m = sevMeta(r.severity);
        return (
          <div key={r.name || i} style={{ background: m.bg, border: `1px solid ${m.bd}`, borderRadius: 11, padding: "11px 14px", display: "flex", gap: 12, alignItems: "flex-start" }}>
            <span style={{ fontFamily: MONO, fontSize: 9, fontWeight: 800, color: m.color, background: `${m.color}14`, padding: "3px 8px", borderRadius: 6, whiteSpace: "nowrap", flexShrink: 0 }}>{r.name}</span>
            <div style={{ flex: 1, minWidth: 0, fontSize: 11, color: C.grey600, lineHeight: 1.6 }}>
              <span style={{ fontWeight: 800, color: m.color }}>{r.typeText}</span>
              <span style={{ color: C.grey700 }}> — {r.explanation}</span>
              <div style={{ marginTop: 5, display: "flex", gap: 14, flexWrap: "wrap", fontSize: 10, color: C.grey500, fontFamily: MONO }}>
                <span>Consommé <strong style={{ color: C.grey800 }}>{formatCurrency(r.consumed)}</strong></span>
                <span>Budget <strong style={{ color: C.info }}>{formatCurrency(r.budget)}</strong></span>
                {r.factureEnCours != null && <span>Facture en cours <strong style={{ color: C.warning }}>{formatCurrency(r.factureEnCours)}</strong></span>}
                {r.engage != null && <span>Engagé <strong style={{ color: C.info }}>{formatCurrency(r.engage)}</strong></span>}
                <span>Projeté <strong style={{ color: m.color }}>{formatCurrency(r.projected)}</strong></span>
                <span>Restant <strong style={{ color: r.remaining < 0 ? C.red : C.success }}>{formatCurrency(r.remaining)}</strong></span>
                {r.disponibleProjete != null && <span>Disponible projeté <strong style={{ color: r.disponibleProjete < 0 ? C.red : C.success }}>{formatCurrency(r.disponibleProjete)}</strong></span>}
                {r.thresholdDate && <span style={{ color: C.grey400 }}>· seuil ~{r.thresholdDate}</span>}
              </div>
            </div>
          </div>
        );
      })}
    </div>
  );
}

export function SeasonalRiskBanner({ risks = [] }) {
  if (!risks || risks.length === 0) return null;
  return (
    <div style={{ background: "rgba(245,158,11,.06)", border: "1px solid rgba(245,158,11,.28)", borderRadius: 16, padding: "16px 20px", display: "flex", flexDirection: "column", gap: 12 }}>
      <div style={{ display: "flex", alignItems: "center", gap: 10 }}>
        <Brain size={16} color={C.warning} />
        <span style={{ fontSize: 9, fontWeight: 800, textTransform: "uppercase", letterSpacing: "0.14em", color: C.warning }}>
          Analyse saisonnière — Risques identifiés pour le reste de l'année
        </span>
      </div>
      {risks.map((r, i) => (
        <div key={r.name || i} style={{ background: "rgba(245,158,11,.06)", border: "1px solid rgba(245,158,11,.15)", borderRadius: 10, padding: "12px 16px", display: "flex", gap: 12, alignItems: "flex-start" }}>
          <span style={{ fontFamily: MONO, fontSize: 9, fontWeight: 800, color: C.warning, background: "rgba(245,158,11,.12)", padding: "3px 8px", borderRadius: 6, whiteSpace: "nowrap", flexShrink: 0 }}>{r.name}</span>
          <div style={{ fontSize: 11, color: C.grey600, lineHeight: 1.6 }}>
            <strong style={{ color: C.grey800 }}>Attention :</strong> seulement{" "}
            <strong style={{ color: C.warning }}>{r.pct}%</strong> du budget consommé à ce jour,
            mais <strong style={{ color: C.grey800 }}>{Math.round((r.futureFraction || 0) * 100)}%</strong> des dépenses historiques
            tombent après ce mois.
            Budget restant <strong style={{ color: r.remaining < r.futureMonthsAvg ? C.red : C.success }}>{formatCurrency(r.remaining)}</strong> —
            projection saisonnière restante <strong style={{ color: C.grey700 }}>{formatCurrency(r.futureMonthsAvg)}</strong>.
            {r.remaining < r.futureMonthsAvg && (
              <span style={{ color: C.red }}> Risque de dépassement — prévoir notamment {r.peakMonth}.</span>
            )}
          </div>
        </div>
      ))}
    </div>
  );
}
