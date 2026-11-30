import { Plus, X } from "lucide-react";
import { INTEGRATION_COLORS } from "@/features/integrations/utils/theme";

export function WizardApiConnectionSection({ data, setData, apiResources, onAddResource, onUpdateResource, onRemoveResource }) {
  return (
    <div style={{ display: "flex", flexDirection: "column", gap: 10 }}>
      <div>
        <label className="label" htmlFor="wizard-api-endpoint">Endpoint de base</label>
        <input
          id="wizard-api-endpoint"
          value={data.apiEndpoint || ""}
          onChange={(e) => setData({ ...data, apiEndpoint: e.target.value })}
          className="input mono"
          placeholder="https://api.exemple.com"
        />
      </div>
      <div>
        <label className="label" htmlFor="wizard-api-token">Token API</label>
        <input
          id="wizard-api-token"
          value={data.apiAuthToken || ""}
          onChange={(e) => setData({ ...data, apiAuthToken: e.target.value })}
          className="input"
          placeholder="Bearer / API key"
        />
      </div>
      <div style={{ display: "flex", alignItems: "center", justifyContent: "space-between" }}>
        <div>
          <div className="label" style={{ marginBottom: 2 }}>
            Ressources API
          </div>
          <div style={{ fontSize: 10, color: INTEGRATION_COLORS.g400 }}>
            Chaque ressource est considérée comme une table.
          </div>
        </div>
        <button type="button" className="btn btn-ghost" onClick={onAddResource} style={{ fontSize: 11 }}>
          <Plus size={12} /> Ressource
        </button>
      </div>
      {apiResources.map((resource, index) => (
        <div
          key={[resource.name, resource.path, resource.method].map((value) => String(value || "")).join("|")}
          style={{
            display: "grid",
            gridTemplateColumns: "1fr 1.4fr 1.2fr 32px",
            gap: 8,
            alignItems: "center",
            padding: 10,
            borderRadius: 10,
            border: `1px solid ${INTEGRATION_COLORS.g200}`,
            background: "#fff",
          }}
        >
          <input
            className="input mono"
            value={resource.name || ""}
            onChange={(e) => onUpdateResource(index, { name: e.target.value })}
            placeholder="factures"
            aria-label={`Nom de la ressource API ${index + 1}`}
          />
          <input
            className="input mono"
            value={resource.path || ""}
            onChange={(e) => onUpdateResource(index, { path: e.target.value })}
            placeholder="/factures"
            aria-label={`Chemin de la ressource API ${index + 1}`}
          />
          <input
            className="input mono"
            value={(resource.cols || []).join(", ")}
            onChange={(e) =>
              onUpdateResource(index, {
                cols: e.target.value
                  .split(",")
                  .map((x) => x.trim())
                  .filter(Boolean),
              })
            }
            placeholder="id, date, amount"
            aria-label={`Colonnes de la ressource API ${index + 1}`}
          />
          <button
            type="button"
            className="btn btn-ghost"
            onClick={() => onRemoveResource(index)}
            style={{ padding: 6 }}
          >
            <X size={12} />
          </button>
        </div>
      ))}
    </div>
  );
}
