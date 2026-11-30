import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import { profileGrouping } from "@/features/integrations/api/IntegrationAdminApi";
import { dimensionColumns, hydrateAdapterState } from "@/features/integrations/model/adapterWorkbenchModel";

function profilerCacheKey(activeKey, tenant, lookbackYears, combo) {
  return `${activeKey}|${tenant?.id || "*"}|w${lookbackYears}|${(combo || []).join("+") || "auto"}`;
}

function tenantDatabaseForProfile(tenant) {
  return tenant?.storageMode === "isolated" && tenant?.database?.jdbcUrl ? tenant.database : null;
}

function profileConnector(data, tenantDb) {
  return {
    jdbcUrl: tenantDb ? tenantDb.jdbcUrl : data.jdbcUrl,
    jdbcUsername: tenantDb ? tenantDb.jdbcUsername : data.jdbcUsername,
    jdbcPassword: tenantDb ? tenantDb.jdbcPassword : data.jdbcPassword,
    jdbcDriverClassName: data.jdbcDriverClassName || "org.postgresql.Driver",
    connectionType: "jdbc",
    name: data.name || "profiler",
  };
}

function profileRequest({ adapterState, combo, data, dims, lookbackYears, pl, tenant }) {
  return {
    connector: profileConnector(data, tenantDatabaseForProfile(tenant)),
    sql: pl.adapterSql,
    dateColumn: adapterState.roles?.date,
    amountColumn: adapterState.roles?.amount,
    dimensions: dims.map((column) => ({ column, label: column })),
    tenantColumn: adapterState.roles?.tenant || "",
    externalTenantId: tenant?.id && adapterState.roles?.tenant ? tenant.id : "",
    combo: combo?.length ? combo : null,
    lookbackYears: lookbackYears > 0 ? lookbackYears : null,
  };
}

export function useSeriesProfilerModal({ open, data, tenant, onApplyGlobal, onApplyTenant }) {
  const pipelineKeys = useMemo(() => {
    const keys = [];
    for (const [key, pl] of Object.entries(data.pipelines || {})) {
      if (pl && pl.enabled !== false && pl.adapterSql && String(pl.adapterSql).trim()) keys.push(key);
    }
    return keys;
  }, [data.pipelines]);
  const [activeKey, setActiveKey] = useState(pipelineKeys[0] || "facture");
  const [profiles, setProfiles] = useState({});
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState(null);
  const [applied, setApplied] = useState(null);
  const [lookbackYears, setLookbackYears] = useState(4);
  const [focusCombo, setFocusCombo] = useState(null);
  const requestSeq = useRef(0);

  useEffect(() => {
    if (open) {
      setActiveKey((key) => (pipelineKeys.includes(key) ? key : pipelineKeys[0]));
      setApplied(null);
    }
  }, [open, pipelineKeys]);

  const pl = useMemo(() => data.pipelines?.[activeKey] || {}, [data.pipelines, activeKey]);
  const adapterState = useMemo(() => hydrateAdapterState(pl), [pl]);
  const dims = useMemo(() => dimensionColumns(adapterState.adapterColumns, adapterState.roles || {}), [adapterState]);
  const currentCombo = useMemo(() => {
    const cols = (adapterState.groupByCols || []).filter((column) => dims.includes(column));
    return [...cols].sort((a, b) => dims.indexOf(a) - dims.indexOf(b));
  }, [adapterState.groupByCols, dims]);
  const currentComboId = currentCombo.join("+");

  const runProfile = useCallback(
    async (combo) => {
      const cacheKey = profilerCacheKey(activeKey, tenant, lookbackYears, combo);
      if (profiles[cacheKey]) return;
      const seq = ++requestSeq.current;
      setLoading(true);
      setError(null);
      try {
        const res = await profileGrouping(profileRequest({ adapterState, combo, data, dims, lookbackYears, pl, tenant }));
        if (seq !== requestSeq.current) return;
        if (res.status === "ok") setProfiles((prev) => ({ ...prev, [cacheKey]: res }));
        else setError(res.message || "Analyse impossible");
      } catch (e) {
        if (seq === requestSeq.current) setError(e.message || String(e));
      } finally {
        if (seq === requestSeq.current) setLoading(false);
      }
    },
    [activeKey, adapterState, data, dims, pl.adapterSql, profiles, tenant, lookbackYears],
  );

  useEffect(() => {
    setFocusCombo(null);
  }, [activeKey, tenant?.id]);

  useEffect(() => {
    if (open && pl.adapterSql) runProfile(focusCombo);
  }, [open, activeKey, focusCombo, pl.adapterSql, runProfile]);

  const cacheKey = profilerCacheKey(activeKey, tenant, lookbackYears, focusCombo);
  const profile = profiles[cacheKey];
  const focus = profile?.focus;
  const reco = profile?.recommendation;
  const provenance = profile?.provenance;
  const applyGlobal = () => {
    if (!focus) return;
    onApplyGlobal?.(activeKey, focus.columns);
    setApplied("global");
  };
  const applyTenant = () => {
    if (!focus || !tenant) return;
    onApplyTenant?.(activeKey, focus.columns, tenant.id);
    setApplied("tenant");
  };

  return {
    activeKey,
    applied,
    applyGlobal,
    applyTenant,
    currentComboId,
    error,
    focus,
    focusCombo,
    loading,
    lookbackYears,
    pipelineKeys,
    profile,
    provenance,
    reco,
    setActiveKey,
    setFocusCombo,
    setLookbackYears,
  };
}
