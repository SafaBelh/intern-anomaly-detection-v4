import { Fragment, useMemo } from "react";
import { TriangleAlert } from "lucide-react";
import { COLORS } from "@/constants/colors";
import {
  CURRENT_EXERCISE_YEAR,
  CURRENT_MONTH_IDX,
  HEAT_BLUE,
  HEAT_LEVELS,
  formatCurrency,
  heatLevel,
  monthName,
  monthShort,
} from "@/features/budget/utils/budgetHelpers";
import { Card, KpiTile, SectionLabel } from "@/features/budget/components/analysis/BudgetWidgets";

const C = COLORS;
const MONO = "'JetBrains Mono',monospace";
const fmtM = formatCurrency;

export function CommandesBudgetPanel({ commandes = [], budgetSeries = [] }) {
  const nowYear = CURRENT_EXERCISE_YEAR;
  const nowMonth = CURRENT_MONTH_IDX;

  const totalOrdered = budgetSeries.reduce((s, c) => s + (c.totalCommandes || 0), 0);
  const totalBudget = budgetSeries.reduce((s, c) => s + (c.budgetAlloue || 0), 0);
  const totalProjection = budgetSeries.reduce((s, c) => s + (c.projection || 0), 0);
  const overrunSeries = budgetSeries.filter((s) => (s.projection || 0) > (s.budgetAlloue || 0));

  const seasonalRisks = useMemo(() => {
    return budgetSeries.map((s) => {
      const rhythm = s.monthlyRhythm || s.monthlyForecast || [];
      const total = rhythm.reduce((a, b) => a + (b || 0), 0);
      if (total <= 0) return null;
      const lateAvg = (rhythm[10] || 0) + (rhythm[11] || 0);
      const latePct = lateAvg / total;
      const risk = latePct > 0.2 && (s.projection || 0) > (s.budgetAlloue || 0);
      return risk ? { name: s.label || s.budgetCode, latePct: Math.round(latePct * 100), lateAvg } : null;
    }).filter(Boolean);
  }, [budgetSeries]);

  const seasonalStatusMeta = {
    normal: { label: "Normal", color: C.success, bg: "rgba(34,197,94,.08)", border: "rgba(34,197,94,.2)" },
    over: { label: "Dépassement", color: C.red, bg: "rgba(217,79,61,.08)", border: "rgba(217,79,61,.2)" },
  };

  const heatmapPointers = useMemo(() => {
    return budgetSeries.map((s) => {
      const actual = s.monthlyActual || s.monthlyProfile || [];
      const rhythm = s.monthlyRhythm || s.monthlyProfile || [];
      const forecast = s.monthlyForecast || [];
      const cells = Array.from({ length: 12 }, (_, i) => (i < nowMonth ? (actual[i] || 0) : (rhythm[i] || forecast[i] || 0)));
      const dims = Array.isArray(s.dimensions) ? s.dimensions : [];
      const name = s.label || dims.map((d) => d.value).filter(Boolean).join(" · ") || s.budgetCode;
      const anomalyMonths = s.anomalyMonths instanceof Set ? s.anomalyMonths : new Set();
      return {
        code: s.budgetCode,
        name,
        cells,
        anomalyMonths,
        rowFlag: (s.anomalyCount || 0) > 0 && anomalyMonths.size === 0,
      };
    }).filter((s) => s.cells.some((v) => v > 0));
  }, [budgetSeries, nowMonth]);

  const pastMaxHeat = Math.max(...heatmapPointers.flatMap((s) => s.cells.filter((_, i) => i < nowMonth)), 1);
  const futureMaxHeat = Math.max(...heatmapPointers.flatMap((s) => s.cells.filter((_, i) => i >= nowMonth)), 1);

  if (budgetSeries.length === 0) {
    return <Card style={{ padding: 20, fontSize: 12, color: C.grey500 }}>Aucune série commande budgétaire — lancez le pipeline commande correspondant.</Card>;
  }

  return (
    <div style={{ display: "flex", flexDirection: "column", gap: 16 }}>
      <div style={{ display: "flex", gap: 12, flexWrap: "wrap" }}>
        <KpiTile label="Total Commandé" value={fmtM(totalOrdered)} sub={`${commandes.length || budgetSeries.reduce((a, s) => a + (s.orderCount || 0), 0)} commandes`} accent={C.info} delay={0} />
        <KpiTile label="Budget Alloué" value={fmtM(totalBudget)} sub={`Table budgets ${nowYear}`} accent={C.success} delay={60} />
        <KpiTile label="Projection Fin d'Année" value={fmtM(totalProjection)} sub="Réalisé + profil restant" accent={overrunSeries.length ? C.red : C.success} delay={120} />
        <KpiTile label="Alertes Budget" value={overrunSeries.length} sub="Projection > budget" accent={overrunSeries.length ? C.red : C.success} delay={180} />
      </div>

      {seasonalRisks.length > 0 && (
        <div style={{ background: "rgba(245,158,11,.06)", border: "1px solid rgba(245,158,11,.28)", borderRadius: 16, padding: "16px 20px", display: "flex", flexDirection: "column", gap: 10 }}>
          <div style={{ display: "flex", alignItems: "center", gap: 10 }}>
            <TriangleAlert size={16} color={C.warning} />
            <span style={{ fontSize: 9, fontWeight: 800, textTransform: "uppercase", letterSpacing: "0.14em", color: C.warning }}>Risque de dépassement saisonnier — fin d'exercice</span>
          </div>
          <p style={{ fontSize: 11, color: C.grey600, margin: 0, lineHeight: 1.7 }}>
            Les pointeurs <strong style={{ color: C.grey800 }}>{seasonalRisks.map((r) => r.name).join(", ")}</strong> ont historiquement un pic en fin d'année.
            Les deux derniers mois représentent <strong style={{ color: C.warning }}>{Math.round(seasonalRisks.reduce((a, r) => a + r.latePct, 0) / seasonalRisks.length)}%</strong> du rythme annuel moyen.
            Sur la base de l'historique, environ <strong style={{ color: C.red }}>{fmtM(seasonalRisks.reduce((a, r) => a + r.lateAvg, 0))}</strong> supplémentaires sont attendus — vérifiez l'adéquation du budget restant.
          </p>
        </div>
      )}

      <Card>
        <div style={{ borderBottom: "1px solid rgba(255,255,255,.85)", padding: "12px 18px", fontFamily: MONO, fontSize: 9, fontWeight: 700, textTransform: "uppercase", letterSpacing: ".1em", color: C.grey400, background: "rgba(0,0,0,.025)", borderRadius: "18px 18px 0 0" }}>
          Analyse par pointeur budgétaire — exercice {nowYear}
        </div>
        <div style={{ overflowX: "auto" }}>
          <table style={{ width: "100%", minWidth: 700, borderCollapse: "collapse", fontSize: 11 }}>
            <thead>
              <tr style={{ background: "rgba(0,0,0,.02)", borderBottom: `1.5px solid ${C.grey200}` }}>
                {[
                  { h: "Pointeur", align: "left" }, { h: "Libellé", align: "left" }, { h: "Volume", align: "left" },
                  { h: `Total ${nowYear}`, align: "right" }, { h: "Budget alloué", align: "right", c: C.info },
                  { h: "Projection", align: "right" }, { h: "Dépassement", align: "right" }, { h: "Projection/Budget", align: "right" }, { h: "Alerte projection", align: "center", c: C.warning },
                ].map((col) => (
                  <th key={col.h} style={{ padding: "11px 14px", textAlign: col.align, fontSize: 9, fontWeight: 800, textTransform: "uppercase", letterSpacing: ".1em", color: col.c || C.grey400, whiteSpace: "nowrap", borderBottom: `1.5px solid ${C.grey200}` }}>{col.h}</th>
                ))}
              </tr>
            </thead>
            <tbody>
              {budgetSeries.map((c, i) => {
                const overrun = (c.projection || 0) > (c.budgetAlloue || 0);
                const sm = overrun ? seasonalStatusMeta.over : seasonalStatusMeta.normal;
                const taux = c.budgetAlloue > 0 ? (c.projection / c.budgetAlloue) * 100 : 0;
                return (
                  <tr key={c.budgetCode || i} style={{ borderBottom: `1px solid ${C.grey100}` }}>
                    <td style={{ padding: "12px 14px", fontFamily: MONO, fontWeight: 700, color: C.grey900, fontSize: 10 }}>{c.budgetCode}</td>
                    <td style={{ padding: "12px 14px", color: C.grey600 }}>{c.label}</td>
                    <td style={{ padding: "12px 14px", color: C.grey600, fontSize: 10 }}>{c.orderCount} commandes</td>
                    <td style={{ padding: "12px 14px", textAlign: "right", fontFamily: MONO, fontWeight: 600, color: C.grey700 }}>{fmtM(c.totalCommandes)}</td>
                    <td style={{ padding: "12px 14px", textAlign: "right", fontFamily: MONO, fontWeight: 800, color: C.info }}>{fmtM(c.budgetAlloue)}</td>
                    <td style={{ padding: "12px 14px", textAlign: "right", fontFamily: MONO, fontWeight: 600, color: C.grey700 }}>{fmtM(c.projection)}</td>
                    <td style={{ padding: "12px 14px", textAlign: "right", fontFamily: MONO, fontWeight: 800, color: overrun ? C.red : C.success }}>{overrun ? `+${fmtM(c.overrunAmount)}` : "0 €"}</td>
                    <td style={{ padding: "12px 14px", textAlign: "right", fontFamily: MONO, fontWeight: 700, color: overrun ? C.red : C.grey600 }}>{taux.toFixed(1)}%</td>
                    <td style={{ padding: "12px 14px", textAlign: "center" }}>
                      <span style={{ display: "inline-flex", alignItems: "center", padding: "3px 9px", borderRadius: 20, fontSize: 10, fontWeight: 700, color: sm.color, background: sm.bg, border: `1px solid ${sm.border}`, fontFamily: MONO, whiteSpace: "nowrap" }}>
                        {overrun ? `BUDGET_OVERRUN +${fmtM(c.overrunAmount)}` : sm.label}
                      </span>
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      </Card>

      <Card style={{ padding: "18px 22px" }}>
        <SectionLabel n="">Heatmap de saisonnalité — rythme des commandes par mois</SectionLabel>
        <div style={{ overflowX: "auto", paddingBottom: 4 }}>
          <div style={{ display: "grid", gridTemplateColumns: "minmax(190px,230px) repeat(12, minmax(30px,1fr))", gap: 5, alignItems: "center", minWidth: 720 }}>
            <div />
            {Array.from({ length: 12 }).map((_, m) => (
              <div key={monthShort(m)} style={{ textAlign: "center", fontSize: 10, fontWeight: 600, color: m >= nowMonth ? C.info : C.grey400, letterSpacing: ".02em" }}>{monthShort(m)}</div>
            ))}
            {heatmapPointers.map((s) => (
              <Fragment key={s.code}>
                <div style={{ minWidth: 0, paddingRight: 10 }}>
                  <div style={{ display: "flex", alignItems: "center", gap: 5, fontSize: 11, fontWeight: 700, color: C.grey800, lineHeight: 1.25 }}>
                    {s.rowFlag && <TriangleAlert size={11} color={C.warning} style={{ flexShrink: 0 }} aria-label="série signalée" />}
                    <span style={{ overflow: "hidden", textOverflow: "ellipsis", whiteSpace: "nowrap" }}>{s.name || s.code}</span>
                  </div>
                  {s.name && s.name !== s.code && <div style={{ fontFamily: MONO, fontSize: 9, color: C.grey400 }}>{s.code}</div>}
                </div>
                {s.cells.map((val, m) => {
                  const future = m >= nowMonth;
                  const scale = future ? HEAT_BLUE : HEAT_LEVELS;
                  const flagged = s.anomalyMonths.has(m);
                  const unflaggedBorderColor = future ? "rgba(59,130,246,.12)" : "rgba(217,79,61,.10)";
                  const cellBorder = flagged ? `1.5px solid ${C.warning}` : `1px solid ${unflaggedBorderColor}`;
                  return (
                    <div key={monthName(m)} title={`${s.name || s.code} — ${monthName(m)} : ${fmtM(val)} ${future ? "(moyenne historique)" : "(réel · année en cours)"}${flagged ? " · anomalie (pic vs historique)" : ""}`}
                      style={{ position: "relative", height: 26, borderRadius: 7, cursor: "default", background: scale[heatLevel(val, future ? futureMaxHeat : pastMaxHeat)], border: cellBorder, boxShadow: flagged ? "0 0 0 2px rgba(245,158,11,.22)" : "none" }}>
                      {flagged && <span style={{ position: "absolute", top: 3, right: 3, width: 6, height: 6, borderRadius: "50%", background: C.warning, border: "1px solid #fff" }} />}
                    </div>
                  );
                })}
              </Fragment>
            ))}
          </div>
        </div>
        <div style={{ display: "flex", alignItems: "center", justifyContent: "space-between", gap: 16, marginTop: 14, flexWrap: "wrap" }}>
          <span style={{ fontSize: 10, color: C.grey400 }}>Mois écoulés = dépense réelle (année en cours) · mois à venir = moyenne historique du mois (même base, rythme saisonnier). Survolez pour le montant.</span>
          <div style={{ display: "flex", alignItems: "center", gap: 16 }}>
            <div style={{ display: "flex", alignItems: "center", gap: 5 }}>
              <span style={{ fontSize: 10, color: C.grey400 }}>Réel</span>
              {[1, 2, 3, 4].map((l) => <span key={l} style={{ width: 13, height: 13, borderRadius: 4, background: HEAT_LEVELS[l], display: "inline-block" }} />)}
            </div>
            <div style={{ display: "flex", alignItems: "center", gap: 5 }}>
              <span style={{ fontSize: 10, color: C.info }}>Moy. historique</span>
              {[1, 2, 3, 4].map((l) => <span key={l} style={{ width: 13, height: 13, borderRadius: 4, background: HEAT_BLUE[l], display: "inline-block" }} />)}
            </div>
            <div style={{ display: "flex", alignItems: "center", gap: 5 }}>
              <span style={{ position: "relative", width: 13, height: 13, borderRadius: 4, background: HEAT_LEVELS[3], border: `1.5px solid ${C.warning}`, display: "inline-block" }}>
                <span style={{ position: "absolute", top: -2, right: -2, width: 5, height: 5, borderRadius: "50%", background: C.warning, border: "1px solid #fff" }} />
              </span>
              <span style={{ fontSize: 10, color: C.warning }}>Anomalie (pic vs historique)</span>
            </div>
          </div>
        </div>
      </Card>
    </div>
  );
}
