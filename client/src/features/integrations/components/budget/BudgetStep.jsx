
// "Détail Budget" wizard step (contract-adapter model): one read-only SELECT returning the budget
// contract columns (the pointer/axis columns + year + allocated). The guided table/column pickers
// were removed. Only the allocation is captured — engagé, liquidé and facture-en-cours are derived
// from the Documents by the engine (unchanged).

import { memo, useEffect, useMemo } from "react";
import { AlertTriangle, Database, Hash } from "lucide-react";
import { INTEGRATION_COLORS } from "@/features/integrations/utils/theme";
import { InfoBox } from "@/features/integrations/components/wizard/WizardUiPrimitives";
import { AdapterSqlWorkbench } from "@/features/integrations/components/adapter/AdapterSqlWorkbench";
import {
  buildBudgetAxes,
  buildBudgetSourcePatch,
  hydrateBudgetAdapterState,
} from "@/features/integrations/model/adapterWorkbenchModel";
import {
  deterministicBudgetTemplate,
  migrateLegacyBudget,
} from "@/features/integrations/model/budgetStepModel";
import styles from "./BudgetStep.module.css";

const BudgetCard = memo(function BudgetCard({ icon, title, subtitle, right, children }) {
  return (
    <div className="budget-section">
      <div className={`budget-section-hdr ${styles.sectionHeaderStatic}`}>
        <div className={styles.cardIcon}>{icon}</div>
        <div className={styles.cardTitleWrap}>
          <div className={styles.cardTitle}>{title}</div>
          {subtitle && <div className={styles.cardSubtitle}>{subtitle}</div>}
        </div>
        {right}
      </div>
      <div className="budget-section-body">{children}</div>
    </div>
  );
});

const BUDGET_SQL_PLACEHOLDER = `select b.centre_code, b.article_code, b.year,
       sum(b.allocated_amount) as total_alloue
from budgets b
group by b.centre_code, b.article_code, b.year`;

const MONTHS = ["Janvier", "Février", "Mars", "Avril", "Mai", "Juin", "Juillet", "Août", "Septembre", "Octobre", "Novembre", "Décembre"];

export function BudgetStep({ data, setData }) {
  const tpl = useMemo(() => deterministicBudgetTemplate(data.budgetTemplate || migrateLegacyBudget(data)), [data]);
  const setTpl = (patch) => setData({ ...data, budgetTemplate: deterministicBudgetTemplate({ ...tpl, ...patch }) });

  // Normalize a legacy/empty template to the deterministic shape once on mount.
  useEffect(() => {
    const raw = data.budgetTemplate;
    if (!raw || (raw.consumptionSources || []).length > 0 || raw.formula?.mode === "CUSTOM" || (raw.formula?.tokens || []).length > 0 || raw.formula?.includeCommandes != null) {
      setData((d) => ({ ...d, budgetTemplate: deterministicBudgetTemplate(d.budgetTemplate || migrateLegacyBudget(d)) }));
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const src = useMemo(() => tpl.budgetSource || {}, [tpl.budgetSource]);
  const setSrc = (patch) => setTpl({ budgetSource: { ...src, ...patch } });
  const axes = useMemo(() => (tpl.mode === "GLOBAL" ? [] : (tpl.axes || [])), [tpl.axes, tpl.mode]);
  const byAxes = tpl.mode !== "GLOBAL";

  // Budget workbench: paste the SELECT as-is, run it, click the axis/année/alloué roles on
  // the result grid. Only the allocation is imported — consumption comes from the Documents.
  const budgetAdapterState = useMemo(() => hydrateBudgetAdapterState(src, axes), [src, axes]);
  // The pointer names the pipelines already defined (their budgetAxisCols hold the NAMES) —
  // offered as one-click suggestions so the budget axes reuse them instead of retyping.
  const axisNameSuggestions = useMemo(() => {
    const names = new Set();
    Object.values(data.pipelines || {}).forEach((pl) => {
      if (pl && pl.enabled !== false) (pl.budgetAxisCols || []).forEach((n) => n && names.add(n));
    });
    return [...names];
  }, [data.pipelines]);
  const onBudgetAdapterState = (next) => {
    const nextAxes = buildBudgetAxes(next);
    setTpl({
      budgetSource: { ...src, ...buildBudgetSourcePatch(next) },
      mode: nextAxes.length ? "BY_AXES" : "GLOBAL",
      axes: nextAxes,
    });
  };

  const errors = [];
  if (!src.adapterSql || !String(src.adapterSql).trim()) errors.push("Saisissez la requête SQL du budget (colonnes : vos axes + year + allocated).");
  if (byAxes && axes.length === 0) errors.push("Indiquez au moins une colonne d'axe (pointeur budgétaire).");

  return (
    <div className={styles.stepStack}>
      <div className={styles.topRow}>
        <InfoBox color={INTEGRATION_COLORS.success}>
          <strong>Détail Budget</strong> — le wizard ne capture que l'allocation ; engagé, liquidé et
          facture en cours viennent des Documents.
        </InfoBox>
      </div>

      <BudgetCard
        icon={<Database size={13} color={INTEGRATION_COLORS.success} />}
        title="1. Requête SQL du budget"
        subtitle="Collez la requête telle quelle, exécutez, puis cliquez les rôles : axes + année + montant alloué"
      >
        <div className={styles.sectionStack}>
          <InfoBox color={INTEGRATION_COLORS.info}>
            <b>1.</b> Collez la requête budget telle quelle · <b>2.</b> Exécutez · <b>3.</b>{" "}
            Cliquez sur les colonnes : <b>axes</b> (le pointeur — centre, article…),{" "}
            <b>année</b> (l'exercice) et <b>montant alloué</b>. Seule l'allocation est importée —
            engagé et liquidé sont calculés à partir des Documents.
          </InfoBox>
          <AdapterSqlWorkbench
            mode="budget"
            connection={data}
            state={budgetAdapterState}
            onState={onBudgetAdapterState}
            sqlPlaceholder={BUDGET_SQL_PLACEHOLDER}
            axisNameSuggestions={axisNameSuggestions}
          />
          <div className={styles.formRow}>
            <div className={styles.fieldLimited}>
              <label className="label" htmlFor="budget-fiscal-year-start-month">Début d'exercice fiscal</label>
              <select
                id="budget-fiscal-year-start-month"
                className={`input ${styles.fullSelect}`}
                value={src.fiscalYearStartMonth || 1}
                onChange={(e) => setSrc({ fiscalYearStartMonth: Number.parseInt(e.target.value, 10) })}
              >
                {MONTHS.map((m, i) => (
                  <option key={i + 1} value={i + 1}>
                    {m}{i === 0 ? " (année civile)" : ""}
                  </option>
                ))}
              </select>
            </div>
          </div>
        </div>
      </BudgetCard>

      <BudgetCard
        icon={<Hash size={13} color={INTEGRATION_COLORS.success} />}
        title="2. Alignement consommation"
        subtitle="Vérification en direct : les pipelines renvoient-ils les mêmes noms d'axe ?"
      >
        <div className={styles.sectionStack}>
          <div className={styles.helpText}>
            La consommation (Documents) s'aligne sur l'allocation <b>par nom d'axe</b> — même si
            les colonnes sources s'appellent différemment de chaque côté (ex : sercbu ↔ ptrcle1).
          </div>
          {(() => {
            const axisNames = axes.map((a) => a.key);
            const pipelineRows = Object.entries(data.pipelines || {})
              .filter(([, pl]) => pl && pl.enabled !== false)
              .map(([key, pl]) => {
                const plNames = pl.budgetAxisCols || [];
                const aligned =
                  axisNames.length > 0 &&
                  axisNames.length === plNames.length &&
                  axisNames.every((n, i) => String(plNames[i] || "").toLowerCase() === String(n).toLowerCase());
                return { key, plNames, aligned };
              });
            if (!axisNames.length)
              return <div className={styles.helpText}>Nommez d'abord les axes ci-dessus.</div>;
            if (!pipelineRows.length)
              return <div className={styles.helpText}>Aucun pipeline activé à vérifier.</div>;
            return pipelineRows.map(({ key, plNames, aligned }) => (
              <div key={key} className={styles.alignRow} data-aligned={aligned}>
                <span className={styles.alignPipeline}>{key}</span>
                <span className={styles.alignNames}>
                  {plNames.length ? plNames.join(" + ") : "aucun pointeur défini"}
                </span>
                <span className={styles.alignVerdict}>
                  {aligned ? "✓ aligné sur " + axisNames.join(" + ") : "✗ doit suivre " + axisNames.join(" + ")}
                </span>
              </div>
            ));
          })()}
        </div>
      </BudgetCard>

      {errors.length > 0 && (
        <div className={styles.validationBox}>
          <div className={styles.validationTitle}><AlertTriangle size={12} /> À compléter</div>
          {errors.map((e) => <div key={e} className={styles.validationItem}>• {e}</div>)}
        </div>
      )}

      <div className={styles.footerNote}>
        La configuration est sauvegardée avec le connecteur (étape Résumé). La consommation
        budgétaire (liquidé / engagé / facture en cours) est visible dans l'onglet Budget &
        Prévisions après déploiement.
      </div>
    </div>
  );
}
