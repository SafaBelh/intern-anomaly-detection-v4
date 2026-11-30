import { useCallback, useState } from "react";
import { Icon } from "@/shared/ui/Icon";
import { COLORS } from "@/constants/colors";
import { ToastCtx } from "@/contexts/toastContextValue";
import styles from "./ToastContext.module.css";

export function ToastProvider({ children }) {
  const [toasts, setToasts] = useState([]);
  const removeToast = useCallback((id) => setToasts((p) => p.filter((t) => t.id !== id)), []);
  const toast = useCallback((msg, type = "info") => {
    const id = Date.now();
    setToasts((p) => [...p, { id, msg, type }]);
    setTimeout(() => removeToast(id), 3500);
  }, [removeToast]);
  const colors = {
    success: COLORS.success,
    info: COLORS.info,
    warning: COLORS.warning,
    error: COLORS.red,
  };
  const toneClass = (type) => styles[type] || styles.info;
  return (
    <ToastCtx.Provider value={toast}>
      {children}
      <div className={styles.toastStack}>
        {toasts.map((t) => {
          let icon;
          if (t.type === "success") {
            icon = <Icon name="check" size={15} color={colors.success} />;
          } else if (t.type === "error") {
            icon = <Icon name="x" size={15} color={colors.error} />;
          } else {
            icon = <Icon name="alerts" size={15} color={colors[t.type] || COLORS.info} />;
          }
          return (
            <div
              key={t.id}
              className={`fade-in ${styles.toast} ${toneClass(t.type)}`}
            >
              <span className={styles.toastIcon}>{icon}</span>
              {t.msg}
            </div>
          );
        })}
      </div>
    </ToastCtx.Provider>
  );
}
