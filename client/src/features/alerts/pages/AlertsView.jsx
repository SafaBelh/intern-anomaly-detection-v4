import { useState, useEffect, useMemo } from "react";
import { BellOff, Check, Download } from "lucide-react";
import { EmptyState } from "@/shared/ui/EmptyState";
import { PageHeader } from "@/shared/ui/PageHeader";
import { COLORS } from "@/constants/colors";
import styles from "./AlertsView.module.css";
import { useToast } from "@/contexts/toastContextValue";
import { useSession } from "@/features/auth/model/useSession";
import { selectPipelinesForTenant, selectPipelinesByTenantId } from "@/features/pipelines/model/pipelineSelectors";
import { selectTenants } from "@/features/tenants/model/tenantSelectors";
import { useAppSelector } from "@/store/hooks";
import { markAlertRead } from "@/features/alerts/model/alertActions";
import { loadTenants, loadPipelinesForTenant } from "@/shared/model/dataLoaders";
import { ALERT_TABS } from "@/constants/uiConstants";
import { downloadCSV } from "@/features/pipelines/api/PipelineWorkspaceApi";
import { addAuditEntry } from "@/features/audit/model/auditActions";
import { AlertCard } from "@/features/alerts/components/AlertCard";
import { setCssVars } from "@/features/alerts/components/alertViewUtils";
import { formatAlertMessage, normalizeAnomalyType, normalizeSeverity } from "@/utils/formatters";
import { getAlerts, sendAlertFeedback, updateAlertStatus } from "@/features/alerts/api/alertsApi";
import { logError } from "@/shared/utils/logError";

function fetchAlertsForTenant(id, isEngineAdmin, pageSize) {
  return getAlerts(isEngineAdmin ? { size: pageSize, adminTenantId: id } : { size: pageSize })
    .then((res) => (res?.content || []).map((a) => ({ ...a, tenantId: a.tenantId || id })))
    .catch(() => []);
}

export function AlertsView() {
  const toast = useToast();
  const { tenant, isEngineAdmin } = useSession();
  const [tab, setTab] = useState("toutes");
  const [localAlerts, setLocalAlerts] = useState([]);
  const [pageSize, setPageSize] = useState(200);
  const [hasMore, setHasMore] = useState(false);
  const [adminTenantFilter, setAdminTenantFilter] = useState("");
  const tenants = useAppSelector(selectTenants);
  const tenantPipelines = useAppSelector((state) => selectPipelinesForTenant(state, tenant?.id));
  const pipelinesByTenantId = useAppSelector(selectPipelinesByTenantId);

  const allTenants = useMemo(() => {
    if (!isEngineAdmin) return [];
    return tenants;
  }, [isEngineAdmin, tenants]);

  useEffect(() => {
    if (isEngineAdmin) loadTenants().catch((error) => logError("alerts.loadTenants", error));
  }, [isEngineAdmin]);

  const alertTenantIds = useMemo(() => {
    if (tenant?.id) return [tenant.id];
    if (adminTenantFilter) return [adminTenantFilter];
    return allTenants.map(t => t.id);
  }, [tenant?.id, adminTenantFilter, allTenants]);
  useEffect(() => {
    if (!tenant?.id && !isEngineAdmin) return;
    // Engine admins must impersonate each business tenant (adminTenantId →
    // X-Tenant-ID); otherwise the backend resolves the ADMIN tenant, which owns
    // no alerts, and the page shows 0 even though alerts exist.
    const ids = alertTenantIds;
    if (ids.length === 0) { setLocalAlerts([]); return; }
    Promise.all(ids.map((id) => fetchAlertsForTenant(id, isEngineAdmin, pageSize)))
      .then((lists) => {
        setHasMore(lists.some((list) => list.length >= pageSize));
        const apiAlerts = lists.flat();
        setLocalAlerts(apiAlerts.map(a => ({
          ...a,
          tenantId: a.tenantId || "admin",
          severity: normalizeSeverity(a.severity),
          type: normalizeAnomalyType(a.type || a.anomalyType || "anomaly"),
          message: formatAlertMessage(a.message || a.explanation || ""),
          status: a.status?.toLowerCase() === "read" ? "read" : a.status?.toLowerCase() || "en_attente",
          read: a.read === true || a.status?.toUpperCase?.() === "READ" || a.status?.toUpperCase?.() === "RESOLVED",
          timestamp: a.detectedAt || a.detectionDate || a.createdAt || a.timestamp,
        })));
      })
      .catch(err => console.error("Failed to fetch alerts:", err));
  }, [tenant?.id, isEngineAdmin, alertTenantIds, pageSize]);

  // Load each alert tenant's pipelines so admin alerts can show their pipeline name.
  useEffect(() => {
    if (tenant?.id) return;
    alertTenantIds.forEach((id) =>
      loadPipelinesForTenant(id).catch((err) => console.error("Failed to load pipelines for alerts:", err)),
    );
  }, [tenant?.id, alertTenantIds]);

  if (!tenant && !isEngineAdmin) return null;
  const allAlerts = localAlerts
    .slice()
    .sort((a, b) => +new Date(b.timestamp) - +new Date(a.timestamp));
  // Admin/all-tenant view: resolve pipeline names across every alert tenant (the
  // old `[]` meant alerts never showed their pipeline context in admin mode).
  const pipelines = tenant
    ? tenantPipelines
    : alertTenantIds.flatMap((id) => pipelinesByTenantId[id] || []);
  const pipelineNameOf = (a) =>
    pipelines.find((p) => p.id === a.pipelineId)?.name;
  const counts = {
    critique: allAlerts.filter((a) => a.severity === "critical").length,
    attention: allAlerts.filter((a) => a.severity === "warning").length,
    info: allAlerts.filter((a) => a.severity === "info").length,
    pending: allAlerts.filter((a) => !a.read).length,
  };
  const filtered = allAlerts.filter((a) => {
    if (tab === "toutes") return true;
    if (tab === "en_attente") return !a.read;
    if (tab === "pipeline") return a.type === "pipeline";
    if (tab === "system") return a.type === "system" || a.type === "systeme";
    // "Anomalies" = any anomaly-typed alert (amount/duplicate/missing/frequency/order_*),
    // i.e. everything that isn't a pipeline/system alert. The previous `a.type === "anomaly"`
    // never matched because the type is the concrete anomaly kind (e.g. "amount"). (B)
    if (tab === "anomaly") return a.type !== "pipeline" && a.type !== "system" && a.type !== "systeme";
    return a.type === tab;
  });
  const TABS = ALERT_TABS;
  const updateLocalAlert = (id, patch) => {
    setLocalAlerts(prev => prev.map(a => a.id === id ? { ...a, ...patch } : a));
  };
  const handleMarkRead = async (a) => {
    try { await updateAlertStatus(a.id, "READ"); } catch (e) { console.error("Mark read failed:", e); }
    await markAlertRead(a.id);
    updateLocalAlert(a.id, { read: true, status: "read" });
    toast("Alerte marquée comme lue", "success");
  };
  const handleMarkAllRead = async () => {
    const unread = filtered.filter((a) => !a.read);
    await Promise.all(unread.map((a) => handleMarkRead(a)));
  };
  const handleConfirm = async (a) => {
    try { await sendAlertFeedback(a.id, "CONFIRMED"); } catch (e) { console.error("Feedback failed:", e); }
    updateLocalAlert(a.id, { status: "confirmée", read: true });
    toast("Anomalie confirmée — alerte envoyée.", "success");
    addAuditEntry("Anomalie confirmée", `${a.invoiceRef || a.id} — ${(a.message || "").slice(0, 60)}`);
  };
  const handleFalse = async (a) => {
    try { await sendAlertFeedback(a.id, "REJECTED", "Faux positif"); } catch (e) { console.error("Feedback failed:", e); }
    updateLocalAlert(a.id, { status: "rejetée", read: true });
    toast("Faux positif — modèle ML réajuste le seuil K.", "info");
    addAuditEntry("Faux positif", `${a.invoiceRef || a.id} — ${(a.message || "").slice(0, 60)}`);
  };
  const handleIgnore = async (a) => {
    try { await sendAlertFeedback(a.id, "IGNORED"); } catch (e) { console.error("Feedback failed:", e); }
    updateLocalAlert(a.id, { status: "ignorée", read: true });
    toast("Alerte ignorée.", "warning");
    addAuditEntry("Alerte ignorée", `${a.id} — ${(a.message || "").slice(0, 60)}`);
  };
  return (
    <div
      className={`fade-up ${styles.root}`}
    >
      <PageHeader
        eyebrow="Surveillance"
        title="Centre d'alertes"
        subtitle={<>{counts.pending} en attente{counts.critique > 0 && <span className={styles.criticalSubtitle}>· {counts.critique} critiques</span>}</>}
        actions={(
          <>
          {[
            { k: "Critique", c: COLORS.red, n: counts.critique },
            { k: "Attention", c: COLORS.warning, n: counts.attention },
            { k: "Info", c: COLORS.info, n: counts.info },
            ].map((x) => (
            <div
              key={x.k}
              className={styles.severityChip}
              ref={setCssVars({
                "--chip-border": `${x.c}25`,
                "--chip-bg": `${x.c}0d`,
                "--chip-dot": x.c,
              })}
            >
              <span
                className={styles.severityDot}
              />
              <span>{x.k}</span>
              <strong className={styles.severityCount}>{x.n}</strong>
            </div>
          ))}
          </>
        )}
      />
      <div className={styles.toolbar}>
        <div className={styles.tabsWrap}>
        {TABS.map((t) => (
          <button
            key={t.id}
            onClick={() => setTab(t.id)}
            className={`tab${tab === t.id ? " active" : ""} ${styles.tabBtn}`}
          >
            {t.label}
          </button>
        ))}
        {!tenant && isEngineAdmin && allTenants.length > 0 && (
          <select value={adminTenantFilter} onChange={e => setAdminTenantFilter(e.target.value)} className={styles.adminTenantSelect}>
            <option value="">Tous les tenants</option>
            {allTenants.map(t => <option key={t.id} value={t.id}>{t.name}</option>)}
          </select>
        )}
        </div>
        <div className={styles.toolbarActions}>
          <button
            className={`btn-ghost ${styles.topActionBtn}`}
            onClick={() => {
              downloadCSV(filtered.map(a => ({
                id: a.id,
                type: a.type,
                severite: a.severity,
                message: a.message,
                timestamp: a.timestamp,
                lu: a.read ? "oui" : "non",
                ref_facture: a.invoiceRef || "",
                score: a.anomalyScore || "",
              })), `alertes-${tenant?.name || "admin"}-${new Date().toISOString().slice(0, 10)}.csv`);
              addAuditEntry("Export CSV", `Alertes — ${filtered.length} lignes exportées`);
            }}
          >
            <Download size={12} /> Exporter CSV <span className={styles.actionCount}>{filtered.length}</span>
          </button>
          {filtered.some((a) => !a.read) && (
            <button className={`btn-ghost ${styles.topActionBtn}`} onClick={handleMarkAllRead}>
              <Check size={12} /> Tout marquer lu
            </button>
          )}
        </div>
      </div>
      <div className={styles.alertList}>
        {filtered.length === 0 && (
          <div className={styles.emptySlot}>
            <EmptyState icon={<BellOff size={32} color={COLORS.red} strokeWidth={1.8} />} title="Aucune alerte" subtitle="Aucune alerte ne correspond à ce filtre pour le moment." />
          </div>
        )}
        {filtered.map((a) => {
          const pipelineName = pipelineNameOf(a);
          const tenantName = tenant?.name || allTenants.find(t => t.id === a.tenantId)?.name || a.tenantId;
          return (
            <AlertCard
              key={a.id}
              alert={a}
              tenantName={tenantName}
              pipelineName={pipelineName}
              onConfirm={handleConfirm}
              onFalse={handleFalse}
              onIgnore={handleIgnore}
              onMarkRead={handleMarkRead}
            />
          );
        })}
        {hasMore && (
          <button
            type="button"
            onClick={() => setPageSize((size) => size + 500)}
            style={{ margin: "8px auto 2px", padding: "10px 18px", borderRadius: "10px", border: "1px solid #e5e7eb", background: "#fff", color: "#555", fontWeight: 700, fontSize: "12px", cursor: "pointer" }}
          >
            + Charger plus d'alertes
          </button>
        )}
      </div>
    </div>
  );
}
