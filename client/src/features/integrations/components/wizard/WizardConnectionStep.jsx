import { useState } from "react";
import { AlertCircle, CheckCircle2, Database, Layers, Network, RefreshCw, Zap } from "lucide-react";
import {
  DEFAULT_API_RESOURCE,
  INTEGRATION_CONNECTION_TYPES,
  buildApiSchema,
  buildCsvSchema,
  normalizeTableName,
} from "@/constants/integrationWizard";
import { INTEGRATION_COLORS } from "@/features/integrations/utils/theme";
import { WizardApiConnectionSection } from "./WizardApiConnectionSection";
import { WizardConnectionTableSelector } from "./WizardConnectionTableSelector";
import { WizardConnectionTypeSelector } from "./WizardConnectionTypeSelector";
import { WizardCsvConnectionSection } from "./WizardCsvConnectionSection";
import { WizardJdbcConnectionFields } from "./WizardJdbcConnectionFields";
import styles from "./WizardSteps.module.css";

const TABLE_RENDER_CAP = 300;

export function ConnectionStep({ data, setData, schema, onTestConnection, onDiscoverSchema }) {
  const [testState, setTestState] = useState(null);
  const [testMessage, setTestMessage] = useState("");
  const [tableSearch, setTableSearch] = useState("");
  const iconByName = { Database, Network, Layers };
  const connTypes = INTEGRATION_CONNECTION_TYPES.map((type) => ({
    ...type,
    Icon: iconByName[type.icon],
  }));
  const allTables = schema?.tables || [];
  const selectedTables = data.selectedTables || [];
  const tableQuery = tableSearch.trim().toLowerCase();
  const filteredTables = tableQuery
    ? allTables.filter((t) => t.name.toLowerCase().includes(tableQuery))
    : allTables;
  const shownTables = filteredTables.slice(0, TABLE_RENDER_CAP);
  const csvFiles = data.csvFiles || [];
  const apiResources = data.apiResources || [];

  const toggleTable = (name) =>
    setData({
      ...data,
      selectedTables: selectedTables.includes(name)
        ? selectedTables.filter((t) => t !== name)
        : [...selectedTables, name],
    });

  const parseCsvFiles = async (files) => {
    const parsed = await Promise.all(
      Array.from(files || []).map(async (file) => {
        const text = await file.text();
        const firstLine = text.split(/\r?\n/).find((line) => line.trim()) || "";
        const delimiter = firstLine.includes(";") ? ";" : ",";
        const cols = firstLine
          .split(delimiter)
          .map((col) => col.trim().replace(/^"|"$/g, ""))
          .filter(Boolean);
        const rowCount = Math.max(0, text.split(/\r?\n/).filter((line) => line.trim()).length - 1);
        return { name: file.name, tableName: normalizeTableName(file.name), cols, rowCount };
      }),
    );
    const nextFiles = [...csvFiles, ...parsed];
    const nextSchema = buildCsvSchema(nextFiles);
    setData({
      ...data,
      connectionType: "csv",
      csvFiles: nextFiles,
      selectedTables: nextSchema.tables.map((t) => t.name),
    });
  };

  const addCsvPreset = (preset) => {
    const exists = csvFiles.some((file) => file.name === preset.name);
    const nextFiles = exists
      ? csvFiles.filter((file) => file.name !== preset.name)
      : [...csvFiles, preset];
    const nextSchema = buildCsvSchema(nextFiles);
    setData({
      ...data,
      connectionType: "csv",
      csvFiles: nextFiles,
      selectedTables: nextSchema.tables.map((t) => t.name),
    });
  };

  const removeCsvFile = (name) => {
    const nextFiles = csvFiles.filter((file) => file.name !== name);
    const nextSchema = buildCsvSchema(nextFiles);
    setData({
      ...data,
      csvFiles: nextFiles,
      selectedTables: (data.selectedTables || []).filter((t) =>
        nextSchema.tables.some((table) => table.name === t),
      ),
    });
  };

  const updateApiResource = (index, patch) => {
    const next = apiResources.map((resource, i) =>
      i === index ? { ...resource, ...patch } : resource,
    );
    const nextSchema = buildApiSchema(next);
    setData({ ...data, apiResources: next, selectedTables: nextSchema.tables.map((t) => t.name) });
  };

  const addApiResource = () => {
    const next = [
      ...apiResources,
      {
        ...DEFAULT_API_RESOURCE,
        name: `resource_${apiResources.length + 1}`,
        path: data.apiEndpoint || DEFAULT_API_RESOURCE.path,
      },
    ];
    const nextSchema = buildApiSchema(next);
    setData({
      ...data,
      connectionType: "api",
      apiResources: next,
      selectedTables: nextSchema.tables.map((t) => t.name),
    });
  };

  const removeApiResource = (index) => {
    const next = apiResources.filter((_, i) => i !== index);
    const nextSchema = buildApiSchema(next);
    setData({
      ...data,
      apiResources: next,
      selectedTables: (data.selectedTables || []).filter((t) =>
        nextSchema.tables.some((table) => table.name === t),
      ),
    });
  };

  const runConnectionTest = async () => {
    setTestState("testing");
    setTestMessage("");
    try {
      const res = await onTestConnection?.();
      if (res?.status === "error") throw new Error(res.message || "Connexion échouée");
      setTestState("ok");
      setTestMessage(res?.message || "Connexion réussie");
      await onDiscoverSchema?.();
    } catch (err) {
      setTestState("error");
      setTestMessage(err.message || "Connexion échouée");
    }
  };

  return (
    <div className={styles.stepStack}>
      <WizardConnectionTypeSelector data={data} setData={setData} connTypes={connTypes} />
      {data.connectionType === "jdbc" && <WizardJdbcConnectionFields data={data} setData={setData} />}
      {data.connectionType === "csv" && (
        <WizardCsvConnectionSection
          csvFiles={csvFiles}
          onAddPreset={addCsvPreset}
          onParseCsvFiles={parseCsvFiles}
          onRemoveCsvFile={removeCsvFile}
        />
      )}
      {data.connectionType === "api" && (
        <WizardApiConnectionSection
          data={data}
          setData={setData}
          apiResources={apiResources}
          onAddResource={addApiResource}
          onUpdateResource={updateApiResource}
          onRemoveResource={removeApiResource}
        />
      )}
      {data.connectionType !== "csv" && (
        <div style={{ display: "flex", alignItems: "center", gap: 8 }}>
          <button className="btn btn-ghost" onClick={runConnectionTest} style={{ fontSize: 11 }}>
            {testState === "testing" ? <RefreshCw size={12} className="spin" /> : <Zap size={12} />} {" "}
            Tester la connexion
          </button>
          {testState === "ok" && (
            <span style={{ fontSize: 11, color: INTEGRATION_COLORS.success, fontWeight: 600, display: "flex", alignItems: "center", gap: 4 }}>
              <CheckCircle2 size={13} /> {testMessage || "Connexion réussie"}
            </span>
          )}
          {testState === "error" && (
            <span style={{ fontSize: 11, color: INTEGRATION_COLORS.red, fontWeight: 600, display: "flex", alignItems: "center", gap: 4 }}>
              <AlertCircle size={13} /> {testMessage}
            </span>
          )}
        </div>
      )}
      {allTables.length > 0 && (
        <WizardConnectionTableSelector
          allTables={allTables}
          filteredTables={filteredTables}
          shownTables={shownTables}
          tableQuery={tableQuery}
          tableSearch={tableSearch}
          setTableSearch={setTableSearch}
          selectedTables={selectedTables}
          onToggleTable={toggleTable}
          onSelectFiltered={() =>
            setData({
              ...data,
              selectedTables: Array.from(new Set([...selectedTables, ...filteredTables.map((t) => t.name)])),
            })
          }
          onClear={() => setData({ ...data, selectedTables: [] })}
        />
      )}
    </div>
  );
}
