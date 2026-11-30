import { AlertTriangle } from "lucide-react";
import { Modal } from "@/shared/ui/Modal";
import styles from "@/features/integrations/pages/IntegrationsView.module.css";

export function IntegrationDeleteConfirmModal({ connector, deleting, onClose, onConfirm }) {
  return (
    <Modal
      open={!!connector}
      onClose={() => !deleting && onClose()}
      size="560px"
      zIndex={11050}
      title="Supprimer ce connecteur ERP ?"
      subtitle={connector?.name || ""}
      icon={<div className={styles.deleteConfirmIcon}><AlertTriangle size={18} /></div>}
    >
      <div className={styles.deleteConfirmBody}>
        <p className={styles.deleteConfirmText}>
          Les tenants liés doivent d'abord être détachés. Si des liens existent encore, le serveur refusera la suppression et affichera la liste concernée.
        </p>
        <div className={styles.deleteConfirmActions}>
          <button className="btn-ghost" onClick={onClose} disabled={deleting}>Annuler</button>
          <button className="btn-primary" onClick={onConfirm} disabled={deleting}>{deleting ? "Suppression…" : "Supprimer"}</button>
        </div>
      </div>
    </Modal>
  );
}
