import { Building2 } from "lucide-react";
import { COLORS } from "@/constants/colors";
import { ErpConnectInline, ErpConnectionForm } from "@/features/tenants/components/TenantErpConnection";
import { TenantForm } from "@/features/tenants/components/TenantForm";
import { ChangeCredentialsForm, CredsPanel } from "@/features/tenants/components/TenantCredentialsPanel";
import { TenantSourceDbForm } from "@/features/tenants/components/TenantSourceDbForm";
import { Icon } from "@/shared/ui/Icon";
import { identityColorStyle } from "@/utils/stableColors";
import styles from "./TenantsView.module.css";

const SYNC_TEMPLATES = ["facture", "commande", "budget"];

function parseProcessedTemplates(raw) {
  try {
    return JSON.parse(raw || "[]");
  } catch {
    return [];
  }
}

function TenantErpConnectionCard({
  configErpConnId,
  configTemplates,
  conn,
  fetchErpConnections,
  onSaveErpConfig,
  onToggleErpConnection,
  setConfigErpConnId,
  setConfigTemplates,
  setConfirmErpDelete,
  tenant,
  toast,
}) {
  const templates = parseProcessedTemplates(conn.processedTemplatesJson);
  const currentTemplates = configTemplates[conn.id] || templates;
  const isConfigOpen = configErpConnId === conn.id;

  const toggleConfig = () => {
    setConfigErpConnId(isConfigOpen ? null : conn.id);
    setConfigTemplates((previous) => ({ ...previous, [conn.id]: previous[conn.id] || templates }));
  };

  const toggleTemplate = (template) => {
    const nextTemplates = currentTemplates.includes(template)
      ? currentTemplates.filter((item) => item !== template)
      : [...currentTemplates, template];
    setConfigTemplates((previous) => ({ ...previous, [conn.id]: nextTemplates }));
  };

  return (
    <div className={`${styles.connectionCard} ${conn.active ? styles.connectionActive : ""}`}>
      <div className={styles.connectionRow}>
        <div className={styles.connectionLogo} style={identityColorStyle(conn.connectorColor || conn.color, conn.connectorId, conn.connectorName)}>{conn.connectorLogo || conn.logo || conn.connectorName?.[0] || "?"}</div>
        <div className={styles.connectionInfo}>
          <div className={styles.connectionName}>{conn.connectorName || "ERP"}</div>
          <div className={styles.connectionMeta}>{conn.connectorType} · ID: {conn.externalId} · {templates.length ? templates.join(", ") : "Aucun template sync"}</div>
        </div>
        <button type="button" onClick={toggleConfig} className={`btn-ghost ${styles.smallGhost}`}>
          Configurer
        </button>
        <label className={styles.switch}>
          <span className="sr-only">Activer la connexion ERP {conn.connectorName || "ERP"}</span>
          <input type="checkbox" checked={conn.active !== false} onChange={() => onToggleErpConnection(tenant.id, conn)} className={styles.switchInput} />
          <span className={styles.switchTrack}>
            <span className={styles.switchThumb} />
          </span>
        </label>
        <button type="button" onClick={() => setConfirmErpDelete({ tenantId: tenant.id, tenantName: tenant.name, conn })} className={`btn-icon ${styles.tinyIconButton}`}>
          <Icon name="x" size={11} color={COLORS.grey400} />
        </button>
      </div>
      {isConfigOpen && (
        <div className={styles.configPanel}>
          <div className={styles.configTitle}>Configuration de synchronisation</div>
          <div className={styles.templateChips}>
            {SYNC_TEMPLATES.map((template) => {
              const checked = currentTemplates.includes(template);
              return (
                <button key={template} type="button" onClick={() => toggleTemplate(template)} className={`${styles.templateChip} ${checked ? styles.templateChipActive : ""}`}>
                  {template}
                </button>
              );
            })}
          </div>
          <div className={styles.configActions}>
            <button type="button" className={`btn-ghost ${styles.configButton}`} onClick={() => fetchErpConnections(tenant.id)}>
              Synchroniser
            </button>
            <button type="button" className={`btn-primary ${styles.configButtonPrimary}`} onClick={() => onSaveErpConfig(tenant.id, conn.id, currentTemplates)}>
              Sauvegarder
            </button>
          </div>
          <TenantSourceDbForm connectionId={conn.id} toast={toast} />
        </div>
      )}
    </div>
  );
}

function connectionLabel(childrenCount, erpConnCount) {
  if (erpConnCount > 0) {
    return `${erpConnCount} connexion ERP${erpConnCount > 1 ? "s" : ""}`;
  }
  return `${childrenCount} partenaire ERP${childrenCount > 1 ? "s" : ""}`;
}

function toggleTenantExpansion(setExpanded, fetchErpConnections, tenantId) {
  setExpanded((previous) => {
    const next = new Set(previous);
    if (next.has(tenantId)) {
      next.delete(tenantId);
    } else {
      next.add(tenantId);
      fetchErpConnections(tenantId);
    }
    return next;
  });
}

function EmptyTenantList({ isAdmin, setEditingId, setShowAdd }) {
  return (
    <div className={styles.emptyState}>
      <div className={styles.emptyIcon}>
        <Building2 size={34} color={COLORS.red} strokeWidth={1.8} />
      </div>
      <div className={styles.emptyTitle}>Aucun partenaire ERP</div>
      <div className={styles.emptyText}>Vous n'avez pas encore créé de partenaire ERP.</div>
      {isAdmin && (
        <button onClick={() => { setShowAdd(true); setEditingId(null); }} className="btn-primary">
          ＋ Nouveau tenant
        </button>
      )}
    </div>
  );
}

function TenantStats({ pipelineCount, tenant }) {
  return (
    <div className={styles.statsGrid}>
      {[
        [(tenant.invoiceCount || 0).toLocaleString("fr-FR"), "Factures", styles.statNeutral],
        [tenant.anomalyCount || 0, "Anomalies", styles.statDanger],
        [pipelineCount, "Pipelines", styles.statInfo],
      ].map(([value, label, toneClass]) => (
        <div key={label}>
          <div className={`${styles.statValue} ${toneClass}`}>{value}</div>
          <div className={styles.statLabel}>{label}</div>
        </div>
      ))}
    </div>
  );
}

function TenantHeader({
  childTenants,
  drawerTenantId,
  fetchErpConnections,
  isAdmin,
  isExpand,
  pipes,
  setConfirmDel,
  setDrawerTenantId,
  setEditingId,
  setExpanded,
  tenant,
}) {
  const erpConnCount = new Set(pipes.map((pipeline) => pipeline.connectorId).filter(Boolean)).size;
  const label = connectionLabel(childTenants.length, erpConnCount);
  const drawerOpen = drawerTenantId === tenant.id;

  return (
    <div className={styles.tenantHeader}>
      <button onClick={() => toggleTenantExpansion(setExpanded, fetchErpConnections, tenant.id)} className="btn-icon">
        <Icon name={isExpand ? "chevronDown" : "chevronRight"} size={14} color={COLORS.grey500} />
      </button>
      <button onClick={() => setDrawerTenantId(drawerOpen ? null : tenant.id)} className={styles.tenantTrigger}>
        <div className={`${styles.tenantLogo} ${drawerOpen ? styles.tenantLogoActive : ""}`} style={identityColorStyle(tenant.color, tenant.id, tenant.name)}>
          {tenant.logo}
        </div>
        <div className={styles.tenantInfo}>
          <div className={`${styles.tenantName} ${drawerOpen ? styles.tenantNameActive : ""}`}>
            {tenant.name}
          </div>
          <div className={styles.tenantMeta}>
            {tenant.plan} · {label} · <span className={styles.infoText}>voir pipelines</span>
          </div>
        </div>
      </button>
      <TenantStats tenant={tenant} pipelineCount={pipes.length} />
      {isAdmin && (
        <div className={styles.iconActions}>
          <button onClick={() => setEditingId(tenant.id)} className="btn-icon">
            <Icon name="edit" size={14} color={COLORS.grey500} />
          </button>
          <button onClick={() => setConfirmDel(tenant.id)} className="btn-icon">
            <Icon name="trash" size={14} color={COLORS.red} />
          </button>
        </div>
      )}
    </div>
  );
}

function TenantCredentialsSection({ changingCredsFor, handleChangeCredentials, setChangingCredsFor, tenant }) {
  return (
    <>
      <CredsPanel tenantId={tenant.id} username={tenant.username} onChangeCreds={() => setChangingCredsFor(tenant.id)} />
      {changingCredsFor === tenant.id && (
        <ChangeCredentialsForm
          tenantId={tenant.id}
          tenantName={tenant.name}
          onSave={(data) => handleChangeCredentials(tenant.id, data)}
          onCancel={() => setChangingCredsFor(null)}
        />
      )}
    </>
  );
}

function TenantAutomationBlock({ onToggleAutomation, tenant }) {
  return (
    <div className={styles.automationBlock}>
      <div className={styles.sectionHeader}>
        <span className={styles.sectionTitle}>Automatisation des pipelines</span>
        <label className={`${styles.switch} ${styles.switchLarge}`}>
          <span className="sr-only">Activer l'automatisation des pipelines pour {tenant.name}</span>
          <input
            type="checkbox"
            checked={tenant.automationEnabled !== false}
            onChange={(event) => onToggleAutomation(tenant.id, event.target.checked)}
            className={styles.switchInput}
          />
          <span className={styles.switchTrack}>
            <span className={styles.switchThumb} />
          </span>
        </label>
      </div>
      <p className={styles.helperText}>
        Si activé, les pipelines seront créés et configurés automatiquement à partir du schéma ERP déclaré.
      </p>
    </div>
  );
}

function TenantErpConnectionsSection({
  addErpFor,
  configErpConnId,
  configTemplates,
  erpConnections,
  fetchErpConnections,
  onSaveErpConfig,
  onToggleErpConnection,
  setAddErpFor,
  setConfigErpConnId,
  setConfigTemplates,
  setConfirmErpDelete,
  tenant,
  toast,
}) {
  const connections = erpConnections[tenant.id] || [];
  const addingErp = addErpFor === tenant.id;

  return (
    <div>
      <div className={styles.sectionHeaderSpaced}>
        <span className={styles.sectionTitle}>Connexions ERP ({connections.length})</span>
      </div>
      <div className={styles.connectionList}>
        {connections.map((conn) => (
          <TenantErpConnectionCard
            key={conn.id}
            configErpConnId={configErpConnId}
            configTemplates={configTemplates}
            conn={conn}
            fetchErpConnections={fetchErpConnections}
            onSaveErpConfig={onSaveErpConfig}
            onToggleErpConnection={onToggleErpConnection}
            setConfigErpConnId={setConfigErpConnId}
            setConfigTemplates={setConfigTemplates}
            setConfirmErpDelete={setConfirmErpDelete}
            tenant={tenant}
            toast={toast}
          />
        ))}
      </div>
      <button onClick={() => setAddErpFor(addingErp ? null : tenant.id)} className={`btn-ghost ${styles.addErpButton} ${addingErp ? styles.addErpButtonActive : ""}`}>
        <span className={styles.addErpIcon}>{addingErp ? "−" : "+"}</span>
        {addingErp ? "Fermer" : "Lier un ERP"}
      </button>
      {addingErp && (
        <div className={`fade-in ${styles.addErpPanel}`}>
          <ErpConnectInline
            tenantId={tenant.id}
            existingConnections={connections}
            onCancel={() => setAddErpFor(null)}
            onDone={() => {
              fetchErpConnections(tenant.id);
              setAddErpFor(null);
            }}
            toast={toast}
          />
        </div>
      )}
    </div>
  );
}

function SubTenantRow({ handleEdit, pipelinesByTenantId, setConfirmDel, setEditingId, sub, editingId }) {
  if (editingId === sub.id) {
    return <TenantForm title={`Modifier ${sub.name}`} initial={sub} onSave={(data) => handleEdit(sub.id, data)} onCancel={() => setEditingId(null)} />;
  }

  return (
    <div className={`group ${styles.subRow}`}>
      <div className={styles.subLogoWrap} style={identityColorStyle(sub.color, sub.id, sub.name)}>
        <div className={styles.subLogoDot} />
      </div>
      <div className={styles.subInfo}>
        <div className={styles.subName}>{sub.name}</div>
        <div className={styles.subPlan}>{sub.plan}</div>
      </div>
      <div className={styles.subStats}>
        <span className={styles.subStat}>
          <Icon name="fileText" size={11} color={COLORS.grey400} />
          {sub.invoiceCount || 0}
        </span>
        <span className={`${styles.subStat} ${styles.warningText}`}>
          <Icon name="triangle" size={11} color={COLORS.warning} />
          {sub.anomalyCount || 0}
        </span>
        <span className={styles.subStat}>
          <Icon name="pipelines" size={11} color={COLORS.grey400} />
          {(pipelinesByTenantId[sub.id] || []).length}
        </span>
      </div>
      <div className={styles.subActions}>
        <button onClick={() => setEditingId(sub.id)} className="btn-icon">
          <Icon name="edit" size={13} color={COLORS.grey500} />
        </button>
        <button onClick={() => setConfirmDel(sub.id)} className="btn-icon">
          <Icon name="trash" size={13} color={COLORS.red} />
        </button>
      </div>
    </div>
  );
}

function TenantChildrenSection({
  addingSubFor,
  childTenants,
  editingId,
  handleEdit,
  pipelinesByTenantId,
  refresh,
  setAddingSubFor,
  setConfirmDel,
  setEditingId,
  tenant,
}) {
  return (
    <div>
      <div className={styles.sectionHeaderSpaced}>
        <span className={styles.sectionTitle}>Partenaires ERP ({childTenants.length})</span>
        <button onClick={() => setAddingSubFor(tenant.id)} className={`btn-ghost ${styles.addSubButton}`}>
          ＋ Ajouter
        </button>
      </div>
      {addingSubFor === tenant.id && (
        <div className={styles.addSubPanel}>
          <ErpConnectionForm tenantId={tenant.id} onCancel={() => setAddingSubFor(null)} onDone={() => { setAddingSubFor(null); refresh(); }} />
        </div>
      )}
      <div className={styles.subList}>
        {childTenants.map((sub) => (
          <div key={sub.id}>
            <SubTenantRow
              editingId={editingId}
              handleEdit={handleEdit}
              pipelinesByTenantId={pipelinesByTenantId}
              setConfirmDel={setConfirmDel}
              setEditingId={setEditingId}
              sub={sub}
            />
          </div>
        ))}
        {childTenants.length === 0 && <div className={styles.emptySubList}>Aucun partenaire ERP</div>}
      </div>
    </div>
  );
}

function TenantExpandedPanel({
  addErpFor,
  addingSubFor,
  changingCredsFor,
  childTenants,
  configErpConnId,
  configTemplates,
  editingId,
  erpConnections,
  fetchErpConnections,
  handleChangeCredentials,
  handleEdit,
  onSaveErpConfig,
  onToggleAutomation,
  onToggleErpConnection,
  pipelinesByTenantId,
  refresh,
  setAddErpFor,
  setAddingSubFor,
  setConfigErpConnId,
  setConfigTemplates,
  setChangingCredsFor,
  setConfirmDel,
  setConfirmErpDelete,
  setEditingId,
  tenant,
  toast,
}) {
  return (
    <div className={styles.expandedPanel}>
      <TenantCredentialsSection changingCredsFor={changingCredsFor} handleChangeCredentials={handleChangeCredentials} setChangingCredsFor={setChangingCredsFor} tenant={tenant} />
      <TenantAutomationBlock onToggleAutomation={onToggleAutomation} tenant={tenant} />
      <TenantErpConnectionsSection
        addErpFor={addErpFor}
        configErpConnId={configErpConnId}
        configTemplates={configTemplates}
        erpConnections={erpConnections}
        fetchErpConnections={fetchErpConnections}
        onSaveErpConfig={onSaveErpConfig}
        onToggleErpConnection={onToggleErpConnection}
        setAddErpFor={setAddErpFor}
        setConfigErpConnId={setConfigErpConnId}
        setConfigTemplates={setConfigTemplates}
        setConfirmErpDelete={setConfirmErpDelete}
        tenant={tenant}
        toast={toast}
      />
      <TenantChildrenSection
        addingSubFor={addingSubFor}
        childTenants={childTenants}
        editingId={editingId}
        handleEdit={handleEdit}
        pipelinesByTenantId={pipelinesByTenantId}
        refresh={refresh}
        setAddingSubFor={setAddingSubFor}
        setConfirmDel={setConfirmDel}
        setEditingId={setEditingId}
        tenant={tenant}
      />
    </div>
  );
}

function TenantCard({
  addErpFor,
  addingSubFor,
  changingCredsFor,
  childTenants,
  configErpConnId,
  configTemplates,
  drawerTenantId,
  editingId,
  erpConnections,
  expanded,
  fetchErpConnections,
  handleChangeCredentials,
  handleEdit,
  isAdmin,
  onSaveErpConfig,
  onToggleAutomation,
  onToggleErpConnection,
  pipes,
  pipelinesByTenantId,
  refresh,
  setAddErpFor,
  setAddingSubFor,
  setConfigErpConnId,
  setConfigTemplates,
  setChangingCredsFor,
  setConfirmDel,
  setConfirmErpDelete,
  setDrawerTenantId,
  setEditingId,
  setExpanded,
  tenant,
  toast,
}) {
  const isExpand = expanded.has(tenant.id);

  return (
    <div className={`glass-card ${styles.tenantCard}`}>
      {editingId === tenant.id ? (
        <TenantForm
          title={`Modifier ${tenant.name}`}
          initial={tenant}
          onSave={(data) => handleEdit(tenant.id, data)}
          onCancel={() => setEditingId(null)}
        />
      ) : (
        <>
          <TenantHeader
            childTenants={childTenants}
            drawerTenantId={drawerTenantId}
            fetchErpConnections={fetchErpConnections}
            isAdmin={isAdmin}
            isExpand={isExpand}
            pipes={pipes}
            setConfirmDel={setConfirmDel}
            setDrawerTenantId={setDrawerTenantId}
            setEditingId={setEditingId}
            setExpanded={setExpanded}
            tenant={tenant}
          />

          {isExpand && (
            <TenantExpandedPanel
              addErpFor={addErpFor}
              addingSubFor={addingSubFor}
              changingCredsFor={changingCredsFor}
              childTenants={childTenants}
              configErpConnId={configErpConnId}
              configTemplates={configTemplates}
              editingId={editingId}
              erpConnections={erpConnections}
              fetchErpConnections={fetchErpConnections}
              handleChangeCredentials={handleChangeCredentials}
              handleEdit={handleEdit}
              onSaveErpConfig={onSaveErpConfig}
              onToggleAutomation={onToggleAutomation}
              onToggleErpConnection={onToggleErpConnection}
              pipelinesByTenantId={pipelinesByTenantId}
              refresh={refresh}
              setAddErpFor={setAddErpFor}
              setAddingSubFor={setAddingSubFor}
              setConfigErpConnId={setConfigErpConnId}
              setConfigTemplates={setConfigTemplates}
              setChangingCredsFor={setChangingCredsFor}
              setConfirmDel={setConfirmDel}
              setConfirmErpDelete={setConfirmErpDelete}
              setEditingId={setEditingId}
              tenant={tenant}
              toast={toast}
            />
          )}
        </>
      )}
    </div>
  );
}

export function TenantsList({
  addErpFor,
  addingSubFor,
  changingCredsFor,
  configErpConnId,
  configTemplates,
  drawerTenantId,
  editingId,
  enrichTenant,
  erpConnections,
  expanded,
  fetchErpConnections,
  handleChangeCredentials,
  handleEdit,
  isAdmin,
  onSaveErpConfig,
  onToggleAutomation,
  onToggleErpConnection,
  pipelinesByTenantId,
  refresh,
  setAddErpFor,
  setAddingSubFor,
  setConfigErpConnId,
  setConfigTemplates,
  setChangingCredsFor,
  setConfirmDel,
  setConfirmErpDelete,
  setDrawerTenantId,
  setEditingId,
  setExpanded,
  setShowAdd,
  tenantList,
  toast,
  visibleTenants,
}) {
  return (
    <div className={styles.tenantList}>
      {visibleTenants.length === 0 && <EmptyTenantList isAdmin={isAdmin} setEditingId={setEditingId} setShowAdd={setShowAdd} />}

      {visibleTenants.map((tenant) => {
        const childTenants = tenantList.filter((item) => item.parentId === tenant.id).map(enrichTenant);
        const pipes = pipelinesByTenantId[tenant.id] || [];
        return (
          <TenantCard
            key={tenant.id}
            addErpFor={addErpFor}
            addingSubFor={addingSubFor}
            changingCredsFor={changingCredsFor}
            childTenants={childTenants}
            configErpConnId={configErpConnId}
            configTemplates={configTemplates}
            drawerTenantId={drawerTenantId}
            editingId={editingId}
            erpConnections={erpConnections}
            expanded={expanded}
            fetchErpConnections={fetchErpConnections}
            handleChangeCredentials={handleChangeCredentials}
            handleEdit={handleEdit}
            isAdmin={isAdmin}
            onSaveErpConfig={onSaveErpConfig}
            onToggleAutomation={onToggleAutomation}
            onToggleErpConnection={onToggleErpConnection}
            pipes={pipes}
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
            tenant={tenant}
            toast={toast}
          />
        );
      })}
    </div>
  );
}
