import { useEffect, useState } from "react";
import { COLORS } from "@/constants/colors";
import { getPipelineSeries, updatePipelineSeriesConfig } from "@/features/pipelines/api/pipelinesApi";
import { useToast } from "@/contexts/toastContextValue";
import { logError } from "@/shared/utils/logError";

/*
 Per-series tolerance editor for the pipeline config modal. The pipeline carries a
 default tolerance; each series can override it (montant % and jours). Backend:
 GET /pipelines/{id}/series + PUT /pipelines/{id}/series/{sid}/config. Works for
 tenant and admin context (same endpoints the workspace uses).
*/
export function PipelineSeriesTolerance({ pipelineId, tenantId, defaultTolerancePct = 10, defaultToleranceDays = 10 }) {
  const toast = useToast();
  const [series, setSeries] = useState(null); // null = loading
  const [edits, setEdits] = useState({});
  const [savingId, setSavingId] = useState(null);

  useEffect(() => {
    if (!pipelineId) return;
    let live = true;
    setSeries(null);
    setEdits({});
    getPipelineSeries(pipelineId, { size: 500, adminTenantId: tenantId })
      .then((res) => { if (live) setSeries(res?.content || res || []); })
      .catch((e) => { if (live) { setSeries([]); logError("seriesTolerance.load", e); } });
    return () => { live = false; };
  }, [pipelineId, tenantId]);

  const valueOf = (s, field, fallback) => {
    const e = edits[s.id];
    if (e?.[field] != null && e[field] !== "") return e[field];
    return s[field] ?? fallback;
  };
  const setEdit = (id, field, value) =>
    setEdits((p) => ({ ...p, [id]: { ...p[id], [field]: value } }));

  const save = async (s) => {
    setSavingId(s.id);
    try {
      const tolerancePct = Number(valueOf(s, "tolerancePct", defaultTolerancePct));
      const toleranceDays = Number(valueOf(s, "toleranceDays", defaultToleranceDays));
      await updatePipelineSeriesConfig(pipelineId, s.id, { tolerancePct, toleranceDays, adminTenantId: tenantId });
      setSeries((prev) => prev.map((x) => (x.id === s.id ? { ...x, tolerancePct, toleranceDays } : x)));
      setEdits((p) => { const n = { ...p }; delete n[s.id]; return n; });
      toast(`Tolérance mise à jour — ${s.name || s.displayName || "série"}`, "success");
    } catch (e) {
      toast(e.message || "Mise à jour impossible", "error");
    } finally {
      setSavingId(null);
    }
  };

  if (series === null) return <div style={hint}>Chargement des séries…</div>;
  if (series.length === 0) return <div style={hint}>Aucune série — lancez le pipeline d'abord pour en générer.</div>;

  return (
    <div style={{ display: "flex", flexDirection: "column", gap: 8 }}>
      <div style={hint}>
        Tolérance par série (montant % et jours). Une valeur ici remplace la tolérance globale du
        pipeline pour cette série uniquement.
      </div>
      <div style={{ border: `1px solid ${COLORS.grey200}`, borderRadius: 10, overflow: "hidden", maxHeight: 320, overflowY: "auto" }}>
        {series.map((s, i) => {
          const dirty = !!edits[s.id];
          return (
            <div key={s.id} style={{ ...row, borderTop: i === 0 ? "none" : `1px solid ${COLORS.grey100}` }}>
              <div style={{ flex: 1, minWidth: 0 }}>
                <div style={{ fontWeight: 600, fontSize: 12, color: COLORS.grey900, overflow: "hidden", textOverflow: "ellipsis", whiteSpace: "nowrap" }}>
                  {s.name || s.displayName || s.groupKey || s.id}
                </div>
                <div style={{ fontSize: 10, color: COLORS.grey400 }}>
                  {s.count ?? s.documentCount ?? 0} docs{s.flagged ? " · ⚠ flag" : ""}
                </div>
              </div>
              <label style={fieldLbl}>
                ± %{" "}
                <input type="number" min="0" max="100" value={valueOf(s, "tolerancePct", defaultTolerancePct)}
                  onChange={(e) => setEdit(s.id, "tolerancePct", e.target.value)} style={numInput} />
              </label>
              <label style={fieldLbl}>
                ± jours{" "}
                <input type="number" min="0" value={valueOf(s, "toleranceDays", defaultToleranceDays)}
                  onChange={(e) => setEdit(s.id, "toleranceDays", e.target.value)} style={numInput} />
              </label>
              <button disabled={!dirty || savingId === s.id} onClick={() => save(s)}
                className="btn btn-primary" style={{ padding: "5px 12px", fontSize: 11, opacity: dirty ? 1 : 0.45 }}>
                {savingId === s.id ? "…" : "OK"}
              </button>
            </div>
          );
        })}
      </div>
    </div>
  );
}

const hint = { fontSize: 11, color: COLORS.grey500 };
const row = { display: "flex", alignItems: "center", gap: 10, padding: "9px 12px" };
const fieldLbl = { display: "flex", flexDirection: "column", fontSize: 9, color: COLORS.grey400, gap: 2, textTransform: "uppercase", letterSpacing: ".04em" };
const numInput = { width: 62, padding: "5px 7px", borderRadius: 7, border: `1px solid ${COLORS.grey200}`, fontSize: 12 };
