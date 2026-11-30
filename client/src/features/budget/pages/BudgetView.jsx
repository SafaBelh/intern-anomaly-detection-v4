import styles from "./BudgetView.module.css";
import { COLORS } from "@/constants/colors";
import ErpAnalysisTabs from "@/features/budget/components/erpAnalysis/ErpAnalysisTabs";
import { CURRENT_EXERCISE_YEAR, formatCompactCurrency, formatCurrency } from "@/features/budget/utils/budgetHelpers";
import { BudgetAlertsBanner, KpiTile, SectionLabel, SeasonalRiskBanner } from "@/features/budget/components/analysis/BudgetWidgets";
import { TrendAreaChart } from "@/features/budget/components/charts/BudgetProjectionCharts";
import { BudgetConnectorBar, CommandesBudgetPanel, ErpBudgetPanel, GlobalAdminDashboard, GlobalBudgetTable, SeriesBudgetPanel, SimulationPanel } from "@/features/budget/components/panels/BudgetPanels";
import { Globe, Lightbulb } from "lucide-react";
import { ANALYSIS_TABS } from "./BudgetViewModel";
import { useBudgetViewModel } from "./useBudgetViewModel";

function consumptionAccentFor(rate) {
  if (rate > 100) return COLORS.red;
  if (rate > 90) return COLORS.warning;
  return COLORS.success;
}

function BudgetHeaderTitle({ model, selectedTenantSubtitle }) {
  return (
    <div>
      <div className={styles.headerKicker}>
        <div className={styles.headerLine} />
        <span className={styles.headerEyebrow}>{model.showGlobalDashboard ? "Pilotage" : "Budget"}</span>
      </div>
      <h2 className={styles.title}>
        {model.showGlobalDashboard ? "Vue Globale — Tous les Tenants" : "Budget & Prévisions"}
      </h2>
      <p className={styles.subtitle}>
        {model.showGlobalDashboard
          ? `Moteur — ${model.adminTenants.length} organisations · exercice ${CURRENT_EXERCISE_YEAR}`
          : `Démo · Suivi saisonnalisé · Gardien budgétaire${selectedTenantSubtitle}`
        }
      </p>
    </div>
  );
}

function BudgetHeaderActions({ model }) {
  return (
    <div className={styles.headerActions}>
      {model.isEngineAdmin && (
        <div className={styles.tenantSelectShell}>
          <Globe size={13} color={model.adminTenantId ? COLORS.grey500 : COLORS.red} className={styles.tenantSelectIcon} />
          <select
            value={model.adminTenantId}
            onChange={e => model.handleSelectTenant(e.target.value)}
            className={`${styles.tenantSelect} ${model.adminTenantId ? "" : styles.tenantSelectGlobal}`}
          >
            <option value="">Vue globale</option>
            {model.adminTenants.map(t => <option key={t.id} value={t.id}>{t.name}</option>)}
          </select>
        </div>
      )}

      {model.isEngineAdmin && model.adminTenantId && (
        <button onClick={() => model.handleSelectTenant("")} className={styles.globalBackButton}>
          <Globe size={13} /> Vue globale
        </button>
      )}
    </div>
  );
}

function BudgetTabs({ model }) {
  if (model.showGlobalDashboard || !model.budgetContextReady) return null;
  return (
    <div className={styles.tabsOuter}>
      <div className={styles.tabsList}>
        {model.tabs.map(t => {
          const active = model.tab === t.id;
          const badge = t.id === "alertes" ? model.budgetRisks.length : 0;
          return (
            <button key={t.id} onClick={() => model.setTab(t.id)} className={`${styles.tabButton} ${active ? styles.tabButtonActive : ""}`}>
              {t.label}
              {badge > 0 && (
                <span className={`${styles.tabBadge} ${active ? styles.tabBadgeActive : ""}`}>{badge}</span>
              )}
            </button>
          );
        })}
      </div>
    </div>
  );
}

export function BudgetView() {
  const model = useBudgetViewModel();
  const consumptionAccent = consumptionAccentFor(model.consumptionRate);
  const selectedTenantSubtitle = model.selectedTenantName ? ` · ${model.selectedTenantName}` : "";

  return (
    <div className={styles.root}>
      <div className={styles.header}>
        <BudgetHeaderTitle model={model} selectedTenantSubtitle={selectedTenantSubtitle} />
        <BudgetHeaderActions model={model} />
      </div>

      <BudgetTabs model={model} />

      {model.showGlobalDashboard && (
        <GlobalAdminDashboard
          tenants={model.adminTenants}
          allInvoices={model.allTenantInvoices}
          historicalInvoices={model.historicalInvoices}
          onSelectTenant={model.handleSelectTenant}
        />
      )}

      {!model.showGlobalDashboard && !model.budgetContextReady && (
        <div className={`card ${styles.budgetLoadingCard}`}>
          <div className={styles.budgetLoadingTitle}>Chargement du périmètre budget</div>
          <div className={styles.budgetLoadingText}>Préparation des connecteurs ERP et du mode budgétaire avant affichage.</div>
        </div>
      )}

      {!model.showGlobalDashboard && model.budgetContextReady && (
        <>
          {model.budgetConnectors.length > 1 && (
            <BudgetConnectorBar
              connectors={model.budgetConnectors}
              connectorId={model.budgetConnectorId}
              onSelect={(id) => model.setBudgetConnectorId(id)}
            />
          )}
          {model.needsBudgetConnectorSelection && (
            <div className={`card ${styles.emptyAlertCard}`}>
              <div className={styles.emptyAlertTitle}>Sélectionnez un connecteur budget</div>
              <div className={styles.emptyAlertText}>Choisissez un connecteur budget ci-dessus pour afficher ce tab.</div>
            </div>
          )}
          {!model.needsBudgetConnectorSelection && ANALYSIS_TABS.has(model.tab) && (
            <ErpAnalysisTabs tab={model.tab} tenantId={model.selectedTenantId} isEngineAdmin={model.isEngineAdmin} connectorId={model.budgetConnectorId} />
          )}
          {!model.needsBudgetConnectorSelection && model.tab === "alertes" && model.isErpBudget && (
            model.budgetRisks.length > 0
              ? <BudgetAlertsBanner risks={model.budgetRisks} />
              : (
                <div className={`card ${styles.emptyAlertCard}`}>
                  <div className={styles.emptyAlertTitle}>Aucune alerte budgétaire active</div>
                  <div className={styles.emptyAlertText}>Tous les pointeurs sont sous le seuil de risque de dépassement.</div>
                </div>
              )
          )}
          {!model.needsBudgetConnectorSelection && model.tab === "suivi" && (
            <ErpBudgetPanel tenantId={model.selectedTenantId} isEngineAdmin={model.isEngineAdmin} connectorId={model.budgetConnectorId} mode={model.budgetMode} />
          )}
          {!model.isErpBudget && !model.connectorsLoading && !ANALYSIS_TABS.has(model.tab) && (
            <div className={styles.kpiGrid}>
              <KpiTile label="Total Réalisé" value={formatCurrency(model.totalRealized)} sub={`Sur ${model.allMonths.slice(-12).length} mois glissants`} accent={model.ecart > 0 ? COLORS.red : COLORS.success} delay={0} />
              <KpiTile label="Budget Total" value={formatCurrency(model.totalBudget)} sub="Calculé sur historique N-1 / N-2" delay={60} />
              <KpiTile label="Écart" value={`${model.ecart > 0 ? "+" : ""}${formatCompactCurrency(model.ecart)}`} sub={model.ecart > 0 ? "Dépassement global" : "Économie globale"} accent={model.ecart > 0 ? COLORS.red : COLORS.success} delay={120} />
              <KpiTile label="Taux de consommation" value={`${model.consumptionRate.toFixed(1)}%`} sub={`${model.exceededCount} série(s) dépassée(s)`} accent={consumptionAccent} delay={180} />
            </div>
          )}

          {!model.needsBudgetConnectorSelection && model.tab === "suivi" && (
            <>
              {!model.isErpBudget && !model.connectorsLoading && <SeasonalRiskBanner risks={model.seasonalRisks} />}

              {!model.isErpBudget && !model.connectorsLoading && (
                <div className={`card ${styles.chartCard}`}>
                  <SectionLabel n="1">Évolution mensuelle — Réalisé vs Budget</SectionLabel>
                  <TrendAreaChart trendData={model.trendData} />
                  <div className={styles.chartLegend}>
                    {[
                      { color: COLORS.red, label: "Dépenses Réelles", dash: false },
                      { color: COLORS.grey400, label: "Budget Mensuel Moyen", dash: true },
                    ].map(l => (
                      <div key={l.label} className={styles.chartLegendItem}>
                        <svg width="24" height="10">
                          <line x1="0" y1="5" x2="24" y2="5" stroke={l.color} strokeWidth="2" strokeDasharray={l.dash ? "4 3" : "0"} />
                        </svg>
                        <span className={styles.chartLegendText}>{l.label}</span>
                      </div>
                    ))}
                  </div>
                </div>
              )}

              {!model.isErpBudget && !model.connectorsLoading && (
                <GlobalBudgetTable
                  seriesStats={model.seriesStats}
                  onSelectSeries={s => { model.setSelectedSeries(s); model.setSeriesBudgetInput(""); model.setTab("serie"); }}
                  flaggedSuppliers={model.flaggedSuppliers}
                  onToggleFlag={model.handleToggleFlag}
                  invoices={model.invoices}
                />
              )}

              {Object.keys(model.customBudgets).length > 0 && (
                <div className={styles.resetRow}>
                  <button onClick={() => model.setCustomBudgets({})} className={styles.manualBudgetResetButton}>Réinitialiser tous les budgets manuels</button>
                </div>
              )}
            </>
          )}

          {!model.needsBudgetConnectorSelection && (model.tab === "serie" || model.tab === "facture-analyse") && (
            <div className={styles.seriesStack}>
              <div className={`card ${styles.seriesSelectorCard}`}>
                <div className={styles.seriesSelectorColumn}>
                  <label className={styles.fieldLabel} htmlFor="budget-series-select">Sélectionner une série</label>
                  <select
                    id="budget-series-select"
                    className={styles.seriesSelect}
                    value={model.selectedSeries?.name || ""}
                    onChange={e => {
                      const s = model.seriesStats.find(x => x.name === e.target.value) || null;
                      model.setSelectedSeries(s);
                      model.setSeriesBudgetInput("");
                    }}
                  >
                    <option value="">— Choisir un fournisseur / série —</option>
                    {model.seriesStats.map(s => (
                      <option key={s.name} value={s.name}>
                        {s.name} · {formatCurrency(s.currentYearTotal)} / {formatCurrency(s.annualBudget)}{s.exceeded ? " · Dépassement" : ""}
                      </option>
                    ))}
                  </select>
                </div>

                {model.selectedSeries && <div className={styles.seriesDivider} />}

                {model.selectedSeries && (
                  <div className={styles.seriesSelectorColumn}>
                    <label className={styles.fieldLabel} htmlFor="budget-series-annual-budget">Budget annuel — {model.selectedSeries.name}</label>
                    <div className={styles.budgetInputRow}>
                      <input
                        id="budget-series-annual-budget"
                        type="number"
                        className={styles.budgetInput}
                        placeholder={String(model.selectedSeries.autoAnnualBudget)}
                        value={model.seriesBudgetInput}
                        onChange={e => model.setSeriesBudgetInput(e.target.value)}
                      />
                      <span className={styles.currencySuffix}>€ / an</span>
                      {model.seriesBudgetInput !== "" && (
                        <button className={styles.autoBudgetButton} onClick={() => model.setSeriesBudgetInput("")}>Auto</button>
                      )}
                    </div>
                    <div className={styles.budgetHelperText}>
                      {model.seriesBudgetInput === ""
                        ? `Budget auto : ${formatCurrency(model.selectedSeries.autoAnnualBudget)}`
                        : `Auto : ${formatCurrency(model.selectedSeries.autoAnnualBudget)}`}
                    </div>
                  </div>
                )}
              </div>

              {!model.selectedSeries && (
                <div className={styles.seriesInfoBox}>
                  <Lightbulb size={16} color={COLORS.info} />
                  <span>
                    <strong className={styles.seriesInfoStrong}>Mode Analyse par Série</strong> — Sélectionnez un fournisseur ci-dessus.
                    Le système calculera la prévision saisonnière mensuelle et vous alertera sur les mois à risque.
                  </span>
                </div>
              )}

              {model.selectedSeries && (
                <SeriesBudgetPanel
                  key={model.selectedSeries.name}
                  series={model.selectedSeries}
                  invoices={model.invoices}
                  historicalInvoices={model.historicalInvoices}
                  allMonths={model.allMonths}
                  budgetInput={model.seriesBudgetInput}
                  autoAnnualBudget={model.selectedSeries.autoAnnualBudget}
                />
              )}
            </div>
          )}

          {!model.needsBudgetConnectorSelection && model.tab === "simulation" && (
            <SimulationPanel invoices={model.invoices} seriesStats={model.seriesStats} historicalInvoices={model.historicalInvoices} />
          )}

          {!model.needsBudgetConnectorSelection && (model.tab === "commandes" || model.tab === "commande-analyse") && (
            <div style={{ display: "flex", flexDirection: "column", gap: 16 }}>
              <CommandesBudgetPanel commandes={model.commandes} invoices={model.invoices} budgetSeries={model.commandBudgetSeries} />
            </div>
          )}
        </>
      )}
    </div>
  );
}
