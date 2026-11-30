import { Fragment, useEffect, useState } from "react";
import { ChevronRight, TrendingUp } from "lucide-react";
import { Bar, CartesianGrid, ComposedChart, Legend, Line, ResponsiveContainer, Tooltip, XAxis, YAxis } from "recharts";
import { getBudgetAnalysis } from "@/features/budget/api/BudgetApi";
import { cleanDisplayText, monthShort } from "@/features/budget/utils/budgetHelpers";
import { ActualVsExpectedChart } from "../charts/ActualVsExpectedChart";
import { SeasonalityHistoryChart } from "../charts/SeasonalityHistoryChart";
import { KIND_META } from "./ErpAnalysisModel";
import { kindForPointer } from "./erpKindAggregation";
import {
  C,
  ERP_BUDGET_STATUS,
  ERP_BUDGET_TARGETS,
  erpFmt,
  erpIso,
  MONO,
  normalizeErpBudgetPointer,
  num,
  supplierLabelFromDetail,
} from "./erpBudgetPanelUtils";

function SuiviPointerCharts({ row }) {
  const pointer = {
    engage: row.engageAnalysis,
    engageFerme: row.engageFermeAnalysis,
    factureEnCours: row.factureEnCoursAnalysis,
    liquide: row.liquideAnalysis,
    synthese: row.synthese,
  };
  const items = ["engage", "factureEnCours", "liquide"].map((key) => {
    const kind = kindForPointer(pointer, key);
    return { key, kind, meta: KIND_META[key] };
  }).filter(({ kind }) => num(kind.totalInPeriod) > 0 || (kind.monthly || []).some((month) => num(month.actual) > 0 || month.expected != null) || (kind.history || []).length > 0);
  if (items.length === 0) {
    return <div style={{ fontSize: 10, color: C.grey500, padding: "8px 10px", border: `1px dashed ${C.grey200}`, borderRadius: 10, background: "#fff", marginBottom: 10 }}>Aucun réel mensuel disponible pour ce pointeur sur la période.</div>;
  }
  return (
    <div style={{ display: "grid", gridTemplateColumns: "repeat(auto-fit, minmax(260px, 1fr))", gap: 10, marginBottom: 10 }}>
      {items.map(({ key, kind, meta }) => (
        <div key={key} style={{ background: "#fff", border: `1px solid ${C.grey200}`, borderRadius: 12, padding: "10px 12px" }}>
          <div style={{ display: "flex", justifyContent: "space-between", gap: 8, alignItems: "center", marginBottom: 7 }}>
            <div style={{ fontSize: 10, fontWeight: 800, color: meta.color, textTransform: "uppercase", letterSpacing: ".05em" }}>{meta.title}</div>
            <div style={{ fontSize: 10, color: C.grey500, fontFamily: MONO }}>Réel {erpFmt(kind.totalInPeriod)}</div>
          </div>
          <ActualVsExpectedChart monthly={kind.monthly} color={meta.color} emptyMessage={`Pas encore de ${meta.title.toLowerCase()} sur la période.`} />
          <SeasonalityHistoryChart history={kind.history} monthly={kind.monthly} />
        </div>
      ))}
    </div>
  );
}

export function ErpBudgetPanel({ tenantId, isEngineAdmin, connectorId, mode }) {
  const [targetMode, setTargetMode] = useState("END_OF_YEAR");
  const [customDate, setCustomDate] = useState("");
  const [state, setState] = useState(null);
  const [expanded, setExpanded] = useState(null);
  const [groupAxis, setGroupAxis] = useState("__pointer");

  const targetDate = (() => {
    const now = new Date();
    if (targetMode === "TODAY") return erpIso(now);
    if (targetMode === "END_OF_MONTH") return erpIso(new Date(now.getFullYear(), now.getMonth() + 1, 0));
    if (targetMode === "CUSTOM" && customDate) return customDate;
    return "";
  })();

  useEffect(() => {
    if (!tenantId) { setState(null); return; }
    let live = true;
    setState((s) => ({ ...s, loading: true, error: null }));
    const params = isEngineAdmin ? { adminTenantId: tenantId } : {};
    if (targetDate) params.targetDate = targetDate;
    if (connectorId) params.connectorId = connectorId;
    if (mode) params.mode = mode;
    getBudgetAnalysis(params)
      .then((res) => { if (live) setState({ result: res, loading: false }); })
      .catch((err) => { if (live) setState({ error: err.message || "Erreur budget ERP", loading: false }); });
    return () => { live = false; };
  }, [tenantId, targetDate, isEngineAdmin, connectorId, mode]);

  const result = state?.result;
  if (!tenantId) return null;
  if (!state?.loading && !state?.error && result?.configured === false) return null;
  if (result?.status === "needs_selection") {
    return (
      <div style={{ fontSize: 11, color: "#b45309", padding: "12px 14px", borderRadius: 12, background: "rgba(245,158,11,.06)", border: "1px solid rgba(245,158,11,.25)" }}>
        {result.message || "Plusieurs connecteurs budget — choisissez-en un dans le sélecteur ci-dessus."}
      </div>
    );
  }

  const rows = (result?.pointers || []).map(normalizeErpBudgetPointer);
  const totals = result?.totals || {};
  const failedConnectors = (result?.connectors || []).filter((c) => c.status !== "ok");
  const axisKeys = rows.length > 0 ? Object.keys(rows[0].axes || {}) : [];
  const aggregateRows = (axis) => {
    const map = new Map();
    rows.forEach((r) => {
      const k = r.axes?.[axis] ?? "—";
      const cur = map.get(k) || {
        axisKey: cleanDisplayText(k), axes: { [axis]: k }, budgetAllocated: 0, allocated: 0, consumedToDate: 0, engage: 0, liquide: 0,
        factureEnCours: 0, remaining: 0, disponibleProjete: 0, projectedAtTargetDate: 0,
        projectedEngageAtTargetDate: 0, projectedLiquideAtTargetDate: 0, details: {}, topGroups: [],
      };
      ["budgetAllocated", "allocated", "consumedToDate", "engage", "liquide", "factureEnCours", "remaining", "disponibleProjete", "projectedAtTargetDate", "projectedEngageAtTargetDate", "projectedLiquideAtTargetDate"]
        .forEach((f) => { cur[f] += num(r[f]); });
      map.set(k, cur);
    });
    return [...map.values()].map((r) => {
      const alloc = r.budgetAllocated || r.allocated;
      const isExceeded = alloc > 0 && (r.remaining < 0 || r.disponibleProjete < 0);
      const isWarning = alloc > 0 && r.liquide / alloc >= 0.75;
      const isForecastExceeded = alloc > 0 && r.projectedAtTargetDate > alloc;
      let status = "ok";
      if (isExceeded) status = "exceeded";
      else if (isWarning) status = "warning";
      let displayStatus = "ok";
      if (isExceeded) displayStatus = "exceeded";
      else if (isForecastExceeded) displayStatus = "forecast_exceeded";
      else if (isWarning) displayStatus = "warning";
      return {
        ...r,
        budgetAllocated: alloc,
        consumptionRate: alloc > 0 ? Math.round((r.liquide / alloc) * 10000) / 100 : 0,
        status,
        forecastStatus: isForecastExceeded ? "exceeded" : "ok",
        displayStatus,
      };
    }).sort((a, b) => b.budgetAllocated - a.budgetAllocated);
  };
  const displayRows = groupAxis === "__pointer" ? rows : aggregateRows(groupAxis);

  const groupTotals = (() => {
    const m = new Map();
    rows.forEach((r) => (r.topGroups || []).forEach((g) => {
      const cur = m.get(g.group) || { group: g.group, engage: 0, liquide: 0, factureEnCours: 0, total: 0, riskyPointers: 0 };
      cur.engage += num(g.engage); cur.liquide += num(g.liquide); cur.factureEnCours += num(g.factureEnCours); cur.total += num(g.total);
      if (r.displayStatus === "exceeded" || r.displayStatus === "forecast_exceeded" || r.status === "warning") cur.riskyPointers += 1;
      m.set(g.group, cur);
    }));
    const grand = [...m.values()].reduce((s, x) => s + x.total, 0);
    return [...m.values()].map((x) => ({ ...x, sharePct: grand > 0 ? Math.round((x.total / grand) * 1000) / 10 : 0 })).sort((a, b) => b.total - a.total).slice(0, 8);
  })();

  const projE = rows.reduce((s, r) => s + num(r.projectedEngageAtTargetDate), 0);
  const projL = rows.reduce((s, r) => s + num(r.projectedLiquideAtTargetDate), 0);
  const actE = rows.reduce((s, r) => s + num(r.engage), 0);
  const actL = rows.reduce((s, r) => s + num(r.liquide), 0);
  const effectiveTarget = targetDate || (result?.connectors || []).find((c) => c.targetDate)?.targetDate || result?.connectors?.[0]?.targetDate || "";
  const exhaustedBeforeTarget = effectiveTarget
    ? rows.filter((r) => r.estimatedThresholdReachDate && r.estimatedThresholdReachDate <= effectiveTarget).length : 0;

  const monthlyBurn = (result?.monthlyForecast || []).map((m) => {
    const yearSuffix = m.year ? ` ${String(m.year).slice(2)}` : "";
    return {
      name: `${monthShort((m.month || 1) - 1)}${yearSuffix}`,
      actualEngage: num(m.actualEngage),
      actualLiquide: num(m.actualLiquide),
      forecast: m.forecastLiquide != null || m.forecastEngage != null ? num(m.forecastLiquide) + num(m.forecastEngage) : null,
    };
  });
  const hasBurn = monthlyBurn.some((m) => m.actualEngage > 0 || m.actualLiquide > 0 || m.forecast != null);
  const failedConnectorDetails = failedConnectors.map((c) => `${c.connectorName}: ${c.message || "erreur"}`).join(" · ");

  return (
    <div style={{ background: C.glass, border: `1px solid ${C.glassBd}`, borderRadius: 18, padding: "18px 20px", backdropFilter: "blur(12px)", boxShadow: "0 10px 30px rgba(24,25,28,.05)" }}>
      <div style={{ display: "flex", alignItems: "center", gap: 10, flexWrap: "wrap", marginBottom: 12 }}>
        <div style={{ width: 30, height: 30, borderRadius: 9, background: "rgba(34,197,94,.12)", display: "flex", alignItems: "center", justifyContent: "center" }}>
          <TrendingUp size={15} color={C.success} />
        </div>
        <div style={{ flex: 1, minWidth: 160 }}>
          <div style={{ fontSize: 13, fontWeight: 800, color: C.grey900 }}>Suivi budgétaire · Détail Budget</div>
          <div style={{ fontSize: 10, color: C.grey500 }}>Configuration connecteur · consommation réelle + projection {result?.connectors?.[0]?.fiscalYear || ""}</div>
        </div>
        {ERP_BUDGET_TARGETS.map((m) => (
          <button key={m.id} type="button" onClick={() => setTargetMode(m.id)} style={{ padding: "5px 11px", borderRadius: 9, cursor: "pointer", fontFamily: "inherit", fontSize: 11, fontWeight: 700, background: targetMode === m.id ? "rgba(34,197,94,.12)" : "#fff", border: `1.5px solid ${targetMode === m.id ? C.success : C.grey200}`, color: targetMode === m.id ? "#15803d" : C.grey600 }}>{m.label}</button>
        ))}
        {targetMode === "CUSTOM" && <input type="date" value={customDate} onChange={(e) => setCustomDate(e.target.value)} style={{ padding: "5px 8px", borderRadius: 9, border: `1.5px solid ${C.grey200}`, fontSize: 11, fontFamily: "inherit" }} />}
      </div>

      {state?.loading && !result && <div style={{ fontSize: 11, color: C.grey500, padding: "10px 0" }}>Chargement du budget ERP…</div>}
      {state?.error && <div style={{ fontSize: 11, color: C.red, padding: "10px 0" }}>{state.error}</div>}

      {result && rows.length > 0 && (
        <>
          <div style={{ display: "flex", gap: 8, flexWrap: "wrap", marginBottom: 12 }}>
            {[
              { label: "Alloué", val: totals.allocated, color: C.grey900 },
              { label: "Liquidé", val: totals.liquide, color: C.success },
              { label: "Facture en cours", val: totals.factureEnCours, color: C.warning },
              { label: "Engagé", val: totals.engageTotal ?? totals.openEngage, color: C.info },
              { label: `Disponible projeté au ${effectiveTarget || "fin d'exercice"}`, val: totals.disponibleProjete, color: num(totals.disponibleProjete) < 0 ? C.red : C.success },
            ].map((k) => (
              <div key={k.label} style={{ flex: 1, minWidth: 120, padding: "8px 12px", borderRadius: 11, background: "#fff", border: `1px solid ${C.grey200}` }}>
                <div style={{ fontSize: 9, color: C.grey400, textTransform: "uppercase", letterSpacing: ".05em" }}>{k.label}</div>
                <div style={{ fontSize: 16, fontWeight: 800, color: k.color, fontFamily: MONO }}>{erpFmt(k.val)}</div>
              </div>
            ))}
          </div>

          <div style={{ background: "#fff", border: `1px solid ${C.grey200}`, borderRadius: 12, padding: "10px 14px", marginBottom: 12, display: "flex", gap: 14, flexWrap: "wrap", alignItems: "center" }}>
            <div style={{ fontSize: 10, fontWeight: 800, color: C.grey700, textTransform: "uppercase", letterSpacing: ".05em" }}>Au {effectiveTarget || "fin d'exercice"}</div>
            <div style={{ fontSize: 11, color: C.grey600 }}>Engagé : <span style={{ fontFamily: MONO, color: C.info, fontWeight: 700 }}>{erpFmt(actE)} → {erpFmt(projE)}</span></div>
            <div style={{ fontSize: 11, color: C.grey600 }}>Liquidé : <span style={{ fontFamily: MONO, color: C.success, fontWeight: 700 }}>{erpFmt(actL)} → {erpFmt(projL)}</span></div>
            <div style={{ fontSize: 11, fontWeight: 700, color: exhaustedBeforeTarget > 0 ? C.red : C.success }}>
              {exhaustedBeforeTarget > 0 ? `${exhaustedBeforeTarget} pointeur(s) épuisé(s) avant cette date` : "Aucun budget épuisé avant cette date"}
            </div>
          </div>

          {hasBurn && (
            <div style={{ background: "#fff", border: `1px solid ${C.grey200}`, borderRadius: 12, padding: "12px 14px", marginBottom: 12 }}>
              <div style={{ fontSize: 10, fontWeight: 800, color: C.grey700, textTransform: "uppercase", letterSpacing: ".05em", marginBottom: 8 }}>Burn mensuel — réel vs prévision</div>
              <ResponsiveContainer width="100%" height={180}>
                <ComposedChart data={monthlyBurn} margin={{ top: 4, right: 10, bottom: 0, left: 0 }}>
                  <CartesianGrid strokeDasharray="3 3" stroke={C.grey100} />
                  <XAxis dataKey="name" tick={{ fontSize: 9, fill: C.grey500 }} tickLine={false} />
                  <YAxis tick={{ fontSize: 9, fill: C.grey500 }} tickLine={false} axisLine={false} tickFormatter={(v) => erpFmt(v)} />
                  <Tooltip formatter={(v, n) => [erpFmt(v), n]} />
                  <Legend wrapperStyle={{ fontSize: 10 }} />
                  <Bar dataKey="actualEngage" name="Engagé (réel)" stackId="a" fill={C.info} />
                  <Bar dataKey="actualLiquide" name="Liquidé (réel)" stackId="a" fill={C.success} radius={[3, 3, 0, 0]} />
                  <Line dataKey="forecast" name="Prévision" stroke={C.warning} strokeWidth={2} strokeDasharray="5 3" dot={{ r: 2, fill: C.warning }} connectNulls={false} />
                </ComposedChart>
              </ResponsiveContainer>
            </div>
          )}

          {axisKeys.length > 0 && (
            <div style={{ display: "flex", gap: 6, flexWrap: "wrap", marginBottom: 10 }}>
              {[{ id: "__pointer", label: "Par pointeur" }, ...axisKeys.map((k) => ({ id: k, label: `Par ${k}` }))].map((p) => (
                <button key={p.id} type="button" onClick={() => { setGroupAxis(p.id); setExpanded(null); }}
                  style={{ padding: "5px 12px", borderRadius: 9, cursor: "pointer", fontFamily: "inherit", fontSize: 10, fontWeight: 700, background: groupAxis === p.id ? "rgba(34,197,94,.12)" : "#fff", border: `1.5px solid ${groupAxis === p.id ? C.success : C.grey200}`, color: groupAxis === p.id ? "#15803d" : C.grey600 }}>
                  {p.label}
                </button>
              ))}
            </div>
          )}

          <div style={{ border: `1px solid ${C.grey200}`, borderRadius: 12, overflow: "hidden", background: "#fff" }}>
            <div style={{ overflowX: "auto", overflowY: "auto", maxHeight: 520 }}>
              <table style={{ width: "100%", borderCollapse: "collapse", fontSize: 11, minWidth: 640 }}>
                <thead>
                  <tr style={{ background: C.grey50 }}>
                    {["Détail budget", "Alloué", "Consommé", "Restant", "Taux", "Projeté", "Seuil", "Statut"].map((h) => (
                      <th key={h} style={{ textAlign: h === "Détail budget" ? "left" : "right", padding: "8px 12px", fontSize: 9, textTransform: "uppercase", letterSpacing: ".05em", color: C.grey500, whiteSpace: "nowrap" }}>{h}</th>
                    ))}
                  </tr>
                </thead>
                <tbody>
                  {displayRows.map((r, i) => {
                    const st = ERP_BUDGET_STATUS[r.displayStatus || r.status] || ERP_BUDGET_STATUS.ok;
                    const isOpen = expanded === i;
                    const alloc = num(r.budgetAllocated ?? r.allocated);
                    const remaining = num(r.remaining);
                    const detailKinds = Object.keys(r.details || {}).filter((kind) => (r.details[kind] || []).length > 0);
                    let seasonalityTitle = "Extrapolation linéaire";
                    let seasonalitySymbol = "—";
                    if (r.seasonality === "series") { seasonalityTitle = "Saisonnalité séries pipeline"; seasonalitySymbol = "◆"; }
                    else if (r.seasonality === "history") { seasonalityTitle = "Historique mensuel N-1"; seasonalitySymbol = "◇"; }
                    return (
                      <Fragment key={`r${r.axisKey}`}>
                        <tr onClick={() => detailKinds.length && setExpanded(isOpen ? null : i)} style={{ borderTop: `1px solid ${C.grey100}`, cursor: detailKinds.length ? "pointer" : "default", background: isOpen ? C.grey50 : "transparent" }}>
                          <td style={{ padding: "8px 12px" }}>
                            <div style={{ display: "flex", alignItems: "center", gap: 6 }}>
                              {detailKinds.length > 0 && <ChevronRight size={11} color={C.grey400} style={{ transform: isOpen ? "rotate(90deg)" : "none", transition: "transform .15s" }} />}
                              <div>
                                <div style={{ fontWeight: 700, color: C.grey900, fontFamily: MONO }}>{r.axisKey}</div>
                                <div style={{ fontSize: 9, color: C.grey400 }}>{r.label || r.connectorName}</div>
                              </div>
                            </div>
                          </td>
                          <td style={{ padding: "8px 12px", textAlign: "right", fontWeight: 700, fontFamily: MONO }}>{erpFmt(alloc)}</td>
                          <td style={{ padding: "8px 12px", textAlign: "right", color: C.grey700, fontFamily: MONO }}>
                            {erpFmt(r.consumedToDate)}
                            {(num(r.engage) > 0 || num(r.liquide) > 0 || num(r.factureEnCours) > 0) && (
                              <div style={{ fontSize: 8, color: C.grey400 }}>E {erpFmt(r.engage)} · FEC {erpFmt(r.factureEnCours)} · L {erpFmt(r.liquide)}</div>
                            )}
                          </td>
                          <td style={{ padding: "8px 12px", textAlign: "right", fontWeight: 700, color: remaining < 0 ? C.red : C.success, fontFamily: MONO }}>{erpFmt(remaining)}</td>
                          <td style={{ padding: "8px 12px", textAlign: "right", minWidth: 88 }}>
                            <div style={{ display: "flex", alignItems: "center", gap: 6, justifyContent: "flex-end" }}>
                              <div style={{ width: 44, height: 5, borderRadius: 3, background: C.grey100, overflow: "hidden" }}>
                                <div style={{ height: "100%", width: `${Math.min(100, num(r.consumptionRate))}%`, background: st.color, borderRadius: 3 }} />
                              </div>
                              <span style={{ fontSize: 10, color: C.grey500, fontFamily: MONO }}>{Math.round(num(r.consumptionRate))}%</span>
                            </div>
                          </td>
                          <td style={{ padding: "8px 12px", textAlign: "right", color: C.grey600, fontFamily: MONO }} title={seasonalityTitle}>
                            {erpFmt(r.projectedAtTargetDate)} <span style={{ fontSize: 8, color: C.grey400 }}>{seasonalitySymbol}</span>
                          </td>
                          <td style={{ padding: "8px 12px", textAlign: "right", fontSize: 10, color: r.estimatedThresholdReachDate ? C.warning : C.grey400, fontFamily: MONO }} title="Date estimée d'atteinte du budget alloué">
                            {r.estimatedThresholdReachDate || "—"}
                          </td>
                          <td style={{ padding: "8px 12px", textAlign: "right" }}>
                            <span style={{ fontSize: 9, fontWeight: 800, color: st.color, background: `${st.color}16`, padding: "2px 8px", borderRadius: 8, whiteSpace: "nowrap" }}>{st.label}</span>
                          </td>
                        </tr>
                        {isOpen && detailKinds.map((kind) => {
                          let kindColor = C.success;
                          let kindLabel = "Factures";
                          if (kind === "COMMANDE") { kindColor = C.info; kindLabel = "Commandes"; }
                          else if (kind === "FACTURE_EN_COURS") { kindColor = C.warning; kindLabel = "Factures en cours"; }
                          return (
                            <tr key={`d${r.axisKey}${kind}`} style={{ background: C.grey50 }}>
                              <td colSpan={8} style={{ padding: "8px 12px 10px 30px" }}>
                                <div style={{ fontSize: 9.5, fontWeight: 800, color: kindColor, textTransform: "uppercase", letterSpacing: ".05em", marginBottom: 7, display: "flex", alignItems: "center", gap: 6 }}>
                                  <span style={{ width: 6, height: 6, borderRadius: "50%", background: kindColor, display: "inline-block" }} />
                                  {kindLabel} rattachées
                                  {r.consumedByKind?.[kind] != null && <span style={{ color: C.grey400, fontWeight: 700 }}>· {erpFmt(r.consumedByKind[kind])}</span>}
                                </div>
                                <div style={{ display: "flex", flexWrap: "wrap", gap: 7 }}>
                                  {(r.details[kind] || []).map((d) => (
                                    <div key={`${String(d.date)}-${d.amount}-${d.group ?? d.status ?? ""}`} style={{ display: "inline-flex", alignItems: "center", gap: 8, padding: "5px 10px", borderRadius: 9, background: "#fff", border: `1px solid ${C.grey200}`, boxShadow: "0 1px 2px rgba(0,0,0,.03)" }}>
                                      <span style={{ fontSize: 9, color: C.grey400, fontFamily: MONO }}>{String(d.date).slice(0, 10)}</span>
                                      <span style={{ fontSize: 11, fontWeight: 800, color: kindColor, fontFamily: MONO }}>{erpFmt(d.amount)}</span>
                                      {supplierLabelFromDetail(d) && <span style={{ fontSize: 10, color: C.grey700, fontWeight: 700 }}>{supplierLabelFromDetail(d)}</span>}
                                      {d.group && <span style={{ fontSize: 10, color: C.grey700, fontWeight: 600 }}>{d.group}</span>}
                                      {d.status && <span style={{ fontSize: 8, fontWeight: 700, color: C.grey500, background: C.grey100, padding: "2px 6px", borderRadius: 5, textTransform: "uppercase", letterSpacing: ".03em" }}>{d.status}</span>}
                                    </div>
                                  ))}
                                </div>
                              </td>
                            </tr>
                          );
                        })}
                        {isOpen && (
                          <tr key={`c${r.axisKey}`} style={{ background: C.grey50 }}>
                            <td colSpan={8} style={{ padding: "2px 12px 8px 30px" }}>
                              <div style={{ fontSize: 9.5, fontWeight: 800, color: C.grey500, textTransform: "uppercase", letterSpacing: ".05em", marginBottom: 7 }}>Rythme mensuel et saisonnalité</div>
                              <SuiviPointerCharts row={r} />
                            </td>
                          </tr>
                        )}
                        {isOpen && (r.topGroups || []).length > 0 && (
                          <tr key={`s${r.axisKey}`} style={{ background: C.grey50 }}>
                            <td colSpan={8} style={{ padding: "6px 12px 10px 30px" }}>
                              <div style={{ fontSize: 9.5, fontWeight: 800, color: C.grey500, textTransform: "uppercase", letterSpacing: ".05em", marginBottom: 7 }}>Responsabilité par groupe</div>
                              <div style={{ display: "flex", flexWrap: "wrap", gap: 7 }}>
                                {r.topGroups.map((g) => (
                                  <div key={g.group} style={{ display: "inline-flex", alignItems: "center", gap: 9, padding: "5px 11px", borderRadius: 9, background: "#fff", border: `1px solid ${C.grey200}`, boxShadow: "0 1px 2px rgba(0,0,0,.03)" }}>
                                    <span style={{ fontSize: 10.5, fontWeight: 700, color: C.grey900 }}>{g.group}</span>
                                    <span style={{ fontSize: 9, fontWeight: 700, color: C.grey500, background: C.grey100, padding: "2px 7px", borderRadius: 20 }}>{Math.round(num(g.sharePct))}%</span>
                                    <span style={{ fontSize: 9.5, color: C.info, fontFamily: MONO }}>E {erpFmt(g.engage)}</span>
                                    <span style={{ fontSize: 9.5, color: C.success, fontFamily: MONO }}>L {erpFmt(g.liquide)}</span>
                                  </div>
                                ))}
                              </div>
                            </td>
                          </tr>
                        )}
                      </Fragment>
                    );
                  })}
                </tbody>
              </table>
            </div>
          </div>
        </>
      )}

      {groupTotals.length > 0 && (
        <div style={{ background: "#fff", border: `1px solid ${C.grey200}`, borderRadius: 12, padding: "12px 14px", marginTop: 12 }}>
          <div style={{ fontSize: 10, fontWeight: 800, color: C.grey700, textTransform: "uppercase", letterSpacing: ".05em", marginBottom: 8 }}>Groupes à risque — contribution à la consommation</div>
          <div style={{ overflowX: "auto" }}>
            <table style={{ width: "100%", borderCollapse: "collapse", fontSize: 11, minWidth: 460 }}>
              <thead>
                <tr style={{ background: C.grey50 }}>
                  {["Groupe", "Part", "Engagé", "Liquidé", "Total", "Pointeurs à risque"].map((h) => (
                    <th key={h} style={{ textAlign: h === "Groupe" ? "left" : "right", padding: "7px 10px", fontSize: 9, textTransform: "uppercase", letterSpacing: ".05em", color: C.grey500 }}>{h}</th>
                  ))}
                </tr>
              </thead>
              <tbody>
                {groupTotals.map((g) => (
                  <tr key={g.group} style={{ borderTop: `1px solid ${C.grey100}` }}>
                    <td style={{ padding: "7px 10px", fontWeight: 700, color: C.grey900 }}>{g.group}</td>
                    <td style={{ padding: "7px 10px", textAlign: "right" }}>
                      <div style={{ display: "flex", alignItems: "center", gap: 6, justifyContent: "flex-end" }}>
                        <div style={{ width: 50, height: 5, borderRadius: 3, background: C.grey100, overflow: "hidden" }}>
                          <div style={{ height: "100%", width: `${Math.min(100, g.sharePct)}%`, background: g.riskyPointers > 0 ? C.red : C.info, borderRadius: 3 }} />
                        </div>
                        <span style={{ fontFamily: MONO, fontSize: 10, color: C.grey600 }}>{g.sharePct}%</span>
                      </div>
                    </td>
                    <td style={{ padding: "7px 10px", textAlign: "right", fontFamily: MONO, color: C.info }}>{erpFmt(g.engage)}</td>
                    <td style={{ padding: "7px 10px", textAlign: "right", fontFamily: MONO, color: C.success }}>{erpFmt(g.liquide)}</td>
                    <td style={{ padding: "7px 10px", textAlign: "right", fontFamily: MONO, fontWeight: 700 }}>{erpFmt(g.total)}</td>
                    <td style={{ padding: "7px 10px", textAlign: "right", fontWeight: 800, color: g.riskyPointers > 0 ? C.red : C.grey400 }}>{g.riskyPointers || "—"}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {result && rows.length === 0 && !state?.loading && (
        <div style={{ fontSize: 11, color: C.grey500, padding: "8px 0" }}>
          Configuration budget trouvée mais aucune ligne pour la période{failedConnectors.length > 0 ? ` — ${failedConnectorDetails}` : "."}
        </div>
      )}
      <div style={{ fontSize: 9, color: C.grey400, marginTop: 8 }}>◆ saisonnalité séries · ◇ historique N-1 · — linéaire · disponible projeté = restant − engagé − facture en cours · Configuré dans Intégrations → Budget</div>
    </div>
  );
}
