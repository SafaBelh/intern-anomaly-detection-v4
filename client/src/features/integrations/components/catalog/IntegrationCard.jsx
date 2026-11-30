import { useState } from "react";
import { Copy, FileBarChart, Plus, RotateCcw, Settings2, Zap } from "lucide-react";
import { resolveIdentityColor } from "@/utils/stableColors";
import styles from "@/features/integrations/pages/IntegrationsView.module.css";

export function IntegrationCard({ integration, onEdit, onReport, onDisconnect, onDuplicate, onSyncFamily, familySize, isAdmin }) {
  const [confirmDis, setConfirmDis] = useState(false);
  const statusMap = {
    connected: { label: "Connecté", dot: "#10b981", bg: "#edf7f3", color: "#2b5c4b", border: "#cce8dc" },
    available: { label: "Disponible", dot: "#93c5fd", bg: "#eff6ff", color: "#1d4ed8", border: "#bfdbfe" },
    coming_soon: { label: "Bientôt", dot: "#e5e7eb", bg: "#f9fafb", color: "#9ca3af", border: "#e5e7eb" },
  };
  const status = statusMap[integration.status] || statusMap.coming_soon;

  return (
    <div className={`${styles.familyRoot} ${integration.status === "coming_soon" ? styles.integrationCardDisabled : ""}`}>
      <div className={styles.familyRootLogo} style={{ background: resolveIdentityColor(integration.color, integration.id, integration.name) }}>
        {integration.logo || integration.name?.slice(0, 2) || "?"}
      </div>
      <div className={styles.familyRootInfo}>
        <div className={styles.familyRootTop}>
          <span className={styles.familyRootName}>{integration.name}</span>
          {integration.status === "connected" && <><span className={styles.baseStatusDot} /><span className={styles.baseStatusText}>Connecté</span></>}
          {integration.status === "available" && (
            <span className={styles.familyCountPill} style={{ background: status.bg, color: status.color, borderColor: status.border }}>
              <span style={{ width: 6, height: 6, borderRadius: "50%", background: status.dot, display: "inline-block" }} />{" "}
              Disponible
            </span>
          )}
          {familySize > 1 && <span className={styles.familyCountPill}>{familySize} bases</span>}
        </div>
        <div className={styles.familyRootDesc}>{integration.description}</div>
        <div className={styles.familyRootBadges}>
          {integration.authType && <span className={styles.cardBadge}>{integration.authType}</span>}
          {integration.category && <span className={styles.cardBadge}>{integration.category.toUpperCase()}</span>}
        </div>
      </div>

      {isAdmin && (
        <div className={styles.familyRootActions}>
          {integration.status === "connected" && !confirmDis && (
            <>
              <button className={styles.famBtn} onClick={onEdit}><Settings2 size={13} /> Configurer</button>
              <button className={styles.famBtn} onClick={onReport}><FileBarChart size={13} /> Rapport</button>
              {onDuplicate && <button className={styles.famBtn} onClick={onDuplicate}><Copy size={13} /> Autre base</button>}
              {onSyncFamily && familySize > 1 && <button className={styles.famBtn} onClick={onSyncFamily}><RotateCcw size={13} /> Sync bases</button>}
              <button className={`${styles.famBtn} ${styles.famBtnPrimary}`} onClick={() => setConfirmDis(true)}><Zap size={13} /> Déconnecter</button>
            </>
          )}
          {integration.status === "connected" && confirmDis && (
            <div className={styles.confirmDisconnect}>
              <span className={styles.confirmText}>Confirmer ?</span>
              <button onClick={onDisconnect} className={styles.confirmYes}>Oui</button>
              <button onClick={() => setConfirmDis(false)} className={styles.confirmNo}>Non</button>
            </div>
          )}
          {integration.status === "available" && <button className={`${styles.famBtn} ${styles.famBtnPrimary}`} onClick={onEdit}><Plus size={13} /> Connecter</button>}
          {integration.status === "coming_soon" && <div className={styles.comingSoonAction}><Zap size={13} /> Bientôt disponible</div>}
        </div>
      )}
    </div>
  );
}
