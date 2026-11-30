import { COLORS } from "@/constants/colors";

const C = COLORS;

export function BudgetConnectorBar({ connectors = [], connectorId, onSelect }) {
  return (
    <div style={{ display: "flex", alignItems: "center", gap: 8, flexWrap: "wrap", padding: "10px 14px", borderRadius: 12, background: "rgba(59,130,246,.05)", border: "1px solid rgba(59,130,246,.18)" }}>
      <span style={{ fontSize: 11, fontWeight: 700, color: C.grey700 }}>Contexte budget :</span>
      {connectors.map((c) => {
        const id = c.connectorId || c.id;
        return (
          <button key={id} type="button" onClick={() => onSelect?.(id)}
            style={{ padding: "5px 11px", borderRadius: 9, cursor: "pointer", fontFamily: "inherit", fontSize: 11, fontWeight: 700, background: connectorId === id ? "rgba(59,130,246,.14)" : "#fff", border: `1.5px solid ${connectorId === id ? C.info : C.grey200}`, color: connectorId === id ? "#1d4ed8" : C.grey600 }}>
            {c.connectorName || c.name || c.label || c.externalId || "Connecteur"}
          </button>
        );
      })}
      {!connectorId && <span style={{ fontSize: 10, color: "#b45309" }}>Choisissez un connecteur budget.</span>}
    </div>
  );
}
