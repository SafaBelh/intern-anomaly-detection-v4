import { useCallback, useMemo, useRef, useState } from "react";
import { CSV_IMPORT_SEQUENCE } from "@/constants/uiConstants";
import { inferSchemaRelations } from "@/constants/integrationWizard";
import { parseCSV, wsAPI, wsStore } from "@/features/pipelines/api/PipelineWorkspaceApi";
import {
  getPipelineSourceSchema,
  previewPipelineSourceConnection,
} from "@/features/pipelines/api/pipelinesApi";
import { hydrateAdapterState } from "@/features/integrations/model/adapterWorkbenchModel";
import {
  apiAuthHeader,
  apiAuthToken,
  cleanSourceError,
  CONNS,
  driverClassNameFor,
  sourceNameFromFile,
  unique,
} from "./PipelineConfigFormHelpers";

function buildCsvImportLine(text, color, fields, rowCount) {
  let lineText = text;
  if (text === "__FIELDS__") {
    lineText = "    " + fields.slice(0, 8).join("  ·  ") + (fields.length > 8 ? `  +${fields.length - 8} autres` : "");
  } else if (text === "__ROWS__") {
    lineText = `  → ${rowCount.toLocaleString("fr-FR")} lignes importées`;
  }
  return { text: lineText, color };
}

export function usePipelineSourceConfig({ pipeline, savedConfig, name, setWizardStep }) {
  // Connection fields may be stored nested (connection.*, from the create form / import preset) or
  // flat (jdbcUrl / jdbcUsername / apiEndpoint, from the backend-persisted config). Read nested first,
  // then fall back to flat so deep-editing a saved standalone pipeline pre-fills correctly.
  const initialConnType = () => {
    let type = savedConfig.connection?.type;
    if (!type && savedConfig.jdbcUrl) type = "jdbc";
    else if (!type && savedConfig.apiEndpoint) type = "api";
    type ||= pipeline?.connector?.toLowerCase() || "jdbc";
    return type.replace("rest", "api");
  };
  const [connType, setConnType] = useState(initialConnType);
  const [apiUrl, setApiUrl] = useState(savedConfig.connection?.apiUrl ?? savedConfig.apiEndpoint ?? "");
  const [apiAuth, setApiAuth] = useState(savedConfig.connection?.apiAuth ?? "Bearer token");
  const [apiToken, setApiToken] = useState(savedConfig.connection?.apiToken ?? "");
  const [jdbcUrl, setJdbcUrl] = useState(savedConfig.connection?.jdbcUrl ?? savedConfig.jdbcUrl ?? "");
  const [jdbcDriver, setJdbcDriver] = useState(savedConfig.connection?.jdbcDriver ?? "PostgreSQL");
  const jdbcHost = savedConfig.connection?.jdbcHost ?? "";
  const jdbcPort = savedConfig.connection?.jdbcPort ?? "5432";
  const jdbcDb = savedConfig.connection?.jdbcDb ?? "";
  const [jdbcUser, setJdbcUser] = useState(savedConfig.connection?.jdbcUser ?? savedConfig.jdbcUsername ?? "");
  const [jdbcPass, setJdbcPass] = useState(savedConfig.connection?.jdbcPass ?? savedConfig.jdbcPassword ?? "");
  const [sftpHost, setSftpHost] = useState(savedConfig.connection?.sftpHost ?? "");
  const [sftpPort, setSftpPort] = useState(savedConfig.connection?.sftpPort ?? "22");
  const [sftpUser, setSftpUser] = useState(savedConfig.connection?.sftpUser ?? "");
  const [sftpPath, setSftpPath] = useState(savedConfig.connection?.sftpPath ?? "");
  const [sftpAuthMethod, setSftpAuthMethod] = useState(savedConfig.connection?.sftpAuthMethod ?? "password");
  const [sftpPass, setSftpPass] = useState(savedConfig.connection?.sftpPass ?? "");
  const [csvDelim, setCsvDelim] = useState(savedConfig.connection?.csvDelim ?? ",");
  const [csvEnc, setCsvEnc] = useState(savedConfig.connection?.csvEnc ?? "UTF-8");
  const [csvHeader, setCsvHeader] = useState(savedConfig.connection?.csvHeader ?? "first");
  const [adapterState, setAdapterState] = useState(() => hydrateAdapterState(savedConfig));
  const [csvTableRows, setCsvTableRows] = useState({});
  const [schemaLoading, setSchemaLoading] = useState(false);
  const [schemaError, setSchemaError] = useState("");
  const [schemaMessage, setSchemaMessage] = useState("");
  const [csvFile, setCsvFile] = useState(null);
  const [csvFiles, setCsvFiles] = useState([]);
  const [csvSources, setCsvSources] = useState([]);
  const [csvImportPhase, setCsvImportPhase] = useState("idle");
  const [csvImportLines, setCsvImportLines] = useState([]);
  const [csvDetectedFields, setCsvDetectedFields] = useState([]);
  const csvDropRef = useRef();
  const standaloneConns = CONNS.filter((conn) => conn.id === "jdbc" || conn.id === "api" || conn.id === "csv");
  const driverClassName = driverClassNameFor(jdbcDriver);
  const effectiveJdbcUrl = jdbcUrl.trim();

  const workbenchConnection = useMemo(
    () => ({
      connectionType: connType,
      jdbcUrl: effectiveJdbcUrl,
      jdbcUsername: jdbcUser,
      jdbcPassword: jdbcPass,
      jdbcDriverClassName: driverClassName,
      apiEndpoint: connType === "api" ? apiUrl : null,
      apiAuthHeader: connType === "api" && apiToken.trim() ? apiAuthHeader(apiAuth) : null,
      apiAuthToken: connType === "api" ? apiAuthToken(apiAuth, apiToken) : null,
      csvTables: connType === "csv" ? csvTableRows : null,
      name: name || "standalone",
    }),
    [connType, effectiveJdbcUrl, jdbcUser, jdbcPass, driverClassName, apiUrl, apiAuth, apiToken, csvTableRows, name],
  );

  const connectorPayload = useCallback(
    () => ({
      name: name.trim() || "Pipeline source",
      connectorType: "ERP",
      authType: "NONE",
      publicKey: "N/A",
      connectionType: connType,
      jdbcUrl: effectiveJdbcUrl,
      jdbcUsername: jdbcUser,
      jdbcPassword: jdbcPass,
      jdbcDriverClassName: driverClassName,
      apiEndpoint: apiUrl,
      apiAuthHeader: apiAuth,
      apiAuthToken: apiToken,
    }),
    [apiAuth, apiToken, apiUrl, connType, driverClassName, effectiveJdbcUrl, jdbcPass, jdbcUser, name],
  );

  const runCsvTerminal = useCallback(
    (fields, rowCount) => {
      setCsvImportPhase("importing");
      setCsvImportLines([]);
      const lastIdx = CSV_IMPORT_SEQUENCE.length - 1;
      for (const [idx, { delay, text, color }] of CSV_IMPORT_SEQUENCE.entries()) {
        setTimeout(() => {
          setCsvImportLines((prev) => [...prev, buildCsvImportLine(text, color, fields, rowCount)]);
          if (idx === lastIdx) {
            setCsvImportPhase("done");
            setCsvDetectedFields(fields);
            setTimeout(() => setWizardStep(2), 600);
          }
        }, delay);
      }
    },
    [setWizardStep],
  );

  const handleCsvFiles = useCallback(
    async (files) => {
      const list = Array.from(files || []).filter(Boolean);
      if (!list.length) return;
      setCsvFiles(list);
      setCsvFile(list[0]);
      try {
        const parsed = [];
        for (const file of list) {
          const text = await file.text();
          const { headers, rows } = parseCSV(text);
          if (!headers || headers.length === 0 || rows.length === 0) {
            throw new Error(`${file.name} : CSV vide ou en-têtes illisibles`);
          }
          parsed.push({ file, name: sourceNameFromFile(file.name), cols: headers, rows });
        }
        const allHeaders = unique(parsed.flatMap((item) => item.cols));
        const allRows = parsed.flatMap((item) => item.rows);
        wsStore.csvHeaders = allHeaders;
        wsStore.csvSampleRows = allRows.slice(0, 5);
        wsStore.csvRawRows = allRows;
        wsStore.invoices = allRows.map((r, i) => ({
          invoice_ref: r.invoice_ref || r.reference || `CSV-${i + 1}`,
          invoice_date: r.invoice_date || r.date || "",
          amount: Number.parseFloat(r.amount) || 0,
          supplier_code: r.supplier_code || r.supplier || r.supplier_id || "",
          label: r.label || r.name || "",
          entity: r.entity || "",
          status: r.status || "",
          due_date: r.due_date || "",
        }));
        wsStore.series = [];
        wsStore.alerts = [];
        wsStore.detectionRun = false;
        setCsvSources(parsed.map((item) => ({ name: item.name, file: item.file, cols: item.cols, rowCount: item.rows.length })));
        setCsvTableRows(Object.fromEntries(parsed.map((item) => [item.name, item.rows.slice(0, 500)])));
        runCsvTerminal(allHeaders, allRows.length);
      } catch (error) {
        const parseError = error;
        try {
          if (!pipeline?.id) throw parseError;
          await wsAPI.importCSV();
          const preview = await wsAPI.previewCSV();
          runCsvTerminal(preview.headers, preview.row_count);
        } catch (error) {
          const importError = error;
          setCsvImportPhase("error");
          setCsvImportLines([
            {
              text: "  ✗ Import impossible : " + (importError?.message || parseError?.message || "fichier illisible"),
              color: "#f87171",
            },
          ]);
        }
      }
    },
    [runCsvTerminal, pipeline?.id],
  );

  const discoverSourceSchema = useCallback(async () => {
    if (connType !== "jdbc") return null;
    if (!effectiveJdbcUrl || !jdbcUser) {
      setSchemaError("Renseignez l'URL JDBC complète et l'utilisateur SQL.");
      return null;
    }
    if (!/^jdbc:[a-z0-9]+:\/\//i.test(effectiveJdbcUrl)) {
      setSchemaError("URL JDBC invalide — format attendu : jdbc:postgresql://hôte:port/base");
      return null;
    }
    setSchemaLoading(true);
    setSchemaError("");
    setSchemaMessage("");
    try {
      const test = await previewPipelineSourceConnection(connectorPayload());
      if (test?.status === "error") throw new Error(test.message || "Connexion impossible");
      const res = await getPipelineSourceSchema(connectorPayload());
      if (res?.status === "error") throw new Error(res.message || "Découverte du schéma impossible");
      const tables = res?.tables || [];
      const rels = inferSchemaRelations(tables, res?.rels || []);
      setSchemaMessage(`${tables.length} table(s), ${rels.length} relation(s) détectée(s).`);
      return { tables, rels };
    } catch (error) {
      setSchemaError(cleanSourceError(error.message || "Connexion ou découverte impossible"));
      return null;
    } finally {
      setSchemaLoading(false);
    }
  }, [connType, connectorPayload, effectiveJdbcUrl, jdbcUser]);

  const handleCsvFile = useCallback((file) => handleCsvFiles(file ? [file] : []), [handleCsvFiles]);

  const standaloneConnectionProps = {
    connType,
    apiUrl,
    setApiUrl,
    apiAuth,
    setApiAuth,
    apiToken,
    setApiToken,
    jdbcDriver,
    setJdbcDriver,
    jdbcUrl,
    setJdbcUrl,
    jdbcUser,
    setJdbcUser,
    jdbcPass,
    setJdbcPass,
    discoverSourceSchema,
    schemaLoading,
    schemaMessage,
    schemaError,
    sftpHost,
    setSftpHost,
    sftpPort,
    setSftpPort,
    sftpUser,
    setSftpUser,
    sftpPath,
    setSftpPath,
    sftpAuthMethod,
    setSftpAuthMethod,
    sftpPass,
    setSftpPass,
    csvImportPhase,
    csvImportLines,
    setCsvImportPhase,
    setCsvImportLines,
    csvFile,
    csvFiles,
    setCsvFile,
    setCsvFiles,
    csvDetectedFields,
    csvDelim,
    setCsvDelim,
    csvEnc,
    setCsvEnc,
    csvHeader,
    setCsvHeader,
    csvDropRef,
    handleCsvFile,
    handleCsvFiles,
  };

  return {
    ...standaloneConnectionProps,
    setConnType,
    standaloneConns,
    driverClassName,
    effectiveJdbcUrl,
    jdbcHost,
    jdbcPort,
    jdbcDb,
    adapterState,
    setAdapterState,
    csvSources,
    csvTableRows,
    standaloneSourceProps: {
      ...standaloneConnectionProps,
      setConnType,
      standaloneConns,
      workbenchConnection,
      adapterState,
      setAdapterState,
    },
  };
}
