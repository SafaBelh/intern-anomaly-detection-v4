import { useEffect, useState } from "react";
import { selectAuthUser } from "@/features/auth/model/authSelectors";
import { useSession } from "@/features/auth/model/useSession";
import { MLContent } from "@/features/pipelines/components/ml/MLContent";
import { selectPipelinesByTenantId } from "@/features/pipelines/model/pipelineSelectors";
import { createTenant, deleteTenant, deleteTenantConnection, getTenantConnections, getTenants, updateTenant, updateTenantConnection } from "@/features/tenants/api/tenantsApi";
import { TenantForm } from "@/features/tenants/components/TenantForm";
import { CredsMView } from "@/features/tenants/components/TenantCredentialsPanel";
import { isSystemTenant, setTenantsCache, updateTenantStore } from "@/features/tenants/model/tenantActions";
import { enrichTenantWithStats, selectTenantStatsById } from "@/features/tenants/model/tenantSelectors";
import { useToast } from "@/contexts/toastContextValue";
import { Icon } from "@/shared/ui/Icon";
import { Modal } from "@/shared/ui/Modal";
import { PageHeader } from "@/shared/ui/PageHeader";
import { loadPipelinesForTenant, loadTenantStats } from "@/shared/model/dataLoaders";
import { logError } from "@/shared/utils/logError";
import { useAppSelector } from "@/store/hooks";
import { resolveIdentityColor } from "@/utils/stableColors";
import { TenantPipelineDrawer } from "./TenantPipelineDrawer";
import { TenantsList } from "./TenantsList";
import styles from "./TenantsView.module.css";

const normalizeTenantConnection = (connection = {}) => {
  const connectorName = connection.connectorName || connection.name || connection.tenantExternalLabel || connection.externalId || "ERP";
  const connectorColor = resolveIdentityColor(connection.connectorColor || connection.color, connection.connectorId, connectorName);
  const connectorLogo = connection.connectorLogo || connection.logo || connectorName.slice(0, 2).toUpperCase();

  return {
    ...connection,
    connectorName,
    connectorColor,
    connectorLogo,
    color: connectorColor,
    logo: connectorLogo,
  };
};

export function TenantsView() {
  const toast = useToast();
  const { isAdmin } = useSession();
  const user = useAppSelector(selectAuthUser);
  const pipelinesByTenantId = useAppSelector(selectPipelinesByTenantId);
  const tenantStatsById = useAppSelector(selectTenantStatsById);
  const [refreshCounter, setRefreshCounter] = useState(0);
  const refresh = () => setRefreshCounter((value) => value + 1);
  const [expanded, setExpanded] = useState(new Set());
  const [showAdd, setShowAdd] = useState(false);
  const [editingId, setEditingId] = useState(null);
  const [addingSubFor, setAddingSubFor] = useState(null);
  const [confirmDel, setConfirmDel] = useState(null);
  const [newCreds, setNewCreds] = useState(null);
  const [drawerTenantId, setDrawerTenantId] = useState(null);
  const [mlPipeline, setMlPipeline] = useState(null);
  const [changingCredsFor, setChangingCredsFor] = useState(null);
  const [erpConnections, setErpConnections] = useState({});
  const [addErpFor, setAddErpFor] = useState(null);
  const [configErpConnId, setConfigErpConnId] = useState(null);
  const [configTemplates, setConfigTemplates] = useState({});
  const [apiTenants, setApiTenants] = useState(null);
  const [confirmErpDelete, setConfirmErpDelete] = useState(null);
  const [deletingErpConnectionId, setDeletingErpConnectionId] = useState(null);

  useEffect(() => {
    if (!isAdmin) return;
    const loadTenantStatsSafe = (tenant) => loadTenantStats(tenant.id).catch((error) => logError("tenants.loadTenantStats", error));
    getTenants({ size: 100 })
      .then((res) => {
        const fetched = res?.content || [];
        setApiTenants(fetched);
        setTenantsCache(fetched);
        if (fetched.length > 0) {
          Promise.all(fetched.map((tenant) => loadPipelinesForTenant(tenant.id))).catch((error) => console.error("Failed to fetch pipelines:", error));
          fetched.forEach(loadTenantStatsSafe);
        }
      })
      .catch((error) => console.error("Failed to fetch tenants:", error));
  }, [isAdmin, refreshCounter]);

  if (!user) return null;

  const tenantList = apiTenants || [];
  const enrichTenant = (tenant) => enrichTenantWithStats(tenant, tenantStatsById[tenant?.id]);
  const drawerTenant = drawerTenantId ? enrichTenant(tenantList.find((tenant) => tenant.id === drawerTenantId)) : null;
  const drawerPipelines = drawerTenantId ? pipelinesByTenantId[drawerTenantId] || [] : [];
  const visibleTenants = (isAdmin
    ? tenantList.filter((tenant) => !tenant.parentId && !isSystemTenant(tenant))
    : tenantList.filter((tenant) => tenant.id === user.tenantId)
  ).map(enrichTenant);

  const handleCreate = async (parentId, data) => {
    try {
      await createTenant({ name: data.name, username: data.username, password: data.password, color: data.color });
      setNewCreds({ name: data.name, creds: { username: data.username, password: data.password } });
      if (parentId) setExpanded((previous) => new Set(previous).add(parentId));
      setShowAdd(false);
      setAddingSubFor(null);
      const res = await getTenants({ size: 100 });
      if (res?.content) { setApiTenants(res.content); setTenantsCache(res.content); }
      toast(`${parentId ? "Partenaire ERP" : "Tenant"} créé`, "success");
    } catch (error) {
      console.error("Failed to create tenant:", error);
      // Surface the backend reason (e.g. the password rule) instead of a generic message.
      toast(error?.message ? `Erreur lors de la création du tenant : ${error.message}` : "Erreur lors de la création du tenant", "error");
    }
  };

  const handleEdit = async (id, data) => {
    try {
      await updateTenant(id, { name: data.name, color: data.color, username: data.username, ...(data.password ? { password: data.password } : {}) });
      setEditingId(null);
      refresh();
      toast("Mis à jour", "success");
    } catch (error) {
      console.error("Failed to update tenant:", error);
      toast("Erreur lors de la mise à jour", "error");
    }
  };

  const handleDelete = async (id) => {
    try {
      await deleteTenant(id);
      setConfirmDel(null);
      refresh();
      toast("Supprimé", "warning");
    } catch (error) {
      console.error("Failed to delete tenant:", error);
      toast("Erreur lors de la suppression", "error");
    }
  };

  const handleChangeCredentials = async (id, data) => {
    try {
      await updateTenant(id, { username: data.username, password: data.password });
      setChangingCredsFor(null);
      toast("Credentials mis à jour", "success");
    } catch (error) {
      console.error("Failed to update credentials:", error);
      toast("Erreur lors de la mise à jour des credentials", "error");
    }
  };

  const fetchErpConnections = async (tenantId) => {
    try {
      const res = await getTenantConnections({ tenantId });
      const list = Array.isArray(res) ? res : res?.content || [];
      setErpConnections((previous) => ({ ...previous, [tenantId]: list.map(normalizeTenantConnection) }));
      await loadPipelinesForTenant(tenantId);
    } catch (error) {
      console.error("Failed to fetch ERP connections:", error);
    }
  };

  const handleToggleAutomation = async (tenantId, enabled) => {
    try {
      await updateTenant(tenantId, { automationEnabled: enabled });
      updateTenantStore(tenantId, { automationEnabled: enabled });
      toast("Automatisation " + (enabled ? "activée" : "désactivée"), "info");
    } catch {
      toast("Erreur", "error");
    }
  };

  const handleToggleErpConnection = async (tenantId, conn) => {
    try {
      await updateTenantConnection(conn.id, { active: !conn.active });
      setErpConnections((previous) => ({ ...previous, [tenantId]: (previous[tenantId] || []).map((item) => (item.id === conn.id ? { ...item, active: !conn.active } : item)) }));
      toast(conn.active ? "Désactivé" : "Activé", "info");
    } catch {
      toast("Erreur", "error");
    }
  };

  const handleSaveErpConfig = async (tenantId, connId, currentTemplates) => {
    const nextJson = JSON.stringify(currentTemplates);
    await updateTenantConnection(connId, { processedTemplatesJson: nextJson });
    setErpConnections((previous) => ({ ...previous, [tenantId]: (previous[tenantId] || []).map((item) => (item.id === connId ? { ...item, processedTemplatesJson: nextJson } : item)) }));
    toast("Configuration ERP sauvegardée", "success");
  };

  const handleDeleteErpConnection = async () => {
    if (!confirmErpDelete?.conn || deletingErpConnectionId) return;
    const { tenantId, conn } = confirmErpDelete;
    setDeletingErpConnectionId(conn.id);
    try {
      await deleteTenantConnection(conn.id);
      setErpConnections((previous) => ({ ...previous, [tenantId]: (previous[tenantId] || []).filter((item) => item.id !== conn.id) }));
      setConfigTemplates((previous) => {
        const next = { ...previous };
        delete next[conn.id];
        return next;
      });
      if (configErpConnId === conn.id) setConfigErpConnId(null);
      await Promise.all([
        loadPipelinesForTenant(tenantId).catch((error) => logError("tenants.reloadPipelinesAfterErpDelete", error)),
        loadTenantStats(tenantId).catch((error) => logError("tenants.reloadStatsAfterErpDelete", error)),
      ]);
      setConfirmErpDelete(null);
      toast("Connexion ERP supprimée", "warning");
    } catch (error) {
      toast(error.message || "Suppression impossible", "error");
    } finally {
      setDeletingErpConnectionId(null);
    }
  };

  return (
    <div className={`fade-up ${styles.page}`}>
      <PageHeader
        eyebrow="Administration"
        title={isAdmin ? "Gestion des tenants" : "Mes partenaires ERP"}
        subtitle={`${visibleTenants.length} tenant${visibleTenants.length > 1 ? "s" : ""} · administration hiérarchique`}
        actions={isAdmin && visibleTenants.length > 0 && (
          <button onClick={() => { setShowAdd(true); setEditingId(null); }} className="btn-primary">
            ＋ Nouveau tenant
          </button>
        )}
      />

      {showAdd && <TenantForm title="Créer un nouveau tenant" parentId={null} onSave={(data) => handleCreate(null, data)} onCancel={() => setShowAdd(false)} />}

      <TenantsList
        addErpFor={addErpFor}
        addingSubFor={addingSubFor}
        changingCredsFor={changingCredsFor}
        configErpConnId={configErpConnId}
        configTemplates={configTemplates}
        drawerTenantId={drawerTenantId}
        editingId={editingId}
        enrichTenant={enrichTenant}
        erpConnections={erpConnections}
        expanded={expanded}
        fetchErpConnections={fetchErpConnections}
        handleChangeCredentials={handleChangeCredentials}
        handleEdit={handleEdit}
        isAdmin={isAdmin}
        onSaveErpConfig={handleSaveErpConfig}
        onToggleAutomation={handleToggleAutomation}
        onToggleErpConnection={handleToggleErpConnection}
        pipelinesByTenantId={pipelinesByTenantId}
        refresh={refresh}
        setAddErpFor={setAddErpFor}
        setAddingSubFor={setAddingSubFor}
        setConfigErpConnId={setConfigErpConnId}
        setConfigTemplates={setConfigTemplates}
        setChangingCredsFor={setChangingCredsFor}
        setConfirmDel={setConfirmDel}
        setConfirmErpDelete={setConfirmErpDelete}
        setDrawerTenantId={setDrawerTenantId}
        setEditingId={setEditingId}
        setExpanded={setExpanded}
        setShowAdd={setShowAdd}
        tenantList={tenantList}
        toast={toast}
        visibleTenants={visibleTenants}
      />

      <TenantPipelineDrawer
        drawerPipelines={drawerPipelines}
        drawerTenant={drawerTenant}
        setDrawerTenantId={setDrawerTenantId}
        setMlPipeline={setMlPipeline}
      />

      {confirmDel && (
        <div className="modal-overlay">
          <button
            type="button"
            className="modal-bg"
            aria-label="Fermer"
            onClick={() => setConfirmDel(null)}
          />
          <div className={`modal-box scale-in ${styles.confirmBox}`}>
            <div className={styles.confirmBody}>
              <div className={styles.confirmTitle}>Supprimer ce tenant ?</div>
              <p className={styles.confirmText}>Cette action est irréversible.</p>
              <div className={styles.confirmActions}>
                <button onClick={() => setConfirmDel(null)} className="btn-ghost">Annuler</button>
                <button onClick={() => handleDelete(confirmDel)} className="btn-primary">Supprimer</button>
              </div>
            </div>
          </div>
        </div>
      )}

      {confirmErpDelete && (
        <div className="modal-overlay">
          <button
            type="button"
            className="modal-bg"
            aria-label="Fermer"
            onClick={() => !deletingErpConnectionId && setConfirmErpDelete(null)}
          />
          <div className={`modal-box scale-in ${styles.confirmBox}`}>
            <div className={styles.confirmBody}>
              <div className={styles.confirmTitle}>Supprimer cette connexion ERP ?</div>
              <p className={styles.confirmText}>
                Les pipelines et données importées pour cette liaison seront supprimés pour {confirmErpDelete.tenantName}.
              </p>
              <div className={styles.confirmActions}>
                <button onClick={() => setConfirmErpDelete(null)} disabled={!!deletingErpConnectionId} className="btn-ghost">Annuler</button>
                <button onClick={handleDeleteErpConnection} disabled={!!deletingErpConnectionId} className="btn-primary">
                  {deletingErpConnectionId ? "Suppression…" : "Supprimer"}
                </button>
              </div>
            </div>
          </div>
        </div>
      )}

      <Modal open={!!newCreds} onClose={() => setNewCreds(null)} size="440px" title={newCreds ? `Credentials — ${newCreds.name}` : ""}>
        {newCreds && <CredsMView creds={newCreds.creds} onClose={() => setNewCreds(null)} />}
      </Modal>

      <Modal
        open={!!mlPipeline}
        onClose={() => setMlPipeline(null)}
        size="1280px"
        title={mlPipeline ? `Analyse ML — ${mlPipeline.name}` : ""}
        subtitle="Vue analytics complète · Tendances · Anomalies · Séries · Radar · Scores · Insights IA"
        icon={(
          <div className={styles.mlIcon}>
            <Icon name="sparkle" size={18} color="#fff" />
          </div>
        )}
      >
        {mlPipeline && <MLContent pipeline={mlPipeline} />}
      </Modal>
    </div>
  );
}
