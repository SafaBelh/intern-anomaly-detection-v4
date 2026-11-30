import { BrainCircuit, Check, CheckCircle2, ChevronDown, Cpu, Link2, Loader2, Play, X } from "lucide-react";
import { IsolatedDbTester } from "./TenantStepControls";
import { GQLTenantLinker } from "./TenantLinker";
import { TenantProcessingCard } from "./TenantProcessingCard";
import { resolvePlatformTenant } from "@/features/integrations/model/tenantLinking";
import { INTEGRATION_COLORS } from "@/features/integrations/utils/theme";
import { cx } from "./tenantsStepClassNames";
import styles from "./TenantsStep.module.css";

function activationTitleFor({ isActive, isLinked, isolatedDbReady }) {
  if (isActive) return "Désactiver le tenant";
  if (isLinked && isolatedDbReady) return "Activer le tenant";
  if (isLinked) return "Renseigner la DB isolee avant activation";
  return "Lier au tenant plateforme avant activation";
}

function tenantIconFor({ isActive, isProcessing }) {
  if (isActive) return <CheckCircle2 size={18} color={INTEGRATION_COLORS.success} />;
  if (isProcessing) return <Loader2 size={18} color={INTEGRATION_COLORS.info} className="spin" />;
  return <Cpu size={18} color={INTEGRATION_COLORS.g400} />;
}

function StatusBadges({ isActive, isCompleted, isIsolated, isLinked, isolatedDbReady, isProcessing }) {
  return (
    <div className={styles.statusBadges}>
      {isActive && <span className={cx(styles.badge, styles.badgeActive)}>ACTIF</span>}
      {isLinked && !isActive && <span className={cx(styles.badge, styles.badgeLinked)}>LIÉ</span>}
      {isIsolated && <span className={cx(styles.badge, styles.badgeIsolated)}>DB ISOLEE{isolatedDbReady ? "" : " INCOMPLETE"}</span>}
      {!isActive && !isProcessing && !isCompleted && <span className={cx(styles.badge, styles.badgeInactive)}>INACTIF</span>}
    </div>
  );
}

function TenantExpandedPanel({ isIsolated, isLinked, linkPlatformTenant, platformTenants, platformTenantsLoading, tenant, updateTenantDatabase }) {
  return (
    <div className={cx("fade-in", styles.expandedPanel)}>
        <div className={styles.formBlock}>
          <div className={cx("label", styles.platformLabel)}><Link2 size={11} color={INTEGRATION_COLORS.info} /> Tenant plateforme</div>
          <GQLTenantLinker tenant={tenant} platformTenants={platformTenants} loading={platformTenantsLoading} onLink={(platformTenant) => linkPlatformTenant(tenant.id, platformTenant)} />
        </div>
      {isIsolated && (
        <div className={styles.isolatedDbPanel}>
          <div className="label">Connexion DB isolee du tenant</div>
          <div className={styles.dbGrid}>
            <input className="input mono" value={tenant.database?.jdbcUrl || ""} onChange={(event) => updateTenantDatabase(tenant.id, "jdbcUrl", event.target.value)} placeholder="jdbc:postgresql://host:5432/client_db" aria-label="URL JDBC de la base isolee du tenant" />
            <input className="input" value={tenant.database?.jdbcUsername || ""} onChange={(event) => updateTenantDatabase(tenant.id, "jdbcUsername", event.target.value)} placeholder="DB user" aria-label="Utilisateur de la base isolee du tenant" />
            <input className="input" type="password" value={tenant.database?.jdbcPassword || ""} onChange={(event) => updateTenantDatabase(tenant.id, "jdbcPassword", event.target.value)} placeholder="DB password" aria-label="Mot de passe de la base isolee du tenant" />
          </div>
          <div className={styles.dbHelp}>Schema identique a la base partagee: seules les informations de connexion DB sont requises.</div>
          <IsolatedDbTester db={tenant.database} />
        </div>
      )}
    </div>
  );
}

export function TenantActivationCard({
  activateTenant,
  completedTenants,
  data,
  deactivateTenant,
  enabledPipelineNames,
  expandedTenant,
  hasAdapterPipelines,
  linkPlatformTenant,
  onProcessingComplete,
  onProcessingError,
  platformTenants,
  platformTenantsLoading,
  processingTenants,
  removeTenant,
  setExpandedTenant,
  setProfiler,
  tenant,
  updateTenantDatabase,
}) {
  const isProcessing = !!processingTenants[tenant.id];
  const isCompleted = completedTenants.has(tenant.id);
  const isActive = tenant.active;
  const linkedPlatformTenant = resolvePlatformTenant(tenant, platformTenants);
  const isLinked = !!linkedPlatformTenant;
  const isIsolated = tenant.storageMode === "isolated";
  const isolatedDbReady = !isIsolated || !!(tenant.database?.jdbcUrl && tenant.database?.jdbcUsername && tenant.database?.jdbcPassword);
  const activationTitle = activationTitleFor({ isActive, isLinked, isolatedDbReady });
  const tenantIcon = tenantIconFor({ isActive, isProcessing });
  const openProfiler = (event) => {
    event.stopPropagation();
    setProfiler({ tenant: { id: tenant.id, label: tenant.label, storageMode: tenant.storageMode, database: tenant.database } });
  };
  const toggleActivation = (event) => {
    event.stopPropagation();
    isActive ? deactivateTenant(tenant.id) : activateTenant(tenant.id);
  };
  const toggleExpanded = (event) => {
    event.stopPropagation();
    setExpandedTenant(expandedTenant === tenant.id ? null : tenant.id);
  };
  const remove = (event) => {
    event.stopPropagation();
    removeTenant(tenant.id);
  };

  return (
    <div className={cx(styles.tenantCard, isActive && styles.tenantCardActive, isProcessing && styles.tenantCardProcessing)}>
      <div className={styles.tenantHeader}>
        <div className={cx(styles.tenantIcon, isActive && styles.tenantIconActive, isProcessing && styles.tenantIconProcessing)}>
          {tenantIcon}
        </div>
        <div className={styles.tenantMain}>
          <div className={cx(styles.tenantName, isActive && styles.tenantNameActive)}>{tenant.label}</div>
          <div className={styles.tenantMeta}>
            ID externe: <span className="mono">{tenant.id}</span>
            {isLinked && <span className={styles.metaLinked}>· Lié à {linkedPlatformTenant?.name || tenant.platformTenantName}</span>}
            <span className={cx(styles.metaStorage, isIsolated ? styles.metaStorageIsolated : styles.metaStorageShared)}>· {isIsolated ? "DB isolee" : "DB partagee"}</span>
          </div>
        </div>
        <StatusBadges isActive={isActive} isCompleted={isCompleted} isIsolated={isIsolated} isLinked={isLinked} isolatedDbReady={isolatedDbReady} isProcessing={isProcessing} />
        {hasAdapterPipelines && (
          <button type="button" onClick={openProfiler} title="Analyse avancée : évaluer tous les regroupements de séries sur les données de ce tenant" className={styles.profilerButton}>
            <BrainCircuit size={12} /> Analyse avancée
            {tenant.groupByOverrides && Object.keys(tenant.groupByOverrides).length > 0 && <span className={styles.overrideDot} title="Regroupement personnalisé pour ce tenant" />}
          </button>
        )}
        {!isProcessing && !isCompleted && (
          <button type="button" onClick={toggleActivation} title={activationTitle} className={cx(styles.toggleButton, isActive && styles.toggleButtonActive, !isActive && (!isLinked || !isolatedDbReady) && styles.toggleButtonBlocked)}>
            <span className={cx(styles.toggleKnob, isActive && styles.toggleKnobActive)}>{isActive ? <Check size={11} /> : <Play size={9} />}</span>
          </button>
        )}
        <button onClick={remove} className={styles.iconButton}>
          <X size={14} />
        </button>
        <ChevronDown size={14} color={INTEGRATION_COLORS.g400} className={cx(styles.chevron, expandedTenant === tenant.id && styles.chevronExpanded)} onClick={toggleExpanded} />
      </div>

      {isProcessing && (
        <div className={styles.processingPanel}>
          <TenantProcessingCard tenant={tenant} connectorId={data.id} platformTenantId={linkedPlatformTenant?.id || tenant.platformTenantId} pipelines={enabledPipelineNames} onComplete={() => onProcessingComplete(tenant.id)} onError={onProcessingError} />
        </div>
      )}
      {expandedTenant === tenant.id && !isProcessing && (
        <TenantExpandedPanel isIsolated={isIsolated} isLinked={isLinked} linkPlatformTenant={linkPlatformTenant} platformTenants={platformTenants} platformTenantsLoading={platformTenantsLoading} tenant={tenant} updateTenantDatabase={updateTenantDatabase} />
      )}
    </div>
  );
}
