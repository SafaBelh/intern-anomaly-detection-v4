import { useCallback, useEffect, useRef, useState } from "react";
import { ChevronDown, Database, FileBarChart, Plus, RotateCcw, Settings2, Zap } from "lucide-react";
import { resolveIdentityColor } from "@/utils/stableColors";
import styles from "@/features/integrations/pages/IntegrationsView.module.css";

export function IntegrationFamilyCascade({ familyKey, members, onEdit, onReport, onDisconnect, onDuplicate, onSyncFamily }) {
  const [open, setOpen] = useState(true);
  const [drawn, setDrawn] = useState(false);
  const [shown, setShown] = useState(false);
  const treeRef = useRef(null);
  const outerRef = useRef(null);
  const original = members.find(m => m.id === familyKey) || members[0];
  const familyName = (original.name || "ERP").replace(/\s*[—-]\s*(nouvelle|autre)\s+base.*/i, "").trim();

  const playCascade = useCallback(() => {
    setDrawn(false);
    setShown(false);
    requestAnimationFrame(() => {
      setDrawn(true);
      setTimeout(() => setShown(true), 150);
    });
  }, []);

  const updateOuterHeight = useCallback((isOpen) => {
    if (!outerRef.current || !treeRef.current) return;
    if (isOpen) {
      outerRef.current.style.maxHeight = (treeRef.current.scrollHeight + 20) + "px";
      outerRef.current.style.opacity = "1";
    } else {
      outerRef.current.style.maxHeight = "0px";
      outerRef.current.style.opacity = "0";
    }
  }, []);

  useEffect(() => {
    updateOuterHeight(open);
    if (open) playCascade();
  }, [open, members.length, updateOuterHeight, playCascade]);

  return (
    <div className={styles.familyWrap}>
      <div className={styles.familyRoot}>
        <button type="button" className={styles.familyRootToggle} aria-expanded={open} onClick={() => setOpen(value => !value)}>
          <div className={styles.familyRootLogo} style={{ background: resolveIdentityColor(original.color, original.id, original.name) }}>
            {original.logo || original.name?.slice(0, 2) || "?"}
          </div>
          <div className={styles.familyRootInfo}>
            <div className={styles.familyRootTop}>
              <span className={styles.familyRootName}>{familyName}</span>
              <span className={styles.familyCountPill}>{members.length} bases</span>
            </div>
            <div className={styles.familyRootDesc}>{original.description}</div>
            <div className={styles.familyRootBadges}>
              {original.authType && <span className={styles.cardBadge}>{original.authType}</span>}
              {original.category && <span className={styles.cardBadge}>{original.category.toUpperCase()}</span>}
              <span className={styles.familyHintTop}>— configuration partagée par toutes les bases</span>
            </div>
          </div>
          <div className={`${styles.famChevron} ${open ? styles.famChevronOpen : ""}`}><ChevronDown size={14} /></div>
        </button>
        <div className={styles.familyRootActions} role="toolbar" aria-label={`Actions ${familyName}`}>
          <button className={styles.famBtn} onClick={() => onEdit({ ...original, __familyModel: true })}><Settings2 size={13} /> Configurer le modèle</button>
          <button className={styles.famBtn} onClick={() => onReport(original)}><FileBarChart size={13} /> Rapport global</button>
          <button className={`${styles.famBtn} ${styles.famBtnPrimary}`} onClick={() => onDuplicate(original)}><Plus size={13} /> Ajouter une base</button>
        </div>
      </div>

      <div ref={outerRef} className={`${styles.familyTreeOuter} ${open ? "" : styles.familyTreeOuterClosed}`}>
        <div ref={treeRef} className={`${styles.familyTree} ${drawn ? styles.familyTreeDrawn : ""}`}>
          {members.map((connector, i) => (
            <div key={connector.id} className={`${styles.baseRow} ${shown ? styles.baseRowShown : ""}`} style={{ transitionDelay: `${i * 90}ms` }}>
              <div className={styles.baseIcon}><Database size={14} /></div>
              <div className={styles.baseInfo}>
                <div className={styles.baseTopLine}>
                  <span className={styles.baseLabel}>{connector.name}</span>
                  {connector.status === "connected" && <><span className={styles.baseStatusDot} /><span className={styles.baseStatusText}>Connecté</span></>}
                </div>
                <div className={styles.baseMeta}>
                  {connector.jdbcUrl && <span className={styles.baseUrl}>{connector.jdbcUrl}</span>}
                  {connector.tenants?.length > 0 && <><span className={styles.baseDot} /><span>{connector.tenants.length} tenants</span></>}
                </div>
              </div>
              <div className={styles.baseActions}>
                <button className={styles.baseIconBtn} title="Configurer" onClick={() => onEdit(connector)}><Settings2 size={13} /></button>
                <button className={styles.baseIconBtn} title="Rapport" onClick={() => onReport(connector)}><FileBarChart size={13} /></button>
                <button className={styles.baseIconBtn} title="Resynchroniser" onClick={() => onSyncFamily(connector)}><RotateCcw size={13} /></button>
                <button className={`${styles.baseIconBtn} ${styles.baseIconBtnDanger}`} title="Déconnecter cette base" onClick={() => onDisconnect(connector.id)}><Zap size={13} /></button>
              </div>
            </div>
          ))}
          <button className={`${styles.addBaseRow} ${shown ? styles.addBaseRowShown : ""}`} style={{ transitionDelay: `${members.length * 90}ms` }} onClick={() => onDuplicate(original)}>
            <Plus size={14} /> Ajouter une autre base de {familyName}
          </button>
        </div>
      </div>
    </div>
  );
}
