import { Download, Search } from "lucide-react";
import { COLORS } from "@/constants/colors";
import { addAuditEntry } from "@/features/audit/model/auditActions";
import { EXT_STATUS_CFG } from "@/features/explorer/model/ExplorerConstants";
import { downloadCSV } from "@/features/pipelines/api/PipelineWorkspaceApi";
import { RECORD_TYPE_OPTIONS } from "./explorerRecordUtils";
import styles from "./ExplorerView.module.css";

function filterLabel(filterOption) {
  if (filterOption === "all") return "Toutes";
  if (filterOption === "anomaly") return "Anomalies";
  if (filterOption === "normal") return "Normales";
  if (filterOption === "OVER_BUDGET") return "Dépassement";
  return "OK budget";
}

export function ExplorerToolbar({
  connectorOptions,
  dataset,
  extFilter,
  filter,
  filtered,
  hasCustomPipelines,
  isCommande,
  isEngineAdmin,
  isInvoice,
  onAdd,
  pipelineOptions,
  recordType,
  recordTypeOption,
  search,
  selConnector,
  selPipeline,
  selTenant,
  setExtFilter,
  setFilter,
  setRecordType,
  setSearch,
  setSelConnector,
  setSelPipeline,
  setSelTenant,
  tenantName,
  tenants,
}) {
  return (
    <div className={styles.toolbar}>
      <div className={styles.searchWrap}>
        <Search size={13} color={COLORS.grey400} className={styles.searchIcon} />
        <input value={search} onChange={(event) => setSearch(event.target.value)} className={`input-field ${styles.searchInput}`} placeholder={isCommande ? "Commande, fournisseur, budget…" : "Référence, fournisseur…"} />
      </div>
      {RECORD_TYPE_OPTIONS.map((option) => (
        <button key={option.value} onClick={() => { setRecordType(option.value); setFilter("all"); setExtFilter("all"); setSelConnector("all"); setSelPipeline("all"); }} className={`${recordType === option.value ? "btn-primary" : "btn-ghost"} ${styles.filterBtn}`}>
          {option.label}
        </button>
      ))}
      {(isCommande ? ["all", "OVER_BUDGET", "ON_TRACK"] : ["all", "anomaly", "normal"]).map((filterOption) => (
        <button key={filterOption} onClick={() => setFilter(filterOption)} className={`${filter === filterOption ? "btn-primary" : "btn-ghost"} ${styles.filterBtn}`}>
          {filterLabel(filterOption)}
        </button>
      ))}
      {isInvoice && (
        <select value={extFilter} onChange={(event) => setExtFilter(event.target.value)} className={`input-field ${styles.selectAuto}`}>
          <option value="all">Statut (tous)</option>
          {Object.entries(EXT_STATUS_CFG).map(([key, value]) => (
            <option key={key} value={key}>{value.label} ({key})</option>
          ))}
        </select>
      )}
      {isEngineAdmin && (
        <select value={selTenant} onChange={(event) => { setSelTenant(event.target.value); setSelConnector("all"); setSelPipeline("all"); }} className={`input-field ${styles.selectAuto}`}>
          <option value="">Tenant (tous)</option>
          {tenants.map((tenant) => <option key={tenant.id} value={tenant.id}>{tenant.name || tenant.id}</option>)}
        </select>
      )}
      <select value={selConnector} onChange={(event) => { setSelConnector(event.target.value); setSelPipeline("all"); }} className={`input-field ${styles.selectAuto}`} title="Filtrer par connecteur ERP">
        <option value="all">Connecteur (tous)</option>
        {connectorOptions.map((connector) => <option key={connector.id} value={connector.id}>{connector.name}</option>)}
        {hasCustomPipelines && <option value="none">Sans connecteur</option>}
      </select>
      <select value={selPipeline} onChange={(event) => setSelPipeline(event.target.value)} className={`input-field ${styles.selectAuto}`} title="Filtrer par pipeline">
        <option value="all">Pipeline (tous)</option>
        {pipelineOptions.map((pipeline) => <option key={pipeline.id} value={pipeline.id}>{pipeline.name || pipeline.id}</option>)}
      </select>
      <button className={`btn-primary ${styles.addBtn}`} disabled={selPipeline === "all"} title={selPipeline === "all" ? "Sélectionnez un pipeline pour ajouter manuellement" : "Ajouter manuellement"} onClick={onAdd}>
        ＋ {recordTypeOption.singular.charAt(0).toUpperCase() + recordTypeOption.singular.slice(1)}
      </button>
      <button
        className={`btn-ghost ${styles.exportBtn}`}
        onClick={() => {
          downloadCSV(filtered.map((item) => ({
            reference: item.reference || item.invoice_ref || item.commandeRef,
            fournisseur: item.supplier || item.supplierName,
            montant: item.amount || item.orderedAmount,
            tva: item.vatAmount,
            date: item.date || item.invoice_date || item.commandeDate,
            echeance: item.dueDate,
            budget: item.budgetCode || "",
            statut: item.status,
            type_anomalie: item.anomalyType || "",
            score: item.score || "",
            ext_statut: item.extStatus,
          })), `${dataset}-${tenantName || "tous-les-tenants"}-${new Date().toISOString().slice(0, 10)}.csv`);
          addAuditEntry("Export CSV", `Explorateur — ${filtered.length} ${recordTypeOption.plural} exportés`);
        }}
      >
        <Download size={13} /> Exporter CSV ({filtered.length})
      </button>
    </div>
  );
}
