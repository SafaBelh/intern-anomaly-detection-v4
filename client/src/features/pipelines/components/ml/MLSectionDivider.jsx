import { COLORS } from "@/constants/colors";
import styles from "./MLContent.module.css";

export function MLSectionDivider({ label, lucide: LucideComp }) {
  return (
    <div className={styles.sectionDivider}>
      <div className={styles.dividerLineLeft} />
      <span className={styles.dividerLabel}>
        <span>{LucideComp && <LucideComp size={12} color={COLORS.grey400} />}</span>
        {label}
      </span>
      <div className={styles.dividerLineRight} />
    </div>
  );
}
