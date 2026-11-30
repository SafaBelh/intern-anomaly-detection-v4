import { useEffect, useState } from "react";
import { INTEGRATION_CATEGORIES } from "@/constants/integrationWizard";
import { useToast } from "@/contexts/toastContextValue";
import { createAdminConnector, deleteAdminConnector, duplicateConnector, getAdminConnectors, syncConnectorFamily, updateAdminConnector } from "@/features/integrations/api/IntegrationAdminApi";
import { ConnectorWizardModal } from "@/features/integrations/components/wizard/ConnectorWizardModal";
import { ERPReportModal } from "@/features/integrations/components/report/ERPReportModal";
import { AssistantBubble, AssistantMiniChat } from "@/features/integrations/components/assistant/IntegrationAssistant";
import { IntegrationDeleteConfirmModal } from "@/features/integrations/components/catalog/IntegrationDeleteConfirmModal";
import { IntegrationDuplicateDialog } from "@/features/integrations/components/catalog/IntegrationDuplicateDialog";
import { IntegrationsCatalog } from "@/features/integrations/components/catalog/IntegrationsCatalog";
import { normalizeConnectorFromApi, toConnectorApiPayload } from "@/features/integrations/api/connectorApi";
import { preparePipelineTemplates } from "@/features/integrations/utils/wizardHelpers";
import { selectTenants } from "@/features/tenants/model/tenantSelectors";
import { activateTenantConnection, getTenantConnections } from "@/features/tenants/api/tenantsApi";
import { useAppSelector } from "@/store/hooks";
import "./IntegrationsRuntime.css";

export function IntegrationsView() {
  const toast = useToast();
  const platformTenantIds = useAppSelector(selectTenants).map((tenant) => tenant.id).filter(Boolean);
  const [connectors, setConnectors] = useState([]);
  const [search, setSearch] = useState("");
  const [category, setCategory] = useState("all");
  const [modal, setModal] = useState(null);
  const [draft, setDraft] = useState(null);
  const [reportConnector, setReportConnector] = useState(null);
  const [duplicateTarget, setDuplicateTarget] = useState(null);
  const [dupForm, setDupForm] = useState({ name: "", jdbcUrl: "", jdbcUsername: "", jdbcPassword: "" });
  const [dupBusy, setDupBusy] = useState(false);
  const [miniOpen, setMiniOpen] = useState(false);
  const [assistantHasData, setAssistantHasData] = useState(false);
  const [deleteConnectorTarget, setDeleteConnectorTarget] = useState(null);
  const [deletingConnector, setDeletingConnector] = useState(false);
  const filtered = connectors.filter(connector => {
    if (category !== "all" && connector.category !== category) return false;
    if (search && !`${connector.name} ${connector.description}`.toLowerCase().includes(search.toLowerCase())) return false;
    return true;
  });
  const connected = connectors.filter(connector => connector.status === "connected");
  const familyCounts = connectors.reduce((acc, connector) => {
    if (connector.familyKey) acc[connector.familyKey] = (acc[connector.familyKey] || 0) + 1;
    return acc;
  }, {});

  useEffect(() => {
    getAdminConnectors({ size: 200 })
      .then(response => setConnectors((response?.content || []).map(normalizeConnectorFromApi)))
      .catch(error => toast(error.message || "Impossible de charger les connecteurs", "error"));
  }, [toast]);

  const connectorFromSaveResponse = (response) => response?.connector || response?.data || response?.item || response;

  const persistConnector = async connectorDraft => {
    const pipelines = preparePipelineTemplates(connectorDraft.pipelines || {}, connectorDraft.budgetTemplate?.axes);
    const saved = { ...connectorDraft, pipelines, pipelineTemplates: pipelines, pipelineTemplatesJson: JSON.stringify(pipelines) };
    const payload = toConnectorApiPayload(saved);
    const response = saved.id ? await updateAdminConnector(saved.id, payload) : await createAdminConnector(payload);
    const responseConnector = connectorFromSaveResponse(response) || {};
    const responseFields = Object.fromEntries(Object.entries(responseConnector).filter(([, value]) => value !== null && value !== undefined));
    const normalized = normalizeConnectorFromApi({ ...saved, ...responseFields, id: responseConnector.id || saved.id });
    if (!normalized.id) throw new Error("Sauvegarde effectuée, mais l'identifiant du connecteur est absent de la réponse serveur.");
    setConnectors(prev => {
      if (!saved.id) return [normalized, ...prev];
      return prev.map(connector => {
        if (connector.id === saved.id) return normalized;
        return connector;
      });
    });
    toast("Connecteur sauvegardé", "success");
    return normalized;
  };

  const handleSave = async connectorDraft => {
    try {
      await persistConnector(connectorDraft);
      setDraft(null);
      setModal(null);
    } catch (err) {
      toast(err.message || "Erreur lors de la sauvegarde du connecteur", "error");
    }
  };

  const handleDeleteConnector = async () => {
    const id = deleteConnectorTarget?.id;
    if (!id) return;
    setDeletingConnector(true);
    try {
      await deleteAdminConnector(id);
      setConnectors(prev => prev.filter(connector => connector.id !== id));
      setModal(null);
      setDeleteConnectorTarget(null);
      toast("Connecteur supprimé", "success");
    } catch (err) {
      toast(err.message || "Suppression impossible (connecteur lié à des tenants ?).", "error");
    } finally {
      setDeletingConnector(false);
    }
  };

  const handleDisconnect = id => setConnectors(prev => prev.map(connector => connector.id === id ? { ...connector, status: "available" } : connector));
  const handleSyncFamily = async (connector) => {
    try {
      const response = await syncConnectorFamily(connector.id);
      toast(`Config propagée vers ${response.updated} base(s) : ${(response.names || []).join(", ")}. Redéployez leurs tenants pour matérialiser.`, "success");
    } catch (error) {
      toast(error.message || "Synchronisation impossible", "error");
    }
  };
  const openDuplicate = (connector) => {
    setDuplicateTarget(connector);
    setDupForm({ name: `${connector.name} — nouvelle base`, jdbcUrl: "", jdbcUsername: "", jdbcPassword: "" });
  };
  const handleDuplicate = async () => {
    if (!duplicateTarget || !dupForm.name.trim() || !dupForm.jdbcUrl.trim() || dupBusy) return;
    setDupBusy(true);
    try {
      const created = await duplicateConnector(duplicateTarget.id, dupForm);
      setConnectors(prev => [normalizeConnectorFromApi(created), ...prev]);
      setDuplicateTarget(null);
      toast(`Connecteur « ${created.name} » créé — configuration et tenants copiés. Testez la connexion puis déployez.`, "success");
    } catch (error) {
      toast(error.message || "Duplication impossible", "error");
    } finally {
      setDupBusy(false);
    }
  };
  const handleAssistantAutofill = (data) => { setAssistantHasData(true); setModal(data); };
  const openConnectorForEdit = async (connector) => {
    const derivedTables = [...new Set([
      ...Object.values(connector.pipelineTemplates || {}).flatMap(pipeline => pipeline?.sourceTables || []),
      ...(connector.budgetSourceTables || []),
      ...(connector.budgetTemplate?.budgetSource?.table ? [connector.budgetTemplate.budgetSource.table] : []),
      ...(connector.schemaTables || []).map(table => table?.name).filter(Boolean),
    ])];
    const selectedTables = connector.selectedTables?.length ? connector.selectedTables : derivedTables;
    let tenants = [];
    try {
      const response = await getTenantConnections({ connectorId: connector.id });
      const list = Array.isArray(response) ? response : (response?.content || []);
      tenants = list.filter(connection => connection.externalId).map(connection => ({
        id: connection.externalId,
        label: connection.tenantExternalLabel || connection.externalId,
        active: connection.active === true,
        platformTenantId: connection.tenantId || null,
        platformTenantName: null,
        storageMode: "shared",
      }));
    } catch { /* empty fallback */ }
    setModal({ ...connector, selectedTables, tenants });
  };
  const handleSyncTemplates = async (integration) => {
    const saved = await persistConnector(integration);
    const connectorId = saved?.id || integration.id;
    const linkedTenants = await getTenantConnections({ connectorId });
    if (linkedTenants.length === 0) {
      toast("Aucun tenant actif lié à cet ERP.", "warning");
      return;
    }
    let accepted = 0;
    for (const connection of linkedTenants.filter(item => item.active !== false)) {
      await activateTenantConnection(connection.id);
      accepted += 1;
    }
    toast(`Mise à jour lancée : ${accepted} tenant(s). Les pipelines existants reçoivent la config/planification sans réimport complet.`, "success");
  };

  return (
    <>
      <IntegrationsCatalog
        categories={INTEGRATION_CATEGORIES}
        category={category}
        connected={connected}
        connectors={connectors}
        draft={draft}
        familyCounts={familyCounts}
        filtered={filtered}
        handleDisconnect={handleDisconnect}
        handleSyncFamily={handleSyncFamily}
        openConnectorForEdit={openConnectorForEdit}
        openDuplicate={openDuplicate}
        search={search}
        setCategory={setCategory}
        setModal={setModal}
        setReportConnector={setReportConnector}
        setSearch={setSearch}
      />

      {modal !== null && (
        <ConnectorWizardModal
          open={true}
          initialData={modal}
          onClose={(currentData) => {
            if (currentData && !currentData.id) setDraft(currentData);
            setModal(null);
          }}
          onSave={handleSave}
          onSyncTemplates={handleSyncTemplates}
          onPersist={persistConnector}
          onDelete={modal.id ? () => setDeleteConnectorTarget(modal) : null}
        />
      )}

      <IntegrationDeleteConfirmModal
        connector={deleteConnectorTarget}
        deleting={deletingConnector}
        onClose={() => setDeleteConnectorTarget(null)}
        onConfirm={handleDeleteConnector}
      />
      <IntegrationDuplicateDialog
        target={duplicateTarget}
        form={dupForm}
        busy={dupBusy}
        onChange={setDupForm}
        onClose={() => setDuplicateTarget(null)}
        onDuplicate={handleDuplicate}
      />

      {reportConnector && <ERPReportModal integration={reportConnector} onClose={() => setReportConnector(null)} />}
      <AssistantBubble onOpen={() => setMiniOpen(open => !open)} hasData={assistantHasData} />
      {miniOpen && <AssistantMiniChat onClose={() => setMiniOpen(false)} onAutofill={handleAssistantAutofill} knownPlatformTenantIds={platformTenantIds} />}
    </>
  );
}
