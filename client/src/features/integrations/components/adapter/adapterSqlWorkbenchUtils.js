import { BUDGET_ROLES, DOCUMENT_ROLES } from "@/features/integrations/model/adapterWorkbenchModel";
import styles from "./AdapterSqlWorkbench.module.css";

export const cx = (...classes) => classes.filter(Boolean).join(" ");

export function roleDefs(mode) {
  return mode === "budget" ? BUDGET_ROLES : DOCUMENT_ROLES;
}

export function columnRole(mode, state, col) {
  if (mode === "budget" && (state.axisCols || []).includes(col)) return "axis";
  const roles = state.roles || {};
  const found = Object.entries(roles).find(([, column]) => column === col);
  return found ? found[0] : null;
}

export const ROLE_BADGE_CLASS = {
  key: "badgeKey",
  date: "badgeDate",
  amount: "badgeAmount",
  status: "badgeStatus",
  tenant: "badgeTenant",
  axis: "badgeAxis",
  year: "badgeDate",
  allocated: "badgeAmount",
};

export function roleBadgeClass(role) {
  return role ? styles[ROLE_BADGE_CLASS[role]] : styles.badgeDim;
}
