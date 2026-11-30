import { useEffect, useMemo, useState } from "react";
import { GitBranchPlus, Upload } from "lucide-react";
import { EmptyState } from "@/shared/ui/EmptyState";
import { Icon } from "@/shared/ui/Icon";
import { Modal } from "@/shared/ui/Modal";
import { PageHeader } from "@/shared/ui/PageHeader";
import { COLORS } from "@/constants/colors";
import { useToast } from "@/contexts/toastContextValue";
import { useSession } from "@/features/auth/model/useSession";
import {
  selectPipelinesByTenantId,
  selectPipelinesForTenant,
} from "@/features/pipelines/model/pipelineSelectors";
import { selectTenants } from "@/features/tenants/model/tenantSelectors";
import { useAppSelector } from "@/store/hooks";
import { loadPipelinesForTenant, loadTenants } from "@/shared/model/dataLoaders";
import { addAuditEntry } from "@/features/audit/model/auditActions";
import { deletePipeline } from "@/features/pipelines/api/pipelinesApi";
import { MLContent } from "@/features/pipelines/components/ml/MLContent";
import { PipelineCard } from "@/features/pipelines/components/card/PipelineCard";
import { PipelineConfigForm } from "@/features/pipelines/components/config/PipelineConfigForm";
import { PipelineImportAssistant } from "@/features/pipelines/components/config/PipelineImportAssistant";
import { PipelineRunReportDrawer } from "@/features/pipelines/components/runReport/PipelineRunReportDrawer";
import { logError } from "@/shared/utils/logError";
import styles from "./PipelinesView.module.css";

// Hierarchy for the pipelines list:
//  - tenant space (or admin viewing one tenant): one group per ERP connector,
//    plus a "Standalone" group for pipelines with no connector.
//  - admin / all tenants: group by tenant, then by connector within each tenant.
// Connector groups come first; standalone last. Ordering is stable + alphabetical.
function groupPipelines(pipelines, adminAllTenants, tenantNameOf) {
  const groups = new Map();
  for (const p of pipelines) {
    const standalone = !p.connectorId;
    const connectorLabel = standalone ? "Pipelines standalone" : p.connector || "Connecteur ERP";
    const key = adminAllTenants
      ? `${p.tenantId || "?"}__${p.connectorId || "standalone"}`
      : p.connectorId || "standalone";
    if (!groups.has(key)) {
      groups.set(key, {
        key,
        label: connectorLabel,
        tenantLabel: adminAllTenants ? tenantNameOf(p.tenantId) : null,
        standalone,
        pipelines: [],
      });
    }
    groups.get(key).pipelines.push(p);
  }
  return Array.from(groups.values()).sort((a, b) => {
    if (adminAllTenants) {
      const t = (a.tenantLabel || "").localeCompare(b.tenantLabel || "");
      if (t !== 0) return t;
    }
    if (a.standalone !== b.standalone) return a.standalone ? 1 : -1;
    return a.label.localeCompare(b.label);
  });
}

function visiblePipelinesFor({ adminTenantFilter, allTenants, isEngineAdmin, pipelinesByTenantId, tenant, tenantPipelines }) {
  if (tenant) return tenantPipelines;
  if (isEngineAdmin && adminTenantFilter) return pipelinesByTenantId[adminTenantFilter] || [];
  if (isEngineAdmin) return allTenants.flatMap((t) => pipelinesByTenantId[t.id] || []);
  return [];
}

function tenantLabelForHeader({ adminTenantFilter, allTenants, tenant }) {
  if (tenant?.name) return tenant.name;
  if (!adminTenantFilter) return "Tous les tenants";
  return allTenants.find((t) => t.id === adminTenantFilter)?.name || adminTenantFilter;
}

export function PipelinesView() {
  const toast = useToast();
  const { tenant, isEngineAdmin } = useSession();
  const [mlPipeline, setMlPipeline] = useState(null);
  const [configPipeline, setConfigPipeline] = useState(null);
  const [auditPipeline, setAuditPipeline] = useState(null);
  const [showCreate, setShowCreate] = useState(false);
  const [deleteTarget, setDeleteTarget] = useState(null);
  const [deletingPipelineId, setDeletingPipelineId] = useState(null);
  const [adminTenantFilter, setAdminTenantFilter] = useState("");
  const [importOpen, setImportOpen] = useState(false);
  const [importedConfig, setImportedConfig] = useState(null);
  const [deepConfigPipeline, setDeepConfigPipeline] = useState(null);

  const deletePipelineNow = async () => {
    if (!deleteTarget || deletingPipelineId) return;
    const tenantId = deleteTarget.tenantId || tenant?.id || adminTenantFilter;
    if (!tenantId) {
      toast("Sélectionnez un tenant avant de supprimer ce pipeline", "error");
      return;
    }
    setDeletingPipelineId(deleteTarget.id);
    try {
      await deletePipeline(deleteTarget.id, { adminTenantId: tenantId });
      await loadPipelinesForTenant(tenantId).catch((error) =>
        logError("pipelines.reloadAfterDelete", error),
      );
      toast(`Pipeline "${deleteTarget.name}" supprimé`, "warning");
      setDeleteTarget(null);
    } catch (err) {
      toast(err.message || "Suppression du pipeline impossible", "error");
    } finally {
      setDeletingPipelineId(null);
    }
  };

  const tenants = useAppSelector(selectTenants);
  const pipelinesByTenantId = useAppSelector(selectPipelinesByTenantId);
  const tenantPipelines = useAppSelector((state) => selectPipelinesForTenant(state, tenant?.id));
  const allTenants = useMemo(() => {
    if (!isEngineAdmin) return [];
    return tenants;
  }, [isEngineAdmin, tenants]);
  const allTenantsKey = allTenants.map((t) => t.id).join(",");
  const createTenantId = tenant?.id || adminTenantFilter || null;
  const openCreateModal = () => {
    if (!createTenantId) {
      toast("Sélectionnez un tenant avant de créer un pipeline standalone", "info");
      return;
    }
    setShowCreate(true);
  };
  const openImportModal = () => {
    if (!createTenantId) {
      toast("Sélectionnez un tenant avant d'importer un pipeline", "info");
      return;
    }
    setImportOpen(true);
  };
  // Import assistant validated a preset → open the create form pre-filled with it.
  const onImportedAutofill = (config) => {
    setImportedConfig(config);
    setImportOpen(false);
    setShowCreate(true);
  };
  const closeCreateModal = () => {
    setShowCreate(false);
    setImportedConfig(null);
  };

  useEffect(() => {
    if (isEngineAdmin) loadTenants().catch((error) => logError("pipelines.loadTenants", error));
  }, [isEngineAdmin]);

  useEffect(() => {
    if (tenant?.id) {
      loadPipelinesForTenant(tenant.id).catch((error) =>
        logError("pipelines.loadTenantPipelines", error),
      );
      return;
    }
    if (isEngineAdmin && adminTenantFilter) {
      loadPipelinesForTenant(adminTenantFilter).catch((error) =>
        logError("pipelines.loadAdminTenantPipelines", error),
      );
      return;
    }
    if (isEngineAdmin && allTenantsKey) {
      Promise.all(allTenantsKey.split(",").map((id) => loadPipelinesForTenant(id))).catch((error) =>
        logError("pipelines.loadAllTenantPipelines", error),
      );
    }
  }, [tenant?.id, isEngineAdmin, adminTenantFilter, allTenantsKey]);

  if (!tenant && !isEngineAdmin) return null;
  const pipelines = visiblePipelinesFor({ adminTenantFilter, allTenants, isEngineAdmin, pipelinesByTenantId, tenant, tenantPipelines });
  const actifs = pipelines.filter((p) => p.status === "actif").length;
  // Admin viewing every tenant → two-level (tenant → connector); otherwise one
  // level (connector + standalone) within the single tenant context.
  const adminAllTenants = !tenant && isEngineAdmin && !adminTenantFilter;
  const pipelineGroups = groupPipelines(
    pipelines,
    adminAllTenants,
    (id) => allTenants.find((t) => t.id === id)?.name || "Tenant",
  );

  return (
    <div className={`fade-up ${styles.page}`}>
      <PageHeader
        eyebrow="Automation"
        title="Pipelines"
        subtitle={
          <>
            {pipelines.length} pipeline{pipelines.length > 1 ? "s" : ""} · {actifs} actif
            {actifs > 1 ? "s" : ""} ·{" "}
            <strong className={styles.tenantName}>
              {tenantLabelForHeader({ adminTenantFilter, allTenants, tenant })}
            </strong>
          </>
        }
        actions={
          <>
            {!tenant && isEngineAdmin && allTenants.length > 0 && (
              <select
                value={adminTenantFilter}
                onChange={(e) => setAdminTenantFilter(e.target.value)}
                className={styles.tenantSelect}
              >
                <option value="">Tous les tenants</option>
                {allTenants.map((t) => (
                  <option key={t.id} value={t.id}>
                    {t.name}
                  </option>
                ))}
              </select>
            )}
            <button onClick={openImportModal} className="btn-ghost">
              <Upload size={14} /> Importer un JSON
            </button>
            {pipelines.length > 0 && (
              <button onClick={openCreateModal} className="btn-primary">
                <span className={styles.createIcon}>+</span> Nouveau pipeline
              </button>
            )}
          </>
        }
      />
      <div className={styles.pipelineList}>
        {pipelines.length === 0 && (
          <div className={styles.emptyStateWrap}>
            <EmptyState
              icon={<GitBranchPlus size={32} color={COLORS.red} strokeWidth={1.8} />}
              title="Aucun pipeline configuré"
              subtitle="Créez votre premier pipeline pour commencer à analyser vos factures et détecter des anomalies automatiquement."
              cta="Créer votre premier pipeline →"
              onCta={openCreateModal}
            />
          </div>
        )}
        {pipelineGroups.map((group) => (
          <div key={group.key} className={styles.groupBlock}>
            <div className={styles.groupHeader}>
              {group.tenantLabel && (
                <span className={styles.groupTenantChip}>{group.tenantLabel}</span>
              )}
              <span className={styles.groupTitle}>{group.label}</span>
              <span className={styles.groupCount}>{group.pipelines.length}</span>
            </div>
            <div className={styles.pipelineGrid}>
              {group.pipelines.map((p) => (
                <PipelineCard
                  key={p.id}
                  pipeline={p}
                  toast={toast}
                  setAuditPipeline={setAuditPipeline}
                  setMlPipeline={setMlPipeline}
                  setConfigPipeline={setConfigPipeline}
                  setDeepConfigPipeline={setDeepConfigPipeline}
                />
              ))}
            </div>
          </div>
        ))}
      </div>

      <Modal
        open={!!mlPipeline}
        onClose={() => setMlPipeline(null)}
        size="1280px"
        title={mlPipeline ? `Analyse ML — ${mlPipeline.name}` : ""}
        subtitle="Vue analytics complète · Tendances · Anomalies · Séries · Radar · Scores · Insights IA"
        icon={
          <div className={`${styles.modalIcon} ${styles.mlModalIcon}`}>
            <Icon name="sparkle" size={18} color="#fff" />
          </div>
        }
      >
        {mlPipeline && <MLContent pipeline={mlPipeline} />}
      </Modal>

      <PipelineRunReportDrawer
        open={!!auditPipeline}
        pipeline={auditPipeline}
        tenantName={
          auditPipeline
            ? allTenants.find((t) => t.id === auditPipeline.tenantId)?.name || tenant?.name
            : ""
        }
        onClose={() => setAuditPipeline(null)}
      />

      <Modal
        open={!!deleteTarget}
        onClose={() => !deletingPipelineId && setDeleteTarget(null)}
        size="440px"
        title="Supprimer ce pipeline ?"
        subtitle={deleteTarget ? deleteTarget.name : ""}
        icon={
          <div className={`${styles.modalIcon} ${styles.deleteModalIcon}`}>
            <Icon name="trash" size={18} color={COLORS.red} />
          </div>
        }
      >
        <div className={styles.confirmBody}>
          <p className={styles.confirmText}>
            Cette action supprime le pipeline, ses documents importés, séries, runs, anomalies et alertes associées.
          </p>
          <div className={styles.confirmActions}>
            <button className="btn-ghost" onClick={() => setDeleteTarget(null)} disabled={!!deletingPipelineId}>Annuler</button>
            <button className="btn-primary" onClick={deletePipelineNow} disabled={!!deletingPipelineId}>
              {deletingPipelineId ? "Suppression…" : "Supprimer"}
            </button>
          </div>
        </div>
      </Modal>

      <Modal
        open={!!configPipeline}
        onClose={() => setConfigPipeline(null)}
        size="1200px"
        noScroll
        title={configPipeline ? `Configuration — ${configPipeline.name}` : ""}
        subtitle="Connexion · Tolérances · MAD"
        icon={
          <div className={`${styles.modalIcon} ${styles.configModalIcon}`}>
            <Icon name="gear" size={18} color={COLORS.red} />
          </div>
        }
      >
        {configPipeline && (
          <PipelineConfigForm
            pipeline={configPipeline}
            mode="compact"
            onDelete={() => { const target = configPipeline; setConfigPipeline(null); setDeleteTarget(target); }}
            onCancel={() => setConfigPipeline(null)}
            onSubmitted={() => {
              loadPipelinesForTenant(
                configPipeline.tenantId || tenant?.id || adminTenantFilter,
              ).catch((error) => logError("pipelines.reloadAfterConfig", error));
              setConfigPipeline(null);
              toast("Pipeline mis à jour", "success");
            }}
          />
        )}
      </Modal>

      <Modal
        open={showCreate}
        onClose={closeCreateModal}
        size="1200px"
        noScroll
        title={importedConfig ? "Nouveau pipeline (importé)" : "Nouveau pipeline"}
        subtitle="Pipeline · connexion · config globale — sur un seul écran"
        icon={
          <div className={`${styles.modalIcon} ${styles.createModalIcon}`}>
            <Icon name="sparkle" size={18} color="#fff" />
          </div>
        }
      >
        <PipelineConfigForm
          mode="wizard"
          tenantId={createTenantId}
          importedConfig={importedConfig}
          onRequestImport={() => { setShowCreate(false); setImportOpen(true); }}
          onCancel={closeCreateModal}
          onSubmitted={(id) => {
            if (!id) {
              toast("Impossible de créer le pipeline : aucun tenant sélectionné", "error");
              return;
            }
            loadPipelinesForTenant(createTenantId).catch((error) =>
              logError("pipelines.reloadAfterCreate", error),
            );
            closeCreateModal();
            toast("Pipeline créé", "success");
            addAuditEntry("Pipeline créé", id);
          }}
        />
      </Modal>

      <Modal
        open={importOpen}
        onClose={() => setImportOpen(false)}
        size="640px"
        title="Importer un pipeline (JSON)"
        subtitle="Collez une configuration prête — connexion, requête, rôles — tout est pré-rempli"
        icon={
          <div className={`${styles.modalIcon} ${styles.createModalIcon}`}>
            <Icon name="sparkle" size={18} color="#fff" />
          </div>
        }
      >
        <PipelineImportAssistant onAutofill={onImportedAutofill} />
      </Modal>

      <Modal
        open={!!deepConfigPipeline}
        onClose={() => setDeepConfigPipeline(null)}
        size="1200px"
        noScroll
        title={deepConfigPipeline ? `Configuration avancée — ${deepConfigPipeline.name}` : ""}
        subtitle="Source · requête · rôles · regroupement — un changement structurel reconstruit les séries"
        icon={
          <div className={`${styles.modalIcon} ${styles.configModalIcon}`}>
            <Icon name="gear" size={18} color={COLORS.red} />
          </div>
        }
      >
        {deepConfigPipeline && (
          <PipelineConfigForm
            pipeline={deepConfigPipeline}
            deepEdit
            tenantId={deepConfigPipeline.tenantId}
            onCancel={() => setDeepConfigPipeline(null)}
            onSubmitted={() => {
              loadPipelinesForTenant(deepConfigPipeline.tenantId).catch((error) =>
                logError("pipelines.reloadAfterDeepConfig", error),
              );
              setDeepConfigPipeline(null);
              toast("Configuration mise à jour", "success");
            }}
          />
        )}
      </Modal>
    </div>
  );
}
