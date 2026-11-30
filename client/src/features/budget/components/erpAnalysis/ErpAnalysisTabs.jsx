import { useState } from "react";
import { ErpAnalysisHeader } from "./ErpAnalysisHeader";
import { ErpKindTab } from "./ErpKindTab";
import { ErpPrevisionsTab } from "./ErpPrevisionsTab";
import { ErpSyntheseTab } from "./ErpSyntheseTab";
import { iso } from "./ErpAnalysisModel";
import { useBudgetAnalysis } from "../analysis/useBudgetAnalysis";
import styles from "./ErpAnalysisTabs.module.css";

export default function ErpAnalysisTabs({ tab, tenantId, isEngineAdmin, connectorId, mode }) {
  const [targetMode, setTargetMode] = useState("END_OF_YEAR");
  const [customDate, setCustomDate] = useState("");
  const [refresh, setRefresh] = useState(0);
  const targetDate = (() => {
    const now = new Date();
    if (targetMode === "TODAY") return iso(now);
    if (targetMode === "END_OF_MONTH") return iso(new Date(now.getFullYear(), now.getMonth() + 1, 0));
    if (targetMode === "CUSTOM" && customDate) return customDate;
    return "";
  })();
  const state = useBudgetAnalysis(tenantId, isEngineAdmin, targetDate, connectorId, mode, refresh);
  if (!tenantId) return null;

  const result = state?.result;
  const needsSelection = result?.status === "needs_selection";
  const configured = result && result.configured !== false;

  return (
    <div className={styles.root}>
      <ErpAnalysisHeader
        tab={tab}
        result={result}
        state={state}
        targetMode={targetMode}
        setTargetMode={setTargetMode}
        customDate={customDate}
        setCustomDate={setCustomDate}
        setRefresh={setRefresh}
      />
      {configured && !needsSelection && !state?.loading && !state?.error && (
        <>
          {(tab === "engage" || tab === "factureEnCours" || tab === "liquide") && <ErpKindTab result={result} kindKey={tab} />}
          {tab === "synthese" && <ErpSyntheseTab result={result} />}
          {tab === "previsions" && <ErpPrevisionsTab result={result} />}
        </>
      )}
    </div>
  );
}
