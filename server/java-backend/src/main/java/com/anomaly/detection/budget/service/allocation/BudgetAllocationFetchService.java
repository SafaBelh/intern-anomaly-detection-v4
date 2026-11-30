package com.anomaly.detection.budget.service.allocation;

import com.anomaly.detection.budget.dto.BudgetAxisDTO;
import com.anomaly.detection.budget.dto.BudgetSourceDTO;
import com.anomaly.detection.connector.entity.ErpConnector;
import com.anomaly.detection.engine.adapter.ApiAdapter;
import com.anomaly.detection.engine.adapter.CsvAdapter;
import com.anomaly.detection.engine.adapter.JdbcAdapter;
import com.anomaly.detection.pipeline.entity.Pipeline;
import com.anomaly.detection.pipeline.enums.SourceType;
import com.anomaly.detection.pipeline.dto.config.ExtraFieldDTO;
import com.anomaly.detection.pipeline.dto.config.FieldMappingDTO;
import com.anomaly.detection.pipeline.dto.config.JoinConfigDTO;
import com.anomaly.detection.pipeline.dto.config.PipelineConfigDTO;
import com.anomaly.detection.pipeline.dto.config.TableConfigDTO;
import com.anomaly.detection.tenant.entity.TenantErpConnection;
import org.springframework.stereotype.Service;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class BudgetAllocationFetchService {

    private final JdbcAdapter jdbcAdapter;
    private final CsvAdapter csvAdapter;
    private final ApiAdapter apiAdapter;
    private final ObjectMapper objectMapper;

    public BudgetAllocationFetchService(JdbcAdapter jdbcAdapter,
                                        CsvAdapter csvAdapter,
                                        ApiAdapter apiAdapter,
                                        ObjectMapper objectMapper) {
        this.jdbcAdapter = jdbcAdapter;
        this.csvAdapter = csvAdapter;
        this.apiAdapter = apiAdapter;
        this.objectMapper = objectMapper;
    }

    List<Map<String, String>> fetchRows(ErpConnector erp, TenantErpConnection link, PipelineConfigDTO config) {
        Pipeline pipeline = new Pipeline();
        pipeline.setTenantId(link.getTenantId());
        pipeline.setConnectorId(link.getConnectorId());
        pipeline.setExternalId(link.getExternalId());
        SourceType sourceType = sourceType(erp);
        pipeline.setSourceType(sourceType);
        return switch (sourceType) {
            case CSV -> csvAdapter.fetch(pipeline, config, null);
            case JDBC -> jdbcAdapter.fetch(pipeline, config, null);
            case API -> apiAdapter.fetch(pipeline, config, null);
        };
    }

    PipelineConfigDTO buildFetchConfig(ErpConnector erp, BudgetSourceDTO source, List<BudgetAxisDTO> axes) {
        PipelineConfigDTO config = new PipelineConfigDTO();
        FieldMappingDTO mapping = new FieldMappingDTO();
        mapping.setAmount(source.getAllocatedAmountColumn());
        if ("DATE_COLUMN".equalsIgnoreCase(String.valueOf(source.getDateMode()))) {
            mapping.setDate(source.getDateColumn());
        }
        config.setFieldMapping(mapping);
        config.setTenantIdColumn(source.getTenantColumn());
        config.setAdapterSql(source.getAdapterSql());
        config.setTables(tables(source, readCsvSources(erp)));
        config.setJoins(source.getJoins() != null ? source.getJoins() : List.of());
        config.setExtraFields(extraFields(source, axes));
        config.setJdbcUrl(erp.getJdbcUrl());
        config.setJdbcUsername(erp.getJdbcUsername());
        config.setJdbcPassword(erp.getJdbcPassword());
        config.setJdbcDriverClassName(erp.getJdbcDriverClassName());
        config.setApiEndpoint(erp.getApiEndpoint());
        config.setAuthHeader(erp.getApiAuthHeader());
        config.setAuthToken(erp.getApiAuthToken());
        return config;
    }

    private List<TableConfigDTO> tables(BudgetSourceDTO source, Map<String, String> csvSources) {
        Map<String, TableConfigDTO> out = new LinkedHashMap<>();
        addTable(out, source.getTable(), csvSources);
        if (source.getJoins() != null) {
            for (JoinConfigDTO join : source.getJoins()) {
                addTable(out, join.resolveToRef(), csvSources);
            }
        }
        return new ArrayList<>(out.values());
    }

    private void addTable(Map<String, TableConfigDTO> out, String tableName, Map<String, String> csvSources) {
        if (isBlank(tableName)) return;
        String key = tableName.toLowerCase(Locale.ROOT);
        if (out.containsKey(key)) return;
        TableConfigDTO table = new TableConfigDTO();
        table.setName(tableName);
        table.setAlias(key);
        table.setCsvFilePath(firstNonBlank(csvSources.get(tableName), csvSources.get(key)));
        out.put(key, table);
    }

    private List<ExtraFieldDTO> extraFields(BudgetSourceDTO source, List<BudgetAxisDTO> axes) {
        List<ExtraFieldDTO> fields = new ArrayList<>();
        addExtra(fields, source.getYearColumn(), BudgetAllocationImporter.YEAR_ALIAS);
        addExtra(fields, source.getStartDateColumn(), BudgetAllocationImporter.START_ALIAS);
        addExtra(fields, source.getEndDateColumn(), BudgetAllocationImporter.END_ALIAS);
        addExtra(fields, source.getDateColumn(), BudgetAllocationImporter.DATE_ALIAS);
        addExtra(fields, source.getCurrencyColumn(), BudgetAllocationImporter.CURRENCY_ALIAS);
        addExtra(fields, source.getLabelColumn(), BudgetAllocationImporter.LABEL_ALIAS);
        addExtra(fields, source.getTenantColumn(), BudgetAllocationImporter.TENANT_ALIAS);
        if (axes != null) {
            for (int i = 0; i < axes.size(); i++) {
                BudgetAxisDTO axis = axes.get(i);
                if (axis != null) addExtra(fields, axis.getBudgetColumn(), BudgetAllocationImporter.axisAlias(i));
            }
        }
        return fields;
    }

    private void addExtra(List<ExtraFieldDTO> fields, String column, String alias) {
        if (isBlank(column) || isBlank(alias)) return;
        ExtraFieldDTO field = new ExtraFieldDTO();
        field.setColumn(column);
        field.setAlias(alias);
        fields.add(field);
    }

    private SourceType sourceType(ErpConnector erp) {
        if (!readCsvSources(erp).isEmpty()) return SourceType.CSV;
        if (!isBlank(erp.getJdbcUrl())) return SourceType.JDBC;
        return SourceType.API;
    }

    private Map<String, String> readCsvSources(ErpConnector erp) {
        if (erp == null || isBlank(erp.getCsvSourcesJson())) return Map.of();
        try {
            Map<String, String> sources = objectMapper.readValue(erp.getCsvSourcesJson(), new TypeReference<Map<String, String>>() {});
            return sources != null ? sources : Map.of();
        } catch (Exception _) {
            return Map.of();
        }
    }

    private String firstNonBlank(String... values) {
        if (values == null) return null;
        for (String value : values) {
            if (value != null && !value.isBlank()) return value.trim();
        }
        return null;
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
