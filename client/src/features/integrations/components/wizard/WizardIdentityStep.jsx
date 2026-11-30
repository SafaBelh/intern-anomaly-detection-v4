import { useEffect } from "react";
import { Settings2 } from "lucide-react";
import { INTEGRATION_COLORS } from "@/features/integrations/utils/theme";
import { InfoBox } from "@/features/integrations/components/wizard/WizardUiPrimitives";
import styles from "./WizardSteps.module.css";

export function IdentityStep({ data, setData }) {
  // ERP connectors authenticate via JWT signed by the external ERP's public key — one method only.
  useEffect(() => {
    if (data.authType !== "JWT_PUBLIC_KEY") {
      setData((d) => ({ ...d, authType: "JWT_PUBLIC_KEY", algorithm: d.algorithm || "RS256" }));
    }
  }, []); // eslint-disable-line react-hooks/exhaustive-deps
  const pem = (data.publicKey || "").trim();
  const pemValid = /-----BEGIN [A-Z ]*PUBLIC KEY-----[\s\S]+-----END [A-Z ]*PUBLIC KEY-----/.test(
    pem,
  );
  return (
    <div className={styles.stepStack}>
      <InfoBox color={INTEGRATION_COLORS.red}>
        Définissez l'identité du connecteur ERP et son mode d'authentification.
      </InfoBox>
      <div style={{ display: "grid", gridTemplateColumns: "1fr 1fr", gap: 10 }}>
        <div style={{ gridColumn: "1/-1" }}>
          <label className="label" htmlFor="wizard-connector-name">Nom du connecteur</label>
          <input
            id="wizard-connector-name"
            value={data.name || ""}
            onChange={(e) => setData({ ...data, name: e.target.value })}
            className="input"
            placeholder="ex: SAP S/4HANA Production"
          />
        </div>
        <div>
          <label className="label" htmlFor="wizard-connector-type">Type</label>
          <select
            id="wizard-connector-type"
            value={data.connectorType || "ERP"}
            onChange={(e) => setData({ ...data, connectorType: e.target.value })}
            className="select"
          >
            <option value="ERP">ERP</option>
            <option value="DATA_SOURCE">Source de données</option>
            <option value="ACCOUNTING">Comptabilité</option>
          </select>
        </div>
        <div>
          <label className="label" htmlFor="wizard-connector-authentication">Authentification</label>
          <select id="wizard-connector-authentication" value="JWT_PUBLIC_KEY" disabled className="select">
            <option value="JWT_PUBLIC_KEY">JWT signé (clé publique)</option>
          </select>
        </div>
        <div>
          <label className="label" htmlFor="wizard-connector-logo">Logo (2 lettres)</label>
          <input
            id="wizard-connector-logo"
            value={data.logo || ""}
            maxLength={2}
            onChange={(e) => setData({ ...data, logo: e.target.value })}
            className="input"
            placeholder="SG"
          />
        </div>
        <div>
          <label className="label" htmlFor="wizard-connector-color-picker">Couleur principale</label>
          <div style={{ display: "flex", gap: 8 }}>
            <input
              id="wizard-connector-color-picker"
              type="color"
              value={data.color || "#D94F3D"}
              onChange={(e) => setData({ ...data, color: e.target.value })}
              style={{
                width: 40,
                height: 40,
                padding: 2,
                border: "1px solid #e5e7eb",
                borderRadius: 8,
                cursor: "pointer",
              }}
            />
            <input
              id="wizard-connector-color-value"
              value={data.color || "#D94F3D"}
              onChange={(e) => setData({ ...data, color: e.target.value })}
              className="input"
              style={{ flex: 1 }}
              aria-label="Valeur de la couleur principale"
            />
          </div>
        </div>
        <div style={{ gridColumn: "1/-1" }}>
          <label className="label" htmlFor="wizard-connector-description">Description</label>
          <input
            id="wizard-connector-description"
            value={data.description || ""}
            onChange={(e) => setData({ ...data, description: e.target.value })}
            className="input"
            placeholder="Connecteur ERP…"
          />
        </div>
      </div>
      <div style={{ borderTop: `1px solid ${INTEGRATION_COLORS.g100}`, paddingTop: 12 }}>
        <div
          style={{
            fontSize: 11,
            fontWeight: 700,
            color: INTEGRATION_COLORS.g700,
            marginBottom: 6,
            display: "flex",
            alignItems: "center",
            gap: 6,
          }}
        >
          <Settings2 size={13} color={INTEGRATION_COLORS.red} /> Authentification — JWT signé (clé
          publique)
        </div>
        <div style={{ fontSize: 10, color: INTEGRATION_COLORS.g400, marginBottom: 10 }}>
          Collez la clé publique de l'ERP externe. Elle sera utilisée pour vérifier les JWT signés
          par cet ERP.
        </div>
        <div style={{ marginBottom: 10 }}>
          <label className="label" htmlFor="wizard-connector-public-key">
            Clé publique (PEM) <span style={{ color: INTEGRATION_COLORS.red }}>*</span>
          </label>
          <textarea
            id="wizard-connector-public-key"
            value={data.publicKey || ""}
            onChange={(e) => setData({ ...data, publicKey: e.target.value })}
            className="input"
            rows={6}
            autoComplete="off"
            spellCheck={false}
            placeholder={"-----BEGIN PUBLIC KEY-----\n…\n-----END PUBLIC KEY-----"}
            style={{
              resize: "vertical",
              height: 120,
              fontFamily: "inherit",
              fontSize: 11,
            }}
          />
          {pem && !pemValid && (
            <div style={{ fontSize: 10, color: INTEGRATION_COLORS.red, marginTop: 4 }}>
              Format PEM invalide — attendu : -----BEGIN PUBLIC KEY----- … -----END PUBLIC KEY-----
            </div>
          )}
          {pemValid && (
            <div
              style={{
                fontSize: 10,
                color: INTEGRATION_COLORS.success,
                marginTop: 4,
              }}
            >
              ✓ Clé publique valide
            </div>
          )}
        </div>
        <div style={{ display: "grid", gridTemplateColumns: "1fr 1fr", gap: 10 }}>
          <div>
            <label className="label" htmlFor="wizard-connector-issuer">Issuer (optionnel)</label>
            <input
              id="wizard-connector-issuer"
              value={data.issuer || ""}
              onChange={(e) => setData({ ...data, issuer: e.target.value })}
              className="input"
              placeholder="ex: askgo"
            />
          </div>
          <div>
            <label className="label" htmlFor="wizard-connector-audience">Audience (optionnel)</label>
            <input
              id="wizard-connector-audience"
              value={data.audience || ""}
              onChange={(e) => setData({ ...data, audience: e.target.value })}
              className="input"
              placeholder="ex: anomalyiq-widgets"
            />
          </div>
          <div>
            <label className="label" htmlFor="wizard-connector-kid">Key ID / kid (optionnel)</label>
            <input
              id="wizard-connector-kid"
              value={data.kid || ""}
              onChange={(e) => setData({ ...data, kid: e.target.value })}
              className="input"
            />
          </div>
          <div>
            <label className="label" htmlFor="wizard-connector-algorithm">Algorithme</label>
            <select
              id="wizard-connector-algorithm"
              value={data.algorithm || "RS256"}
              onChange={(e) => setData({ ...data, algorithm: e.target.value })}
              className="select"
            >
              <option>RS256</option>
              <option>RS384</option>
              <option>RS512</option>
              <option>ES256</option>
            </select>
          </div>
        </div>
      </div>
    </div>
  );
}
