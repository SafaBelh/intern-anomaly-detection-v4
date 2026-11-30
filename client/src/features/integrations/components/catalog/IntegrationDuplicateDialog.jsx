import { Copy, Loader2 } from "lucide-react";
import styles from "@/features/integrations/pages/IntegrationsView.module.css";

export function IntegrationDuplicateDialog({ target, form, busy, onChange, onClose, onDuplicate }) {
  if (!target) return null;

  return (
    <div className={styles.dupOverlay}>
      <button type="button" className={styles.dupBackdrop} aria-label="Fermer" onClick={onClose} disabled={busy} />
      <dialog open className={styles.dupDialog}>
        <div className={styles.dupTitle}><Copy size={15} /> Autre base de « {target.name} »</div>
        <div className={styles.dupHint}>
          Même ERP, autre base (ex : db2018 → db2019). Toute la configuration (SQL, statuts, budget, clé publique) et les tenants (liens, DB isolées, regroupements) sont copiés — seule la connexion change. Il restera à « Déployer » les tenants sur la nouvelle base.
        </div>
        <label className="label" htmlFor="duplicate-connector-name">Nom du nouveau connecteur</label>
        <input id="duplicate-connector-name" className="input" value={form.name} onChange={event => onChange(values => ({ ...values, name: event.target.value }))} placeholder="askgo — db2019" />
        <label className="label" htmlFor="duplicate-connector-jdbc-url">URL JDBC de la nouvelle base</label>
        <input id="duplicate-connector-jdbc-url" className="input mono" value={form.jdbcUrl} onChange={event => onChange(values => ({ ...values, jdbcUrl: event.target.value }))} placeholder="jdbc:postgresql://host:5432/askgo_2019" />
        <div className={styles.dupCredsRow}>
          <input className="input" value={form.jdbcUsername} onChange={event => onChange(values => ({ ...values, jdbcUsername: event.target.value }))} placeholder="Utilisateur (vide = identique)" aria-label="Utilisateur JDBC de la nouvelle base" />
          <input className="input" type="password" value={form.jdbcPassword} onChange={event => onChange(values => ({ ...values, jdbcPassword: event.target.value }))} placeholder="Mot de passe (vide = identique)" aria-label="Mot de passe JDBC de la nouvelle base" />
        </div>
        <div className={styles.dupActions}>
          <button className="btn" onClick={onClose} disabled={busy}>Annuler</button>
          <button className="btn btn-primary" onClick={onDuplicate} disabled={busy || !form.name.trim() || !form.jdbcUrl.trim()}>
            {busy ? <Loader2 size={13} className="spin" /> : <Copy size={13} />} Dupliquer
          </button>
        </div>
      </dialog>
    </div>
  );
}
