import {
  AlertTriangle,
  Award,
  BrainCircuit,
  ChevronRight,
  Database,
  FlaskConical,
  Loader2,
  Sparkles,
  Table2,
  X,
} from "lucide-react";
import { PIPELINE_DEFS } from "@/constants/integrationWizard";
import { SeriesProfilerDetail } from "./SeriesProfilerDetail";
import { cx, fmtNum, scoreTone } from "./SeriesProfilerModalUtils";
import { useSeriesProfilerModal } from "./useSeriesProfilerModal";
import styles from "./SeriesProfilerModal.module.css";

export function SeriesProfilerModal({ open, onClose, data, tenant, onApplyGlobal, onApplyTenant }) {
  const profiler = useSeriesProfilerModal({ open, data, tenant, onApplyGlobal, onApplyTenant });

  if (!open) return null;

  return (
    <div className={styles.overlay}>
      <div className={styles.page}>
        <div className={styles.hero}>
          <div className={styles.heroIcon}><BrainCircuit size={22} /></div>
          <div className={styles.heroText}>
            <div className={styles.heroTitle}>
              Analyse avancée des séries
              {tenant && <span className={styles.tenantBadge}>{tenant.label || tenant.id}</span>}
            </div>
            <div className={styles.heroSubtitle}>
              Toutes les combinaisons de regroupement, notées sur vos données réelles — stabilité des montants, rythme, saisonnalité, couverture.
            </div>
          </div>
          {profiler.profile && (
            <div className={styles.heroStats}>
              <div className={styles.heroStat}>
                <span className={styles.heroStatValue}>{fmtNum(profiler.profile.rowsAnalyzed)}</span>
                <span className={styles.heroStatLabel}>documents analysés</span>
              </div>
              <div className={styles.heroStat}>
                <span className={styles.heroStatValue}>{profiler.profile.dateSpan?.from?.slice(0, 7)} → {profiler.profile.dateSpan?.to?.slice(0, 7)}</span>
                <span className={styles.heroStatLabel}>{profiler.profile.dateSpan?.months} mois d'historique</span>
              </div>
              <div className={styles.heroStat}>
                <span className={styles.heroStatValue}>{profiler.profile.combos?.length}</span>
                <span className={styles.heroStatLabel}>regroupements évalués</span>
              </div>
            </div>
          )}
          <div className={styles.windowControl}>
            <span className={styles.windowLabel}>Période analysée</span>
            <div className={styles.windowBtns}>
              {[{ v: 2, l: "2 ans" }, { v: 4, l: "4 ans" }, { v: 8, l: "8 ans" }, { v: 0, l: "Tout" }].map((o) => (
                <button
                  key={o.v}
                  type="button"
                  className={cx(styles.windowBtn, profiler.lookbackYears === o.v && styles.windowBtnActive)}
                  onClick={() => profiler.setLookbackYears(o.v)}
                >
                  {o.l}
                </button>
              ))}
            </div>
            {profiler.profile?.window?.from && profiler.profile.window.droppedRows > 0 && (
              <span className={styles.windowNote}>
                depuis {profiler.profile.window.from.slice(0, 7)} · {fmtNum(profiler.profile.window.droppedRows)} ligne(s) ancienne(s) ignorée(s)
              </span>
            )}
          </div>
          <button type="button" className={styles.closeButton} onClick={onClose}><X size={18} /></button>
        </div>

        {profiler.provenance && (
          <div className={styles.provenance}>
            <span className={styles.provTitle}><Database size={11} /> Vos données</span>
            <span className={styles.provGroup}>
              <Table2 size={11} className={styles.provIcon} />
              {(profiler.provenance.tables || []).map((table) => <span key={table} className={cx("mono", styles.provTable)}>{table}</span>)}
            </span>
            <span className={styles.provGroup}>
              <span className={styles.provRole}>date <b className="mono">{profiler.provenance.roles?.date}</b></span>
              <span className={styles.provRole}>montant <b className="mono">{profiler.provenance.roles?.amount}</b></span>
              {(profiler.provenance.dimensions || []).map((dimension) => (
                <span key={dimension.column} className={styles.provDim}>
                  {dimension.label === dimension.column ? "" : `${dimension.label} `}<b className="mono">{dimension.column}</b>
                </span>
              ))}
            </span>
          </div>
        )}

        <div className={styles.tabBar}>
          {profiler.pipelineKeys.map((key) => {
            const def = PIPELINE_DEFS[key];
            const label = def?.label || (data.customPipelines || []).find((cp) => cp.id === key)?.label || key;
            return (
              <button
                key={key}
                type="button"
                className={cx(styles.tab, key === profiler.activeKey && styles.tabActive)}
                onClick={() => profiler.setActiveKey(key)}
              >
                {label}
              </button>
            );
          })}
          {profiler.loading && (
            <span className={styles.loadingChip}><Loader2 size={12} className={styles.spin} /> calcul en cours…</span>
          )}
        </div>

        {profiler.error && (
          <div className={styles.errorBox}>
            <AlertTriangle size={14} />
            <pre className={styles.errorText}>{profiler.error}</pre>
          </div>
        )}

        {!profiler.profile && !profiler.error && (
          <div className={styles.loadingScreen}>
            <FlaskConical size={34} className={styles.loadingIcon} />
            <div className={styles.loadingTitle}>Profilage statistique des données sources…</div>
            <div className={styles.loadingHint}>
              Lecture des documents, construction de chaque regroupement candidat, calcul des scores de qualité de série (CV robuste, rythme, saisonnalité, couverture).
            </div>
          </div>
        )}

        {profiler.profile && (
          <div className={styles.body}>
            <div className={styles.leaderboard}>
              <div className={styles.panelTitle}><Award size={13} /> Classement des regroupements</div>
              {profiler.profile.combos.map((combo, index) => {
                const isFocus = profiler.focus && combo.id === profiler.focus.id;
                const isBest = index === 0;
                const isCurrent = combo.id === profiler.currentComboId;
                return (
                  <button
                    key={combo.id}
                    type="button"
                    className={cx(styles.comboRow, isFocus && styles.comboRowActive)}
                    onClick={() => profiler.setFocusCombo(combo.columns)}
                  >
                    <span className={styles.comboRank}>#{index + 1}</span>
                    <span className={styles.comboMain}>
                      <span className={styles.comboLabel}>
                        {combo.label}
                        {isBest && <span className={styles.bestBadge}><Sparkles size={9} /> Recommandé</span>}
                        {isCurrent && <span className={styles.currentBadge}>Actuel</span>}
                      </span>
                      <span className={styles.comboBar}>
                        <span className={cx(styles.comboBarFill, styles[`tone_${scoreTone(combo.score)}`])} style={{ width: `${Math.min(100, combo.score)}%` }} />
                      </span>
                      <span className={styles.comboMeta}>{combo.viableSeriesCount} séries viables · couverture {combo.coverage} % · {fmtNum(combo.groupCount)} groupes</span>
                    </span>
                    <span className={cx(styles.comboScore, styles[`text_${scoreTone(combo.score)}`])}>{combo.score}</span>
                    <ChevronRight size={13} className={styles.comboChevron} />
                  </button>
                );
              })}
              <div className={styles.formulaNote}>{profiler.profile.scoreFormula}</div>
            </div>

            <SeriesProfilerDetail
              profile={profiler.profile}
              focus={profiler.focus}
              reco={profiler.reco}
              applied={profiler.applied}
              tenant={tenant}
              applyGlobal={profiler.applyGlobal}
              applyTenant={profiler.applyTenant}
            />
          </div>
        )}
      </div>
    </div>
  );
}
