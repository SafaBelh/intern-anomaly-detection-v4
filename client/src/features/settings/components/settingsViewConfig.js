export const SETTINGS_DEFAULTS = {
  lightMode: true,
  compactMode: false,
  pipelineMode: "manual",
  alertChannel: "email",
  storageMode: "shared",
  authMode: "password",
  anomalyMinInvoices: 6,
  anomalyTolerancePct: 5,
};

export const SETTINGS_OPTIONS = {
  storageModes: [
    ["shared", "Shared"],
    ["isolated", "Isolated"],
  ],
  authModes: [
    ["password", "Mot de passe"],
    ["sso", "SSO"],
  ],
  pipelineModes: [
    ["manual", "Manuel"],
    ["auto", "Automatique"],
  ],
  alertChannels: [
    ["email", "Email"],
    ["webhook", "Webhook"],
    ["none", "Aucun"],
  ],
};

export const STATIC_DATA_REPORT = [];
export const EMPTY_CONNECTORS = [];
export const EMPTY_TENANT_CONNECTIONS = [];

export const ADMIN_NAV = [
  ["profil_admin", "key", "Profil plateforme"],
  ["tenants", "tenants", "Tenants & acces"],
  ["connecteurs", "integrations", "Connecteurs ERP"],
  ["pipelines", "pipelines", "Pipelines"],
  ["anomalies", "alerts", "Moteur anomalies"],
  ["budget", "fileText", "Budget"],
  ["notifs", "alerts", "Alertes"],
  ["donnees", "shield", "Donnees"],
  ["apparence", "eye", "Apparence"],
  ["danger", "shield", "Zone dangereuse"],
];

export const TENANT_NAV = [
  ["profil_tenant", "key", "Profil tenant"],
  ["compte", "tenants", "Mon compte"],
  ["erp", "integrations", "Connexion ERP"],
  ["pipelines", "pipelines", "Pipelines"],
  ["anomalies", "alerts", "Anomalies"],
  ["budget", "fileText", "Budget"],
  ["notifs", "alerts", "Notifications"],
  ["donnees", "shield", "Donnees"],
  ["apparence", "eye", "Apparence"],
  ["danger", "shield", "Zone dangereuse"],
];
