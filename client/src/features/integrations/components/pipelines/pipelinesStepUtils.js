export const getPipelineTheme = (color) => {
  switch (String(color || "").toUpperCase()) {
    case "#D94F3D":
      return "red";
    case "#3B82F6":
      return "blue";
    case "#8B5CF6":
      return "purple";
    case "#14B8A6":
      return "teal";
    case "#F97316":
      return "orange";
    case "#EC4899":
      return "pink";
    default:
      return "gray";
  }
};

// Natural SQL: no alias contract, no CASE, no defensive filters — the roles (clé/date/
// montant/statut) are assigned by clicking the result grid after « Exécuter ».
export const SQL_PLACEHOLDER = `select f.facture_id, f.invoice_date, f.amount, f.status,
       f.centre_code, f.article_code, s.name
from factures f
left join suppliers s on s.supplier_id = f.supplier_id`;
