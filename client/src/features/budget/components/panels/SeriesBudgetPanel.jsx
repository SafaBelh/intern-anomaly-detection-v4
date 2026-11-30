import { useMemo } from "react";
import { BarChart3, Waves } from "lucide-react";
import { COLORS } from "@/constants/colors";
import {
  CURRENT_EXERCISE_YEAR,
  CURRENT_MONTH_IDX,
  DATA_YEAR,
  computeSeasonalForecast,
  formatBudgetComparison,
  formatCurrency,
  formatDisplayDate,
  getStatus,
  monthName,
  monthShort,
  seriesNameForInvoice,
} from "@/features/budget/utils/budgetHelpers";
import { Card, KpiTile, SectionLabel, StatusPill } from "@/features/budget/components/analysis/BudgetWidgets";
import { MonthlyBarsChart } from "@/features/budget/components/charts/BudgetProjectionCharts";

const C = COLORS;
const MONO = "'JetBrains Mono',monospace";
const fmtM = formatCurrency;

const MONTHLY_CHART_LEGEND = [
  { color: C.info, label: "Attendu" },
  { color: C.success, label: "Normal" },
  { color: C.red, label: "Dépassement" },
  { color: C.warning, label: "En cours" },
];

const PROJECTION_LEGEND = [
  { color: "rgba(34,197,94,.55)", label: "Projection <= budget" },
  { color: "rgba(245,158,11,.65)", label: "Vigilance projection" },
  { color: "rgba(217,79,61,.75)", label: "Dépassement" },
  { color: "rgba(59,130,246,.18)", label: "Projeté" },
];

function annualBudgetFor(budgetInput, autoAnnualBudget) {
  return budgetInput !== "" && budgetInput != null ? Math.max(0, Number(budgetInput)) : autoAnnualBudget;
}

function historicalMonthlyPatternFor(historicalInvoices, seriesName) {
  const map = {};
  historicalInvoices.forEach((inv) => {
    if (seriesNameForInvoice(inv) === seriesName) {
      const m = inv.date?.slice(0, 7);
      if (m) map[m] = (map[m] || 0) + inv.amount;
    }
  });
  return map;
}

function currentMonthlyActualFor(invoices, seriesName, dataYear, nowMonth) {
  const map = {};
  invoices.forEach((inv) => {
    if (seriesNameForInvoice(inv) !== seriesName) return;
    const yr = Number(inv.date?.slice(0, 4));
    const mIdx = Number(inv.date?.slice(5, 7)) - 1;
    if (yr !== dataYear || mIdx > nowMonth) return;
    const m = inv.date?.slice(0, 7);
    if (m) map[m] = (map[m] || 0) + inv.amount;
  });
  return map;
}

function expectedInvoiceDaysFor(historicalInvoices, seriesName) {
  const byMonth = Array.from({ length: 12 }, () => []);
  historicalInvoices.forEach((inv) => {
    if (seriesNameForInvoice(inv) !== seriesName || !inv.date) return;
    const monthIdx = Number(inv.date.slice(5, 7)) - 1;
    const day = Number(inv.date.slice(8, 10));
    if (monthIdx >= 0 && monthIdx < 12 && day > 0) byMonth[monthIdx].push(day);
  });
  return byMonth.map((days) => (days.length ? Math.round(days.reduce((sum, day) => sum + day, 0) / days.length) : 15));
}

function seasonForecastFor(series, annualBudget, historicalMonthlyPattern) {
  const profile = Array.isArray(series.seasonalProfile) && series.seasonalProfile.some((v) => v > 0) ? series.seasonalProfile : null;
  if (!profile) return computeSeasonalForecast({ monthlyHistorical: historicalMonthlyPattern, annualBudget });
  const flat = annualBudget / 12;
  return profile.map((v, mIdx) => ({ monthIdx: mIdx, name: monthShort(mIdx), nameFull: monthName(mIdx), expected: Math.round(v), flat: Math.round(flat), scalingFactor: 1, rawAvg: v }));
}

function realValueForMonth(isFuture, isCurrentMonth, realVal) {
  return isFuture || (isCurrentMonth && realVal == null) ? null : (realVal || 0);
}

function statusForMonth(isFuture, isCurrentMonth, real, expected) {
  if (isFuture) return "upcoming";
  if (isCurrentMonth) return "in_progress";
  return getStatus(real, expected, false);
}

function forecastMonthsFor({ currentMonthlyActual, dataYear, expectedInvoiceDays, nowMonth, nowYear, seasonForecast }) {
  return seasonForecast.map((sf) => {
    const mKey = `${dataYear}-${String(sf.monthIdx + 1).padStart(2, "0")}`;
    const realVal = currentMonthlyActual[mKey] ?? null;
    const isFuture = sf.monthIdx > nowMonth;
    const isCurrentMonth = sf.monthIdx === nowMonth;
    const real = realValueForMonth(isFuture, isCurrentMonth, realVal);
    const status = statusForMonth(isFuture, isCurrentMonth, real, sf.expected);
    const expectedInvoiceDate = new Date(nowYear, sf.monthIdx, expectedInvoiceDays[sf.monthIdx] || 15);
    return { ...sf, real, isFuture, isCurrentMonth, status, expectedInvoiceDate };
  });
}

function realYtdFor(forecast12) {
  return forecast12.filter((m) => !m.isFuture).reduce((s, m) => s + (m.real || 0), 0);
}

function projectedFor(forecast12, realYtd) {
  return realYtd + forecast12.filter((m) => m.isFuture).reduce((s, m) => s + m.expected, 0);
}

function budgetPctFor(realYtd, annualBudget) {
  return annualBudget > 0 ? realYtd / annualBudget : 0;
}

function budgetAccentFor(exceeded, pct) {
  if (exceeded) return C.red;
  if (pct > 0.9) return C.warning;
  return C.grey900;
}

function budgetExhaustionMonthFor(forecast12, annualBudget, projected) {
  if (projected <= annualBudget) return null;
  let cumul = 0;
  for (const m of forecast12) {
    cumul += (m.real ?? m.expected);
    if (cumul > annualBudget) return m.nameFull;
  }
  return null;
}

function monthlyAveragesFor(series, historicalMonthlyPattern) {
  if (Array.isArray(series.seasonalProfile) && series.seasonalProfile.some((v) => v > 0)) {
    return series.seasonalProfile;
  }
  const byMonth = Array.from({ length: 12 }, () => ({ sum: 0, count: 0 }));
  Object.entries(historicalMonthlyPattern).forEach(([key, amount]) => {
    const idx = Number(key.slice(5, 7)) - 1;
    if (idx >= 0 && idx < 12) { byMonth[idx].sum += amount; byMonth[idx].count += 1; }
  });
  return byMonth.map(({ sum, count }) => (count ? sum / count : 0));
}

function hasSeasonality(series, historicalMonthlyPattern) {
  const monthlyAvg = monthlyAveragesFor(series, historicalMonthlyPattern);
  const nonZero = monthlyAvg.filter((v) => v > 0);
  if (nonZero.length < 2) return false;
  const mu = nonZero.reduce((a, b) => a + b, 0) / nonZero.length;
  return mu > 0 && (Math.max(...nonZero) - Math.min(...nonZero)) / mu > 0.25;
}

function futureHeavyMonthsFor(forecast12, useSeasonality) {
  if (!useSeasonality) return [];
  return forecast12.filter((m) => m.isFuture && m.expected > m.flat).map((m) => m.nameFull);
}

function seriesInvoiceCountFor(invoices, seriesName) {
  return invoices.filter((i) => seriesNameForInvoice(i) === seriesName).length;
}

function SeasonalityBanner({ invoiceCount, useSeasonality }) {
  const icon = useSeasonality ? <Waves size={15} color={C.info} /> : <BarChart3 size={15} color={C.success} />;
  const color = useSeasonality ? C.info : C.success;
  const background = useSeasonality ? "rgba(59,130,246,.06)" : "rgba(34,197,94,.06)";
  const border = useSeasonality ? "rgba(59,130,246,.2)" : "rgba(34,197,94,.2)";

  return (
    <div style={{ background, border: `1px solid ${border}`, borderRadius: 12, padding: "10px 16px", display: "flex", gap: 10, alignItems: "center", fontSize: 11 }}>
      {icon}
      <div>
        <strong style={{ color }}>{useSeasonality ? "Saisonnalité détectée" : "Distribution uniforme"}</strong>
        <span style={{ color: C.grey400, marginLeft: 8, fontSize: 10 }}>
          {useSeasonality ? "— Cycle identifié · Budget réparti selon l'historique" : "— Répartition mensuelle uniforme (budget/12)"}
        </span>
      </div>
      <div style={{ marginLeft: "auto", fontFamily: MONO, fontSize: 10, color: C.grey400 }}>
        {invoiceCount} factures
      </div>
    </div>
  );
}

function BudgetKpiTiles({ annualBudget, budgetAccent, budgetExhaustionMonth, exceeded, flaggedMonths, pct, projected, realYtd, remaining }) {
  return (
    <div style={{ display: "flex", gap: 10, flexWrap: "wrap" }}>
      <KpiTile label="Budget Annuel" value={fmtM(annualBudget)} sub={`Moy. ${fmtM(annualBudget / 12)} / mois`} accent={C.info} delay={0} />
      <KpiTile label="Réalisé YTD" value={fmtM(realYtd)} sub={exceeded ? "Budget dépassé" : "Sous le budget"} accent={exceeded ? C.red : C.success} delay={60} />
      <KpiTile label="Restant" value={fmtM(remaining)} sub="Budget restant" accent={remaining < 0 ? C.red : C.success} delay={120} />
      <KpiTile label="Projection Fin d'Année" value={fmtM(projected)} sub={projected > annualBudget ? "Dépassement probable" : "Dans le budget"} accent={projected > annualBudget ? C.red : C.success} delay={180} />
      <KpiTile label="Consommation" value={`${Math.round(pct * 100)}%`} sub={`${flaggedMonths} mois dépassé(s)`} accent={budgetAccent} delay={240} />
      <KpiTile label="Épuisement Budget" value={budgetExhaustionMonth || "—"} sub={budgetExhaustionMonth ? "Dépassement estimé" : "Aucun dépassement projeté"} accent={budgetExhaustionMonth ? C.warning : C.success} delay={300} />
    </div>
  );
}

function MonthlyChartCard({ forecast12, seriesName }) {
  return (
    <Card style={{ padding: "18px 22px" }}>
      <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", marginBottom: 14, flexWrap: "wrap", gap: 8 }}>
        <SectionLabel n="">GRAPH. MENSUEL — {seriesName}</SectionLabel>
        <div style={{ display: "flex", gap: 14, fontSize: 10, color: C.grey400 }}>
          {MONTHLY_CHART_LEGEND.map((l) => (
            <span key={l.label} style={{ display: "flex", alignItems: "center", gap: 5 }}>
              <span style={{ width: 10, height: 10, borderRadius: 2, background: l.color }} />{l.label}
            </span>
          ))}
        </div>
      </div>
      <MonthlyBarsChart months={forecast12.map((m) => ({ monthIdx: m.monthIdx, realAmount: m.real ?? 0, expectedAmount: m.expected, status: m.status, isFuture: m.isFuture }))} />
    </Card>
  );
}

function monthlyRowDetails(d) {
  const rDiff = d.expected - d.flat;
  const rDiffPct = d.flat > 0 ? (rDiff / d.flat) * 100 : 0;
  const variance = d.real == null ? null : d.real - d.expected;
  const variancePct = variance != null && d.expected > 0 ? (variance / d.expected) * 100 : null;
  const realizedRatio = d.real != null && d.expected > 0 ? (d.real / d.expected) * 100 : null;
  let realCell = fmtM(d.real);
  if (d.real == null) {
    realCell = d.isCurrentMonth ? <span style={{ color: C.warning, fontSize: 10 }}>attendue le {formatDisplayDate(d.expectedInvoiceDate)}</span> : "—";
  }
  let rDiffColor = C.grey500;
  if (rDiff > 0) rDiffColor = C.warning;
  else if (rDiff < 0) rDiffColor = C.info;
  let varianceColor = C.grey300;
  if (variance !== null) varianceColor = variance > 0 ? C.red : C.success;
  return { rDiff, rDiffColor, rDiffPct, realCell, realizedRatio, variance, varianceColor, variancePct };
}

function MonthlyBudgetRow({ d }) {
  const details = monthlyRowDetails(d);

  return (
    <tr style={{ borderBottom: `1px solid ${C.grey100}` }}>
      <td style={{ padding: "15px 18px", fontWeight: d.isCurrentMonth ? 800 : 500, fontSize: 13, color: C.grey900 }}>
        {d.nameFull}
        {d.isCurrentMonth && <span style={{ marginLeft: 7, fontSize: 9, color: C.warning, fontFamily: MONO }}>(en cours)</span>}
        {d.isFuture && <span style={{ marginLeft: 7, fontSize: 9, color: C.grey300, fontFamily: MONO }}>À VENIR</span>}
      </td>
      <td style={{ padding: "15px 18px", textAlign: "right", fontFamily: MONO, fontWeight: 600, color: d.isFuture ? C.grey300 : C.grey800 }}>
        {details.realCell}
      </td>
      <td style={{ padding: "15px 18px", textAlign: "right", fontFamily: MONO, fontWeight: 800, color: C.info }}>{fmtM(d.expected)}</td>
      <td style={{ padding: "15px 18px", textAlign: "right", fontFamily: MONO, color: C.grey400 }}>{fmtM(d.flat)}</td>
      <td style={{ padding: "15px 18px", textAlign: "right", fontFamily: MONO, fontWeight: 600, color: details.rDiffColor }}>
        {formatBudgetComparison({ diff: details.rDiff, pct: details.rDiffPct, zeroLabel: "Aligné au flat" })}
      </td>
      <td style={{ padding: "15px 18px", textAlign: "right", fontFamily: MONO, fontWeight: 600, color: details.varianceColor }}>
        {formatBudgetComparison({ diff: details.variance, pct: details.variancePct, zeroLabel: "Conforme", ratio: details.realizedRatio })}
      </td>
      <td style={{ padding: "15px 18px", textAlign: "center" }}><StatusPill status={d.status} /></td>
    </tr>
  );
}

function MonthlyTransparencyTable({ forecast12, nowYear, seriesName }) {
  return (
    <Card>
      <div style={{ borderBottom: "1px solid rgba(255,255,255,.85)", padding: "12px 18px", fontFamily: MONO, fontSize: 9, fontWeight: 700, textTransform: "uppercase", letterSpacing: ".1em", color: C.grey400, background: "rgba(0,0,0,.025)", borderRadius: "18px 18px 0 0" }}>
        Transparence budgétaire mensuelle — {nowYear} · {seriesName}
      </div>
      <div style={{ overflowX: "auto" }}>
        <table style={{ width: "100%", minWidth: 600, borderCollapse: "collapse", fontSize: 11 }}>
          <thead>
            <tr style={{ background: "rgba(0,0,0,.02)", borderBottom: `1.5px solid ${C.grey200}` }}>
              {[
                { h: "Mois", align: "left" }, { h: "Réel", align: "right" }, { h: "Attendu (Saison)", align: "right", c: C.info },
                { h: "Rythme Flat", align: "right" }, { h: "Δ Saison vs Flat", align: "right" }, { h: "Δ Réel vs Saison", align: "right" }, { h: "Statut", align: "center" },
              ].map((col) => (
                <th key={col.h} style={{ padding: "13px 18px", textAlign: col.align, fontSize: 9, fontWeight: 800, textTransform: "uppercase", letterSpacing: ".1em", color: col.c || C.grey400, whiteSpace: "nowrap" }}>{col.h}</th>
              ))}
            </tr>
          </thead>
          <tbody>
            {forecast12.map((d) => <MonthlyBudgetRow key={d.monthIdx} d={d} />)}
          </tbody>
        </table>
      </div>
    </Card>
  );
}

function projectionBarColor({ isBudgetExhaustionMonth, isMonthlyOverrun, isProjectionWarning, m }) {
  if (m.isFuture) {
    if (isBudgetExhaustionMonth) return "rgba(217,79,61,.75)";
    if (isProjectionWarning) return "rgba(245,158,11,.65)";
    return "rgba(59,130,246,.18)";
  }
  if (isMonthlyOverrun || isBudgetExhaustionMonth) return "rgba(217,79,61,.75)";
  if (isProjectionWarning) return "rgba(245,158,11,.65)";
  return "rgba(34,197,94,.55)";
}

function ProjectedMonthBar({ annualBudget, budgetExhaustionMonth, forecast12, idx, m, projected }) {
  const cumulProjected = forecast12.slice(0, idx + 1).reduce((s, x) => s + (x.real ?? x.expected), 0);
  const isToday = m.isCurrentMonth;
  const isMonthlyOverrun = m.status === "critical";
  const isBudgetExhaustionMonth = projected > annualBudget && budgetExhaustionMonth === m.nameFull;
  const isProjectionWarning = projected > annualBudget && cumulProjected / annualBudget > 0.8;
  const barColor = projectionBarColor({ isBudgetExhaustionMonth, isMonthlyOverrun, isProjectionWarning, m });

  return (
    <div key={m.nameFull} style={{ flex: 1, borderRadius: 4, background: barColor, border: isToday ? `2px solid ${C.warning}` : "1px solid rgba(0,0,0,.06)", display: "flex", alignItems: "center", justifyContent: "center", fontSize: 8, fontFamily: MONO, color: m.isFuture ? C.grey400 : "#fff", fontWeight: 700 }}
      title={`${m.nameFull}: réel ${fmtM(m.real ?? 0)}, attendu ${fmtM(m.expected)}, cumul projeté ${fmtM(cumulProjected)} / ${fmtM(annualBudget)}`}>
      {m.name.slice(0, 1)}
    </div>
  );
}

function ProjectionMessage({ budgetExhaustionMonth, forecast12, futureHeavyMonths, monthlyOverruns, remaining }) {
  const futureMonthCount = forecast12.filter((m) => m.isFuture).length;
  if (budgetExhaustionMonth) {
    return <>À ce rythme saisonnier, le budget sera épuisé en <strong style={{ color: C.red }}>{budgetExhaustionMonth}</strong>. Il vous reste <strong style={{ color: remaining < 0 ? C.red : C.success }}>{fmtM(remaining)}</strong> pour {futureMonthCount} mois à venir{futureHeavyMonths.length > 0 && <>, dont <strong style={{ color: C.warning }}>{futureHeavyMonths.join(" et ")}</strong> qui sont historiquement vos mois les plus chargés</>}.</>;
  }
  if (monthlyOverruns.length > 0) {
    return <>Comportement anormal détecté en <strong style={{ color: C.red }}>{monthlyOverruns.map((m) => m.nameFull).join(", ")}</strong> : le réel dépasse l'attendu saisonnier. La projection annuelle reste toutefois dans le budget avec <strong style={{ color: C.success }}>{fmtM(remaining)}</strong> restant pour {futureMonthCount} mois.</>;
  }
  return <>À ce rythme saisonnier, la projection reste dans le budget. Reste <strong style={{ color: C.success }}>{fmtM(remaining)}</strong> pour {futureMonthCount} mois.{futureHeavyMonths.length > 0 && <> Vigilance sur <strong style={{ color: C.warning }}>{futureHeavyMonths.join(" et ")}</strong>.</>}</>;
}

function projectionAlertStyle(projected, annualBudget) {
  const warning = projected > annualBudget;
  return {
    background: warning ? "rgba(217,79,61,.06)" : "rgba(59,130,246,.05)",
    border: `1px solid ${warning ? "rgba(217,79,61,.2)" : "rgba(59,130,246,.18)"}`,
  };
}

function SeasonalProjectionCard({ annualBudget, budgetExhaustionMonth, forecast12, futureHeavyMonths, monthlyOverruns, projected, remaining }) {
  const alertStyle = projectionAlertStyle(projected, annualBudget);

  return (
    <Card style={{ padding: "18px 22px" }}>
      <SectionLabel n="">Projection &amp; Alerte Saisonnière</SectionLabel>
      <div style={{ position: "relative", marginBottom: 18 }}>
        <div style={{ display: "flex", gap: 2, height: 28 }}>
          {forecast12.map((m, idx) => (
            <ProjectedMonthBar key={m.nameFull} annualBudget={annualBudget} budgetExhaustionMonth={budgetExhaustionMonth} forecast12={forecast12} idx={idx} m={m} projected={projected} />
          ))}
        </div>
        <div style={{ display: "flex", justifyContent: "space-between", marginTop: 6, fontSize: 8, fontFamily: MONO, color: C.grey400 }}>
          <span>Jan</span><span>|aujourd'hui</span><span>Déc</span>
        </div>
        <div style={{ display: "flex", gap: 16, marginTop: 8, fontSize: 10, flexWrap: "wrap" }}>
          {PROJECTION_LEGEND.map((l) => (
            <span key={l.label} style={{ display: "flex", alignItems: "center", gap: 5, color: C.grey400 }}>
              <span style={{ width: 10, height: 10, borderRadius: 2, background: l.color }} />{l.label}
            </span>
          ))}
        </div>
      </div>

      <div style={{ ...alertStyle, borderRadius: 10, padding: "12px 16px", fontSize: 11, color: C.grey600, lineHeight: 1.7 }}>
        <ProjectionMessage budgetExhaustionMonth={budgetExhaustionMonth} forecast12={forecast12} futureHeavyMonths={futureHeavyMonths} monthlyOverruns={monthlyOverruns} remaining={remaining} />
      </div>
    </Card>
  );
}

export function SeriesBudgetPanel({ series, invoices = [], historicalInvoices = [], budgetInput, autoAnnualBudget }) {
  const nowMonth = CURRENT_MONTH_IDX;
  const nowYear = CURRENT_EXERCISE_YEAR;
  const dataYear = DATA_YEAR;

  const annualBudget = annualBudgetFor(budgetInput, autoAnnualBudget);
  const historicalMonthlyPattern = useMemo(() => historicalMonthlyPatternFor(historicalInvoices, series.name), [historicalInvoices, series.name]);
  const currentMonthlyActual = useMemo(() => currentMonthlyActualFor(invoices, series.name, dataYear, nowMonth), [invoices, series.name, nowMonth, dataYear]);
  const expectedInvoiceDays = useMemo(() => expectedInvoiceDaysFor(historicalInvoices, series.name), [historicalInvoices, series.name]);
  const seasonForecast = useMemo(() => seasonForecastFor(series, annualBudget, historicalMonthlyPattern), [series, historicalMonthlyPattern, annualBudget]);
  const forecast12 = useMemo(() => forecastMonthsFor({ currentMonthlyActual, dataYear, expectedInvoiceDays, nowMonth, nowYear, seasonForecast }), [seasonForecast, currentMonthlyActual, nowMonth, dataYear, nowYear, expectedInvoiceDays]);
  const realYtd = useMemo(() => realYtdFor(forecast12), [forecast12]);
  const remaining = annualBudget - realYtd;
  const projected = useMemo(() => projectedFor(forecast12, realYtd), [forecast12, realYtd]);
  const pct = budgetPctFor(realYtd, annualBudget);
  const exceeded = realYtd > annualBudget;
  const monthlyOverruns = useMemo(() => forecast12.filter((m) => m.status === "critical"), [forecast12]);
  const budgetExhaustionMonth = useMemo(() => budgetExhaustionMonthFor(forecast12, annualBudget, projected), [forecast12, annualBudget, projected]);
  const budgetAccent = budgetAccentFor(exceeded, pct);
  const useSeasonality = useMemo(() => hasSeasonality(series, historicalMonthlyPattern), [series, historicalMonthlyPattern]);
  const futureHeavyMonths = useMemo(() => futureHeavyMonthsFor(forecast12, useSeasonality), [forecast12, useSeasonality]);
  const invoiceCount = useMemo(() => seriesInvoiceCountFor(invoices, series.name), [invoices, series.name]);

  return (
    <div style={{ display: "flex", flexDirection: "column", gap: 16 }}>
      <SeasonalityBanner invoiceCount={invoiceCount} useSeasonality={useSeasonality} />
      <BudgetKpiTiles annualBudget={annualBudget} budgetAccent={budgetAccent} budgetExhaustionMonth={budgetExhaustionMonth} exceeded={exceeded} flaggedMonths={monthlyOverruns.length} pct={pct} projected={projected} realYtd={realYtd} remaining={remaining} />
      <MonthlyChartCard forecast12={forecast12} seriesName={series.name} />
      <MonthlyTransparencyTable forecast12={forecast12} nowYear={nowYear} seriesName={series.name} />
      <SeasonalProjectionCard annualBudget={annualBudget} budgetExhaustionMonth={budgetExhaustionMonth} forecast12={forecast12} futureHeavyMonths={futureHeavyMonths} monthlyOverruns={monthlyOverruns} projected={projected} remaining={remaining} />
    </div>
  );
}
