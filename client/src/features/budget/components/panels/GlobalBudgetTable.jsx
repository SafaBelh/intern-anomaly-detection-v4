import { useMemo, useState } from "react";
import { Flag, Search } from "lucide-react";
import { COLORS } from "@/constants/colors";
import { formatCurrency } from "@/features/budget/utils/budgetHelpers";
import { Card, SectionNum } from "@/features/budget/components/analysis/BudgetWidgets";

const C = COLORS;
const MONO = "'JetBrains Mono',monospace";
const fmtM = formatCurrency;

export function GlobalBudgetTable({ seriesStats = [], onSelectSeries, flaggedSuppliers, onToggleFlag, invoices = [] }) {
  const [search, setSearch] = useState("");
  const isFlagged = useMemo(() => {
    if (flaggedSuppliers instanceof Set) return (name) => flaggedSuppliers.has(name);
    if (Array.isArray(flaggedSuppliers)) return (name) => flaggedSuppliers.includes(name);
    return () => false;
  }, [flaggedSuppliers]);
  const filtered = seriesStats.filter((s) => s.name.toLowerCase().includes(search.toLowerCase()));

  const anomaliesBySupplier = useMemo(() => {
    const m = {};
    (invoices || []).forEach((i) => {
      if (i.status === "anomaly") {
        const key = i.supplierName || i.supplier || "";
        m[key] = (m[key] || 0) + 1;
      }
    });
    return m;
  }, [invoices]);

  return (
    <Card>
      <div style={{ display: "flex", alignItems: "center", gap: 14, padding: "18px 22px", borderBottom: "1px solid rgba(255,255,255,.85)" }}>
        <SectionNum n="2" />
        <div style={{ flex: 1 }}>
          <div style={{ fontSize: 9, fontWeight: 800, textTransform: "uppercase", letterSpacing: ".16em", color: C.grey400 }}>Analyse des dépenses par groupe</div>
          <div style={{ fontSize: 10, color: C.grey400, marginTop: 2, textTransform: "none", letterSpacing: 0 }}>
            Comportement de dépense &amp; prévision · le budget officiel (alloué/engagé/liquidé) est dans les onglets Synthèse / Engagé / Liquidé.
          </div>
        </div>
        <div style={{ position: "relative" }}>
          <Search size={12} color={C.grey300} style={{ position: "absolute", left: 10, top: "50%", transform: "translateY(-50%)", pointerEvents: "none" }} />
          <input style={{ width: 210, fontSize: 11, borderRadius: 10, border: `1.5px solid ${C.grey200}`, background: "rgba(255,255,255,.88)", padding: "9px 13px 9px 30px", outline: "none", fontFamily: "inherit", color: C.grey900 }}
            placeholder="Filtrer fournisseur…" value={search} onChange={(e) => setSearch(e.target.value)} />
        </div>
      </div>
      <div style={{ overflowX: "auto" }}>
        <table style={{ width: "100%", minWidth: 800, borderCollapse: "collapse", fontSize: 11 }}>
          <thead>
            <tr style={{ background: "rgba(0,0,0,.02)" }}>
              {["Groupe / Fournisseur", "Réalisé YTD", "Moy. mensuelle", "Projeté fin d'année", "Anomalies", "Comportement", "Alerte", "Analyse"].map((h, i) => {
                let headAlign = "right";
                if (i === 0) headAlign = "left";
                else if (i >= 4) headAlign = "center";
                return (
                  <th key={h} style={{ textAlign: headAlign, padding: "11px 14px", borderBottom: `1.5px solid ${C.grey200}`, color: C.grey400, fontSize: 9, fontWeight: 800, textTransform: "uppercase", letterSpacing: "0.1em", whiteSpace: "nowrap" }}>{h}</th>
                );
              })}
            </tr>
          </thead>
          <tbody>
            {filtered.slice(0, 20).map((s, i) => {
              const flagged = isFlagged(s.name);
              const monthsWithData = (s.monthly ? Object.keys(s.monthly).length : 0) || 12;
              const avgMonthly = s.avg == null ? (s.currentYearTotal / Math.max(1, monthsWithData)) : s.avg;
              const anomalies = anomaliesBySupplier[s.supplier] || anomaliesBySupplier[s.name] || 0;
              const accelerating = s.projectedYearTotal > s.currentYearTotal * 1.5 && s.currentYearTotal > 0;
              let behaviour = "normal";
              if (anomalies > 0) behaviour = "anomalie";
              else if (accelerating) behaviour = "accélération";
              let bColor = C.success;
              let bLabel = "Normal";
              if (behaviour === "anomalie") { bColor = C.red; bLabel = "Anomalies"; }
              else if (behaviour === "accélération") { bColor = C.warning; bLabel = "Accélération"; }
              return (
                <tr key={`${s.name}-${i}`} style={{ borderBottom: `1px solid ${C.grey100}`, cursor: "pointer" }} onClick={() => onSelectSeries?.(s)}>
                  <td style={{ padding: "12px 14px", fontWeight: 700, fontSize: 12, color: C.grey900 }}>{s.name}</td>
                  <td style={{ padding: "12px 14px", textAlign: "right", fontFamily: MONO, fontWeight: 800, color: C.grey900 }}>{fmtM(s.currentYearTotal)}</td>
                  <td style={{ padding: "12px 14px", textAlign: "right", fontFamily: MONO, color: C.grey600 }}>{fmtM(avgMonthly)}</td>
                  <td style={{ padding: "12px 14px", textAlign: "right", fontFamily: MONO, color: C.grey700 }}>{fmtM(s.projectedYearTotal)}</td>
                  <td style={{ padding: "12px 14px", textAlign: "center" }}>
                    {anomalies > 0 ? <span style={{ fontFamily: MONO, fontSize: 10, fontWeight: 800, color: C.red, background: "rgba(217,79,61,.1)", padding: "2px 8px", borderRadius: 8 }}>{anomalies}</span> : <span style={{ fontSize: 10, color: C.grey300 }}>—</span>}
                  </td>
                  <td style={{ padding: "12px 14px", textAlign: "center" }}><span style={{ fontFamily: MONO, fontSize: 10, fontWeight: 700, color: bColor }}>{bLabel}</span></td>
                  <td style={{ padding: "12px 14px", textAlign: "center" }} onClick={(e) => e.stopPropagation()}>
                    <button onClick={() => onToggleFlag?.(s.name)} style={{ background: "none", border: "none", cursor: "pointer", padding: 5, borderRadius: 7, display: "inline-flex", alignItems: "center", justifyContent: "center" }} title={flagged ? "Désactiver l'alerte" : "Créer une alerte"}>
                      <Flag size={14} fill={flagged ? C.red : "none"} color={flagged ? C.red : C.grey400} />
                    </button>
                  </td>
                  <td style={{ padding: "12px 14px", textAlign: "center" }} onClick={(e) => e.stopPropagation()}>
                    <button onClick={() => onSelectSeries?.(s)} style={{ padding: "6px 14px", borderRadius: 9, fontSize: 10, fontWeight: 700, cursor: "pointer", border: `1px solid ${C.grey200}`, background: "transparent", color: C.grey500, fontFamily: "inherit" }}>Analyse</button>
                  </td>
                </tr>
              );
            })}
            {filtered.length === 0 && (
              <tr><td colSpan={99} style={{ padding: 36, textAlign: "center", color: C.grey300, fontStyle: "italic", fontSize: 12 }}>Aucun fournisseur trouvé</td></tr>
            )}
          </tbody>
        </table>
      </div>
      {filtered.length > 20 && (
        <div style={{ padding: "10px 14px", textAlign: "center", fontSize: 10, color: C.grey400, fontStyle: "italic" }}>Affichage des 20 premiers sur {filtered.length} lignes de dépense</div>
      )}
    </Card>
  );
}
