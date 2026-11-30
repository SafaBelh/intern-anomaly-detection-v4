import { CheckCircle2, Users } from "lucide-react";
import { INTEGRATION_COLORS } from "@/features/integrations/utils/theme";
import styles from "./TenantsStep.module.css";

export function PlatformTenantPanel({ platformTenants, tenants }) {
  if (platformTenants.length === 0) return null;

  return (
    <div className={styles.platformPanel}>
      <div className={styles.platformHeader}>
        <Users size={13} color={INTEGRATION_COLORS.g500} />
        <span className={styles.platformTitle}>Tenants plateforme ({platformTenants.length})</span>
      </div>
      <div className={styles.platformList}>
        {platformTenants.map((platformTenant) => (
          <div key={platformTenant.id} className={styles.platformRow}>
            <div className={styles.platformIcon}>
              <CheckCircle2 size={12} color={INTEGRATION_COLORS.info} />
            </div>
            <div className={styles.platformInfo}>
              <div className={styles.platformName}>{platformTenant.name}</div>
              <div className={styles.platformMeta}>ID: {platformTenant.id}{platformTenant.industry ? ` · ${platformTenant.industry}` : ""}</div>
            </div>
            {tenants.some((tenant) => tenant.platformTenantId === platformTenant.id) && <span className={styles.platformLinked}>Lié</span>}
          </div>
        ))}
      </div>
    </div>
  );
}
