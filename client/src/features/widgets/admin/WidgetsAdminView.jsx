import { useEffect, useState } from "react";
import { Activity, AlertTriangle, ArrowLeft, ChevronDown, Code2, Copy, Eye, GaugeCircle, KeyRound, Monitor, Palette, Save, ShieldCheck, SlidersHorizontal } from "lucide-react";
import { EmptyState } from "@/shared/ui/EmptyState";
import { Spinner } from "@/shared/ui/Spinner";
import { api } from "../api";
import { ANOMALY_WIDGET_TYPES } from "../catalog";
import { WidgetPreview } from "./WidgetPreview";
import styles from "./WidgetsAdminView.module.css";

const DEFAULT_THEME = {
  companyName: "AnomalyIQ",
  primaryColor: "#D94F3D",
  accentColor: "#2F7D69",
  borderRadius: "14px",
  fontFamily: "'DM Sans', system-ui, sans-serif",
};

const WIDGETS = [
  { type: "anomaly-alerts", icon: AlertTriangle },
  { type: "anomaly-anomalies", icon: Activity },
  { type: "anomaly-score", icon: GaugeCircle },
].map((item) => ({ ...item, ...ANOMALY_WIDGET_TYPES[item.type] }));

const fontOptions = [
  { label: "DM Sans", value: "'DM Sans', system-ui, sans-serif" },
  { label: "Inter", value: "Inter, -apple-system, BlinkMacSystemFont, 'Segoe UI', sans-serif" },
  { label: "System", value: "-apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif" },
];

// The exact fields an ERP must POST to /widgets/score-check for THIS connector, derived from its
// invoice (FACTURE) pipeline template: amount, date, optional status, then one input per grouping
// dimension. Mirrors the backend /widgets/score-check/schema so the doc matches the live contract.
function scoreFieldsForConnector(connector) {
  const templates = connector?.pipelineTemplates || {};
  const invoice = Object.values(templates).find((tpl) => String(tpl?.kind) === "FACTURE");
  if (!invoice) return null;
  const labelOf = (col) => {
    const extra = (invoice.extraFields || []).find(
      (entry) => entry && String(entry.column).toLowerCase() === String(col).toLowerCase() && entry.alias,
    );
    if (extra?.alias) return extra.alias;
    const text = String(col || "");
    return text.includes(".") ? text.slice(text.lastIndexOf(".") + 1) : text;
  };
  const fields = [
    { name: "amount", label: "Montant", type: "number", required: true },
    { name: "date", label: "Date", type: "date", required: true },
  ];
  const mapping = invoice.fieldMappings || {};
  if (mapping.status || invoice.importStatusColumn) {
    fields.push({ name: "status", label: "Statut", type: "text", required: false });
  }
  // All configured dimensions: series group-by (required) + budget-axis + extra captured
  // columns (optional, e.g. fournisseur) — mirrors the backend /score-check/schema.
  const seen = new Set();
  const addDim = (col, label, required) => {
    const key = String(col || "").toLowerCase();
    if (!col || seen.has(key)) return;
    seen.add(key);
    fields.push({ name: col, label: label || labelOf(col), type: "text", required, dimension: true });
  };
  (invoice.groupByCols || []).forEach((col) => addDim(col, labelOf(col), true));
  (invoice.budgetAxisCols || []).forEach((col) => addDim(col, labelOf(col), false));
  (invoice.extraFields || []).forEach((extra) => extra && addDim(extra.column, extra.alias || labelOf(extra.column), false));
  return fields;
}

// Per-widget API contract (what each widget calls on AnomalyIQ) shown in the integration guide.
function widgetApiDoc(type) {
  switch (type) {
    case "anomaly-alerts":
      return { scope: "alerts:read", calls: [
        { method: "GET", path: "/widgets/alerts?status=&page=&size=", note: "Liste des alertes récentes. Aucun corps." },
      ] };
    case "anomaly-anomalies":
      return { scope: "anomalies:read  alerts:feedback", calls: [
        { method: "GET", path: "/widgets/anomalies", note: "Liste des anomalies." },
        { method: "GET", path: "/widgets/anomalies/{id}/distribution", note: "Historique de la série." },
        { method: "POST", path: "/widgets/anomalies/{id}/feedback", note: "Corps : { decision: CONFIRMED | REJECTED, comment }" },
      ] };
    case "anomaly-score":
      return { scope: "score:read", calls: [
        { method: "GET", path: "/widgets/score-check/schema", note: "Renvoie les champs à remplir (ci-dessous)." },
        { method: "POST", path: "/widgets/score-check", note: "Corps : { amount, date, sourceStatus, extraFields: { <dimension>: valeur } }" },
      ] };
    default:
      return null;
  }
}

function cx(...classes) {
  return classes.filter(Boolean).join(" ");
}

function pickSelectedConnectorId(nextConnectors, current) {
  return nextConnectors.some((connector) => connector.id === current) ? current : nextConnectors[0]?.id ?? "";
}

function isObject(value) {
  return value && typeof value === "object" && !Array.isArray(value);
}

function sanitizeTheme(theme = {}, connector = {}) {
  return {
    companyName: String(theme.companyName || connector.name || DEFAULT_THEME.companyName),
    primaryColor: String(theme.primaryColor || DEFAULT_THEME.primaryColor),
    accentColor: String(theme.accentColor || DEFAULT_THEME.accentColor),
    borderRadius: String(theme.borderRadius || DEFAULT_THEME.borderRadius),
    fontFamily: String(theme.fontFamily || DEFAULT_THEME.fontFamily),
  };
}

function readTheme(config = {}, connector = {}) {
  if (isObject(config.theme)) return sanitizeTheme(config.theme, connector);
  const widgetEntry = WIDGETS.map((widget) => config[widget.type]).find((entry) => isObject(entry) && isObject(entry.config));
  return sanitizeTheme(widgetEntry?.config, connector);
}

function isEntryEnabled(entry) {
  if (typeof entry === "boolean") return entry;
  if (!isObject(entry)) return true;
  if (entry.enabled === false) return false;
  return String(entry.status || "active").toLowerCase() !== "paused";
}

function widgetEntry(config, connector, theme, type) {
  if (config === undefined) config = {};
  if (connector === undefined) connector = {};
  if (theme === undefined) theme = {};
  const meta = ANOMALY_WIDGET_TYPES[type];
  const raw = config[type];
  const object = isObject(raw) ? raw : {};
  const enabled = isEntryEnabled(raw);
  const currentConfig = isObject(object.config) ? object.config : {};
  const nextTheme = sanitizeTheme(theme, connector);
  const nextConfig = {
    ...currentConfig,
    webComponent: meta.webComponent,
    slot: meta.slot,
    companyName: nextTheme.companyName,
    primaryColor: nextTheme.primaryColor,
    accentColor: nextTheme.accentColor,
    borderRadius: nextTheme.borderRadius,
    fontFamily: nextTheme.fontFamily,
  };
  if (type === "anomaly-alerts" && !nextConfig.statusFilter) nextConfig.statusFilter = "PENDING";
  return {
    ...object,
    name: object.name ?? meta.label,
    status: enabled ? "active" : "paused",
    enabled,
    config: nextConfig,
  };
}

function applyTheme(config = {}, connector = {}, theme = {}) {
  const next = { ...config };
  const safeTheme = sanitizeTheme(theme, connector);
  next.theme = { ...(isObject(next.theme) ? next.theme : {}), ...safeTheme };
  for (const widget of WIDGETS) {
    next[widget.type] = widgetEntry(next, connector, safeTheme, widget.type);
  }
  return next;
}

function setWidgetEnabled(config, connector, theme, type, enabled) {
  if (config === undefined) config = {};
  if (connector === undefined) connector = {};
  if (theme === undefined) theme = {};
  const next = applyTheme(config, connector, theme);
  next[type] = {
    ...widgetEntry(next, connector, theme, type),
    enabled,
    status: enabled ? "active" : "paused",
  };
  return next;
}

function previewWidget(connector, row, requestedType) {
  const requested = WIDGETS.find((widget) => widget.type === requestedType);
  const active = requested ?? WIDGETS.find((widget) => widgetEntry(row.config, connector, row.theme, widget.type).enabled) ?? WIDGETS[0];
  const entry = widgetEntry(row.config, connector, row.theme, active.type);
  return {
    id: `${connector.id}__${active.type}`,
    name: entry.name,
    type: active.type,
    clientId: connector.id,
    status: entry.status,
    createdAt: "",
    config: entry.config,
  };
}

function connectorName(connector) {
  return connector.name || connector.label || connector.id;
}

function connectorInitials(connector) {
  return String(connectorName(connector)).slice(0, 2).toUpperCase();
}

function hasPublicKey(connector) {
  const value = String(connector?.publicKey || "").trim();
  return value.length > 0 && value !== "N/A";
}

function radiusNumber(value) {
  const n = Number.parseInt(String(value || DEFAULT_THEME.borderRadius), 10);
  return Number.isFinite(n) ? n : 14;
}

function widgetSnippet(preview) {
  const tag = preview.config.webComponent || "anomaly-alerts-workspace";
  const status = preview.type === "anomaly-alerts" ? ' status-filter="PENDING"' : "";
  return `<${tag} company-name="${preview.config.companyName || "ERP client"}"${status}></${tag}>`;
}

function setupSnippet() {
  return `import { setupAnomalyWidgets } from "https://<anomalyiq-host>/widgets/embed/widgets.esm.js";

setupAnomalyWidgets({
  endpoint: "https://<anomalyiq-host>/widgets",
  tokenProvider: () => fetch("/erp/anomalyiq-widget-token")
    .then((res) => res.json())
    .then((payload) => payload.token)
});`;
}

function copyText(value) {
  navigator.clipboard?.writeText(value).catch(() => {});
}

export function WidgetsAdminView() {
  const [connectors, setConnectors] = useState([]);
  const [rows, setRows] = useState({});
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [selectedConnectorId, setSelectedConnectorId] = useState("");
  const [previewType, setPreviewType] = useState(WIDGETS[0].type);
  const [rightTab, setRightTab] = useState("preview");

  const load = async () => {
    setLoading(true);
    setError("");
    try {
      const nextConnectors = await api.getConnectors();
      const nextRows = {};
      await Promise.all(nextConnectors.map(async (connector) => {
        let config = {};
        try {
          config = await api.getConnectorWidgetConfig(connector.id);
        } catch {
          config = {};
        }
        nextRows[connector.id] = {
          config: isObject(config) ? config : {},
          theme: readTheme(isObject(config) ? config : {}, connector),
          saving: false,
          dirty: false,
          message: "",
          error: "",
        };
      }));
      setConnectors(nextConnectors);
      setRows(nextRows);
      setSelectedConnectorId((current) => nextConnectors.some((connector) => connector.id === current) ? current : nextConnectors[0]?.id ?? "");
    } catch (loadError) {
      setError(loadError.message || "Impossible de charger les connecteurs.");
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    let active = true;
    api.getConnectors()
      .then(async (nextConnectors) => {
        const nextRows = {};
        await Promise.all(nextConnectors.map(async (connector) => {
          let config = {};
          try {
            config = await api.getConnectorWidgetConfig(connector.id);
          } catch {
            config = {};
          }
          nextRows[connector.id] = {
            config: isObject(config) ? config : {},
            theme: readTheme(isObject(config) ? config : {}, connector),
            saving: false,
            dirty: false,
            message: "",
            error: "",
          };
        }));
        if (!active) return;
        setConnectors(nextConnectors);
        setRows(nextRows);
        setSelectedConnectorId((current) => pickSelectedConnectorId(nextConnectors, current));
        setError("");
      })
      .catch((loadError) => {
        if (!active) return;
        setError(loadError.message || "Impossible de charger les connecteurs.");
      })
      .finally(() => {
        if (active) setLoading(false);
      });
    return () => {
      active = false;
    };
  }, []);

  const updateRow = (connectorId, updater) => {
    setRows((current) => ({
      ...current,
      [connectorId]: typeof updater === "function" ? updater(current[connectorId]) : { ...current[connectorId], ...updater },
    }));
  };

  const persist = async (connector, nextConfig, nextTheme) => {
    updateRow(connector.id, (row) => ({ ...row, saving: true, error: "", message: "" }));
    try {
      const saved = await api.updateConnectorWidgetConfig(connector.id, nextConfig);
      updateRow(connector.id, (row) => ({
        ...row,
        config: isObject(saved) ? saved : nextConfig,
        theme: sanitizeTheme(nextTheme, connector),
        saving: false,
        dirty: false,
        message: "Enregistré",
      }));
    } catch (saveError) {
      updateRow(connector.id, (row) => ({
        ...row,
        saving: false,
        error: saveError.message || "Enregistrement impossible.",
      }));
    }
  };

  const changeTheme = (connectorId, patch) => {
    updateRow(connectorId, (row) => ({ ...row, theme: sanitizeTheme({ ...row.theme, ...patch }, connectors.find((connector) => connector.id === connectorId)), dirty: true, message: "", error: "" }));
  };

  const saveTheme = (connector) => {
    const row = rows[connector.id];
    if (!row) return;
    const nextTheme = sanitizeTheme(row.theme, connector);
    persist(connector, applyTheme(row.config, connector, nextTheme), nextTheme);
  };

  const toggleWidget = (connector, type, enabled) => {
    const row = rows[connector.id];
    if (!row) return;
    const nextTheme = sanitizeTheme(row.theme, connector);
    persist(connector, setWidgetEnabled(row.config, connector, nextTheme, type, enabled), nextTheme);
  };

  const selectedConnector = connectors.find((connector) => connector.id === selectedConnectorId) ?? connectors[0];
  const selectedRow = selectedConnector ? rows[selectedConnector.id] : null;
  const activeCount = selectedConnector && selectedRow
    ? WIDGETS.filter((widget) => widgetEntry(selectedRow.config, selectedConnector, selectedRow.theme, widget.type).enabled).length
    : 0;
  const publicKeyReady = selectedConnector ? hasPublicKey(selectedConnector) : false;
  const preview = selectedConnector && selectedRow ? previewWidget(selectedConnector, selectedRow, previewType) : null;
  const currentRadius = selectedRow ? radiusNumber(selectedRow.theme.borderRadius) : 14;

  return (
    <div className={styles.root}>
      {loading && (
        <div className={styles.loadingCard}>
          <Spinner size={22} /> Chargement des connecteurs ERP…
        </div>
      )}

      {!loading && error && (
        <EmptyState icon={<AlertTriangle size={20} />} title="Chargement impossible" subtitle={error} cta="Réessayer" onCta={load} />
      )}

      {!loading && !error && connectors.length === 0 && (
        <EmptyState icon={<SlidersHorizontal size={20} />} title="Aucun ERP" subtitle="Créez d'abord un connecteur ERP dans Intégrations." />
      )}

      {!loading && !error && selectedConnector && selectedRow && preview && (
        <div className={styles.studio}>
          <div className={styles.topbar}>
            <div className={styles.brand}>
              <div className={styles.brandMark}>AI</div>
              <div className={styles.brandText}>
                <span className={styles.brandName}>Espace Widgets</span>
                <span className={styles.brandSub}>Widget Studio</span>
              </div>
            </div>

            <label className={styles.connectorSwitch}>
              <span className={styles.connectorAvatar}>{connectorInitials(selectedConnector)}</span>
              <span className={styles.connectorInfo}>
                <span className={styles.connectorTitle}>{connectorName(selectedConnector)}</span>
                <span className={styles.connectorType}>{selectedConnector.connectorType || selectedConnector.type || "ERP"}</span>
              </span>
              <ChevronDown size={14} />
              <select className={styles.connectorSelect} value={selectedConnector.id} onChange={(event) => setSelectedConnectorId(event.target.value)} aria-label="Connecteur ERP">
                {connectors.map((connector) => <option key={connector.id} value={connector.id}>{connectorName(connector)}</option>)}
              </select>
            </label>

            <span className={cx(styles.livePill, rowStatusClass(selectedRow))}>
              {(selectedRow.error && "Erreur") || (selectedRow.dirty && "À sauvegarder") || "Synchro"}
            </span>
            <div className={styles.topbarSpacer} />
            <div className={styles.activeCount}><b>{activeCount}</b> widgets actifs</div>
            <a className={styles.exitButton} href="/dashboard">
              <ArrowLeft size={15} /> Retour à AnomalyIQ
            </a>
          </div>

          <div className={styles.workspace}>
            <aside className={cx(styles.col, styles.widgetsCol)}>
              <div className={styles.colTitle}>Widgets exposés</div>
              <div className={styles.widgetList}>
                {WIDGETS.map((widget) => {
                  const entry = widgetEntry(selectedRow.config, selectedConnector, selectedRow.theme, widget.type);
                  const Icon = widget.icon;
                  return (
                    <div
                      key={widget.type}
                      className={cx(styles.widgetCard, !entry.enabled && styles.widgetCardOff, previewType === widget.type && styles.widgetCardActive)}
                      data-widget={widget.type}
                    >
                      <span className={styles.widgetCardTop}>
                        <button type="button" className={styles.widgetCardPreview} onClick={() => setPreviewType(widget.type)}>
                          <span className={styles.widgetIcon}><Icon size={16} /></span>
                          <span className={styles.widgetText}>
                            <span className={styles.widgetName}>{widget.label}</span>
                            <span className={styles.widgetComponent}>{widget.webComponent}</span>
                          </span>
                        </button>
                        <span
                          role="switch"
                          aria-checked={entry.enabled}
                          aria-disabled={selectedRow.saving}
                          tabIndex={0}
                          className={cx(styles.switch, entry.enabled && styles.switchOn)}
                          onClick={(event) => {
                            event.stopPropagation();
                            if (selectedRow.saving) return;
                            toggleWidget(selectedConnector, widget.type, !entry.enabled);
                          }}
                          onKeyDown={(event) => {
                            if (event.key !== "Enter" && event.key !== " ") return;
                            event.preventDefault();
                            event.stopPropagation();
                            if (selectedRow.saving) return;
                            toggleWidget(selectedConnector, widget.type, !entry.enabled);
                          }}
                        >
                          <span className={styles.switchThumb} />
                        </span>
                      </span>
                    </div>
                  );
                })}
              </div>
              <p className={styles.widgetsHint}>Les widgets désactivés restent prévisualisables ici, mais ne sont pas exposés au bundle ERP après sauvegarde.</p>
            </aside>

            <section className={cx(styles.col, styles.themeCol)}>
              <div className={styles.colTitle}>Thème global</div>
              {!publicKeyReady && (
                <div className={styles.keyWarning}>
                  <AlertTriangle size={14} />{" "}Clé publique RSA manquante : l'aperçu utilise des données d'exemple pour régler le thème ; le widget ERP réel exigera cette clé pour authentifier ses JWT.
                </div>
              )}
              <div className={styles.fieldGroup}>
                <div className={styles.fieldGroupLabel}><Palette size={14} />{" "}Identité</div>
                <label className={styles.field}>
                  Société{" "}
                  <input value={selectedRow.theme.companyName} onChange={(event) => changeTheme(selectedConnector.id, { companyName: event.target.value })} />
                </label>
                <label className={styles.field}>
                  Police{" "}
                  <select value={selectedRow.theme.fontFamily} onChange={(event) => changeTheme(selectedConnector.id, { fontFamily: event.target.value })}>
                    {fontOptions.map((option) => <option key={option.value} value={option.value}>{option.label}</option>)}
                  </select>
                  <span className={styles.fontCaption}>{selectedRow.theme.fontFamily}</span>
                </label>
              </div>

              <div className={styles.fieldGroup}>
                <div className={styles.fieldGroupLabel}><Monitor size={14} /> Couleurs</div>
                <label className={styles.field}>
                  Couleur primaire
                  <div className={styles.colorField}>
                    <input className={styles.colorInput} type="color" value={selectedRow.theme.primaryColor} onChange={(event) => changeTheme(selectedConnector.id, { primaryColor: event.target.value })} />
                    <input value={selectedRow.theme.primaryColor} onChange={(event) => changeTheme(selectedConnector.id, { primaryColor: event.target.value })} />
                  </div>
                </label>
                <label className={styles.field}>
                  Accent
                  <div className={styles.colorField}>
                    <input className={styles.colorInput} type="color" value={selectedRow.theme.accentColor} onChange={(event) => changeTheme(selectedConnector.id, { accentColor: event.target.value })} />
                    <input value={selectedRow.theme.accentColor} onChange={(event) => changeTheme(selectedConnector.id, { accentColor: event.target.value })} />
                  </div>
                </label>
              </div>

              <div className={styles.fieldGroup}>
                <div className={styles.fieldGroupLabel}><SlidersHorizontal size={14} /> Forme</div>
                <label className={styles.field}>
                  Radius
                  <div className={styles.radiusRow}>
                    <input type="range" min="0" max="28" step="2" value={currentRadius} onChange={(event) => changeTheme(selectedConnector.id, { borderRadius: `${event.target.value}px` })} />
                    <span className={styles.radiusValue}>{currentRadius}px</span>
                  </div>
                </label>
              </div>

              <div className={styles.saveRow}>
                {selectedRow.error && <span className={styles.errorText}>{selectedRow.error}</span>}
                {selectedRow.message && !selectedRow.error && <span className={styles.savedText}>{selectedRow.message}</span>}
                <button type="button" className={styles.saveButton} onClick={() => saveTheme(selectedConnector)} disabled={selectedRow.saving || !selectedRow.dirty}>
                  {selectedRow.saving ? <Spinner size={14} color="#fff" /> : <Save size={14} />} Enregistrer
                </button>
              </div>
            </section>

            <section className={styles.rightCol}>
              <div className={styles.tabs}>
                <button type="button" className={cx(styles.tab, rightTab === "preview" && styles.tabActive)} onClick={() => setRightTab("preview")}>
                  <Eye size={14} /> Aperçu en direct
                </button>
                <button type="button" className={cx(styles.tab, rightTab === "guide" && styles.tabActive)} onClick={() => setRightTab("guide")}>
                  <Code2 size={14} /> Guide d'intégration
                </button>
              </div>

              {/* ── Preview Tab Panel ── */}
              <div className={cx(styles.tabPanel, rightTab === "preview" && styles.tabPanelActive)}>
                <div className={styles.widgetTabs}>
                  {WIDGETS.map((widget) => {
                    const entry = widgetEntry(selectedRow.config, selectedConnector, selectedRow.theme, widget.type);
                    return (
                      <button key={widget.type} type="button" className={cx(styles.widgetTab, previewType === widget.type && styles.widgetTabActive, !entry.enabled && styles.widgetTabMuted)} onClick={() => setPreviewType(widget.type)}>
                        {widget.label}
                      </button>
                    );
                  })}
                </div>
                <div className={styles.stageFrame}>
                  <div className={styles.stageToolbar}>
                    <span className={styles.stageDots}><i /><i /><i /></span>
                    <span className={styles.stageUrl}>erp://{String(connectorName(selectedConnector)).toLowerCase().replace(/\s+/g, "-")}/{preview.config.webComponent}</span>
                  </div>
                  <div className={styles.previewStage} style={{ "--studio-preview-bg": selectedRow.theme.primaryColor }}>
                    <WidgetPreview widget={preview} scope="saas-configurator" />
                  </div>
                </div>
                <div className={styles.stageCaption}><ShieldCheck size={14} /> Ce cadre reflète en direct chaque réglage de thème — c'est le composant réellement servi aux ERP.</div>
              </div>

              {/* ── Integration Guide Tab Panel ── */}
              <div className={cx(styles.tabPanel, rightTab === "guide" && styles.tabPanelActive)}>
                <div className={styles.guideStep}>
                  <div className={styles.guideNum}>1</div>
                  <div className={styles.guideContent}>
                    <h3 className={styles.guideTitle}>Charger le bundle</h3>
                    <p className={styles.guideDesc}>Une seule balise script, une seule fois par page — les trois widgets sont inclus.</p>
                    <div className={styles.codeBlock}>
                      <pre>{setupSnippet()}</pre>
                      <button type="button" className={styles.copyButton} onClick={() => copyText(setupSnippet())}><Copy size={11} /> Copier</button>
                    </div>
                  </div>
                </div>
                <div className={styles.guideStep}>
                  <div className={styles.guideNum}>2</div>
                  <div className={styles.guideContent}>
                    <h3 className={styles.guideTitle}>Placer le widget sélectionné</h3>
                    <p className={styles.guideDesc}>Le composant ci-dessous correspond à l'onglet actif et utilise le thème du connecteur.</p>
                    <div className={styles.codeBlock}>
                      <pre>{widgetSnippet(preview)}</pre>
                      <button type="button" className={styles.copyButton} onClick={() => copyText(widgetSnippet(preview))}><Copy size={11} /> Copier</button>
                    </div>
                  </div>
                </div>
                <div className={styles.guideStep}>
                  <div className={styles.guideNum}>3</div>
                  <div className={styles.guideContent}>
                    <h3 className={styles.guideTitle}>Émettre le token</h3>
                    <p className={styles.guideDesc}>Votre backend ERP signe un JWT de courte durée avec sa propre clé privée et le transmet au widget. AnomalyIQ le vérifie avec la clé publique enregistrée pour ce connecteur.</p>
                    <table className={styles.claimsTable}>
                      <tbody>
                        <tr><th>Claim</th><th>Valeur attendue</th></tr>
                        <tr><td><code>iss</code></td><td><code>inamigt</code> ou issuer configuré</td></tr>
                        <tr><td><code>aud</code></td><td><code>anomalyiq-widgets</code></td></tr>
                        <tr><td><code>externalId</code></td><td><code>inamigt</code></td></tr>
                        <tr><td><code>scope</code></td><td><code>alerts:read anomalies:read score:read</code></td></tr>
                      </tbody>
                    </table>
                    <div className={styles.keyNote}><KeyRound size={14} /> <span><b>Important :</b> Enregistrez la clé publique RSA correspondante dans Intégrations → {connectorName(selectedConnector)} → Clé publique. Le navigateur ne reçoit jamais la clé privée.</span></div>
                  </div>
                </div>
                <div className={styles.guideStep}>
                  <div className={styles.guideNum}>4</div>
                  <div className={styles.guideContent}>
                    <h3 className={styles.guideTitle}>API & paramètres requis — {ANOMALY_WIDGET_TYPES[previewType]?.label}</h3>
                    <p className={styles.guideDesc}>Ce que ce widget appelle sur AnomalyIQ, et les paramètres attendus.</p>
                    {widgetApiDoc(previewType) && (
                      <>
                        <table className={styles.claimsTable}>
                          <tbody>
                            <tr><th>Méthode</th><th>Endpoint</th></tr>
                            {widgetApiDoc(previewType).calls.map((call) => (
                              <tr key={call.path}>
                                <td><code>{call.method}</code></td>
                                <td><code>{call.path}</code><div className={styles.guideDesc} style={{ margin: "3px 0 0" }}>{call.note}</div></td>
                              </tr>
                            ))}
                          </tbody>
                        </table>
                        <p className={styles.guideDesc}>Scope requis : <code>{widgetApiDoc(previewType).scope}</code></p>
                      </>
                    )}
                    {previewType === "anomaly-score" && (
                      scoreFieldsForConnector(selectedConnector) ? (
                        <>
                          <p className={styles.guideDesc}>Champs à saisir pour <b>{connectorName(selectedConnector)}</b> (d'après sa configuration factures) :</p>
                          <table className={styles.claimsTable}>
                            <tbody>
                              <tr><th>Champ</th><th>Libellé</th><th>Type</th><th>Requis</th></tr>
                              {scoreFieldsForConnector(selectedConnector).map((field) => (
                                <tr key={field.name}>
                                  <td><code>{field.name}</code></td>
                                  <td>{field.label}</td>
                                  <td>{field.type}</td>
                                  <td>{field.required ? "oui" : "non"}</td>
                                </tr>
                              ))}
                            </tbody>
                          </table>
                        </>
                      ) : (
                        <p className={styles.guideDesc}>Les champs exacts sont renvoyés en direct par <code>GET /widgets/score-check/schema</code> (amount, date, statut, puis un champ par dimension de regroupement du pipeline factures).</p>
                      )
                    )}
                  </div>
                </div>
              </div>
            </section>
          </div>
        </div>
      )}
    </div>
  );
}

function rowStatusClass(row) {
  if (row?.error) return styles.livePillError;
  if (row?.dirty) return styles.livePillDirty;
  return styles.livePillOk;
}
