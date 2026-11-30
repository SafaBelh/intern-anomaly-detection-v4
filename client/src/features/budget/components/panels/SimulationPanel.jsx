import { useEffect, useMemo, useState } from "react";
import { COLORS } from "@/constants/colors";
import {
  CURRENT_EXERCISE_YEAR,
  CURRENT_MONTH_IDX,
  DATA_YEAR,
  computeSeasonalForecast,
  formatCurrency,
  formatDisplayDate,
  getStatus,
  monthName,
  monthShort,
  seriesNameForInvoice,
} from "@/features/budget/utils/budgetHelpers";
import { Card, SectionLabel, SectionNum, StatusPill } from "@/features/budget/components/analysis/BudgetWidgets";

const C = COLORS;
const MONO = "'JetBrains Mono',monospace";
const fmtM = formatCurrency;

export function SimulationPanel({ invoices = [], seriesStats = [], historicalInvoices = [] }) {
  const safeInvoices = Array.isArray(invoices) ? invoices : [];
  const safeSeriesStats = Array.isArray(seriesStats) ? seriesStats : [];
  const [simSeriesName, setSimSeriesName] = useState(safeSeriesStats[0]?.name || "");
  const selectedSimSeries = safeSeriesStats.find((s) => s.name === simSeriesName) || safeSeriesStats[0] || null;
  const [simBudget, setSimBudget] = useState(selectedSimSeries?.autoAnnualBudget || 0);
  const nowYear = CURRENT_EXERCISE_YEAR;
  const dataYear = DATA_YEAR;
  const nowMonth = CURRENT_MONTH_IDX;

  useEffect(() => { if (selectedSimSeries) setSimBudget(selectedSimSeries.autoAnnualBudget || selectedSimSeries.annualBudget || 0); }, [selectedSimSeries?.name]); // eslint-disable-line react-hooks/exhaustive-deps

  const historicalPattern = useMemo(() => {
    const map = {};
    if (!selectedSimSeries) return map;
    historicalInvoices.filter((i) => seriesNameForInvoice(i) === selectedSimSeries.name).forEach((inv) => {
      const m = inv.date?.slice(0, 7);
      if (m) map[m] = (map[m] || 0) + inv.amount;
    });
    return map;
  }, [historicalInvoices, selectedSimSeries?.name]); // eslint-disable-line react-hooks/exhaustive-deps

  const currentActual = useMemo(() => {
    const map = {};
    if (!selectedSimSeries) return map;
    safeInvoices.filter((i) => seriesNameForInvoice(i) === selectedSimSeries.name).forEach((inv) => {
      const yr = Number(inv.date?.slice(0, 4));
      const mIdx = Number(inv.date?.slice(5, 7)) - 1;
      if (yr !== dataYear || mIdx > nowMonth) return;
      const m = inv.date?.slice(0, 7);
      if (m) map[m] = (map[m] || 0) + inv.amount;
    });
    return map;
  }, [safeInvoices, selectedSimSeries?.name, nowMonth, dataYear]); // eslint-disable-line react-hooks/exhaustive-deps

  const expectedInvoiceDays = useMemo(() => {
    const byMonth = Array.from({ length: 12 }, () => []);
    if (!selectedSimSeries) return byMonth.map(() => 15);
    historicalInvoices.forEach((inv) => {
      if (seriesNameForInvoice(inv) !== selectedSimSeries.name || !inv.date) return;
      const monthIdx = Number(inv.date.slice(5, 7)) - 1;
      const day = Number(inv.date.slice(8, 10));
      if (monthIdx >= 0 && monthIdx < 12 && day > 0) byMonth[monthIdx].push(day);
    });
    return byMonth.map((days) => (days.length ? Math.round(days.reduce((sum, day) => sum + day, 0) / days.length) : 15));
  }, [historicalInvoices, selectedSimSeries?.name]); // eslint-disable-line react-hooks/exhaustive-deps

  const simProfile = useMemo(() => (
    Array.isArray(selectedSimSeries?.seasonalProfile) && selectedSimSeries.seasonalProfile.some((v) => v > 0) ? selectedSimSeries.seasonalProfile : null
  ), [selectedSimSeries?.seasonalProfile]);

  const seasForecastFor = (budget) => {
    if (simProfile) {
      const flat = budget / 12;
      return simProfile.map((v, mIdx) => ({ monthIdx: mIdx, name: monthShort(mIdx), nameFull: monthName(mIdx), expected: Math.round(v), flat: Math.round(flat), scalingFactor: 1, rawAvg: v }));
    }
    return computeSeasonalForecast({ monthlyHistorical: historicalPattern, annualBudget: budget });
  };
  const forecast = useMemo(() => seasForecastFor(simBudget), [simProfile, historicalPattern, simBudget]); // eslint-disable-line react-hooks/exhaustive-deps

  const rows = forecast.map((sf) => {
    const mKey = `${dataYear}-${String(sf.monthIdx + 1).padStart(2, "0")}`;
    const real = currentActual[mKey] ?? null;
    const isFuture = sf.monthIdx > nowMonth;
    const isCurrentMonth = sf.monthIdx === nowMonth;
    const diff = real == null ? null : real - sf.expected;
    const status = isFuture ? "upcoming" : getStatus(real ?? 0, sf.expected, false);
    const expectedInvoiceDate = new Date(nowYear, sf.monthIdx, expectedInvoiceDays[sf.monthIdx] || 15);
    return { ...sf, real, isFuture, isCurrentMonth, diff, status: isCurrentMonth ? "in_progress" : status, expectedInvoiceDate };
  });

  const referenceBudget = selectedSimSeries?.autoAnnualBudget || 1;
  const scalingFactor = simBudget / referenceBudget;

  const scenariosData = useMemo(() => {
    return [
      { label: "Scénario A — Budget actuel", budget: simBudget, color: C.info },
      { label: "Scénario B — +10%", budget: Math.round(simBudget * 1.1), color: C.success },
      { label: "Scénario C — −10%", budget: Math.round(simBudget * 0.9), color: C.warning },
    ].map((sc) => {
      const fc = seasForecastFor(sc.budget);
      const realYtd = rows.filter((r) => !r.isFuture).reduce((s, r) => s + (r.real ?? 0), 0);
      const futureExp = fc.filter((_, idx) => idx > nowMonth).reduce((s, m) => s + m.expected, 0);
      const projected = realYtd + futureExp;
      return { ...sc, avg: Math.round(sc.budget / 12), projected, surplus: sc.budget - projected };
    });
  }, [simBudget, historicalPattern, rows, nowMonth]); // eslint-disable-line react-hooks/exhaustive-deps

  const calendarMonths = useMemo(() => {
    let cumul = 0;
    return rows.map((r) => {
      cumul += r.real ?? r.expected;
      const pct = simBudget > 0 ? cumul / simBudget : 0;
      let color = C.success;
      if (pct > 1) color = C.red; else if (pct >= 0.8) color = C.warning;
      return { ...r, cumul, pct, calColor: color };
    });
  }, [rows, simBudget]);
  const maxMonthExpected = Math.max(...rows.map((r) => r.expected), 1);

  if (!selectedSimSeries) {
    return <Card style={{ padding: 20, fontSize: 12, color: C.grey500 }}>Aucune série disponible pour la simulation budgétaire.</Card>;
  }

  return (
    <div style={{ display: "flex", flexDirection: "column", gap: 16 }}>
      <Card>
        <div style={{ padding: "16px 22px", borderBottom: "1px solid rgba(255,255,255,.85)", display: "flex", alignItems: "center", gap: 12, flexWrap: "wrap" }}>
          <SectionNum n="3" color={C.teal} />
          <span style={{ fontSize: 9, fontWeight: 800, textTransform: "uppercase", letterSpacing: ".16em", color: C.grey400, flex: 1 }}>Simulation Budget — {selectedSimSeries?.name || "Série"}</span>
          <select value={selectedSimSeries?.name || ""} onChange={(e) => { const next = safeSeriesStats.find((s) => s.name === e.target.value); setSimSeriesName(e.target.value); setSimBudget(next?.autoAnnualBudget || 0); }}
            style={{ minWidth: 280, maxWidth: 420, padding: "8px 12px", borderRadius: 10, border: `1.5px solid ${C.grey200}`, background: "rgba(255,255,255,.88)", fontSize: 11, fontWeight: 700, color: C.grey800, outline: "none", fontFamily: MONO }}>
            {safeSeriesStats.map((s) => <option key={s.name} value={s.name}>{s.name}</option>)}
          </select>
          <div style={{ display: "flex", alignItems: "center", gap: 10 }}>
            <span style={{ fontSize: 10, color: C.grey400, fontFamily: MONO }}>Budget annuel simulé :</span>
            <input type="number" value={simBudget} onChange={(e) => setSimBudget(Number(e.target.value))}
              style={{ width: 110, textAlign: "right", fontFamily: MONO, fontSize: 14, fontWeight: 800, border: `1.5px solid ${C.info}50`, borderRadius: 10, padding: "7px 10px", background: "rgba(59,130,246,.05)", outline: "none", color: C.grey900 }} />
            <span style={{ fontSize: 10, color: C.grey400 }}>€/an</span>
          </div>
        </div>
        <div style={{ padding: "14px 22px" }}>
          <div style={{ marginBottom: 10, display: "flex", gap: 16, fontSize: 10, fontFamily: MONO, flexWrap: "wrap" }}>
            <span style={{ color: C.grey400 }}>Scaling factor: <strong style={{ color: C.info }}>{scalingFactor.toFixed(2)}×</strong></span>
            <span style={{ color: C.grey400 }}>Budget implicite de référence: <strong style={{ color: C.grey600 }}>{fmtM(referenceBudget)}</strong></span>
            <span style={{ color: C.grey400 }}>Source: <strong style={{ color: C.grey600 }}>historique N-1 / N-2</strong></span>
          </div>
          <div style={{ overflowX: "auto" }}>
            <table style={{ width: "100%", minWidth: 500, borderCollapse: "collapse", fontSize: 11 }}>
              <thead>
                <tr style={{ background: "rgba(0,0,0,.02)", borderBottom: `1.5px solid ${C.grey200}` }}>
                  {["Mois", "Réel", "Attendu (Scaled)", "Réel / Attendu", "Statut"].map((h, i) => (
                    <th key={h} style={{ padding: "10px 14px", textAlign: i > 0 ? "right" : "left", fontSize: 9, fontWeight: 800, textTransform: "uppercase", letterSpacing: ".1em", color: C.grey400, whiteSpace: "nowrap" }}>{h}</th>
                  ))}
                </tr>
              </thead>
              <tbody>
                {rows.map((r) => {
                  let realCell = fmtM(r.real);
                  if (r.real == null) {
                    realCell = r.isCurrentMonth ? <span style={{ color: C.warning, fontSize: 10 }}>attendue le {formatDisplayDate(r.expectedInvoiceDate)}</span> : "—";
                  }
                  let diffColor = C.success;
                  if (r.diff == null) diffColor = C.grey300;
                  else if (r.diff > 0) diffColor = C.red;
                  else if (r.diff < 0) diffColor = C.info;
                  return (
                  <tr key={r.monthIdx} style={{ borderBottom: `1px solid ${C.grey100}` }}>
                    <td style={{ padding: "11px 14px", fontWeight: 500, color: C.grey800 }}>{r.nameFull}</td>
                    <td style={{ padding: "11px 14px", textAlign: "right", fontFamily: MONO, color: r.isFuture ? C.grey300 : C.grey800 }}>
                      {realCell}
                    </td>
                    <td style={{ padding: "11px 14px", textAlign: "right", fontFamily: MONO, fontWeight: 700, color: C.info }}>{fmtM(r.expected)}</td>
                    <td style={{ padding: "11px 14px", textAlign: "right", fontFamily: MONO, fontWeight: 600, color: diffColor }}>
                      {r.diff == null ? "—" : (
                        <span>
                          <span>{r.expected > 0 ? `${((r.real / r.expected) * 100).toFixed(1)}%` : "—"}</span>
                          <span style={{ marginLeft: 6, color: C.grey400, fontSize: 10 }}>({r.diff > 0 ? "+" : ""}{fmtM(r.diff)})</span>
                        </span>
                      )}
                    </td>
                    <td style={{ padding: "11px 14px", textAlign: "right" }}><StatusPill status={r.status} /></td>
                  </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        </div>
      </Card>

      <Card style={{ padding: "18px 22px" }}>
        <SectionLabel n="">Scénario Comparatif — 3 hypothèses budgétaires</SectionLabel>
        <div style={{ display: "flex", flexDirection: "column", gap: 12 }}>
          {scenariosData.map((sc) => {
            const barPct = Math.min(sc.projected / (sc.budget * 1.15 || 1), 1);
            const isOver = sc.projected > sc.budget;
            return (
              <div key={sc.label} style={{ background: "rgba(0,0,0,.02)", borderRadius: 12, padding: "14px 18px", border: `1px solid ${isOver ? "rgba(217,79,61,.2)" : "rgba(34,197,94,.15)"}` }}>
                <div style={{ display: "flex", alignItems: "center", gap: 12, marginBottom: 10, flexWrap: "wrap" }}>
                  <span style={{ fontSize: 11, fontWeight: 700, color: C.grey800, flex: 1 }}>{sc.label}</span>
                  <span style={{ fontFamily: MONO, fontSize: 10, color: C.grey400 }}>Budget: <strong style={{ color: sc.color }}>{fmtM(sc.budget)}</strong></span>
                  <span style={{ fontFamily: MONO, fontSize: 10, color: C.grey400 }}>Moy: <strong style={{ color: C.grey700 }}>{fmtM(sc.avg)}/mois</strong></span>
                  <span style={{ fontFamily: MONO, fontSize: 10, color: C.grey400 }}>Fin d'année: <strong style={{ color: isOver ? C.red : C.success }}>{fmtM(sc.projected)}</strong></span>
                  <span style={{ fontSize: 9, fontWeight: 700, padding: "3px 10px", borderRadius: 20, background: isOver ? "rgba(217,79,61,.10)" : "rgba(34,197,94,.10)", color: isOver ? C.red : C.success, border: `1px solid ${isOver ? "rgba(217,79,61,.25)" : "rgba(34,197,94,.25)"}`, fontFamily: MONO }}>
                    {isOver ? `−${fmtM(Math.abs(sc.surplus))}` : `+${fmtM(sc.surplus)}`}
                  </span>
                </div>
                <div style={{ height: 8, background: "rgba(0,0,0,.06)", borderRadius: 6, overflow: "hidden" }}>
                  <div style={{ width: `${barPct * 100}%`, height: "100%", borderRadius: 6, background: isOver ? C.red : sc.color, transition: "width .5s ease" }} />
                </div>
              </div>
            );
          })}
        </div>
      </Card>

      <Card style={{ padding: "18px 22px" }}>
        <SectionLabel n="">Calendrier de Consommation — Cumul budgétaire mensuel</SectionLabel>
        <div style={{ display: "flex", flexDirection: "column", gap: 6 }}>
          {calendarMonths.map((m) => {
            const barW = maxMonthExpected > 0 ? (m.expected / maxMonthExpected) * 100 : 0;
            return (
              <div key={m.name} style={{ display: "flex", alignItems: "center", gap: 10 }}>
                <span style={{ fontFamily: MONO, fontSize: 9, color: C.grey400, width: 30, textAlign: "right", flexShrink: 0 }}>{m.name}</span>
                <div style={{ flex: 1, height: 16, background: "rgba(0,0,0,.04)", borderRadius: 4, overflow: "hidden", position: "relative" }}>
                  <div style={{ width: `${barW}%`, height: "100%", borderRadius: 4, background: m.calColor, opacity: m.isFuture ? 0.45 : 0.85, transition: "width .4s ease" }} />
                </div>
                <span style={{ fontFamily: MONO, fontSize: 9, color: C.grey400, width: 64, textAlign: "right", flexShrink: 0 }}>{fmtM(m.expected)}</span>
                <span style={{ fontFamily: MONO, fontSize: 9, color: m.calColor, width: 44, textAlign: "right", flexShrink: 0, fontWeight: 700 }}>{Math.round(m.pct * 100)}%</span>
              </div>
            );
          })}
        </div>
        <div style={{ display: "flex", gap: 16, marginTop: 12, fontSize: 10, flexWrap: "wrap" }}>
          {[{ color: C.success, label: "En rythme (< 80%)" }, { color: C.warning, label: "Alerte (80–100%)" }, { color: C.red, label: "Dépassement (> budget)" }].map((l) => (
            <span key={l.label} style={{ display: "flex", alignItems: "center", gap: 5, color: C.grey400 }}>
              <span style={{ width: 10, height: 10, borderRadius: 2, background: l.color }} />{l.label}
            </span>
          ))}
        </div>
      </Card>
    </div>
  );
}
