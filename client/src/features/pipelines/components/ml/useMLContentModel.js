import { useEffect, useState } from "react";
import { CHART_COLORS } from "@/constants/colors";
import { ML_RADAR_METRICS } from "@/constants/uiConstants";
import { wsAPI, wsStore } from "@/features/pipelines/api/PipelineWorkspaceApi";
import { selectPipelineById } from "@/features/pipelines/model/pipelineSelectors";
import { useAppSelector } from "@/store/hooks";
import { logError } from "@/shared/utils/logError";

export function useMLContentModel(pipeline) {
  const p = useAppSelector((state) => selectPipelineById(state, pipeline.id));
  const pipelineTenantId = p?.tenantId || pipeline?.tenantId || null;
  const [summary, setSummary] = useState(null);

  useEffect(() => {
    let live = true;
    setSummary(null);
    wsStore.activePipelineId = pipeline.id;
    wsStore.activeTenantId = pipelineTenantId;
    wsAPI.getMlSummary()
      .then((res) => { if (live) setSummary(res || {}); })
      .catch((error) => { logError("mlContent.loadSummary", error); if (live) setSummary({}); });
    return () => { live = false; };
  }, [pipeline.id, pipelineTenantId]);

  const s = summary || {};
  const colors = CHART_COLORS;
  const stats = {
    totalInvoices: s.totalDocuments ?? s.totalInvoices ?? 0,
    anomalies: s.anomalies ?? 0,
    anomalyRate: s.anomalyRate ?? 0,
    kFactor: s.minInvoices ?? 3,
    monthly: s.monthly ?? [],
    anomalyByType: (s.anomalyByType ?? []).map((t, i) => ({ ...t, color: colors[i % colors.length] })),
    scatter: s.scatter ?? [],
  };
  const totalAmt = s.totalAmount ?? 0;
  const anomalyAmt = s.suspiciousAmount ?? 0;
  const monthlyChart = (s.monthly ?? []).map((m) => ({
    m: String(m.month || "").slice(5),
    normal: (m.total || 0) - (m.anomalies || 0),
    anomaly: m.anomalies || 0,
    total: m.total || 0,
  }));
  const groupVolume = s.groupVolume ?? s.supplierVolume ?? [];
  const supplierMap = groupVolume.map((d, i) => ({ ...d, color: colors[i % colors.length] }));
  const supplierAnomalyRates = s.groupAnomalyRates ?? s.supplierAnomalyRates ?? [];
  const scoreDistrib = s.scoreDistribution ?? [];
  const cvData = (s.cvBySeries ?? []).map((d, i) => ({ ...d, color: colors[i % colors.length] }));
  const muData = s.muBands ?? [];
  const wsSeries = new Array(s.seriesCount ?? 0);
  const wsTop5 = groupVolume.slice(0, 5).map((d) => d.name);
  const wsMaxCount = Math.max(...groupVolume.map((d) => d.count), 1);
  const wsRadarData = ML_RADAR_METRICS.map((row) => {
    const obj = { ...row };
    wsTop5.forEach((id) => {
      const vol = groupVolume.find((d) => d.name === id);
      const cvRow = (s.cvBySeries ?? []).find((d) => String(d.name).startsWith(String(id).slice(0, 12)));
      const rate = supplierAnomalyRates.find((d) => d.name === id);
      if (row.metric === "Volume") obj[id] = vol ? (vol.count / wsMaxCount) * 100 : 0;
      else if (row.metric === "Stabilité CV") obj[id] = cvRow ? Math.max(0, 100 - (cvRow.cv || 0) * 1.5) : 50;
      else if (row.metric === "Taille série") obj[id] = vol ? Math.min(100, (vol.count / 50) * 100) : 0;
      else if (row.metric === "Tolérance") obj[id] = 70;
      else if (row.metric === "Score anomalie") obj[id] = rate ? Math.min(100, rate.rate * 10) : 0;
    });
    return obj;
  });
  const isCommand = (p?.kind || pipeline?.kind) === "COMMANDE"
    || (p?.recordType || pipeline?.recordType) === "COMMANDE"
    || /commande/i.test(p?.templateKey || pipeline?.templateKey || "");

  return {
    anomalyAmt,
    cvData,
    docNoun: isCommand ? "Commandes" : "Factures",
    docNounLower: isCommand ? "commandes" : "factures",
    monthlyChart,
    muData,
    p,
    scoreDistrib,
    stats,
    supplierAnomalyRates,
    supplierMap,
    totalAmt,
    wsRadarData,
    wsSeries,
    wsTop5,
  };
}
