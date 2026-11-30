import { useMemo } from "react";
import { AlertTriangle, Building2, ChevronRight } from "lucide-react";
import { COLORS } from "@/constants/colors";
import {
  computeTenantStats,
  formatCurrency,
  formatCompactCurrency,
} from "@/features/budget/utils/budgetHelpers";
import { Card, SectionLabel } from "@/features/budget/components/analysis/BudgetWidgets";

const C = COLORS;
const MONO = "'JetBrains Mono',monospace";
const fmtM = formatCurrency;
const fmtK = formatCompactCurrency;

export function GlobalAdminDashboard({ tenants = [], allInvoices = [], historicalInvoices = [], onSelectTenant }) {
  const tenantStats = useMemo(() =>
    tenants.map((t) => ({ tenant: t, stats: computeTenantStats(t.id, allInvoices, historicalInvoices) })),
    [tenants, allInvoices, historicalInvoices]
  );

  const allOverruns = useMemo(() => {
    const rows = [];
    tenantStats.forEach(({ tenant, stats }) => {
      stats.overrunSeries.forEach((s) => {
        rows.push({
          tenantId: tenant.id,
          tenantName: tenant.name,
          seriesName: s.name,
          overrun: s.projectedYearTotal - s.autoAnnualBudget,
          pct: s.autoAnnualBudget > 0 ? (s.projectedYearTotal / s.autoAnnualBudget) * 100 : 0,
        });
      });
    });
    return [...rows].sort((a, b) => b.overrun - a.overrun).slice(0, 10);
  }, [tenantStats]);

  return (
    <div style={{ display: "flex", flexDirection: "column", gap: 20 }}>
      <div>
        <SectionLabel n="1">Détail par organisation</SectionLabel>
        <div style={{ display: "grid", gridTemplateColumns: "repeat(auto-fill, minmax(300px, 1fr))", gap: 14 }}>
          {tenantStats.map(({ tenant, stats }) => {
            const isOver = stats.ecart > 0;
            const ratePct = Math.min(stats.consumptionRate, 100);
            let barColor = C.success;
            if (stats.consumptionRate > 100) barColor = C.red;
            else if (stats.consumptionRate > 90) barColor = C.warning;
            return (
              <button type="button" key={tenant.id} onClick={() => onSelectTenant?.(tenant.id)} style={{ textAlign: "left", background: "rgba(255,255,255,.72)", backdropFilter: "blur(18px) saturate(180%)", border: `1px solid ${isOver ? "rgba(217,79,61,.25)" : "rgba(255,255,255,.85)"}`, borderRadius: 16, boxShadow: isOver ? "0 2px 8px rgba(217,79,61,.08), 0 0 0 1px rgba(217,79,61,.08)" : "0 2px 8px rgba(0,0,0,.04), 0 0 0 1px rgba(0,0,0,.03)", padding: "18px 20px", cursor: "pointer", transition: "transform .15s, box-shadow .15s" }}>
                <div style={{ display: "flex", alignItems: "flex-start", justifyContent: "space-between", marginBottom: 14 }}>
                  <div style={{ display: "flex", alignItems: "center", gap: 10 }}>
                    <div style={{ width: 34, height: 34, borderRadius: 10, background: isOver ? "rgba(217,79,61,.12)" : "rgba(34,197,94,.10)", display: "flex", alignItems: "center", justifyContent: "center" }}>
                      <Building2 size={16} color={isOver ? C.red : C.success} />
                    </div>
                    <div>
                      <div style={{ fontSize: 13, fontWeight: 700, color: C.grey900, lineHeight: 1.2 }}>{tenant.name || tenant.id}</div>
                      <div style={{ fontSize: 9, color: C.grey400, fontFamily: MONO, marginTop: 2 }}>{stats.seriesCount} lignes dépense · {tenant.id}</div>
                    </div>
                  </div>
                  <ChevronRight size={14} color={C.grey300} />
                </div>
                <div style={{ display: "grid", gridTemplateColumns: "1fr 1fr", gap: 10, marginBottom: 14 }}>
                  {[
                    { label: "Réalisé", value: fmtK(stats.totalRealized), color: C.grey900 },
                    { label: "Budget", value: fmtK(stats.totalBudget), color: C.info },
                    { label: "Écart", value: `${stats.ecart > 0 ? "+" : ""}${fmtK(stats.ecart)}`, color: isOver ? C.red : C.success },
                    { label: "Alertes", value: `${stats.exceededCount} ligne(s)`, color: stats.exceededCount > 0 ? C.red : C.success },
                  ].map((kpi) => (
                    <div key={kpi.label} style={{ background: "rgba(0,0,0,.025)", borderRadius: 10, padding: "10px 12px" }}>
                      <div style={{ fontSize: 8, fontWeight: 700, textTransform: "uppercase", letterSpacing: ".1em", color: C.grey400, marginBottom: 4 }}>{kpi.label}</div>
                      <div style={{ fontFamily: MONO, fontSize: 13, fontWeight: 800, color: kpi.color }}>{kpi.value}</div>
                    </div>
                  ))}
                </div>
                <div>
                  <div style={{ display: "flex", justifyContent: "space-between", marginBottom: 5 }}>
                    <span style={{ fontSize: 9, color: C.grey400, fontWeight: 600 }}>Consommation budgétaire</span>
                    <span style={{ fontFamily: MONO, fontSize: 10, fontWeight: 800, color: barColor }}>{stats.consumptionRate.toFixed(1)}%</span>
                  </div>
                  <div style={{ height: 6, background: "rgba(0,0,0,.06)", borderRadius: 6, overflow: "hidden" }}>
                    <div style={{ width: `${ratePct}%`, height: "100%", borderRadius: 6, background: barColor, transition: "width .5s ease" }} />
                  </div>
                </div>
              </button>
            );
          })}
        </div>
      </div>

      {allOverruns.length > 0 && (
        <Card>
          <div style={{ borderBottom: "1px solid rgba(255,255,255,.85)", padding: "14px 20px", display: "flex", alignItems: "center", gap: 10 }}>
            <AlertTriangle size={15} color={C.red} />
            <span style={{ fontSize: 9, fontWeight: 800, textTransform: "uppercase", letterSpacing: ".16em", color: C.grey400 }}>Top dépassements toutes organisations</span>
          </div>
          <div style={{ overflowX: "auto" }}>
            <table style={{ width: "100%", minWidth: 560, borderCollapse: "collapse", fontSize: 11 }}>
              <thead>
                <tr style={{ background: "rgba(0,0,0,.02)" }}>
                  {[
                    { h: "Organisation", align: "left" },
                    { h: "Série / Fournisseur", align: "left" },
                    { h: "Dépassement projeté", align: "right", c: C.red },
                    { h: "% du budget", align: "right" },
                    { h: "Accès", align: "center" },
                  ].map((col) => (
                    <th key={col.h} style={{ padding: "10px 16px", textAlign: col.align, fontSize: 9, fontWeight: 800, textTransform: "uppercase", letterSpacing: ".1em", color: col.c || C.grey400, whiteSpace: "nowrap", borderBottom: `1.5px solid ${C.grey200}` }}>{col.h}</th>
                  ))}
                </tr>
              </thead>
              <tbody>
                {allOverruns.map((row, i) => (
                  <tr key={`${row.tenantId}-${i}`} style={{ borderBottom: `1px solid ${C.grey100}`, cursor: "pointer" }} onClick={() => onSelectTenant?.(row.tenantId)}>
                    <td style={{ padding: "12px 16px" }}><span style={{ fontSize: 10, fontWeight: 700, padding: "3px 9px", borderRadius: 8, background: "rgba(217,79,61,.08)", color: C.red, fontFamily: MONO }}>{row.tenantName || row.tenantId}</span></td>
                    <td style={{ padding: "12px 16px", color: C.grey700, fontWeight: 500 }}>{row.seriesName}</td>
                    <td style={{ padding: "12px 16px", textAlign: "right", fontFamily: MONO, fontWeight: 800, color: C.red }}>+{fmtM(row.overrun)}</td>
                    <td style={{ padding: "12px 16px", textAlign: "right", fontFamily: MONO, fontWeight: 700, color: C.warning }}>{row.pct.toFixed(1)}%</td>
                    <td style={{ padding: "12px 16px", textAlign: "center" }}><button onClick={(e) => { e.stopPropagation(); onSelectTenant?.(row.tenantId); }} style={{ padding: "5px 12px", borderRadius: 8, fontSize: 10, fontWeight: 700, border: `1px solid ${C.grey200}`, background: "transparent", color: C.grey500, cursor: "pointer", fontFamily: "inherit" }}>Voir détail</button></td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </Card>
      )}
    </div>
  );
}
