function firstPresent(values, fallback = "") {
  for (const value of values) {
    if (value !== null && value !== undefined && value !== "") return value;
  }
  return fallback;
}

function normalizePage(page, normalizeItem = (item) => item) {
  let source = [];
  if (Array.isArray(page)) source = page;
  else if (Array.isArray(page?.items)) source = page.items;
  else if (Array.isArray(page?.content)) source = page.content;
  const items = source.map(normalizeItem);
  return {
    items,
    total: Number(firstPresent([page?.total, page?.totalElements], items.length)),
    page: Number(firstPresent([page?.page, page?.number], 0)),
    size: Number(firstPresent([page?.size], items.length)),
    totalPages: Number(firstPresent([page?.totalPages], 1)),
  };
}

function normalizeAlert(alert = {}) {
  const amount = firstPresent([alert.amount, alert.actualAmount], null);
  const series = firstPresent([alert.series, alert.seriesName, alert.seriesGroupLabel, alert.seriesGroupKey], "");
  return {
    ...alert,
    amount,
    series,
    id: firstPresent([alert.id], ""),
    type: firstPresent([alert.type, alert.anomalyType], "UNKNOWN"),
    date: firstPresent([alert.date, alert.detectionDate, alert.expectedDate], ""),
    label: firstPresent([alert.label, alert.seriesName, alert.seriesGroupLabel, alert.seriesGroupKey, alert.supplier], "Alert"),
    score: firstPresent([alert.score], 0),
    status: firstPresent([alert.status], "PENDING"),
  };
}

function normalizeAnomaly(anomaly = {}) {
  const detectedDate = typeof anomaly.detectedAt === "string" ? anomaly.detectedAt.slice(0, 10) : null;
  const series = firstPresent([anomaly.series, anomaly.seriesName, anomaly.seriesGroupLabel, anomaly.seriesGroupKey, anomaly.documentGroupKey], "");
  return {
    ...anomaly,
    series,
    id: firstPresent([anomaly.id], ""),
    type: firstPresent([anomaly.type, anomaly.anomalyType], "UNKNOWN"),
    date: firstPresent([anomaly.date, anomaly.documentDate, detectedDate], ""),
    amount: firstPresent([anomaly.amount, anomaly.documentAmount], null),
    label: firstPresent([anomaly.label, anomaly.seriesName, anomaly.seriesGroupLabel, anomaly.supplier, series], "Anomaly"),
    score: firstPresent([anomaly.score], 0),
    severity: firstPresent([anomaly.severity], "NORMAL"),
  };
}

function normalizeScoreResult(result = {}) {
  return {
    ...result,
    anomalyType: firstPresent([result.anomalyType, result.anomaly_type], null),
    referenceMu: firstPresent([result.referenceMu, result.reference_mu], null),
    maxAcceptable: firstPresent([result.maxAcceptable, result.max_acceptable], null),
  };
}

export { normalizeAlert, normalizeAnomaly, normalizePage, normalizeScoreResult };
