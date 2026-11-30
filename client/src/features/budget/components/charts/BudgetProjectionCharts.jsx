import { memo, useMemo } from "react";
import { COLORS } from "@/constants/colors";
import { formatCompactCurrency, formatCurrency, monthShort } from "@/features/budget/utils/budgetHelpers";

const C = COLORS;
const MONO = "'JetBrains Mono',monospace";

export const MonthlyBarsChart = memo(function MonthlyBarsChart({ months = [], showExpected = true, height = 180 }) {
  const maxVal = useMemo(() => {
    const vals = months.flatMap((m) => [m.realAmount ?? 0, showExpected ? (m.expectedAmount ?? 0) : 0]);
    return Math.max(...vals, 100) * 1.12;
  }, [months, showExpected]);

  const W = 680, H = height;
  const PL = 54, PR = 16, PT = 14, PB = 28;
  const CW = W - PL - PR, CH = H - PT - PB;

  return (
    <svg width="100%" height={H} viewBox={`0 0 ${W} ${H}`} style={{ overflow: "visible" }}>
      <defs>
        <linearGradient id="bvGradExp" x1="0" y1="0" x2="0" y2="1">
          <stop offset="0%" stopColor="#60a5fa" stopOpacity=".85" />
          <stop offset="100%" stopColor="#3b82f6" stopOpacity=".85" />
        </linearGradient>
        <linearGradient id="bvGradNormal" x1="0" y1="0" x2="0" y2="1">
          <stop offset="0%" stopColor="#22c55e" stopOpacity=".9" />
          <stop offset="100%" stopColor="#16a34a" stopOpacity=".9" />
        </linearGradient>
        <linearGradient id="bvGradCrit" x1="0" y1="0" x2="0" y2="1">
          <stop offset="0%" stopColor="#f87171" stopOpacity=".9" />
          <stop offset="100%" stopColor="#dc2626" stopOpacity=".9" />
        </linearGradient>
        <linearGradient id="bvGradUnder" x1="0" y1="0" x2="0" y2="1">
          <stop offset="0%" stopColor="#60a5fa" stopOpacity=".9" />
          <stop offset="100%" stopColor="#2563eb" stopOpacity=".9" />
        </linearGradient>
        <linearGradient id="bvGradProgress" x1="0" y1="0" x2="0" y2="1">
          <stop offset="0%" stopColor="#f59e0b" stopOpacity=".9" />
          <stop offset="100%" stopColor="#d97706" stopOpacity=".9" />
        </linearGradient>
      </defs>

      {[0, .25, .5, .75, 1].map((r) => {
        const y = PT + CH * r;
        return (
          <g key={r}>
            <line x1={PL} y1={y} x2={W - PR} y2={y} stroke={C.grey200} strokeDasharray="3 3" />
            <text x={PL - 8} y={y + 4} fill={C.grey400} fontSize="9" textAnchor="end" fontFamily={MONO}>
              {formatCompactCurrency(Math.round(maxVal * (1 - r)))}
            </text>
          </g>
        );
      })}

      {months.map((m, idx) => {
        const xCenter = PL + (idx * CW / 12) + (CW / 24);
        const realVal = m.realAmount ?? 0;
        const expVal = m.expectedAmount ?? 0;
        const status = m.status;
        const isFuture = m.isFuture || status === "upcoming";
        const expH = maxVal > 0 ? (expVal / maxVal) * CH : 0;
        const expY = PT + CH - expH;
        const realH = maxVal > 0 ? (realVal / maxVal) * CH : 0;
        const realY = PT + CH - realH;
        let realFill = "url(#bvGradNormal)";
        if (status === "critical") realFill = "url(#bvGradCrit)";
        else if (status === "under") realFill = "url(#bvGradUnder)";
        else if (status === "in_progress") realFill = "url(#bvGradProgress)";
        else if (isFuture) realFill = "rgba(0,0,0,.06)";
        const monthLabel = monthShort(m.monthIdx ?? idx);
        return (
          <g key={m.monthIdx ?? monthLabel}>
            {showExpected && expVal > 0 && (
              <rect x={xCenter - 9} y={expY} width="8" height={expH} rx="2" fill="url(#bvGradExp)">
                <title>{`Attendu ${monthLabel}: ${formatCurrency(expVal)}`}</title>
              </rect>
            )}
            {(realVal > 0 || !isFuture) && (
              <rect x={xCenter + 1} y={realY} width="8" height={Math.max(realH, 2)} rx="2" fill={realFill} opacity={isFuture ? .35 : 1}>
                <title>{`Réel ${monthLabel}: ${formatCurrency(realVal)} (${status || "—"})`}</title>
              </rect>
            )}
            <text x={xCenter} y={H - 8} fill={C.grey400} fontSize="9" textAnchor="middle">{monthLabel}</text>
          </g>
        );
      })}
      <line x1={PL} y1={PT + CH} x2={W - PR} y2={PT + CH} stroke={C.grey200} />
    </svg>
  );
});

export const TrendAreaChart = memo(function TrendAreaChart({ trendData = [] }) {
  if (!trendData?.length) return null;
  const W = 680, H = 140, PL = 44, PR = 16, PT = 10, PB = 28;
  const CW = W - PL - PR, CH = H - PT - PB;
  const maxVal = Math.max(...trendData.flatMap((d) => [d.real, d.budget]), 100) * 1.1;
  const xPos = (i) => PL + (i / Math.max(1, trendData.length - 1)) * CW;
  const yPos = (v) => PT + CH - (v / maxVal) * CH;
  const realPath = trendData.map((d, i) => `${i === 0 ? "M" : "L"}${xPos(i).toFixed(1)} ${yPos(d.real).toFixed(1)}`).join(" ");
  const budgPath = trendData.map((d, i) => `${i === 0 ? "M" : "L"}${xPos(i).toFixed(1)} ${yPos(d.budget).toFixed(1)}`).join(" ");
  const realFill = `${realPath} L${xPos(trendData.length - 1).toFixed(1)} ${PT + CH} L${PL} ${PT + CH} Z`;
  return (
    <svg width="100%" height={H} viewBox={`0 0 ${W} ${H}`} style={{ overflow: "visible" }}>
      <defs>
        <linearGradient id="bvTrendFill" x1="0" y1="0" x2="0" y2="1">
          <stop offset="5%" stopColor={C.red} stopOpacity=".18" />
          <stop offset="95%" stopColor={C.red} stopOpacity="0" />
        </linearGradient>
      </defs>
      {[0, .5, 1].map((r) => (
        <line key={r} x1={PL} y1={PT + CH * r} x2={W - PR} y2={PT + CH * r} stroke={C.grey200} strokeDasharray="3 3" />
      ))}
      <path d={realFill} fill="url(#bvTrendFill)" />
      <path d={budgPath} stroke={C.grey300} strokeWidth="1.5" strokeDasharray="5 4" fill="none" />
      <path d={realPath} stroke={C.red} strokeWidth="2.5" fill="none" />
      {trendData.map((d, i) => (
        <text key={d.m} x={xPos(i)} y={H - 8} fill={C.grey400} fontSize="9" textAnchor="middle">{d.m}</text>
      ))}
      <line x1={PL} y1={PT + CH} x2={W - PR} y2={PT + CH} stroke={C.grey200} />
    </svg>
  );
});
