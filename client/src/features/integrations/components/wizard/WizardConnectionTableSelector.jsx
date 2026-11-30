import { CheckCircle2 } from "lucide-react";
import { INTEGRATION_COLORS } from "@/features/integrations/utils/theme";

export function WizardConnectionTableSelector({
  allTables,
  filteredTables,
  shownTables,
  tableQuery,
  tableSearch,
  setTableSearch,
  selectedTables,
  onToggleTable,
  onSelectFiltered,
  onClear,
}) {
  return (
    <div>
      <div
        style={{
          display: "flex",
          alignItems: "center",
          justifyContent: "space-between",
          marginBottom: 8,
          gap: 8,
          flexWrap: "wrap",
        }}
      >
        <div>
          <div className="label" style={{ marginBottom: 2 }}>
            Tables disponibles
          </div>
          <div style={{ fontSize: 10, color: INTEGRATION_COLORS.g400 }}>
            {allTables.length} tables détectées
            {tableQuery ? ` · ${filteredTables.length} filtrée(s)` : ""} · {" "}
            {selectedTables.length} sélectionnée(s)
          </div>
        </div>
        <div style={{ display: "flex", gap: 6 }}>
          <button className="btn btn-ghost" onClick={onSelectFiltered} style={{ fontSize: 10, padding: "4px 10px" }}>
            {tableQuery ? "Tout (filtré)" : "Tout"}
          </button>
          <button className="btn btn-ghost" onClick={onClear} style={{ fontSize: 10, padding: "4px 10px" }}>
            Effacer
          </button>
        </div>
      </div>
      <input
        value={tableSearch}
        onChange={(e) => setTableSearch(e.target.value)}
        className="input"
        placeholder="Rechercher une table par nom…"
        aria-label="Rechercher une table par nom"
        style={{ fontSize: 11, marginBottom: 8 }}
      />
      <div
        className="scroll"
        style={{
          border: "1px solid #e5e7eb",
          borderRadius: 12,
          overflow: "hidden",
          maxHeight: 320,
          overflowY: "auto",
        }}
      >
        {shownTables.length === 0 && (
          <div style={{ padding: "14px", fontSize: 11, color: INTEGRATION_COLORS.g400 }}>
            Aucune table ne correspond à « {tableSearch} ».
          </div>
        )}
        {shownTables.map((t, i) => {
          const sel = selectedTables.includes(t.name);
          const columnLabel = t.cols?.length ? `${t.cols.length} cols` : "";
          let rowCountLabel = "";
          if (typeof t.rowCount === "number") {
            rowCountLabel = columnLabel ? ` · ${t.rowCount.toLocaleString()} lignes` : `${t.rowCount.toLocaleString()} lignes`;
          }
          let rowBackground = "#fff";
          if (sel) {
            rowBackground = "rgba(217,79,61,.04)";
          } else if (i % 2 === 0) {
            rowBackground = "rgba(248,247,245,.5)";
          }
          return (
            <button
              type="button"
              key={t.name}
              onClick={() => onToggleTable(t.name)}
              style={{
                display: "flex",
                alignItems: "center",
                gap: 10,
                width: "100%",
                padding: "9px 14px",
                cursor: "pointer",
                background: rowBackground,
                border: "none",
                borderBottom: i < shownTables.length - 1 ? "1px solid rgba(0,0,0,.04)" : "none",
                outline: "none",
                textAlign: "left",
                fontFamily: "inherit",
              }}
            >
              <div
                style={{
                  width: 18,
                  height: 18,
                  borderRadius: 5,
                  border: `2px solid ${sel ? INTEGRATION_COLORS.red : INTEGRATION_COLORS.g300}`,
                  background: sel ? INTEGRATION_COLORS.red : "transparent",
                  display: "flex",
                  alignItems: "center",
                  justifyContent: "center",
                  flexShrink: 0,
                }}
              >
                {sel && <CheckCircle2 size={11} color="#fff" />}
              </div>
              <span
                className="mono"
                style={{
                  fontSize: 11,
                  fontWeight: 700,
                  color: sel ? INTEGRATION_COLORS.red : INTEGRATION_COLORS.g700,
                  flex: 1,
                }}
              >
                {t.name}
              </span>
              <span style={{ fontSize: 10, color: INTEGRATION_COLORS.g400 }}>
                {/* Lazy JDBC discovery lists names only — columns/row counts arrive once the
                    table is selected + described, so render each part only when we have it. */}
                {columnLabel}
                {rowCountLabel}
              </span>
            </button>
          );
        })}
        {filteredTables.length > shownTables.length && (
          <div
            style={{
              padding: "10px 14px",
              fontSize: 10,
              color: INTEGRATION_COLORS.g400,
              textAlign: "center",
              background: "rgba(248,247,245,.5)",
            }}
          >
            … {filteredTables.length - shownTables.length} autres tables — affinez la recherche
            pour les afficher
          </div>
        )}
      </div>
    </div>
  );
}
