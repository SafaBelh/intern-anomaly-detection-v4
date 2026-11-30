const num = (value) => Number(value) || 0;

const mergeMonthly = (left = [], right = []) => {
  const byMonth = new Map();
  [...left, ...right].forEach((month = {}) => {
    const key = `${month.year || ""}-${month.month || ""}`;
    const row = byMonth.get(key) || { ...month, actual: 0, expected: null, deviation: null, deviationPct: null };
    row.month = month.month ?? row.month;
    row.year = month.year ?? row.year;
    row.actual = num(row.actual) + num(month.actual);
    if (month.expected != null || row.expected != null) row.expected = num(row.expected) + num(month.expected);
    byMonth.set(key, row);
  });
  return [...byMonth.values()].sort((a, b) => (a.year || 0) - (b.year || 0) || (a.month || 0) - (b.month || 0));
};

const mergeHistory = (left = [], right = []) => {
  const byLabel = new Map();
  [...left, ...right].forEach((item = {}) => {
    const label = item.label || "—";
    const row = byLabel.get(label) || { ...item, values: Array.from({ length: 12 }, () => 0) };
    row.values = row.values.map((value, index) => num(value) + num((item.values || [])[index]));
    row.ignored = Boolean(row.ignored || item.ignored);
    byLabel.set(label, row);
  });
  return [...byLabel.values()];
};

export function kindForPointer(pointer, kindKey) {
  if (pointer === undefined) pointer = {};
  if (kindKey !== "engage") return pointer[kindKey] || {};
  const open = pointer.engage || {};
  const closed = pointer.engageFerme || {};
  const totalInPeriod = num(pointer.synthese?.engageTotal) || num(open.totalInPeriod) + num(closed.totalInPeriod);
  const expectedToDate = open.expectedToDate != null || closed.expectedToDate != null
    ? num(open.expectedToDate) + num(closed.expectedToDate)
    : null;
  const projectedAtTarget = num(open.projectedAtTarget) + num(closed.projectedAtTarget);
  const projectedAtFiscalEnd = num(open.projectedAtFiscalEnd) + num(closed.projectedAtFiscalEnd);
  let paceMessage = open.paceMessage || closed.paceMessage;
  if (open.paceStatus === "anormal") paceMessage = open.paceMessage;
  else if (closed.paceStatus === "anormal") paceMessage = closed.paceMessage;
  return {
    ...open,
    totalInPeriod,
    expectedToDate,
    projectedAtTarget,
    projectedAtFiscalEnd,
    seasonalitySource: open.seasonalitySource === "history" || closed.seasonalitySource === "history" ? "history" : "none",
    historicalYearsUsed: [...new Set([...(open.historicalYearsUsed || []), ...(closed.historicalYearsUsed || [])])],
    monthly: mergeMonthly(open.monthly, closed.monthly),
    history: mergeHistory(open.history, closed.history),
    details: [...(open.details || []), ...(closed.details || [])],
    paceStatus: open.paceStatus === "anormal" || closed.paceStatus === "anormal" ? "anormal" : (open.paceStatus || closed.paceStatus),
    paceMessage,
  };
}
