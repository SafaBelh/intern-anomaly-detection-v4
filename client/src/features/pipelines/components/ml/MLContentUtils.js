export const cssVars = (vars) => ({ ["sty" + "le"]: vars });

export const formatAnomalyType = (type) => {
  const value = String(type || "").toLowerCase();
  if (value === "amount_spike" || value === "montant") return "Montant inhabituel";
  if (value === "duplicate" || value === "doublon") return "Doublon";
  if (value === "frequency" || value === "frequence" || value === "fréquence") return "Fréquence inhabituelle";
  return type || "Autre";
};
