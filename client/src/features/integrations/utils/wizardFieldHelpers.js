import { TABLE_PALETTE } from "@/constants/integrationWizard";
import { INTEGRATION_COLORS } from "@/features/integrations/utils/theme";

const fallbackTableColor = { fill: INTEGRATION_COLORS.red, light: "#fca5a5", dark: "#b33b2d" };
export const getTableColor = (index = 0) => {
  const raw = TABLE_PALETTE[index % Math.max(TABLE_PALETTE.length, 1)] || fallbackTableColor.fill;
  if (typeof raw === "string") return { fill: raw, light: raw, dark: raw };
  return {
    fill: raw?.fill || raw?.color || fallbackTableColor.fill,
    light: raw?.light || raw?.fill || raw?.color || fallbackTableColor.light,
    dark: raw?.dark || raw?.fill || raw?.color || fallbackTableColor.dark,
  };
};
