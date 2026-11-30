import { useEffect, useState } from "react";
import { DangerZoneSection } from "@/shared/ui/DangerZoneSection";
import { Icon } from "@/shared/ui/Icon";
import { PageHeader } from "@/shared/ui/PageHeader";
import { COLORS } from "@/constants/colors";
import { useToast } from "@/contexts/toastContextValue";
import { getAdminConnectors } from "@/features/integrations/api/IntegrationAdminApi";
import { getTenantConnections } from "@/features/tenants/api/tenantsApi";
import { selectAlertsForTenant } from "@/features/alerts/model/alertSelectors";
import { selectPartnersForTenant } from "@/features/integrations/model/erpConnectionSelectors";
import { selectPipelinesForTenant } from "@/features/pipelines/model/pipelineSelectors";
import { selectTenants } from "@/features/tenants/model/tenantSelectors";
import { getTenantCredentials, updateTenantCredentials } from "@/features/tenants/model/tenantCredentials";
import { useSession } from "@/features/auth/model/useSession";
import { useAppSelector } from "@/store/hooks";
import { updatePipelineStore } from "@/features/pipelines/model/pipelineActions";
import { updateTenantStore } from "@/features/tenants/model/tenantActions";
import { logError } from "@/shared/utils/logError";
import {
  ADMIN_NAV,
  EMPTY_CONNECTORS,
  EMPTY_TENANT_CONNECTIONS,
  SETTINGS_DEFAULTS,
  SETTINGS_OPTIONS,
  STATIC_DATA_REPORT,
  TENANT_NAV,
} from "../components/settingsViewConfig";
import {
  Card,
  Field,
  Row,
  SectionHeader,
  Select,
  StaticDataReportTable,
  StatGrid,
  Toggle,
} from "../components/SettingsViewParts";
import { applyVars, stringifyDetail } from "../components/settingsViewUtils";
import styles from "./SettingsView.module.css";

function isPipelineActive(pipeline) {
  return pipeline.status === "actif" || pipeline.status === "ACTIVE" || pipeline.active;
}

function AdminProfileSection({ context }) {
  return (
    <Card>
      <SectionHeader icon="key" title="Profil plateforme" />
      <StatGrid items={[
        { label: "Tenants", value: context.tenants.length.toLocaleString("fr-FR") },
        { label: "Connecteurs", value: context.platformConnectors.length.toLocaleString("fr-FR") },
        { label: "Liens ERP", value: context.platformConnections.length.toLocaleString("fr-FR") },
      ]} />
      <div className={styles.mt16}>
        <Field label="Utilisateur" value={context.user.name} />
        <Field label="Role" value={context.user.role} />
        <Field label="Mode" value="Backend reel" last />
      </div>
    </Card>
  );
}

function TenantProfileSection({ context }) {
  const { activeTenant, saveTenantProfile, setTenantForm, tenantForm } = context;
  return (
    <Card>
      <SectionHeader icon="key" title="Profil tenant" />
      <div className={styles.twoColGrid}>
        <div>
          <div className={styles.fieldHeading}>Nom</div>
          <input className="input-field" value={tenantForm.name} onChange={(e) => setTenantForm((f) => ({ ...f, name: e.target.value }))} />
        </div>
        <div>
          <div className={styles.fieldHeading}>Logo</div>
          <input className="input-field" value={tenantForm.logo} onChange={(e) => setTenantForm((f) => ({ ...f, logo: e.target.value.toUpperCase().slice(0, 4) }))} />
        </div>
        <div>
          <div className={styles.fieldHeading}>Couleur</div>
          <input type="color" value={tenantForm.color} onChange={(e) => setTenantForm((f) => ({ ...f, color: e.target.value }))} className={styles.colorInput} />
        </div>
        <div>
          <div className={styles.fieldHeading}>Mode DB</div>
          <Select value={tenantForm.storage} onChange={(storage) => setTenantForm((f) => ({ ...f, storage }))} options={SETTINGS_OPTIONS.storageModes} />
        </div>
      </div>
      <Field label="Identifiant" value={activeTenant?.id} mono />
      <Row label="Apercu" right={<span className={styles.tenantPreview}><span className={styles.tenantPreviewBadge} ref={(node) => applyVars(node, { "--badge-color": tenantForm.color })}>{tenantForm.logo || "?"}</span>{tenantForm.name}</span>} />
      <button type="button" className={`btn-primary ${styles.btnMt12}`} onClick={saveTenantProfile}>Enregistrer</button>
    </Card>
  );
}

function AccountSection({ context }) {
  const { accountForm, activeTenant, saveAccount, setAccountForm, user } = context;
  return (
    <Card>
      <SectionHeader icon="tenants" title="Mon compte" accent={COLORS.info} />
      <div className={styles.twoColGrid}>
        <div>
          <div className={styles.fieldHeading}>Nom d'utilisateur</div>
          <input className="input-field" value={accountForm.username} onChange={(e) => setAccountForm((f) => ({ ...f, username: e.target.value }))} />
        </div>
        <div>
          <div className={styles.fieldHeading}>Mot de passe</div>
          <input className="input-field" type="password" value={accountForm.password} onChange={(e) => setAccountForm((f) => ({ ...f, password: e.target.value }))} />
        </div>
      </div>
      <Field label="Role" value={user.role === "engine_admin" && activeTenant ? "tenant_admin" : user.role} last />
      <button type="button" className={`btn-primary ${styles.btnMt12}`} onClick={saveAccount}>Enregistrer</button>
    </Card>
  );
}

function TenantsAccessSection({ context }) {
  return (
    <Card>
      <SectionHeader icon="tenants" title="Tenants & acces" accent={COLORS.info} />
      <Row label="Mode de stockage par defaut" description="Applique aux nouveaux tenants." right={<Select value={context.storageMode} onChange={context.setStorageMode} options={SETTINGS_OPTIONS.storageModes} />} />
      <div className={styles.mt14}>
        {context.tenants.map((item) => (
          <Field key={item.id} label={item.name} value={`${item.storage === "dedicated" ? "Base isolee" : "Base partagee"} · ${item.invoiceCount || 0} factures`} />
        ))}
      </div>
    </Card>
  );
}

function ConnectorsSection({ context }) {
  return (
    <Card>
      <SectionHeader icon="integrations" title="Connecteurs ERP" />
      <StatGrid items={[
        { label: "Connecteurs", value: context.platformConnectors.length.toLocaleString("fr-FR") },
        { label: "Connecteurs lies", value: context.connectorIds.size.toLocaleString("fr-FR") },
        { label: "Liens tenants", value: context.platformConnections.length.toLocaleString("fr-FR") },
      ]} />
      <div className={styles.mt16}>
        <Row label="Authentification par defaut" right={<Select value={context.authMode} onChange={context.setAuthMode} options={SETTINGS_OPTIONS.authModes} />} />
        {context.platformConnectors.slice(0, 6).map((connector) => (
          <Field key={connector.id} label={connector.name} value={connector.description || connector.connectorType || "ERP"} />
        ))}
      </div>
    </Card>
  );
}

function ErpSection({ context }) {
  const firstPartner = context.partners[0];
  return (
    <Card>
      <SectionHeader icon="integrations" title="Connexion ERP" />
      <Field label="Statut" value={context.partners.length ? "Connecte" : "Non connecte"} />
      <Field label="Connexions" value={String(context.partners.length)} />
      <Field label="Connecteur" value={firstPartner?.name || "Aucun"} />
      <Field label="ID ERP externe" value={firstPartner?.external_tenant_id || "-"} mono last />
    </Card>
  );
}

function PipelinesSection({ context }) {
  return (
    <Card>
      <SectionHeader icon="pipelines" title="Pipelines" />
      <StatGrid items={[
        { label: "Pipelines", value: context.settingsPipelines.length.toLocaleString("fr-FR") },
        { label: "Actifs", value: context.activePipelineCount.toLocaleString("fr-FR") },
        { label: "Mode par defaut", value: context.pipelineMode === "automated" ? "Auto" : "Manuel" },
      ]} />
      <div className={styles.mt16}>
        <Row label="Mode d'execution par defaut" right={<Select value={context.pipelineMode} onChange={context.setPipelineMode} options={SETTINGS_OPTIONS.pipelineModes} />} />
        {context.settingsPipelines.map((pipeline) => (
          <Row
            key={pipeline.id}
            label={pipeline.name}
            description={`${pipeline.connector || "ERP"} · ${pipeline.status || "actif"}`}
            right={<Toggle value={isPipelineActive(pipeline)} onChange={(next) => { updatePipelineStore(pipeline.id, { status: next ? "actif" : "paused" }); context.toast(next ? "Pipeline active" : "Pipeline mis en pause", "info"); }} />}
          />
        ))}
      </div>
    </Card>
  );
}

function AnomaliesSection({ context }) {
  return (
    <Card>
      <SectionHeader icon="alerts" title={context.isAdmin ? "Moteur anomalies" : "Anomalies"} />
      <Row label="Minimum de factures" description="Nombre minimum requis pour analyser une serie." right={<span className={styles.inlineValue}>{SETTINGS_DEFAULTS.anomalyMinInvoices} fact.</span>} />
      <Row label="Tolerance d'ecart" description="Marge avant signalement d'une anomalie." right={<span className={styles.inlineValue}>{SETTINGS_DEFAULTS.anomalyTolerancePct}%</span>} />
      <Row label="Types affiches" description="Montant inhabituel, frequence inhabituelle, doublon, ecart habituel." right={<span className={styles.inlineHint}>Moteur</span>} last />
    </Card>
  );
}

function BudgetSection({ context }) {
  return (
    <Card>
      <SectionHeader icon="fileText" title="Budget" accent={COLORS.purple} />
      <StatGrid items={[
        { label: "Exercice", value: String(new Date().getFullYear()) },
        { label: "Lignes budget", value: context.settingsBudgets.length.toLocaleString("fr-FR") },
        { label: "Saisonnalite", value: "Auto" },
      ]} />
      <div className={styles.mt16}>
        <Row label="Alertes budget" description="Déduites automatiquement par série selon le rythme, la saisonnalité et la projection moteur." right={<span className={styles.inlineHint}>Moteur</span>} last />
      </div>
    </Card>
  );
}

function NotificationsSection({ context }) {
  return (
    <Card>
      <SectionHeader icon="alerts" title={context.isAdmin ? "Alertes" : "Notifications"} />
      <StatGrid items={[
        { label: "Alertes", value: context.settingsAlerts.length.toLocaleString("fr-FR") },
        { label: "Non lues", value: context.unreadAlerts.toLocaleString("fr-FR") },
        { label: "Canal", value: context.alertChannel === "inapp" ? "In-app" : context.alertChannel },
      ]} />
      <div className={styles.mt16}>
        <Row label="Canal principal" right={<Select value={context.alertChannel} onChange={context.setAlertChannel} options={SETTINGS_OPTIONS.alertChannels} />} />
        <Row label="Marquer tout lu" description="Action locale en attente de raccord backend." right={<button type="button" className="btn-ghost" onClick={() => context.toast("Toutes les alertes marquees comme lues", "success")}>Marquer tout lu</button>} last />
      </div>
    </Card>
  );
}

function DataSection({ context }) {
  return (
    <Card>
      <SectionHeader icon="shield" title="Donnees" />
      <StatGrid items={[
        { label: "Tables locales", value: STATIC_DATA_REPORT.length.toLocaleString("fr-FR") },
        { label: "Lignes detaillees", value: context.localDataRowCount.toLocaleString("fr-FR") },
        { label: "Colonnes exposees", value: context.localDataColumnCount.toLocaleString("fr-FR") },
      ]} />
      <div className={styles.twoColGridMt}>
        <div className={styles.dataSourceBox}>
          <Field label="Source" value="Backend" mono />
          <Field label="Tenants" value={context.tenants.length.toLocaleString("fr-FR")} />
          <Field label="Connecteurs" value={context.platformConnectors.length.toLocaleString("fr-FR")} />
          <Field label={context.isPlatformSettings ? "Budgets" : "Budgets tenant"} value={context.settingsBudgets.length.toLocaleString("fr-FR")} last />
        </div>
        <div className={styles.dataReportBox}>
          <div>
            <div className={styles.dataReportTitle}>Rapport donnees locales</div>
            <div className={styles.dataReportDesc}>Aucune table de demonstration locale n'est exposee.</div>
          </div>
          <button type="button" className={`btn-primary ${styles.exportBtn}`} onClick={context.exportStaticDataReport}>Exporter JSON</button>
        </div>
      </div>
      <div className={styles.reportList}>
        {STATIC_DATA_REPORT.map((table) => <StaticDataReportTable key={table.id} table={table} />)}
      </div>
    </Card>
  );
}

function AppearanceSection({ context }) {
  return (
    <Card>
      <SectionHeader icon="eye" title="Apparence" />
      <Row label="Theme clair" description="Preference locale de demonstration." right={<Toggle value={context.lightMode} onChange={context.setLightMode} />} />
      <Row label="Cartes compactes" description="Reduit visuellement l'espacement." right={<Toggle value={context.compactMode} onChange={context.setCompactMode} />} last />
    </Card>
  );
}

function DangerSection({ context }) {
  return <DangerZoneSection pipelines={context.pipelines} tenant={context.activeTenant} isAdmin={context.isAdmin} toast={context.toast} />;
}

const SETTINGS_SECTION_COMPONENTS = {
  anomalies: AnomaliesSection,
  apparence: AppearanceSection,
  budget: BudgetSection,
  compte: AccountSection,
  connecteurs: ConnectorsSection,
  danger: DangerSection,
  donnees: DataSection,
  erp: ErpSection,
  notifs: NotificationsSection,
  pipelines: PipelinesSection,
  profil_admin: AdminProfileSection,
  profil_tenant: TenantProfileSection,
  tenants: TenantsAccessSection,
};

function SettingsSectionContent({ activeSection, context }) {
  const Section = SETTINGS_SECTION_COMPONENTS[activeSection];
  return Section ? <Section context={context} /> : null;
}

function navIconColor(id, activeSection) {
  if (activeSection === id) return "#fff";
  if (id === "danger") return COLORS.red;
  return COLORS.grey500;
}

function SettingsSidebar({ activeSection, nav, setActiveSection }) {
  return (
    <div className={`glass-card ${styles.sidebar}`}>
      {nav.map(([id, icon, label]) => (
        <button
          key={id}
          type="button"
          onClick={() => setActiveSection(id)}
          className={`${styles.navBtn} ${activeSection === id ? styles.navBtnActive : ""} ${id === "danger" ? styles.navBtnDanger : ""}`}
        >
          <Icon name={icon} size={14} color={navIconColor(id, activeSection)} />
          {label}
        </button>
      ))}
    </div>
  );
}

export function SettingsView() {
  const { user, tenant, isEngineAdmin } = useSession();
  const toast = useToast();
  const tenants = useAppSelector(selectTenants);
  const hasTenantContext = !!tenant?.id;
  const isPlatformSettings = !!isEngineAdmin && !hasTenantContext;
  const isAdmin = isPlatformSettings;
  const [platformConnectors, setPlatformConnectors] = useState(EMPTY_CONNECTORS);
  const [platformConnections, setPlatformConnections] = useState(EMPTY_TENANT_CONNECTIONS);
  useEffect(() => {
    if (!isPlatformSettings) return;
    getAdminConnectors({ size: 200 })
      .then((res) => setPlatformConnectors(res?.content || []))
      .catch((error) => logError("settings.loadAdminConnectors", error));
    getTenantConnections()
      .then((res) => setPlatformConnections(Array.isArray(res) ? res : []))
      .catch((error) => logError("settings.loadTenantConnections", error));
  }, [isPlatformSettings]);
  const activeTenant = hasTenantContext ? tenants.find((item) => item.id === tenant.id) || tenant : null;
  const pipelines = useAppSelector((state) => selectPipelinesForTenant(state, activeTenant?.id));
  const alerts = useAppSelector((state) => selectAlertsForTenant(state, activeTenant?.id));
  const partners = useAppSelector((state) => selectPartnersForTenant(state, activeTenant?.id));
  const credentials = activeTenant ? getTenantCredentials(activeTenant.id, activeTenant) : null;
  const budgets = [];
  const settingsPipelines = pipelines;
  const settingsAlerts = alerts;
  const settingsBudgets = budgets;
  const connectorIds = new Set(platformConnections.map((item) => item.connectorId));

  const nav = isPlatformSettings ? ADMIN_NAV : TENANT_NAV;
  const defaultSection = isPlatformSettings ? "profil_admin" : "profil_tenant";
  const [activeSection, setActiveSection] = useState(defaultSection);
  const [lightMode, setLightMode] = useState(SETTINGS_DEFAULTS.lightMode);
  const [compactMode, setCompactMode] = useState(SETTINGS_DEFAULTS.compactMode);
  const [pipelineMode, setPipelineMode] = useState(SETTINGS_DEFAULTS.pipelineMode);
  const [alertChannel, setAlertChannel] = useState(SETTINGS_DEFAULTS.alertChannel);
  const [storageMode, setStorageMode] = useState(SETTINGS_DEFAULTS.storageMode);
  const [authMode, setAuthMode] = useState(SETTINGS_DEFAULTS.authMode);
  const [tenantForm, setTenantForm] = useState({ name: "", logo: "", color: "#3B82F6", storage: "shared" });
  const [accountForm, setAccountForm] = useState({ username: "", password: "" });

  useEffect(() => {
    setActiveSection(defaultSection);
  }, [defaultSection]);

  useEffect(() => {
    setTenantForm({
      name: activeTenant?.name || "",
      logo: activeTenant?.logo || "",
      color: activeTenant?.color || "#3B82F6",
      storage: activeTenant?.storage || "shared",
    });
    setAccountForm({
      username: credentials?.username || "",
      password: credentials?.password || "",
    });
  }, [
    activeTenant?.color,
    activeTenant?.id,
    activeTenant?.logo,
    activeTenant?.name,
    activeTenant?.storage,
    credentials?.password,
    credentials?.username,
  ]);

  const saveTenantProfile = () => {
    if (!activeTenant) return;
    updateTenantStore(activeTenant.id, tenantForm);
    toast("Profil tenant enregistre", "success");
  };

  const saveAccount = () => {
    if (!activeTenant) return;
    updateTenantCredentials(activeTenant.id, accountForm, activeTenant);
    updateTenantStore(activeTenant.id, { username: accountForm.username });
    toast("Compte mis a jour", "success");
  };

  if (!user) return null;

  const activePipelineCount = settingsPipelines.filter(isPipelineActive).length;
  const unreadAlerts = settingsAlerts.filter((a) => a.status !== "READ" && a.status !== "RESOLVED").length;
  const localDataRowCount = STATIC_DATA_REPORT.reduce((sum, table) => sum + table.rowCount, 0);
  const localDataColumnCount = STATIC_DATA_REPORT.reduce((sum, table) => sum + table.columns.length, 0);

  const exportStaticDataReport = () => {
    const payload = stringifyDetail(STATIC_DATA_REPORT);
    const blob = new Blob([payload], { type: "application/json" });
    const url = URL.createObjectURL(blob);
    const link = document.createElement("a");
    link.href = url;
    link.download = "static-data-report.json";
    link.click();
    URL.revokeObjectURL(url);
    toast("Rapport donnees locales exporte", "success");
  };

  const sectionContext = {
    accountForm,
    activePipelineCount,
    activeTenant,
    alertChannel,
    authMode,
    compactMode,
    connectorIds,
    exportStaticDataReport,
    isAdmin,
    isPlatformSettings,
    lightMode,
    localDataColumnCount,
    localDataRowCount,
    partners,
    pipelineMode,
    pipelines,
    platformConnections,
    platformConnectors,
    saveAccount,
    saveTenantProfile,
    setAccountForm,
    setAlertChannel,
    setAuthMode,
    setCompactMode,
    setLightMode,
    setPipelineMode,
    setStorageMode,
    setTenantForm,
    settingsAlerts,
    settingsBudgets,
    settingsPipelines,
    storageMode,
    tenantForm,
    tenants,
    toast,
    unreadAlerts,
    user,
  };

  return (
    <div className={`fade-up ${styles.root}`}>
      <PageHeader
        eyebrow={isPlatformSettings ? "Configuration" : "Mon espace"}
        title="Parametres"
        subtitle={isPlatformSettings ? "Profil · tenants · pipelines · audit · securite" : "Profil · compte · pipelines · anomalies · budget"}
      />
      <div className={styles.grid}>
        <SettingsSidebar activeSection={activeSection} nav={nav} setActiveSection={setActiveSection} />
        <div key={activeSection} className={styles.contentPane}>
          <SettingsSectionContent activeSection={activeSection} context={sectionContext} />
        </div>
      </div>
    </div>
  );
}
