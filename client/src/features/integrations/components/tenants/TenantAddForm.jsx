import { Plus } from "lucide-react";
import styles from "./TenantsStep.module.css";

export function TenantAddForm({ addTenant, newTenantId, newTenantLabel, newTenantStorageMode, setNewTenantId, setNewTenantLabel, setNewTenantStorageMode }) {
  return (
    <div className={styles.addTenantGrid}>
      <input value={newTenantId} onChange={(event) => setNewTenantId(event.target.value)} onKeyDown={(event) => event.key === "Enter" && addTenant()} className="input" placeholder="ID externe ERP (ex: CORP_001)" />
      <input value={newTenantLabel} onChange={(event) => setNewTenantLabel(event.target.value)} onKeyDown={(event) => event.key === "Enter" && addTenant()} className="input" placeholder="Libellé (optionnel)" />
      <select className="select" value={newTenantStorageMode} onChange={(event) => setNewTenantStorageMode(event.target.value)}>
        <option value="shared">DB partagee</option>
        <option value="isolated">DB isolee</option>
      </select>
      <button className="btn btn-primary" onClick={addTenant} disabled={!newTenantId.trim()}><Plus size={13} /> Ajouter</button>
    </div>
  );
}
