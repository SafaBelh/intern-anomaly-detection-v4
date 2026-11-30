import { useState } from "react";
import { AlertCircle, CheckCircle2, RefreshCw, Zap } from "lucide-react";
import { previewConnectorConnection } from "@/features/integrations/api/IntegrationAdminApi";
import styles from "./TenantStepControls.module.css";

export function IsolatedDbTester({ db }) {
  const [state, setState] = useState(null);
  const ready = !!(db?.jdbcUrl && db?.jdbcUsername && db?.jdbcPassword);
  const test = async () => {
    setState({ loading: true });
    try {
      const res = await previewConnectorConnection(null, {
        jdbcUrl: db.jdbcUrl,
        jdbcUsername: db.jdbcUsername,
        jdbcPassword: db.jdbcPassword,
        jdbcDriverClassName: db.jdbcDriverClassName || "org.postgresql.Driver",
      });
      if (res?.status === "ok") setState({ ok: res.message || "Connexion réussie" });
      else setState({ error: res?.message || "Échec de connexion" });
    } catch (error) {
      setState({ error: error.message || "Échec de connexion" });
    }
  };

  return (
    <div className={styles.dbTester}>
      <button type="button" className={`btn btn-ghost ${styles.dbTestButton}`} disabled={!ready || state?.loading} onClick={test}>
        {state?.loading ? <RefreshCw size={11} className="spin" /> : <Zap size={11} />} Tester la connexion DB
      </button>
      {state?.ok && <span className={`${styles.dbStatus} ${styles.dbStatusOk}`}><CheckCircle2 size={12} /> {state.ok}</span>}
      {state?.error && <span className={`${styles.dbStatus} ${styles.dbStatusError}`}><AlertCircle size={12} /> {state.error}</span>}
    </div>
  );
}
