// Pure model for the contract-adapter SQL workbench: the wizard state it edits
// (pasted SQL + roles clicked on the result grid + status buckets + dimension labels)
// and the mapping to/from the backend PipelineTemplateDTO fields the deploy path reads.
//
// Key principle: the pasted SELECT is NEVER rewritten. The contract (key/date/amount/
// status) is expressed as ROLES pointing at the query's real output columns, and the
// status classification as a value→class map (Provisoire/Final/Rejeté buckets) — no
// aliases, no CASE, no regex demanded from the configurateur.

export const DOCUMENT_ROLES = [
  { id: "key", label: "Clé source", short: "CLÉ", hint: "Identifiant stable et unique de la ligne (curseur + dédoublonnage + réconciliation)." },
  { id: "date", label: "Date", short: "DATE", hint: "Date du document — axe du curseur incrémental." },
  { id: "amount", label: "Montant", short: "MONTANT", hint: "Le montant que le moteur surveille." },
  { id: "status", label: "Statut", short: "STATUT", hint: "Colonne de statut — classée ensuite en Provisoire / Final / Rejeté." },
  { id: "tenant", label: "Tenant", short: "TENANT", hint: "Colonne d'identifiant tenant (base partagée uniquement)." },
];

export const BUDGET_ROLES = [
  { id: "axis", label: "Axe (pointeur)", short: "AXE", hint: "Colonne d'axe budgétaire (centre, article…) — plusieurs possibles.", multi: true },
  { id: "year", label: "Année", short: "ANNÉE", hint: "L'exercice budgétaire (ex : 2026)." },
  { id: "allocated", label: "Montant alloué", short: "ALLOUÉ", hint: "Le plafond alloué — la seule valeur budgétaire importée (engagé/liquidé sont dérivés des Documents)." },
  { id: "tenant", label: "Tenant", short: "TENANT", hint: "Colonne d'identifiant tenant (base partagée uniquement)." },
];

/** Dimension columns = every output column not consumed by a single-value role. */
export function dimensionColumns(columns = [], roles = {}) {
  const taken = new Set(Object.values(roles).filter(Boolean));
  return (columns || []).filter((c) => !taken.has(c));
}

/**
 * Derives the backend PipelineTemplateDTO fields from the workbench state, with REAL
 * column names (no alias contract). Dimensions ride the existing extraFields pipe
 * ({column, alias}) so they are selected, normalized into extra_data and groupable.
 */
export function buildDocumentTemplateFields(state) {
  const roles = state.roles || {};
  const statusMap = state.statusMap || {};
  const dims = dimensionColumns(state.adapterColumns, roles);
  const provisional = Object.keys(statusMap).filter((v) => statusMap[v] === "PROVISIONAL");
  const finals = Object.keys(statusMap).filter((v) => statusMap[v] === "FINAL");
  const label = (c) => state.dimLabels?.[c]?.trim() || c;
  // Budget pointer: the AXIS NAME (the dimension's label — the vocabulary shared with the
  // budget wizard's axes, e.g. "centre") goes in budgetAxisCols; budgetAxisColumns maps each
  // axis name to THIS pipeline's real column (e.g. centre → sercbu). Same mechanism as the
  // engine's buildBudgetAxisKey expects — facture, commande and budget key on the same names.
  // Budget pointer columns = the explicit picks, minus any that are a single-value role.
  // Do NOT require dims/adapterColumns membership: those can be stale/empty at import or deploy,
  // which would silently drop the pointer and produce a GLOBAL-only budget (the INAMI bug).
  const takenByRole = new Set(Object.values(roles).filter(Boolean));
  const pointerCols = (state.budgetAxisCols || []).filter((c) => c && !takenByRole.has(c));
  return {
    adapterSql: state.adapterSql || "",
    sourceKeyColumn: roles.key || "",
    tenantColumn: roles.tenant || "",
    importStatusColumn: roles.status || "",
    // The engine imports provisional ∪ final; values classed Rejeté (and unknown
    // values) are never pulled — and a provisional that flips to one of them is
    // soft-removed by the key-based reconcile.
    provisionalStatuses: provisional,
    finalStatuses: finals,
    importStatuses: [],
    fieldMappings: {
      date: roles.date || "",
      amount: roles.amount || "",
      status: roles.status || "",
    },
    extraFields: dims.map((column) => ({ column, alias: label(column) })),
    groupByCols: (state.groupByCols || []).filter((c) => dims.includes(c)),
    budgetAxisCols: pointerCols.map(label),
    budgetAxisColumns: Object.fromEntries(pointerCols.map((c) => [label(c), c])),
    // Legacy guided-mode artifacts stay empty in adapter mode.
    tables: [],
    joins: [],
    conditions: [],
  };
}

/**
 * Rebuilds the workbench state from persisted DTO fields (connector reopened, or a
 * connector JSON imported by the assistant). The result grid itself comes back with
 * the next « Exécuter », but roles/buckets/labels/pickers must survive a reopen.
 */
export function hydrateAdapterState(pl = {}) {
  // `fieldMappings` (plural) from the wizard/import preset; `fieldMapping` (singular) from the
  // backend-persisted standalone config — accept either so deep-edit reopens with roles intact.
  const fm = pl.fieldMapping || pl.fieldMappings || {};
  const roles = {
    key: pl.sourceKeyColumn || undefined,
    date: fm.date || undefined,
    amount: fm.amount || undefined,
    status: pl.importStatusColumn || fm.status || undefined,
    tenant: pl.tenantColumn || undefined,
    // Explicit UI state (same wizard session) wins over the DTO-derived roles.
    ...pl.roles,
  };
  Object.keys(roles).forEach((k) => { if (!roles[k]) delete roles[k]; });
  const statusMap = { ...pl.statusMap };
  (pl.provisionalStatuses || []).forEach((v) => { statusMap[v] = statusMap[v] || "PROVISIONAL"; });
  (pl.finalStatuses || []).forEach((v) => { statusMap[v] = "FINAL"; });
  const extras = Array.isArray(pl.extraFields) ? pl.extraFields : [];
  const dimLabels = { ...pl.dimLabels };
  extras.forEach((e) => {
    if (e?.column && e?.alias && e.alias !== e.column && !dimLabels[e.column]) dimLabels[e.column] = e.alias;
  });
  let adapterColumns = [...Object.values(roles), ...extras.map((e) => e?.column).filter(Boolean)].filter(Boolean);
  if (Array.isArray(pl.adapterColumns) && pl.adapterColumns.length) {
    adapterColumns = pl.adapterColumns;
  }
  // The workbench tracks the pointer picks as RAW columns; the DTO stores axis names +
  // the name→column map. Recover the raw columns from budgetAxisColumns when present.
  let budgetAxisCols = [];
  if (pl.budgetAxisColumns && Object.keys(pl.budgetAxisColumns).length) {
    budgetAxisCols = Object.values(pl.budgetAxisColumns);
  } else if (Array.isArray(pl.budgetAxisCols)) {
    budgetAxisCols = pl.budgetAxisCols;
  }
  return {
    adapterSql: pl.adapterSql || "",
    adapterColumns: [...new Set(adapterColumns)],
    roles,
    statusMap,
    dimLabels,
    groupByCols: Array.isArray(pl.groupByCols) ? pl.groupByCols : [],
    budgetAxisCols,
  };
}

const DATE_VALUE = /^\d{4}-\d{2}-\d{2}([ T]|$)/;
const NUMBER_VALUE = /^-?\d+([.,]\d+)?$/;

export function suggestDocumentRoles(columns = [], rows = []) {
  const roles = {};
  const values = (col) => rows.map((r) => r?.[col]).filter((v) => v != null && v !== "");
  const allMatch = (col, re) => {
    const vs = values(col);
    return vs.length > 0 && vs.every((v) => re.test(String(v)));
  };
  const byName = (res) => columns.find((c) => res.some((re) => re.test(c)) && !Object.values(roles).includes(c));

  const dateByValue = columns.find((c) => allMatch(c, DATE_VALUE));
  roles.date = dateByValue || byName([/dat$/i, /date/i]);

  const amountCandidates = columns.filter(
    (c) => c !== roles.date && allMatch(c, NUMBER_VALUE) && values(c).some((v) => /[.,]\d+/.test(String(v))),
  );
  roles.amount = amountCandidates.find((c) => /mnt|amount|montant|liq|brut|net/i.test(c)) || amountCandidates[0]
    || byName([/mnt/i, /amount/i, /montant/i]);

  const keyCandidates = columns.filter((c) => c !== roles.date && c !== roles.amount);
  roles.key = keyCandidates.find((c) => {
    const vs = values(c);
    return /(^|_)(id|ser|key|num)/i.test(c) && vs.length > 1 && new Set(vs).size === vs.length;
  });

  roles.status = columns.find((c) => /sta(tus|tut)?$|intsta|status/i.test(c) && !Object.values(roles).includes(c));

  Object.keys(roles).forEach((k) => { if (!roles[k]) delete roles[k]; });
  return roles;
}

export function hydrateBudgetAdapterState(src = {}, axes = []) {
  const roles = {
    year: src.yearColumn || undefined,
    allocated: src.allocatedAmountColumn || undefined,
    tenant: src.tenantColumn || undefined,
  };
  Object.keys(roles).forEach((k) => { if (!roles[k]) delete roles[k]; });
  const axisCols = (axes || []).map((a) => a?.budgetColumn).filter(Boolean);
  return {
    adapterSql: src.adapterSql || "",
    adapterColumns: Array.isArray(src.adapterColumns) && src.adapterColumns.length
      ? src.adapterColumns
      : [...axisCols, ...Object.values(roles)].filter(Boolean),
    roles,
    axisCols,
    dimLabels: Object.fromEntries((axes || []).filter((a) => a?.budgetColumn && a?.label && a.label !== a.budgetColumn).map((a) => [a.budgetColumn, a.label])),
  };
}

export function buildBudgetSourcePatch(state) {
  return {
    adapterSql: state.adapterSql || "",
    adapterColumns: state.adapterColumns || [],
    allocatedAmountColumn: state.roles?.allocated || "",
    yearColumn: state.roles?.year || "",
    tenantColumn: state.roles?.tenant || "",
    dateMode: "YEAR_COLUMN",
  };
}

export function buildBudgetAxes(state) {
  // key = the axis NAME (label if given, else the column). The document pipelines must use
  // the same names on their pointer dimensions — that's how consumption aligns to allocation.
  return (state.axisCols || []).map((c) => {
    const name = state.dimLabels?.[c]?.trim() || c;
    return { key: name, label: name, budgetColumn: c, type: "string" };
  });
}

export function suggestBudgetRoles(columns = [], rows = []) {
  const roles = {};
  const values = (col) => rows.map((r) => r?.[col]).filter((v) => v != null && v !== "");
  roles.year = columns.find((c) => /year|annee|exe(rcice)?$|budexe/i.test(c))
    || columns.find((c) => { const vs = values(c); return vs.length > 0 && vs.every((v) => /^(19|20)\d{2}$/.test(String(v))); });
  roles.allocated = columns.find((c) => c !== roles.year && /allou|allocat|budget|initial|mnt/i.test(c) && values(c).every((v) => NUMBER_VALUE.test(String(v))))
    || columns.find((c) => c !== roles.year && values(c).length > 0 && values(c).every((v) => NUMBER_VALUE.test(String(v))));
  Object.keys(roles).forEach((k) => { if (!roles[k]) delete roles[k]; });
  return roles;
}
