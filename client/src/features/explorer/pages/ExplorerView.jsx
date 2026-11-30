import { useEffect, useMemo, useState } from "react";
import { addAuditEntry } from "@/features/audit/model/auditActions";
import { useSession } from "@/features/auth/model/useSession";
import { ManualDocumentModal } from "@/features/explorer/components/ManualDocumentModal";
import { checkPipelineDocument, confirmPipelineDocument } from "@/features/pipelines/api/pipelinesApi";
import { selectPipelinesByTenantId } from "@/features/pipelines/model/pipelineSelectors";
import { selectTenants } from "@/features/tenants/model/tenantSelectors";
import { PageHeader } from "@/shared/ui/PageHeader";
import { loadDocumentsForTenant, loadPipelinesForTenant, loadTenants } from "@/shared/model/dataLoaders";
import { logError } from "@/shared/utils/logError";
import { useAppSelector } from "@/store/hooks";
import { ExplorerDocumentTable } from "./ExplorerDocumentTable";
import { ExplorerToolbar } from "./ExplorerToolbar";
import {
  buildBudgetAxisKey,
  buildGroupKey,
  budgetAxisDefsForPipeline,
  canonicalFieldKey,
  COMMANDE_LINK_ALIAS,
  dimensionFieldDefs,
  extraFieldDefs,
  extraInputLabel,
  groupColsForPipeline,
  groupFieldLabel,
  optionForRecordType,
  pipelineRecordType,
  readPipelineConfig,
} from "./explorerRecordUtils";
import styles from "./ExplorerView.module.css";

function pipelineMatchesSelection(item, selPipeline, selectedPipeline, recordType) {
  if (selPipeline === "all" || item.pipelineId === selPipeline) return true;
  return !item.pipelineId && selectedPipeline && pipelineRecordType(selectedPipeline) === recordType;
}

function connectorMatchesSelection(item, selConnector, pipeConnector, connectorOptions) {
  if (selConnector === "all") return true;
  const connector = item.connectorId || pipeConnector.get(item.pipelineId) || null;
  if (!connector && !item.pipelineId && connectorOptions.length === 1 && connectorOptions[0].id === selConnector) return true;
  return selConnector === "none" ? connector === null : connector === selConnector;
}

function statusMatchesSelection(item, filter, extFilter, isCommande, isInvoice) {
  if (!isCommande && filter !== "all") {
    const isAnomaly = (item.status || "") === "anomaly";
    if (filter === "anomaly") return isAnomaly;
    if (filter === "normal") return !isAnomaly;
  }
  if (isInvoice && extFilter !== "all" && (item.extStatus || "") !== extFilter) return false;
  return !(isCommande && filter !== "all" && (item.status || "") !== filter);
}

function searchMatchesSelection(item, searchText) {
  if (!searchText) return true;
  const ref = item.reference || item.invoice_ref || item.invoiceId || item.commandeRef || item.id || "";
  const name = item.supplier || item.supplierName || item.supplier_code || item.budgetCode || "";
  return `${ref} ${name}`.toLowerCase().includes(searchText);
}

function explorerRowMatches(item, context) {
  if (context.selTenant && item.tenantId !== context.selTenant) return false;
  if (!pipelineMatchesSelection(item, context.selPipeline, context.selectedPipeline, context.recordType)) return false;
  if (!connectorMatchesSelection(item, context.selConnector, context.pipeConnector, context.connectorOptions)) return false;
  if (!statusMatchesSelection(item, context.filter, context.extFilter, context.isCommande, context.isInvoice)) return false;
  return searchMatchesSelection(item, context.searchText);
}

function compareExplorerRows(a, b, sortKey, sortDir) {
  let cmp = 0;
  const dateA = a.date || a.invoice_date || "";
  const dateB = b.date || b.invoice_date || "";
  const amountA = a.amount || a.orderedAmount || 0;
  const amountB = b.amount || b.orderedAmount || 0;
  const supplierA = a.supplier || a.supplierName || a.supplier_code || "";
  const supplierB = b.supplier || b.supplierName || b.supplier_code || "";
  if (sortKey === "date") cmp = dateA.localeCompare(dateB);
  if (sortKey === "amount") cmp = amountA - amountB;
  if (sortKey === "supplier") cmp = supplierA.localeCompare(supplierB);
  return sortDir === "asc" ? cmp : -cmp;
}

function filteredExplorerRows(rows, context) {
  return rows
    .filter((item) => explorerRowMatches(item, context))
    .sort((a, b) => compareExplorerRows(a, b, context.sortKey, context.sortDir));
}

function labelsForRecordType(isCommande, isInvoice) {
  if (isCommande) {
    return { ref: "Référence commande", supplier: "Fournisseur", amount: "Montant commande", date: "Date commande", org: "Budget", extStatus: "Statut", status: "Budget" };
  }
  if (isInvoice) {
    return { ref: "Référence facture", supplier: "Fournisseur", amount: "Montant", date: "Date facture", extStatus: "Statut", status: "Anomalie" };
  }
  return { ref: "Référence document", supplier: "Groupe", amount: "Montant", date: "Date", org: "Source", extStatus: "Statut source", status: "Anomalie" };
}

function scopeNameFor({ isEngineAdmin, selTenant, tenant, tenants }) {
  if (!isEngineAdmin) return tenant?.name || "Tous les tenants";
  if (!selTenant) return "Tous les tenants";
  return tenants.find((item) => item.id === selTenant)?.name || selTenant;
}

function scorePct(score) {
  const value = Number(score) || 0;
  return value <= 1 ? value * 100 : value;
}

export function ExplorerView() {
  const { tenant, isEngineAdmin } = useSession();
  const tenants = useAppSelector(selectTenants);
  const pipelinesByTenantId = useAppSelector(selectPipelinesByTenantId);
  const [documentsByTenantId, setDocumentsByTenantId] = useState({});
  const [search, setSearch] = useState("");
  const [filter, setFilter] = useState("all");
  const [extFilter, setExtFilter] = useState("all");
  const [sortKey, setSortKey] = useState("date");
  const [sortDir, setSortDir] = useState("desc");
  const [sel, setSel] = useState(null);
  const [recordType, setRecordType] = useState("INVOICE");
  const [selTenant, setSelTenant] = useState("");
  const [selConnector, setSelConnector] = useState("all");
  const [selPipeline, setSelPipeline] = useState("all");
  const [showAdd, setShowAdd] = useState(false);
  const [addForm, setAddForm] = useState({});
  const [addError, setAddError] = useState("");
  const [addSaving, setAddSaving] = useState(false);
  const [reloadKey, setReloadKey] = useState(0);
  const [checkResult, setCheckResult] = useState(null);
  const [checking, setChecking] = useState(false);

  const tenantIds = useMemo(() => {
    if (isEngineAdmin) {
      const all = tenants.map((item) => item.id);
      return selTenant ? all.filter((id) => id === selTenant) : all;
    }
    return tenant?.id ? [tenant.id] : [];
  }, [isEngineAdmin, tenants, selTenant, tenant?.id]);

  const rows = useMemo(() => {
    const merged = tenantIds.flatMap((tenantId) => {
      const data = documentsByTenantId[tenantId] || [];
      return data
        .filter((row) => (row.recordType || "INVOICE") === recordType)
        .map((row) => ({ ...row, tenantId: row.tenantId || row.tenant_id || tenantId }));
    });
    // Dedupe by document id (global UUID): the same document can arrive more than once
    // (multi-tenant admin fetch or page-boundary overlap), which caused duplicate rows and
    // duplicate React keys in the table.
    const seen = new Set();
    return merged.filter((row) => {
      const id = row.id ?? row.invoice_ref;
      if (id == null) return true;
      if (seen.has(id)) return false;
      seen.add(id);
      return true;
    });
  }, [tenantIds, documentsByTenantId, recordType]);
  const pipelines = useMemo(
    () => tenantIds.flatMap((tenantId) => (pipelinesByTenantId[tenantId] || []).map((pipeline) => ({ ...pipeline, tenantId: pipeline.tenantId || tenantId }))),
    [tenantIds, pipelinesByTenantId],
  );

  useEffect(() => {
    if (!isEngineAdmin) return;
    loadTenants().catch((error) => logError("explorer.loadTenants", error));
  }, [isEngineAdmin]);

  useEffect(() => {
    let mounted = true;
    const loadTenantDocuments = async (tenantId) => {
      const [documents] = await Promise.all([
        loadDocumentsForTenant(tenantId, 1000).catch((error) => { logError("explorer.loadRows", error); return []; }),
        loadPipelinesForTenant(tenantId).catch((error) => logError("explorer.loadPipelines", error)),
      ]);
      return [tenantId, documents];
    };
    (async () => {
      if (tenantIds.length === 0) {
        if (mounted) setSel(null);
        return;
      }
      const entries = await Promise.all(tenantIds.map(loadTenantDocuments));
      if (!mounted) return;
      setDocumentsByTenantId((previous) => ({ ...previous, ...Object.fromEntries(entries) }));
      setSel(null);
    })();
    return () => { mounted = false; };
  }, [tenantIds, reloadKey]);

  const recordTypeOption = optionForRecordType(recordType);
  const dataset = recordTypeOption.dataset;
  const isCommande = recordType === "COMMANDE";
  const isInvoice = recordType === "INVOICE";
  const kindPipelines = pipelines.filter((pipeline) => pipelineRecordType(pipeline) === recordType);
  const pipeConnector = new Map(pipelines.map((pipeline) => [pipeline.id, pipeline.connectorId || null]));
  const connectorMap = new Map();
  let hasCustomPipelines = false;
  kindPipelines.forEach((pipeline) => {
    if (pipeline.connectorId) connectorMap.set(pipeline.connectorId, pipeline.connectorName || `ERP ${String(pipeline.connectorId).slice(0, 8)}`);
    else hasCustomPipelines = true;
  });
  const connectorOptions = [...connectorMap.entries()].map(([id, name]) => ({ id, name }));
  const pipelineOptions = kindPipelines.filter((pipeline) => {
    if (selConnector === "all") return true;
    if (selConnector === "none") return !pipeline.connectorId;
    return pipeline.connectorId === selConnector;
  });
  const selectedPipeline = pipelines.find((pipeline) => pipeline.id === selPipeline) || null;
  const selectedConfig = selectedPipeline ? readPipelineConfig(selectedPipeline) : {};
  const groupCols = groupColsForPipeline(selectedConfig);
  const budgetAxisDefs = budgetAxisDefsForPipeline(selectedConfig);
  const extraDefs = extraFieldDefs(selectedConfig);
  const dimensionFields = dimensionFieldDefs(groupCols, budgetAxisDefs, selectedConfig);
  const dimensionKeys = new Set(dimensionFields.map((field) => canonicalFieldKey(field.sourceColumn)));
  const dimensionFieldForExtra = (def) => dimensionFields.find((field) => {
    const sourceKey = canonicalFieldKey(def.column || def.alias);
    const aliasKey = canonicalFieldKey(def.alias);
    const fieldKey = canonicalFieldKey(field.sourceColumn);
    return fieldKey === sourceKey || fieldKey === aliasKey;
  });
  const extraInputDefs = extraDefs.filter((def) => {
    const sourceKey = canonicalFieldKey(def.column || def.alias);
    const aliasKey = canonicalFieldKey(def.alias);
    return !dimensionKeys.has(sourceKey) && !dimensionKeys.has(aliasKey);
  });
  const statusHints = [...new Set([...(selectedConfig.provisionalStatuses || []), ...(selectedConfig.finalStatuses || []), ...(selectedConfig.importStatuses || [])].filter(Boolean))];
  const dimValue = (col) => addForm.dims?.[col] ?? "";
  const setDim = (col, value) => { setAddForm((form) => ({ ...form, dims: { ...form.dims, [col]: value } })); setCheckResult(null); };
  const aliasValue = (alias) => addForm.extra?.[alias] ?? "";
  const setAlias = (alias, value) => { setAddForm((form) => ({ ...form, extra: { ...form.extra, [alias]: value } })); setCheckResult(null); };

  const buildDocumentDto = () => {
    const form = addForm;
    const amount = form.amount ? Number(form.amount) : 0;
    const date = form.date || new Date().toISOString().slice(0, 10);
    const groupKey = buildGroupKey(groupCols, dimValue);
    const groupLabel = groupCols.map((col) => String(dimValue(col)).trim()).filter((value) => value !== "").join(" · ");
    const dimValueForColumn = (col) => {
      const exact = dimValue(col);
      if (String(exact ?? "").trim() !== "") return exact;
      const canonical = canonicalFieldKey(col);
      const field = dimensionFields.find((item) => canonicalFieldKey(item.sourceColumn) === canonical);
      return field ? dimValue(field.sourceColumn) : "";
    };
    const extraFields = {};
    groupCols.forEach((col) => {
      const value = String(dimValue(col)).trim();
      if (value === "") return;
      const friendly = dimensionFields.find((field) => canonicalFieldKey(field.sourceColumn) === canonicalFieldKey(col))?.label;
      extraFields[col] = value;
      extraFields[friendly || groupFieldLabel(col)] = value;
    });
    extraDefs.forEach((def) => {
      const dimensionField = dimensionFieldForExtra(def);
      const value = String(dimensionField ? dimValue(dimensionField.sourceColumn) : aliasValue(def.alias)).trim();
      if (value !== "") extraFields[def.alias] = value;
    });
    return {
      recordType,
      groupKey,
      groupLabel: groupLabel || undefined,
      amount,
      date,
      sourceKey: form.sourceKey?.trim() || undefined,
      sourceStatus: form.sourceStatus?.trim() || undefined,
      budgetAxisKey: buildBudgetAxisKey(budgetAxisDefs, dimValueForColumn),
      extraFields,
      ...(selectedPipeline?.tenantId ? { adminTenantId: selectedPipeline.tenantId } : {}),
    };
  };
  const checkScore = async () => {
    if (selPipeline === "all") return;
    setChecking(true); setAddError(""); setCheckResult(null);
    try {
      setCheckResult(await checkPipelineDocument(selPipeline, buildDocumentDto()));
    } catch (error) { setAddError(error.message || "Échec de la vérification du score"); }
    finally { setChecking(false); }
  };
  const submitAdd = async () => {
    if (selPipeline === "all" || !selectedPipeline) return;
    setAddSaving(true);
    setAddError("");
    try {
      await confirmPipelineDocument(selPipeline, buildDocumentDto());
      addAuditEntry?.({ action: "manual_add", entity: dataset, pipelineId: selPipeline });
      setShowAdd(false);
      setAddForm({});
      setCheckResult(null);
      setReloadKey((key) => key + 1);
    } catch (error) {
      setAddError(error.message || "Échec de l'ajout");
    } finally {
      setAddSaving(false);
    }
  };

  if (!tenant && !isEngineAdmin) return null;

  const filtered = filteredExplorerRows(rows, {
    connectorOptions,
    extFilter,
    filter,
    isCommande,
    isInvoice,
    pipeConnector,
    recordType,
    searchText: search.toLowerCase(),
    selConnector,
    selPipeline,
    selTenant,
    selectedPipeline,
    sortDir,
    sortKey,
  });
  const toggleSort = (key) => {
    if (sortKey === key) setSortDir((dir) => (dir === "asc" ? "desc" : "asc"));
    else { setSortKey(key); setSortDir("desc"); }
  };
  const labels = labelsForRecordType(isCommande, isInvoice);
  const showOrgColumn = !isInvoice;
  const scopeName = scopeNameFor({ isEngineAdmin, selTenant, tenant, tenants });

  return (
    <div className={`fade-up ${styles.root}`}>
      <PageHeader eyebrow="Data" title="Explorateur" subtitle={`${filtered.length} ${filtered.length > 1 ? recordTypeOption.plural : recordTypeOption.singular} · ${scopeName}`} />
      <ExplorerToolbar
        connectorOptions={connectorOptions}
        dataset={dataset}
        extFilter={extFilter}
        filter={filter}
        filtered={filtered}
        hasCustomPipelines={hasCustomPipelines}
        isCommande={isCommande}
        isEngineAdmin={isEngineAdmin}
        isInvoice={isInvoice}
        onAdd={() => { setAddForm({}); setAddError(""); setCheckResult(null); setShowAdd(true); }}
        pipelineOptions={pipelineOptions}
        recordType={recordType}
        recordTypeOption={recordTypeOption}
        search={search}
        selConnector={selConnector}
        selPipeline={selPipeline}
        selTenant={selTenant}
        setExtFilter={setExtFilter}
        setFilter={setFilter}
        setRecordType={setRecordType}
        setSearch={setSearch}
        setSelConnector={setSelConnector}
        setSelPipeline={setSelPipeline}
        setSelTenant={setSelTenant}
        tenantName={tenant?.name}
        tenants={tenants}
      />
      <ExplorerDocumentTable
        filtered={filtered}
        isCommande={isCommande}
        isInvoice={isInvoice}
        labels={labels}
        recordTypeOption={recordTypeOption}
        scorePct={scorePct}
        sel={sel}
        setSel={setSel}
        showOrgColumn={showOrgColumn}
        sortDir={sortDir}
        sortKey={sortKey}
        toggleSort={toggleSort}
      />
      <p className={styles.footer}>
        {filtered.length} {filtered.length > 1 ? recordTypeOption.plural : recordTypeOption.singular} · Source : {recordTypeOption.source} · Tenant <strong className={styles.footerTenant}>{scopeName}</strong>
      </p>

      {showAdd && (
        <ManualDocumentModal
          recordTypeOption={recordTypeOption}
          isFeminine={isCommande || isInvoice}
          selectedPipeline={selectedPipeline}
          selPipeline={selPipeline}
          addForm={addForm}
          setAddForm={setAddForm}
          dimensionFields={dimensionFields}
          extraInputDefs={extraInputDefs}
          extraInputLabel={extraInputLabel}
          commandeLinkAlias={COMMANDE_LINK_ALIAS}
          statusHints={statusHints}
          groupCols={groupCols}
          dimValue={dimValue}
          setDim={setDim}
          aliasValue={aliasValue}
          setAlias={setAlias}
          checkScore={checkScore}
          checkResult={checkResult}
          setCheckResult={setCheckResult}
          checking={checking}
          scorePct={scorePct}
          addError={addError}
          addSaving={addSaving}
          onClose={() => setShowAdd(false)}
          onSubmit={submitAdd}
        />
      )}
    </div>
  );
}
