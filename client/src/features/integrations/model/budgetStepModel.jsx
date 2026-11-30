/* eslint-disable react-refresh/only-export-components */
const FIXED_BUDGET_FORMULA = { mode: "DEFAULT", includeOrders: false, includeFactures: true };

function defaultBudgetTemplate() {
  return {
    enabled: true,
    mode: "BY_AXES",
    budgetSource: { table: "", allocatedAmountColumn: "", dateMode: "NO_DATE", fiscalYearStartMonth: 1, fiscalSourceMode: "MANUAL", fiscalTable: "", fiscalStartColumn: "", fiscalEndColumn: "", fiscalTenantColumn: "", tenantColumn: "", yearColumn: "", startDateColumn: "", endDateColumn: "", dateColumn: "", currencyColumn: "", labelColumn: "" },
    axes: [],
    consumptionSources: [],
    formula: FIXED_BUDGET_FORMULA,
    forecast: { defaultTargetDateMode: "END_OF_YEAR", seasonalityMode: "SERIES", ignoredYears: [], ignoredYearNotes: {} },
    previewSettings: { limit: 50 },
  };
}

export function migrateLegacyBudget(data) {
  const template = defaultBudgetTemplate();
  if (data.budgetSourceTables?.length) template.budgetSource.table = data.budgetSourceTables[0];
  return template;
}

export function deterministicBudgetTemplate(template = defaultBudgetTemplate()) {
  return {
    ...defaultBudgetTemplate(),
    ...template,
    budgetSource: { ...defaultBudgetTemplate().budgetSource, ...template.budgetSource },
    consumptionSources: [],
    formula: FIXED_BUDGET_FORMULA,
    forecast: { ...defaultBudgetTemplate().forecast, ...template.forecast },
    previewSettings: {
      ...defaultBudgetTemplate().previewSettings,
      ...template.previewSettings,
    },
  };
}
