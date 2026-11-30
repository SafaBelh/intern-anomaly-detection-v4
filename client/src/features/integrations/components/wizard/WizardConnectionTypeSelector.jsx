import { INTEGRATION_COLORS } from "@/features/integrations/utils/theme";

export function WizardConnectionTypeSelector({ data, setData, connTypes }) {
  return (
    <div>
      <div className="label" style={{ marginBottom: 8 }}>
        Type de connexion
      </div>
      <div style={{ display: "flex", gap: 8 }}>
        {connTypes.map((t) => (
          <button
            type="button"
            key={t.id}
            onClick={() => setData({ ...data, connectionType: t.id })}
            style={{
              flex: 1,
              padding: "12px 10px",
              borderRadius: 12,
              cursor: "pointer",
              textAlign: "center",
              background:
                data.connectionType === t.id ? "rgba(217,79,61,.08)" : "rgba(248,247,245,.8)",
              border: `1.5px solid ${data.connectionType === t.id ? INTEGRATION_COLORS.red : INTEGRATION_COLORS.g200}`,
            }}
          >
            <div style={{ display: "flex", justifyContent: "center", marginBottom: 4 }}>
              <t.Icon
                size={22}
                color={
                  data.connectionType === t.id ? INTEGRATION_COLORS.red : INTEGRATION_COLORS.g400
                }
              />
            </div>
            <div
              style={{
                fontSize: 12,
                fontWeight: 700,
                color:
                  data.connectionType === t.id ? INTEGRATION_COLORS.red : INTEGRATION_COLORS.g700,
              }}
            >
              {t.label}
            </div>
            <div style={{ fontSize: 10, color: INTEGRATION_COLORS.g400, marginTop: 2 }}>
              {t.desc}
            </div>
          </button>
        ))}
      </div>
    </div>
  );
}
