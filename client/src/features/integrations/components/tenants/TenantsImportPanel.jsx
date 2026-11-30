import { Download, FileJson, Upload, Wand2 } from "lucide-react";
import { INTEGRATION_COLORS } from "@/features/integrations/utils/theme";
import { cx } from "./tenantsStepClassNames";
import styles from "./TenantsStep.module.css";

export function TenantsImportPanel({ downloadTenantJsonTemplate, importTenantsFromJson, runAutoLink, tenantImportError, unlinkedCount }) {
  return (
    <div className={styles.importPanel}>
      <div>
        <div className={styles.importTitle}><FileJson size={13} color={INTEGRATION_COLORS.info} /> Import tenants JSON</div>
        <div className={styles.importHelp}>Téléchargez le format attendu, remplissez-le, puis importez le fichier JSON directement.</div>
        {tenantImportError && <div className={styles.importError}>{tenantImportError}</div>}
      </div>
      <div className={styles.importActions}>
        <button type="button" className={cx("btn btn-ghost", styles.centerButton, unlinkedCount === 0 && styles.dimmed)} onClick={runAutoLink} disabled={unlinkedCount === 0} title="Associe les IDs externes aux tenants plateforme par correspondance de nom">
          <Wand2 size={13} /> Lier auto ({unlinkedCount})
        </button>
        <button type="button" className={cx("btn btn-ghost", styles.centerButton)} onClick={downloadTenantJsonTemplate}>
          <Download size={13} /> Télécharger format
        </button>
        <label className={cx("btn btn-ghost", styles.importFileButton)}>
          <Upload size={13} /> Importer fichier
          <input type="file" accept="application/json,.json" hidden onChange={(event) => { importTenantsFromJson(event.target.files?.[0]); event.target.value = ""; }} />
        </label>
      </div>
    </div>
  );
}
