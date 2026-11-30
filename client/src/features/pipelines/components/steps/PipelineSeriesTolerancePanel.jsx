import { COLORS } from "@/constants/colors";
import { PipelineSeriesTolerance } from "./PipelineSeriesTolerance";

export function PipelineSeriesTolerancePanel({ pipelineId, tenantId, defaultTolerancePct, defaultToleranceDays }) {
  if (!pipelineId) return null;

  return (
    <div style={{ marginTop: 18, paddingTop: 16, borderTop: `1px solid ${COLORS.grey100}` }}>
      <div style={{ fontSize: 12, fontWeight: 800, color: COLORS.grey700, textTransform: "uppercase", letterSpacing: ".05em", marginBottom: 10 }}>
        Tolérance par série
      </div>
      <PipelineSeriesTolerance
        pipelineId={pipelineId}
        tenantId={tenantId}
        defaultTolerancePct={defaultTolerancePct}
        defaultToleranceDays={defaultToleranceDays}
      />
    </div>
  );
}
