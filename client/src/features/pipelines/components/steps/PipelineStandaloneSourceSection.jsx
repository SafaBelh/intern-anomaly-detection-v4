import { COLORS } from "@/constants/colors";
import { AdapterSqlWorkbench } from "@/features/integrations/components/adapter/AdapterSqlWorkbench";
import { PipelineConnectionTab } from "../config/PipelineConnectionTab";
import styles from "../config/PipelineConfigForm.module.css";

export function PipelineStandaloneSourceSection({
  standaloneConns,
  connType,
  setConnType,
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
  workbenchConnection,
  adapterState,
  setAdapterState,
}) {
  return (
    <>
      <section className={styles.createSection}>
        <div className={styles.createSectionHeader}>
          <div>
            <h3>Source</h3>
            <p>Choisissez une source simple : CSV, API ou JDBC.</p>
          </div>
        </div>
        <div className={styles.connectorGridCompact}>
          {standaloneConns.map((c) => {
            const sel = connType === c.id;
            return (
              <button
                key={c.id}
                type="button"
                onClick={() => setConnType(c.id)}
                className={`${styles.connectorButton} ${sel ? styles.connectorButtonSelected : ""}`}
              >
                <c.LucideComp size={16} color={sel ? COLORS.red : COLORS.grey400} strokeWidth={2} />
                <span>{c.label}</span>
                <span className={`${styles.connectorSub} ${sel ? styles.connectorSubSelected : ""}`}>
                  {c.sub}
                </span>
              </button>
            );
          })}
        </div>
        <div className={styles.connectionPanel}>
          <PipelineConnectionTab
            connType={connType}
            apiUrl={apiUrl}
            setApiUrl={setApiUrl}
            apiAuth={apiAuth}
            setApiAuth={setApiAuth}
            apiToken={apiToken}
            setApiToken={setApiToken}
            jdbcDriver={jdbcDriver}
            setJdbcDriver={setJdbcDriver}
            jdbcUrl={jdbcUrl}
            setJdbcUrl={setJdbcUrl}
            jdbcUser={jdbcUser}
            setJdbcUser={setJdbcUser}
            jdbcPass={jdbcPass}
            setJdbcPass={setJdbcPass}
            discoverSourceSchema={discoverSourceSchema}
            schemaLoading={schemaLoading}
            schemaMessage={schemaMessage}
            schemaError={schemaError}
            sftpHost={sftpHost}
            setSftpHost={setSftpHost}
            sftpPort={sftpPort}
            setSftpPort={setSftpPort}
            sftpUser={sftpUser}
            setSftpUser={setSftpUser}
            sftpPath={sftpPath}
            setSftpPath={setSftpPath}
            sftpAuthMethod={sftpAuthMethod}
            setSftpAuthMethod={setSftpAuthMethod}
            sftpPass={sftpPass}
            setSftpPass={setSftpPass}
            csvImportPhase={csvImportPhase}
            csvImportLines={csvImportLines}
            setCsvImportPhase={setCsvImportPhase}
            setCsvImportLines={setCsvImportLines}
            csvFile={csvFile}
            csvFiles={csvFiles}
            setCsvFile={setCsvFile}
            setCsvFiles={setCsvFiles}
            csvDetectedFields={csvDetectedFields}
            csvDelim={csvDelim}
            setCsvDelim={setCsvDelim}
            csvEnc={csvEnc}
            setCsvEnc={setCsvEnc}
            csvHeader={csvHeader}
            setCsvHeader={setCsvHeader}
            csvDropRef={csvDropRef}
            handleCsvFile={handleCsvFile}
            handleCsvFiles={handleCsvFiles}
          />
        </div>
      </section>

      <section className={styles.createSection}>
        <div className={styles.createSectionHeader}>
          <div>
            <h3>Mapping et séries</h3>
            <p>Collez votre requête SQL, puis cliquez les rôles (clé, date, montant, statut) sur les colonnes — comme pour un connecteur ERP.</p>
          </div>
        </div>
        <AdapterSqlWorkbench
          mode="document"
          connection={workbenchConnection}
          state={adapterState}
          onState={setAdapterState}
          sqlPlaceholder={"select id, date_col, amount_col, status_col, dim1, dim2\nfrom ma_table"}
        />
      </section>
    </>
  );
}
