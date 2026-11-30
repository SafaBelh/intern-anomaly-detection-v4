import { CheckCircle2, Plug, Plus, Search } from "lucide-react";
import { PageHeader } from "@/shared/ui/PageHeader";
import { INTEGRATION_COLORS } from "@/features/integrations/utils/theme";
import { IntegrationCard } from "./IntegrationCard";
import { IntegrationFamilyCascade } from "./IntegrationFamilyCascade";
import styles from "@/features/integrations/pages/IntegrationsView.module.css";

export function IntegrationsCatalog({
  categories,
  category,
  connected,
  connectors,
  draft,
  familyCounts,
  filtered,
  handleDisconnect,
  handleSyncFamily,
  openConnectorForEdit,
  openDuplicate,
  search,
  setCategory,
  setModal,
  setReportConnector,
  setSearch,
}) {
  const groupIntoFamilies = (list) => {
    const byFamily = new Map();
    const standalone = [];
    for (const connector of list) {
      const inFamily = connector.familyKey && (familyCounts[connector.familyKey] || 0) > 1;
      if (!inFamily) { standalone.push(connector); continue; }
      if (!byFamily.has(connector.familyKey)) byFamily.set(connector.familyKey, []);
      byFamily.get(connector.familyKey).push(connector);
    }
    return { standalone, families: [...byFamily.entries()] };
  };

  const card = (connector) => (
    <IntegrationCard
      key={connector.id}
      integration={connector}
      isAdmin={true}
      onEdit={() => openConnectorForEdit(connector)}
      onReport={() => setReportConnector(connector)}
      onDisconnect={() => handleDisconnect(connector.id)}
      onDuplicate={connector.id ? () => openDuplicate(connector) : null}
      onSyncFamily={connector.id && connector.familyKey ? () => handleSyncFamily(connector) : null}
      familySize={connector.familyKey ? familyCounts[connector.familyKey] || 1 : 1}
    />
  );

  const disconnected = filtered.filter(connector => connector.status !== "connected");
  let catalogContent;
  if (category !== "all" || (search && filtered.length === 0)) {
    catalogContent = filtered.length > 0
      ? <div className={styles.integrationsGrid}>{filtered.map(card)}</div>
      : <div className={styles.emptyStateCompact}><Plug size={32} color={INTEGRATION_COLORS.g300} />Aucune intégration trouvée</div>;
  } else if (disconnected.length === 0) {
    catalogContent = !search && connected.length === 0 && (
      <div className={styles.emptyState}>
        <Plug size={34} color={INTEGRATION_COLORS.g300} />
        <div className={styles.emptyStateTitle}>Aucune intégration</div>
        <div>Aucun connecteur n'est configuré pour le moment.</div>
      </div>
    );
  } else {
    catalogContent = (
      <div className={styles.integrationsGrid}>
        {disconnected.map(connector => (
          <IntegrationCard key={connector.id} integration={connector} isAdmin={true} onEdit={() => openConnectorForEdit(connector)} onReport={() => setReportConnector(connector)} onDisconnect={() => handleDisconnect(connector.id)} />
        ))}
      </div>
    );
  }

  return (
    <div className={`root fade-up ${styles.pageRoot}`}>
      <PageHeader
        eyebrow="Connecteurs"
        title="Intégrations ERP"
        subtitle={`${connected.length} connectée${connected.length > 1 ? "s" : ""} · ${connectors.length} disponibles`}
        actions={(
          <>
            <div className={styles.searchWrap}>
              <Search size={13} className={styles.searchIcon} />
              <input value={search} onChange={event => setSearch(event.target.value)} className={`input ${styles.searchInput}`} placeholder="Rechercher…" />
            </div>
            <button onClick={() => setModal(draft || {})} className="btn btn-primary"><Plus size={13} /> {draft ? "Reprendre le brouillon" : "Nouveau connecteur"}</button>
          </>
        )}
      />

      <div className={styles.categoryFilterRow}>
        <div className={styles.categoryFilter}>
          {categories.map(categoryItem => {
            const count = connectors.filter(connector => categoryItem.id === "all" || connector.category === categoryItem.id).length;
            return (
              <button key={categoryItem.id} onClick={() => setCategory(categoryItem.id)} className={`${styles.categoryButton} ${category === categoryItem.id ? styles.categoryButtonActive : ""}`}>
                {categoryItem.label} <span className={styles.categoryCount}>({count})</span>
              </button>
            );
          })}
        </div>
        {connected.length > 0 && category === "all" && <div className={styles.connectedHeading}><CheckCircle2 size={11} /> Connectés ({connected.length})</div>}
      </div>

      {connected.length > 0 && category === "all" && (
        <div>
          {(() => {
            const visible = connected.filter(connector => !search || `${connector.name} ${connector.description}`.toLowerCase().includes(search.toLowerCase()));
            const { standalone, families } = groupIntoFamilies(visible);
            return (
              <>
                {standalone.length > 0 && <div className={styles.integrationsGrid}>{standalone.map(card)}</div>}
                {families.map(([familyKey, familyMembers]) => (
                  <IntegrationFamilyCascade
                    key={familyKey}
                    familyKey={familyKey}
                    members={familyMembers}
                    onEdit={openConnectorForEdit}
                    onReport={setReportConnector}
                    onDisconnect={handleDisconnect}
                    onDuplicate={openDuplicate}
                    onSyncFamily={handleSyncFamily}
                  />
                ))}
              </>
            );
          })()}
        </div>
      )}

      {catalogContent}
    </div>
  );
}
