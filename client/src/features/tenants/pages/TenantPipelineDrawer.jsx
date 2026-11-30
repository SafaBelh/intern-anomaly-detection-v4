import { COLORS } from "@/constants/colors";
import { Icon } from "@/shared/ui/Icon";
import { identityColorStyle } from "@/utils/stableColors";
import styles from "./TenantsView.module.css";

export function TenantPipelineDrawer({ drawerPipelines, drawerTenant, setDrawerTenantId, setMlPipeline }) {
  if (!drawerTenant) return null;

  return (
    <div className={`scale-in ${styles.drawer}`}>
      <div className={styles.drawerHeader}>
        <div className={styles.drawerLogo} style={identityColorStyle(drawerTenant.color, drawerTenant.id, drawerTenant.name)}>
          {drawerTenant.logo}
        </div>
        <div className={styles.drawerInfo}>
          <div className={styles.drawerTitle}>{drawerTenant.name}</div>
          <div className={styles.drawerMeta}>
            {drawerPipelines.length} pipeline{drawerPipelines.length === 1 ? "" : "s"} · {drawerTenant.plan}
          </div>
        </div>
        <button onClick={() => setDrawerTenantId(null)} className="btn-icon">
          <Icon name="x" size={15} color={COLORS.grey500} />
        </button>
      </div>
      <div className={styles.drawerBody}>
        {drawerPipelines.length === 0 && <div className={styles.emptyDrawer}>Aucun pipeline pour ce tenant</div>}
        {drawerPipelines.map((pipeline) => {
          let statusClass = styles.statusPaused;
          let statusLabel = "En pause";
          let statusIcon = "pauseCircle";
          if (pipeline.status === "actif") {
            statusClass = styles.statusActive;
            statusLabel = "Actif";
            statusIcon = "check";
          } else if (pipeline.status === "warning") {
            statusClass = styles.statusWarning;
            statusLabel = "Alerte";
            statusIcon = "triangle";
          }
          const anomalyPct = (pipeline.anomalyRate * 100).toFixed(1);
          const anomalyHigh = Number.parseFloat(anomalyPct) > 2;
          const lastRun = pipeline.lastRun ? new Date(pipeline.lastRun).toLocaleDateString("fr-FR", { day: "2-digit", month: "short", hour: "2-digit", minute: "2-digit" }) : "—";
          return (
            <div key={pipeline.id} className={`card-hover ${styles.pipelineRow}`}>
              <div className={styles.pipelineIcon}>
                <Icon name="pipelines" size={16} color={COLORS.red} />
              </div>
              <div className={styles.pipelineInfo}>
                <div className={styles.pipelineName}>{pipeline.name}</div>
                <div className={styles.pipelineMeta}>
                  <span className={styles.pipelineConnector}>
                    <span className={`${styles.statusDot} ${statusClass}`} />
                    {pipeline.connector}
                  </span>
                  <span>·</span>
                  <span>{pipeline.freq}</span>
                  <span>·</span>
                  <span>Dernier run : {lastRun}</span>
                </div>
              </div>
              <div className={styles.pipelineStats}>
                <div className={styles.pipelineStat}>
                  <div className={styles.pipelineStatValue}>{pipeline.invoicesProcessed.toLocaleString("fr-FR")}</div>
                  <div className={styles.pipelineStatLabel}>Factures</div>
                </div>
                <div className={styles.pipelineStat}>
                  <div className={`${styles.pipelineStatValue} ${anomalyHigh ? styles.statDanger : styles.statSuccess}`}>{anomalyPct}%</div>
                  <div className={styles.pipelineStatLabel}>Anomalies</div>
                </div>
              </div>
              <span className={`${styles.statusBadge} ${statusClass}`}>
                <Icon name={statusIcon} size={10} />
                {statusLabel}
              </span>
              <button onClick={() => setMlPipeline(pipeline)} className={`btn-ghost ${styles.openPipelineButton}`}>
                <Icon name="sparkle" size={12} color={COLORS.grey600} />
                Ouvrir
              </button>
            </div>
          );
        })}
      </div>
    </div>
  );
}
