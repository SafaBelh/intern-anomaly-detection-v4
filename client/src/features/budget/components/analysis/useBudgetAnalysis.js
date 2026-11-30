import { useEffect, useState } from "react";
import { getBudgetAnalysis } from "@/features/budget/api/BudgetApi";
import { budgetAnalysisCache } from "../erpAnalysis/ErpAnalysisModel";

export function useBudgetAnalysis(tenantId, isEngineAdmin, targetDate, connectorId, mode, refresh) {
  const [state, setState] = useState(null);
  useEffect(() => {
    if (!tenantId) { setState(null); return undefined; }
    const key = `${tenantId}|${connectorId || ""}|${mode || ""}|${targetDate}`;
    if (budgetAnalysisCache.has(key)) { setState({ result: budgetAnalysisCache.get(key) }); return undefined; }
    let live = true;
    setState({ loading: true });
    const params = isEngineAdmin ? { adminTenantId: tenantId } : {};
    if (targetDate) params.targetDate = targetDate;
    if (connectorId) params.connectorId = connectorId;
    if (mode) params.mode = mode;
    getBudgetAnalysis(params)
      .then(response => {
        if (!live) {
          return;
        }
        budgetAnalysisCache.set(key, response);
        setState({ result: response });
      })
      .catch(error => { if (live) setState({ error: error.message || "Erreur analyse budget" }); });
    return () => { live = false; };
  }, [tenantId, targetDate, isEngineAdmin, connectorId, mode, refresh]);
  return state;
}
