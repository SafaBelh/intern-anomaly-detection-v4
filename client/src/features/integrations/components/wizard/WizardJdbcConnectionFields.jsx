export function WizardJdbcConnectionFields({ data, setData }) {
  return (
    <div style={{ display: "flex", flexDirection: "column", gap: 10 }}>
      <div>
        <label className="label" htmlFor="wizard-jdbc-url">URL JDBC</label>
        <input
          id="wizard-jdbc-url"
          value={data.jdbcUrl || ""}
          onChange={(e) => setData({ ...data, jdbcUrl: e.target.value })}
          className="input mono"
          placeholder="jdbc:postgresql://host:5432/erp_db"
          style={{ fontSize: 11 }}
        />
      </div>
      <div style={{ display: "flex", gap: 10 }}>
        <div style={{ flex: 1 }}>
          <label className="label" htmlFor="wizard-jdbc-username">Utilisateur</label>
          <input
            id="wizard-jdbc-username"
            value={data.jdbcUsername || ""}
            onChange={(e) => setData({ ...data, jdbcUsername: e.target.value })}
            className="input"
          />
        </div>
        <div style={{ flex: 1 }}>
          <label className="label" htmlFor="wizard-jdbc-password">Mot de passe</label>
          <input
            id="wizard-jdbc-password"
            type="password"
            value={data.jdbcPassword || ""}
            onChange={(e) => setData({ ...data, jdbcPassword: e.target.value })}
            className="input"
          />
        </div>
      </div>
    </div>
  );
}
