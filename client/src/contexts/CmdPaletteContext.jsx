import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import { createPortal } from "react-dom";
import { CornerDownLeft, Search } from "lucide-react";
import { Icon } from "@/shared/ui/Icon";
import { COLORS } from "@/constants/colors";
import { useSession } from "@/features/auth/model/useSession";
import { selectAlertsForTenant } from "@/features/alerts/model/alertSelectors";
import { selectPipelinesForTenant } from "@/features/pipelines/model/pipelineSelectors";
import { useAppSelector } from "@/store/hooks";
import { CmdPaletteContext } from "@/contexts/commandPaletteContextValue";
import styles from "./CmdPaletteContext.module.css";

export function CmdPaletteProvider({ children, onNavigate }) {
  const [open, setOpen] = useState(false);
  const openPalette = useCallback(() => setOpen(true), []);
  const closePalette = useCallback(() => setOpen(false), []);
  const value = useMemo(() => ({ open, openPalette, closePalette, onNavigate }), [open, openPalette, closePalette, onNavigate]);
  return (
    <CmdPaletteContext.Provider value={value}>
      {children}
      {open && <CommandPaletteModal onClose={closePalette} onNavigate={onNavigate} />}
    </CmdPaletteContext.Provider>
  );
}
function CommandPaletteModal({ onClose, onNavigate }) {
  const { tenant, isEngineAdmin } = useSession();
  const [q, setQ] = useState("");
  const inputRef = useRef(null);
  const [idx, setIdx] = useState(0);
  const alerts = useAppSelector((state) => selectAlertsForTenant(state, tenant?.id));
  const pipelines = useAppSelector((state) => selectPipelinesForTenant(state, tenant?.id));
  useEffect(() => { inputRef.current?.focus(); }, []);
  useEffect(() => { setIdx(0); }, [q]);

  const navItems = [
    { type: "nav", label: "Vue d'ensemble", icon: "dashboard", page: "dashboard" },
    { type: "nav", label: "Pipelines", icon: "pipelines", page: "pipelines" },
    { type: "nav", label: "Explorateur de factures", icon: "explorer", page: "explorer" },
    { type: "nav", label: "Anomalies", icon: "anomalies", page: "anomalies" },
    { type: "nav", label: "Alertes", icon: "bell", page: "alerts" },
    { type: "nav", label: "Intégrations", icon: "plug", page: "integrations" },
    ...(isEngineAdmin ? [{ type: "nav", label: "Tenants", icon: "tenants", page: "tenants" }] : []),
    { type: "nav", label: "Paramètres", icon: "gear", page: "settings" },
  ];

  const ql = q.toLowerCase().trim();
  const results = ql.length === 0 ? navItems.slice(0, 6) : [
    ...navItems.filter(n => n.label.toLowerCase().includes(ql)),
    ...pipelines.filter(p => p.name.toLowerCase().includes(ql) || p.connector.toLowerCase().includes(ql))
      .slice(0, 3).map(p => ({ type: "pipeline", label: p.name, sub: `Pipeline · ${p.connector}`, icon: "pipelines", pipelineId: p.id })),
    ...alerts.filter(a => a.message.toLowerCase().includes(ql))
      .slice(0, 3).map(a => ({ type: "alert", label: a.message, sub: `Alerte · ${a.severity}`, icon: "bell", page: "alerts" })),
  ];

  const handleSelect = (r) => {
    if (r.page) onNavigate(r.page);
    onClose();
  };
  const handleKey = (e) => {
    if (e.key === "ArrowDown") { e.preventDefault(); setIdx(i => Math.min(i + 1, results.length - 1)); }
    if (e.key === "ArrowUp") { e.preventDefault(); setIdx(i => Math.max(i - 1, 0)); }
    if (e.key === "Enter" && results[idx]) handleSelect(results[idx]);
    if (e.key === "Escape") onClose();
  };

  const typeColors = { nav: COLORS.info, pipeline: COLORS.purple, alert: COLORS.warning };
  const typeLabels = { nav: "Navigation", pipeline: "Pipeline", alert: "Alerte" };

  return createPortal(
    <div className={styles.overlay}>
      <button type="button" className={styles.backdrop} aria-label="Fermer" onClick={onClose} />
      <div className={`scale-in ${styles.modal}`}>
        <div className={styles.inputRow}>
          <Search size={16} color={COLORS.grey400} />
          <input
            ref={inputRef}
            value={q}
            onChange={e => setQ(e.target.value)}
            onKeyDown={handleKey}
            placeholder="Rechercher — factures, pipelines, alertes, pages…"
            className={styles.input}
          />
          <kbd className={styles.escKey}>ESC</kbd>
        </div>
        <div className={styles.results}>
          {results.length === 0 ? (
            <div className={styles.empty}>Aucun résultat pour « {q} »</div>
          ) : (
            <div className={styles.resultList}>
              {results.map((r, i) => (
                <button
                  key={`${r.type}-${r.label}`}
                  onClick={() => handleSelect(r)}
                  onMouseEnter={() => setIdx(i)}
                  className={`${styles.resultButton} ${i === idx ? styles.selected : ""}`}
                >
                  <div className={`${styles.typeIcon} ${styles[r.type]}`}>
                    <Icon name={r.icon} size={14} color={typeColors[r.type]} />
                  </div>
                  <div className={styles.resultText}>
                    <div className={`${styles.resultLabel} ${r.anomaly ? styles.anomaly : ""}`}>{r.label}</div>
                    {r.sub && <div className={styles.resultSub}>{r.sub}</div>}
                  </div>
                  <span className={`${styles.typeBadge} ${styles[r.type]}`}>{typeLabels[r.type]}</span>
                  {i === idx && <CornerDownLeft size={12} color={COLORS.grey400} />}
                </button>
              ))}
            </div>
          )}
        </div>
        <div className={styles.footer}>
          <span><kbd className={styles.footerKey}>↑↓</kbd> naviguer</span>
          <span><kbd className={styles.footerKey}>↵</kbd> ouvrir</span>
          <span><kbd className={styles.footerKey}>⌘K</kbd> pour rouvrir</span>
        </div>
      </div>
    </div>,
    document.body
  );
}
