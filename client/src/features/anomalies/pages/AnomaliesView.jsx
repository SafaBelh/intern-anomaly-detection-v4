import { useCallback, useEffect, useMemo, useState } from "react";
import "./AnomaliesView.css";
import { Filter } from "lucide-react";
import { addAuditEntry } from "@/features/audit/model/auditActions";
import { useSession } from "@/features/auth/model/useSession";
import { getAnomalies, getAnomalyAggregate, getAnomalyDistribution, sendAnomalyFeedback } from "@/features/anomalies/api/AnomaliesApi";
import { selectPartnersByTenantId } from "@/features/integrations/model/erpConnectionSelectors";
import { selectPipelinesByTenantId } from "@/features/pipelines/model/pipelineSelectors";
import { selectTenants } from "@/features/tenants/model/tenantSelectors";
import { loadPartnersForTenant, loadPipelinesForTenant, loadTenants } from "@/shared/model/dataLoaders";
import { logError } from "@/shared/utils/logError";
import { useAppSelector } from "@/store/hooks";
import { useToast } from "@/contexts/toastContextValue";
import { AnomalyDetailPanel } from "./AnomalyDetailPanel";
import { AnomalyList } from "./AnomalyList";
import { anomalySupplierLabel, connectorLabel, fmtAmount, friendlyType, scoreToneClass, severityOf } from "./anomalyViewUtils";

export function AnomaliesView() {
  const toast = useToast();
  const { tenant, isEngineAdmin } = useSession();
  const [selected, setSelected] = useState(null);
  const [kFactor] = useState(3);
  const [rawAnomalies, setRawAnomalies] = useState([]);
  const [pageSize, setPageSize] = useState(200);
  const [distribution, setDistribution] = useState(null);
  const [aggregate, setAggregate] = useState({ count: 0, avgScore: 0, totalAmount: 0 });
  const [adminTenantFilter, setAdminTenantFilter] = useState("");
  const [erpFilter, setErpFilter] = useState("");
  const [pipelineFilter, setPipelineFilter] = useState("");
  const [typeFilter, setTypeFilter] = useState("");
  const [severityFilter, setSeverityFilter] = useState("");
  const [supplierFilter, setSupplierFilter] = useState("");
  const [query, setQuery] = useState("");
  const tenants = useAppSelector(selectTenants);
  const pipelinesByTenantId = useAppSelector(selectPipelinesByTenantId);
  const partnersByTenantId = useAppSelector(selectPartnersByTenantId);
  const allTenants = useMemo(() => (isEngineAdmin ? tenants : []), [isEngineAdmin, tenants]);

  useEffect(() => {
    if (isEngineAdmin) loadTenants().catch((error) => logError("anomalies.loadTenants", error));
  }, [isEngineAdmin]);

  const tenantIds = useMemo(() => {
    if (tenant?.id) return [tenant.id];
    if (adminTenantFilter) return [adminTenantFilter];
    return allTenants.map((item) => item.id);
  }, [tenant?.id, adminTenantFilter, allTenants]);
  const tenantIdsKey = tenantIds.join(",");

  useEffect(() => {
    if (!tenantIdsKey) return;
    tenantIdsKey.split(",").forEach((id) => {
      loadPartnersForTenant(id).catch((error) => logError("anomalies.loadPartners", error));
      // Pipelines are needed to resolve each anomaly's connector/pipeline for the ERP + pipeline
      // filters; without this the dropdowns were empty and selecting an ERP filtered everything out.
      loadPipelinesForTenant(id).catch((error) => logError("anomalies.loadPipelines", error));
    });
  }, [tenantIdsKey]);

  const allPipelines = useMemo(
    () => tenantIds.flatMap((tenantId) => (pipelinesByTenantId[tenantId] || []).map((pipeline) => ({ ...pipeline, tenantId }))),
    [tenantIds, pipelinesByTenantId],
  );
  const allErps = useMemo(() => {
    const byId = new Map();
    tenantIds.forEach((tenantId) => {
      (partnersByTenantId[tenantId] || []).forEach((partner) => {
        if (partner.connectorId) byId.set(partner.connectorId, partner.name || connectorLabel(partner.connectorId));
      });
    });
    allPipelines.forEach((pipeline) => {
      if (pipeline.connectorId && !byId.has(pipeline.connectorId)) byId.set(pipeline.connectorId, connectorLabel(pipeline.connectorId));
    });
    return Array.from(byId, ([id, name]) => ({ id, name }));
  }, [tenantIds, allPipelines, partnersByTenantId]);

  useEffect(() => {
    if (!tenant?.id && !isEngineAdmin) return;
    let ids;
    if (tenantIds.length) ids = tenantIds;
    else if (tenant?.id) ids = [tenant.id];
    else ids = [];
    if (ids.length === 0) { setRawAnomalies([]); return; }
    Promise.all(ids.map((id) =>
      getAnomalies(isEngineAdmin ? { size: pageSize, adminTenantId: id } : { size: pageSize })
        .then((res) => res?.content || [])
        .catch(() => []),
    ))
      .then((lists) => {
        const merged = lists.flat().map((anomaly) => ({
          ...anomaly,
          supplier: anomalySupplierLabel(anomaly),
          supplierName: anomalySupplierLabel(anomaly),
          amount: anomaly.amount ?? anomaly.documentAmount ?? anomaly.invoiceAmount ?? 0,
          actualAmount: anomaly.actualAmount ?? anomaly.documentAmount ?? anomaly.invoiceAmount ?? anomaly.amount ?? 0,
          score: anomaly.score > 1 ? anomaly.score / 100 : anomaly.score,
        }));
        const scopedItems = merged.filter((anomaly) => !tenantIds.length || tenantIds.includes(anomaly.tenantId));
        setRawAnomalies(scopedItems);
      })
      .catch((error) => console.error("Failed to fetch anomalies:", error));
  }, [tenant?.id, isEngineAdmin, tenantIds, pageSize]);

  const anomalies = useMemo(() => {
    const q = query.trim().toLowerCase();
    return rawAnomalies.filter((anomaly) => {
      const pipeline = allPipelines.find((p) => p.id === anomaly.pipelineId);
      const connectorId = pipeline?.connectorId;
      const pipelineName = pipeline?.name;

      const supplier = anomaly.supplier || anomaly.supplierName || anomaly.supplier_code || "";
      const ref = anomaly.invoiceRef || anomaly.reference || anomaly.invoiceId || anomaly.id || "";
      if (adminTenantFilter && anomaly.tenantId !== adminTenantFilter) return false;
      if (erpFilter && connectorId !== erpFilter) return false;
      if (pipelineFilter && anomaly.pipelineId !== pipelineFilter) return false;
      if (typeFilter && anomaly.anomalyType !== typeFilter) return false;
      if (severityFilter && severityOf(anomaly) !== severityFilter) return false;
      if (supplierFilter && supplier !== supplierFilter) return false;
      return !q || `${supplier} ${ref} ${anomaly.anomalyType || ""} ${pipelineName || ""}`.toLowerCase().includes(q);
    }).map((anomaly) => {
      const pipeline = allPipelines.find((p) => p.id === anomaly.pipelineId);
      return {
        ...anomaly,
        connectorId: pipeline?.connectorId,
        pipelineName: pipeline?.name,
      };
    });
  }, [rawAnomalies, adminTenantFilter, erpFilter, pipelineFilter, typeFilter, severityFilter, supplierFilter, query, allPipelines]);
  const typeOptions = useMemo(() => Array.from(new Set(rawAnomalies.map((anomaly) => anomaly.anomalyType).filter(Boolean))), [rawAnomalies]);
  const supplierOptions = useMemo(() => Array.from(new Set(rawAnomalies.map((anomaly) => anomaly.supplier || anomaly.supplierName || anomaly.supplier_code).filter(Boolean))).sort((a, b) => a.localeCompare(b)), [rawAnomalies]);

  useEffect(() => { setSelected(null); }, [adminTenantFilter, erpFilter, pipelineFilter, typeFilter, severityFilter, supplierFilter, query]);
  useEffect(() => {
    if (!selected) { setDistribution(null); return; }
    let live = true;
    const params = (isEngineAdmin && selected.tenantId) ? { adminTenantId: selected.tenantId } : {};
    getAnomalyDistribution(selected.id, params)
      .then((res) => { if (live) setDistribution(res || null); })
      .catch((error) => { logError("anomalies.loadDistribution", error); if (live) setDistribution(null); });
    return () => { live = false; };
  }, [selected, isEngineAdmin]);
  useEffect(() => {
    if (!tenant?.id && !isEngineAdmin) return;
    let ids;
    if (tenantIds.length) ids = tenantIds;
    else if (tenant?.id) ids = [tenant.id];
    else ids = [];
    if (ids.length === 0) { setAggregate({ count: 0, avgScore: 0, totalAmount: 0 }); return; }
    const filters = {};
    if (typeFilter) filters.type = typeFilter;
    if (severityFilter) filters.severity = severityFilter;
    Promise.all(ids.map((id) =>
      getAnomalyAggregate(isEngineAdmin ? { ...filters, adminTenantId: id } : filters).then((res) => res || {}).catch(() => ({})),
    )).then((parts) => {
      let count = 0;
      let total = 0;
      let scoreSum = 0;
      for (const result of parts) {
        const partCount = result.count || 0;
        count += partCount;
        total += result.totalAmount || 0;
        scoreSum += (result.avgScore || 0) * partCount;
      }
      setAggregate({ count, avgScore: count ? scoreSum / count : 0, totalAmount: total });
    });
  }, [tenant?.id, isEngineAdmin, tenantIds, typeFilter, severityFilter]);

  const handleFeedback = useCallback(async (id, type) => {
    const anomaly = anomalies.find((item) => item.id === id);
    const decision = type === "false_positive" ? "REJECTED" : "CONFIRMED";
    try { await sendAnomalyFeedback(id, decision); } catch (error) { console.error("Feedback failed:", error); }
    if (type === "false_positive") {
      toast(`Faux positif signalé pour ${anomaly?.invoiceRef || anomaly?.id || id}`, "info");
      addAuditEntry("Faux positif", `${anomaly?.invoiceRef || anomaly?.id || id}`);
    } else {
      toast("Anomalie confirmée. Alerte envoyée.", "success");
      addAuditEntry("Anomalie confirmée", `${anomaly?.invoiceRef || anomaly?.id || id} — ${anomaly?.anomalyType || ""}`);
    }
  }, [anomalies, toast]);

  useEffect(() => {
    const handler = (event) => {
      const tag = document.activeElement?.tagName;
      if (tag === "INPUT" || tag === "TEXTAREA" || tag === "SELECT") return;
      if (!selected) return;
      if (event.key === "f" || event.key === "F") handleFeedback(selected.id, "confirmed");
      if (event.key === "d" || event.key === "D") handleFeedback(selected.id, "false_positive");
    };
    document.addEventListener("keydown", handler);
    return () => document.removeEventListener("keydown", handler);
  }, [handleFeedback, selected]);

  if (!tenant && !isEngineAdmin) return null;

  const madResult = selected && distribution ? {
    median: distribution.median || 0,
    mad: distribution.mad || 0,
    upperBound: distribution.high || 0,
    lowerBound: distribution.low || 0,
  } : null;
  const minInvoiceCount = Math.round(kFactor);
  const chartData = (distribution?.points || []).map((point) => ({ index: point.index, montant: point.amount || 0, isAnomaly: !!point.isAnomaly }));
  const avgScore = (aggregate.avgScore || 0) / 100;
  const totalAmount = aggregate.totalAmount || 0;
  const hasFilters = adminTenantFilter || erpFilter || pipelineFilter || typeFilter || severityFilter || supplierFilter || query;

  return (
    <div className="anomalies-root">
      <div className="anm-header">
        <div>
          <div className="anm-eyebrow">Surveillance · Détection IA</div>
          <h1 className="anm-title">Anomalies détectées</h1>
          <div className="anm-subtitle">
            {tenant?.name || (adminTenantFilter ? allTenants.find((item) => item.id === adminTenantFilter)?.name || adminTenantFilter : "Tous les tenants")}
            {" · "}
            {rawAnomalies.length} sur {aggregate.count} anomalie{aggregate.count === 1 ? "" : "s"}
          </div>
        </div>
        {anomalies.length > 0 && (
          <div className="anm-stats">
            <div className="anm-stat"><span className="anm-stat-label">Total</span><span className="anm-stat-value anm-text-default">{aggregate.count}</span></div>
            <div className="anm-stat"><span className="anm-stat-label">Score moyen</span><span className={`anm-stat-value ${scoreToneClass(avgScore)}`}>{(avgScore * 100).toFixed(0)}%</span></div>
            <div className="anm-stat"><span className="anm-stat-label">Montant total</span><span className="anm-stat-value anm-stat-value-amount anm-text-default">{fmtAmount(totalAmount)}</span></div>
          </div>
        )}
      </div>
      <div className="anm-filters">
        <span className="anm-filter-label"><Filter size={11} />Filtres</span>
        {!tenant && isEngineAdmin && allTenants.length > 0 && (
          <select value={adminTenantFilter} onChange={(event) => { setAdminTenantFilter(event.target.value); setErpFilter(""); setPipelineFilter(""); }} className="anm-select">
            <option value="">Tous les tenants</option>
            {allTenants.map((item) => <option key={item.id} value={item.id}>{item.name}</option>)}
          </select>
        )}
        <select value={erpFilter} onChange={(event) => { setErpFilter(event.target.value); setPipelineFilter(""); }} className="anm-select">
          <option value="">Tous les ERP</option>
          {allErps.map((erp) => <option key={erp.id} value={erp.id}>{erp.name}</option>)}
        </select>
        <select value={pipelineFilter} onChange={(event) => setPipelineFilter(event.target.value)} className="anm-select">
          <option value="">Tous les pipelines</option>
          {allPipelines.filter((pipeline) => !erpFilter || pipeline.connectorId === erpFilter).map((pipeline) => <option key={pipeline.id} value={pipeline.id}>{pipeline.name}</option>)}
        </select>
        <select value={typeFilter} onChange={(event) => setTypeFilter(event.target.value)} className="anm-select">
          <option value="">Tous les types</option>
          {typeOptions.map((type) => <option key={type} value={type}>{friendlyType(type)}</option>)}
        </select>
        <select value={severityFilter} onChange={(event) => setSeverityFilter(event.target.value)} className="anm-select">
          <option value="">Toutes criticités</option>
          <option value="critical">Critique</option>
          <option value="warning">À surveiller</option>
          <option value="info">Info</option>
        </select>
        <select value={supplierFilter} onChange={(event) => setSupplierFilter(event.target.value)} className="anm-select">
          <option value="">Tous les groupes</option>
          {supplierOptions.map((supplier) => <option key={supplier} value={supplier}>{supplier}</option>)}
        </select>
        <input value={query} onChange={(event) => setQuery(event.target.value)} placeholder="Rechercher…" className="anm-input anm-input-search" />
        {hasFilters && <button className="anm-reset" onClick={() => { setAdminTenantFilter(""); setErpFilter(""); setPipelineFilter(""); setTypeFilter(""); setSeverityFilter(""); setSupplierFilter(""); setQuery(""); }}>× Réinitialiser</button>}
        <span className="anm-filter-count">{anomalies.length}/{rawAnomalies.length}</span>
        {rawAnomalies.length < aggregate.count && (
          <button className="anm-reset" onClick={() => setPageSize((size) => size + 500)}>
            + Charger plus ({aggregate.count - rawAnomalies.length})
          </button>
        )}
      </div>
      <div className="anm-grid">
        <AnomalyList anomalies={anomalies} onSelect={setSelected} selected={selected} tenantName={tenant?.name} />
        <AnomalyDetailPanel chartData={chartData} handleFeedback={handleFeedback} madResult={madResult} minInvoiceCount={minInvoiceCount} selected={selected} setSelected={setSelected} />
      </div>
    </div>
  );
}
