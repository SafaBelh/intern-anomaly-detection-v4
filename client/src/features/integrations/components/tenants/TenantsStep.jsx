import { useEffect, useRef, useState } from "react";
import { Cpu, Settings2 } from "lucide-react";
import { PIPELINE_DEFS, TENANT_JSON_IMPORT_TEMPLATE } from "@/constants/integrationWizard";
import { useToast } from "@/contexts/toastContextValue";
import { getTenantActivationStatus, validateConnectorPipelines } from "@/features/integrations/api/IntegrationAdminApi";
import { buildDocumentTemplateFields, hydrateAdapterState } from "@/features/integrations/model/adapterWorkbenchModel";
import { resolvePlatformTenant } from "@/features/integrations/model/tenantLinking";
import { SeriesProfilerModal } from "@/features/integrations/components/profiler/SeriesProfilerModal";
import { InfoBox } from "@/features/integrations/components/wizard/WizardUiPrimitives";
import { INTEGRATION_COLORS } from "@/features/integrations/utils/theme";
import { bulkActivateTenants, bulkCreateTenantConnections, bulkCreateTenants, getTenants } from "@/features/tenants/api/tenantsApi";
import { setTenantsCache } from "@/features/tenants/model/tenantActions";
import { selectTenants } from "@/features/tenants/model/tenantSelectors";
import { logError } from "@/shared/utils/logError";
import { useAppSelector } from "@/store/hooks";
import { PlatformTenantPanel } from "./PlatformTenantPanel";
import { TenantActivationCard } from "./TenantActivationCard";
import { TenantAddForm } from "./TenantAddForm";
import { TenantsDeployPanel } from "./TenantsDeployPanel";
import { TenantsImportPanel } from "./TenantsImportPanel";
import styles from "./TenantsStep.module.css";

export function TenantsStep({ data, setData, onPersist }) {
  const toast = useToast();
  const cachedPlatformTenants = useAppSelector(selectTenants);
  const cachedPlatformTenantsRef = useRef(cachedPlatformTenants);
  const tenants = data.tenants || [];
  const customPipelines = data.customPipelines || [];
  const allPipelineKeys = { facture: PIPELINE_DEFS.facture, commande: PIPELINE_DEFS.commande, ...Object.fromEntries(customPipelines.map((pipeline) => [pipeline.id, { label: pipeline.label, color: pipeline.color, Icon: Settings2 }])) };
  const [newTenantId, setNewTenantId] = useState("");
  const [newTenantLabel, setNewTenantLabel] = useState("");
  const [newTenantStorageMode, setNewTenantStorageMode] = useState("shared");
  const [tenantImportError, setTenantImportError] = useState("");
  const [expandedTenant, setExpandedTenant] = useState(null);
  const [processingTenants, setProcessingTenants] = useState({});
  const [completedTenants, setCompletedTenants] = useState(new Set());
  const [platformTenants, setPlatformTenants] = useState(cachedPlatformTenants);
  const [platformTenantsLoading, setPlatformTenantsLoading] = useState(false);
  const [deployState, setDeployState] = useState(null);
  const [savingConnector, setSavingConnector] = useState(false);
  const [profiler, setProfiler] = useState(null);

  useEffect(() => {
    let cancelled = false;
    setPlatformTenantsLoading(true);
    getTenants({ size: 200 })
      .then((res) => {
        if (cancelled) return;
        let rows = [];
        if (Array.isArray(res?.content)) rows = res.content;
        else if (Array.isArray(res)) rows = res;
        setTenantsCache(rows);
        setPlatformTenants(rows.map((tenant) => ({
          ...tenant,
          id: tenant.id || tenant.tenantId,
          name: tenant.name || tenant.tenantName || tenant.username || tenant.id,
        })).filter((tenant) => tenant.id));
      })
      .catch((error) => {
        if (cancelled) return;
        setPlatformTenants(cachedPlatformTenantsRef.current);
        toast(error.message || "Impossible de charger les tenants plateforme", "error");
      })
      .finally(() => { if (!cancelled) setPlatformTenantsLoading(false); });
    return () => { cancelled = true; };
  }, [toast]);

  const buildTenantDefaults = (tenant = {}) => ({
    id: tenant.id || "",
    label: tenant.label || tenant.id || "",
    active: tenant.active === true,
    platformTenantId: tenant.platformTenantId || null,
    platformTenantName: tenant.platformTenantName || null,
    storageMode: tenant.storageMode === "isolated" ? "isolated" : "shared",
    database: {
      jdbcUrl: tenant.database?.jdbcUrl || tenant.jdbcUrl || "",
      jdbcUsername: tenant.database?.jdbcUsername || tenant.jdbcUsername || "",
      jdbcPassword: tenant.database?.jdbcPassword || tenant.jdbcPassword || "",
    },
  });
  const addTenant = () => {
    if (!newTenantId.trim()) return;
    const id = newTenantId.trim();
    const label = newTenantLabel.trim() || id;
    const next = [...tenants.filter((tenant) => tenant.id !== id), buildTenantDefaults({ id, label, storageMode: newTenantStorageMode })];
    setData({ ...data, tenants: next });
    setNewTenantId("");
    setNewTenantLabel("");
    setNewTenantStorageMode("shared");
  };
  const reloadPlatformTenants = async () => {
    const res = await getTenants({ size: 200 }).catch(() => null);
    let rows = [];
    if (Array.isArray(res?.content)) rows = res.content;
    else if (Array.isArray(res)) rows = res;
    setTenantsCache(rows);
    const mapped = rows.map((tenant) => ({
      ...tenant,
      id: tenant.id || tenant.tenantId,
      name: tenant.name || tenant.tenantName || tenant.username || tenant.id,
    })).filter((tenant) => tenant.id);
    setPlatformTenants(mapped);
    return mapped;
  };
  const importTenantsFromJson = async (file) => {
    if (!file) return;
    try {
      setTenantImportError("");
      const parsed = JSON.parse(await file.text());
      const list = Array.isArray(parsed) ? parsed : parsed.tenants;
      if (!Array.isArray(list)) throw new Error("Format attendu: { tenants: [...] } ou un tableau JSON.");
      const importedRaw = list.map((item) => (typeof item === "string" ? { id: item, label: item } : item))
        .filter((item) => String(item.id ?? "").trim());
      const imported = importedRaw.map((item) => buildTenantDefaults(item)).filter((tenant) => tenant.id);
      if (!imported.length) throw new Error("Aucun tenant valide trouve dans le fichier.");

      // Entries carrying credentials → auto-create the platform tenant (idempotent). Passwords are
      // read here only to build the request; they are never written into `data.tenants` (which is
      // persisted in the connector config) — the create result is mapped back to a link by id.
      const toCreate = importedRaw.filter((item) => item.username && item.password)
        .map((item) => ({ externalId: String(item.id).trim(), name: item.label || item.name || item.id, username: item.username, password: item.password, color: item.color }));
      const createLinks = new Map();
      let created = 0;
      let pool = platformTenants;
      if (toCreate.length) {
        const res = await bulkCreateTenants({ tenants: toCreate });
        (res?.results || []).forEach((r) => { if (r.tenantId) createLinks.set(r.externalId, { id: r.tenantId, name: r.name }); });
        created = res?.totalCreated || 0;
        if (res?.totalFailed) toast(`${res.totalFailed} tenant(s) non créé(s) — vérifiez les identifiants (mot de passe ≥ 8 caractères).`, "warning");
        pool = await reloadPlatformTenants();
      }

      const byId = new Map(tenants.map((tenant) => [tenant.id, tenant]));
      imported.forEach((tenant) => {
        const existingTenant = byId.get(tenant.id);
        const merged = existingTenant ? { ...existingTenant, ...tenant } : { ...tenant };
        const link = createLinks.get(tenant.id);
        if (link) { merged.platformTenantId = link.id; merged.platformTenantName = link.name; merged.active = true; }
        byId.set(tenant.id, merged);
      });
      const { next, linked } = autoLinkTenants([...byId.values()], pool);
      setData({ ...data, tenants: next });
      const parts = [`${imported.length} tenant(s) importés`];
      if (created) parts.push(`${created} créé(s)`);
      if (linked) parts.push(`${linked} lié(s) automatiquement`);
      toast(parts.join(", "), "success");
    } catch (error) {
      setTenantImportError(error.message || "JSON invalide");
      toast("Import tenants JSON invalide", "error");
    }
  };
  const downloadTenantJsonTemplate = () => {
    const blob = new Blob([JSON.stringify(TENANT_JSON_IMPORT_TEMPLATE, null, 2)], { type: "application/json" });
    const url = URL.createObjectURL(blob);
    const a = document.createElement("a");
    a.href = url;
    a.download = "tenant-import-template.json";
    document.body.appendChild(a);
    a.click();
    a.remove();
    URL.revokeObjectURL(url);
  };
  const removeTenant = (id) => setData({ ...data, tenants: tenants.filter((tenant) => tenant.id !== id) });
  const activateTenant = (id) => {
    const tenant = tenants.find((item) => item.id === id);
    const platformTenant = resolvePlatformTenant(tenant, platformTenants);
    if (!platformTenant) {
      setExpandedTenant(id);
      toast("Liez d'abord cet ID ERP à un tenant plateforme.", "warning");
      return;
    }
    if (tenant.storageMode === "isolated" && (!tenant.database?.jdbcUrl || !tenant.database?.jdbcUsername || !tenant.database?.jdbcPassword)) {
      setExpandedTenant(id);
      toast("Renseignez les details DB du tenant isole avant activation.", "warning");
      return;
    }
    setData({ ...data, tenants: tenants.map((item) => (item.id === id ? { ...item, active: true } : item)) });
  };
  const onProcessingComplete = (id) => {
    setProcessingTenants((previous) => { const next = { ...previous }; delete next[id]; return next; });
    setCompletedTenants((previous) => new Set([...previous, id]));
    setData({ ...data, tenants: tenants.map((tenant) => (tenant.id === id ? { ...tenant, active: true } : tenant)) });
  };
  const onProcessingError = (id, message) => {
    setProcessingTenants((previous) => { const next = { ...previous }; delete next[id]; return next; });
    toast(message || "Activation tenant échouée", "error");
  };
  const deactivateTenant = (id) => {
    setCompletedTenants((previous) => { const next = new Set(previous); next.delete(id); return next; });
    setData({ ...data, tenants: tenants.map((tenant) => (tenant.id === id ? { ...tenant, active: false } : tenant)) });
  };
  const linkPlatformTenant = (erpId, platformTenant) => {
    setData({ ...data, tenants: tenants.map((tenant) => (tenant.id === erpId ? { ...tenant, platformTenantId: platformTenant ? platformTenant.id : null, platformTenantName: platformTenant ? platformTenant.name : null } : tenant)) });
  };
  const updateTenantDatabase = (tenantId, field, value) => setData({ ...data, tenants: tenants.map((tenant) => (tenant.id === tenantId ? { ...tenant, database: { ...tenant.database, [field]: value } } : tenant)) });
  const enabledPipelineNames = Object.entries(allPipelineKeys).filter(([key]) => data.pipelines?.[key]?.enabled !== false).map(([key, def]) => def.label || key);
  const normalizeKey = (value) => String(value || "").toLowerCase().replace(/[^a-z0-9]/g, "");
  const autoLinkTenants = (list, pool = platformTenants) => {
    let linked = 0;
    const next = list.map((tenant) => {
      if (tenant.platformTenantId) return tenant;
      const keyId = normalizeKey(tenant.id);
      const keyLabel = normalizeKey(tenant.label);
      const match = pool.find((platformTenant) => {
        const platformName = normalizeKey(platformTenant.name);
        const platformUser = normalizeKey(platformTenant.username);
        return (platformName && (platformName === keyLabel || platformName === keyId))
          || (platformUser && (platformUser === keyId || platformUser === keyLabel))
          || (platformName && keyId.includes(platformName))
          || (platformName && keyLabel?.includes(platformName))
          || (keyLabel && platformName?.includes(keyLabel));
      });
      if (match) {
        linked++;
        return { ...tenant, platformTenantId: match.id, platformTenantName: match.name };
      }
      return tenant;
    });
    return { next, linked };
  };
  const unlinkedCount = tenants.filter((tenant) => !resolvePlatformTenant(tenant, platformTenants)).length;
  const runAutoLink = () => {
    const { next, linked } = autoLinkTenants(tenants);
    if (linked === 0) { toast("Aucune correspondance automatique trouvée.", "info"); return; }
    setData({ ...data, tenants: next });
    toast(`${linked} tenant(s) lié(s) automatiquement`, "success");
  };
  const hasAdapterPipelines = Object.values(data.pipelines || {}).some((pipeline) => pipeline && pipeline.enabled !== false && pipeline.adapterSql && String(pipeline.adapterSql).trim());
  const applyGroupingGlobal = (pipelineKey, cols) => {
    setData((currentData) => {
      const pipeline = currentData.pipelines?.[pipelineKey] || {};
      const state = { ...hydrateAdapterState(pipeline), groupByCols: cols };
      return { ...currentData, pipelines: { ...currentData.pipelines, [pipelineKey]: { ...pipeline, ...state, ...buildDocumentTemplateFields(state) } } };
    });
    toast(`Regroupement « ${cols.join(" × ")} » appliqué au pipeline ${pipelineKey} (tous les tenants). Sauvegardez puis (re)déployez.`, "success");
  };
  const applyGroupingTenant = (pipelineKey, cols, tenantExternalId) => {
    setData((currentData) => ({
      ...currentData,
      tenants: (currentData.tenants || []).map((tenant) => (tenant.id === tenantExternalId
        ? { ...tenant, groupByOverrides: { ...tenant.groupByOverrides, [pipelineKey]: cols } }
        : tenant)),
    }));
    toast(`Regroupement « ${cols.join(" × ")} » appliqué uniquement au tenant ${tenantExternalId} pour ${pipelineKey}. (Re)déployez ce tenant.`, "success");
  };
  const enabledTemplatesCount = Object.keys(allPipelineKeys).filter((key) => data.pipelines?.[key]?.enabled !== false).length;
  const activeLinkedTenants = tenants.filter((tenant) => tenant.active && resolvePlatformTenant(tenant, platformTenants));
  const deployAll = async () => {
    if (!data.id || activeLinkedTenants.length === 0) return;
    setDeployState({ phase: "starting" });
    try {
      const validation = await validateConnectorPipelines(data.id).catch(() => null);
      if (validation?.ok === false && (validation.errors || []).length > 0) {
        setDeployState({ phase: "invalid", errors: validation.errors });
        toast(`${validation.errors.length} pipeline(s) invalide(s) — corrigez les mappages avant de déployer.`, "error");
        return;
      }
      await bulkCreateTenantConnections({
        connectorId: data.id,
        mappings: activeLinkedTenants.map((tenant) => ({
          tenantId: resolvePlatformTenant(tenant, platformTenants).id,
          externalId: tenant.id,
          tenantExternalLabel: tenant.label || tenant.id,
          active: true,
          groupByOverrides: tenant.groupByOverrides && Object.keys(tenant.groupByOverrides).length ? tenant.groupByOverrides : undefined,
          ...(tenant.storageMode === "isolated" && tenant.database?.jdbcUrl ? {
            sourceJdbcUrl: tenant.database.jdbcUrl,
            sourceJdbcUsername: tenant.database.jdbcUsername,
            sourceJdbcPassword: tenant.database.jdbcPassword,
          } : {}),
        })),
      }).catch((error) => logError("integrations.bulkTenantConnections", error));
      const res = await bulkActivateTenants({ connectorId: data.id, externalIds: activeLinkedTenants.map((tenant) => tenant.id) });
      const skippedMessage = res?.skippedCount ? `, ${res.skippedCount} ignorée(s)` : "";
      toast(`${res?.startedCount ?? 0} activation(s) lancée(s)${skippedMessage}`, "success");
      setDeployState({ phase: "running" });
    } catch (error) {
      setDeployState({ phase: "error", error: error.message || "Déploiement impossible" });
    }
  };

  useEffect(() => {
    if (!data.id) return;
    getTenantActivationStatus({ connectorId: data.id })
      .then((res) => {
        const totals = res?.totals || {};
        if ((totals.running || 0) + (totals.pending || 0) > 0) setDeployState({ phase: "running", rows: res?.rows || [], totals });
        else if ((res?.rows || []).some((row) => row.jobStatus)) setDeployState({ phase: "done", rows: res.rows, totals });
      })
      .catch((error) => logError("integrations.activationStatusResume", error));
  }, [data.id]);

  const deployPolling = deployState?.phase === "running" || deployState?.phase === "starting";
  useEffect(() => {
    if (!data.id || !deployPolling) return;
    let cancelled = false;
    const tick = async () => {
      try {
        const res = await getTenantActivationStatus({ connectorId: data.id });
        if (cancelled) return;
        const totals = res?.totals || {};
        const busy = (totals.running || 0) + (totals.pending || 0) > 0;
        setDeployState({ phase: busy ? "running" : "done", rows: res?.rows || [], totals });
      } catch (error) {
        logError("integrations.activationStatusPoll", error);
      }
    };
    tick();
    const intervalId = setInterval(tick, 3000);
    return () => { cancelled = true; clearInterval(intervalId); };
  }, [data.id, deployPolling]);

  return (
    <div className={styles.root}>
      <InfoBox color={INTEGRATION_COLORS.info}>
        1. Ajoutez ou importez (JSON) les IDs externes des tenants ERP — la liaison aux tenants plateforme est automatique quand les noms correspondent. 2. Marquez les tenants <strong>actifs</strong>. 3. Sauvegardez puis <strong>déployez</strong> : les pipelines par défaut (factures, commandes, personnalisés) sont créés côté serveur pour tous les tenants actifs, en parallèle.
      </InfoBox>
      <TenantsImportPanel downloadTenantJsonTemplate={downloadTenantJsonTemplate} importTenantsFromJson={importTenantsFromJson} runAutoLink={runAutoLink} tenantImportError={tenantImportError} unlinkedCount={unlinkedCount} />
      <TenantAddForm addTenant={addTenant} newTenantId={newTenantId} newTenantLabel={newTenantLabel} newTenantStorageMode={newTenantStorageMode} setNewTenantId={setNewTenantId} setNewTenantLabel={setNewTenantLabel} setNewTenantStorageMode={setNewTenantStorageMode} />
      {tenants.length === 0 && <div className={styles.emptyState}><Cpu size={32} className={styles.emptyIcon} /><p>Aucun ID externe configuré</p></div>}
      {tenants.map((tenant) => (
        <TenantActivationCard
          key={tenant.id}
          activateTenant={activateTenant}
          completedTenants={completedTenants}
          data={data}
          deactivateTenant={deactivateTenant}
          enabledPipelineNames={enabledPipelineNames}
          expandedTenant={expandedTenant}
          hasAdapterPipelines={hasAdapterPipelines}
          linkPlatformTenant={linkPlatformTenant}
          onProcessingComplete={onProcessingComplete}
          onProcessingError={onProcessingError}
          platformTenants={platformTenants}
          platformTenantsLoading={platformTenantsLoading}
          processingTenants={processingTenants}
          removeTenant={removeTenant}
          setExpandedTenant={setExpandedTenant}
          setProfiler={setProfiler}
          tenant={tenant}
          updateTenantDatabase={updateTenantDatabase}
        />
      ))}
      <TenantsDeployPanel activeLinkedTenants={activeLinkedTenants} data={data} deployAll={deployAll} deployPolling={deployPolling} deployState={deployState} enabledTemplatesCount={enabledTemplatesCount} hasAdapterPipelines={hasAdapterPipelines} onPersist={onPersist} savingConnector={savingConnector} setProfiler={setProfiler} setSavingConnector={setSavingConnector} toast={toast} />
      <PlatformTenantPanel platformTenants={platformTenants} tenants={tenants} />
      <SeriesProfilerModal open={!!profiler} onClose={() => setProfiler(null)} data={data} tenant={profiler?.tenant || null} onApplyGlobal={applyGroupingGlobal} onApplyTenant={applyGroupingTenant} />
    </div>
  );
}
