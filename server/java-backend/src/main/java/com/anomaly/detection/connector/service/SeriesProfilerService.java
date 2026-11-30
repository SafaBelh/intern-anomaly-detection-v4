package com.anomaly.detection.connector.service;

import com.anomaly.detection.connector.dto.ErpConnectorDTO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class SeriesProfilerService {

    private static final Logger log = LoggerFactory.getLogger(SeriesProfilerService.class);
    private static final int DEFAULT_MAX_ROWS = 150_000;

    private final SeriesProfileDataFetcher dataFetcher;
    private final SeriesProfileCalculator calculator;

    public SeriesProfilerService(SeriesProfileDataFetcher dataFetcher,
            SeriesProfileCalculator calculator) {
        this.dataFetcher = dataFetcher;
        this.calculator = calculator;
    }

    public Map<String, Object> profile(ProfileRequest request) {
        try {
            List<String> dimCols = new ArrayList<>();
            Map<String, String> dimLabels = new LinkedHashMap<>();
            for (Map<String, String> d : request.dimensions != null ? request.dimensions : List.<Map<String, String>>of()) {
                String col = d.get("column");
                if (col == null || col.isBlank()) continue;
                dimCols.add(col);
                dimLabels.put(col, d.getOrDefault("label", col));
            }
            if (dimCols.isEmpty()) return error("Aucune dimension à analyser — exécutez la requête et laissez au moins une colonne sans rôle.");
            if (request.dateColumn == null || request.dateColumn.isBlank() || request.amountColumn == null || request.amountColumn.isBlank())
                return error("Les rôles date et montant doivent être assignés avant l'analyse.");

            int cap = request.maxRows != null ? Math.clamp(request.maxRows, 1_000, 300_000) : DEFAULT_MAX_ROWS;
            SeriesProfileDataFetcher.FetchRequest fetchRequest = new SeriesProfileDataFetcher.FetchRequest();
            fetchRequest.dto = request.connector;
            fetchRequest.sql = request.sql;
            fetchRequest.dateCol = request.dateColumn;
            fetchRequest.amountCol = request.amountColumn;
            fetchRequest.dimCols = dimCols;
            fetchRequest.tenantColumn = request.tenantColumn;
            fetchRequest.externalTenantId = request.externalTenantId;
            fetchRequest.cap = cap;
            SeriesProfileDataFetcher.FetchResult fetch = dataFetcher.fetchRows(fetchRequest);
            if (fetch.rows().isEmpty())
                return error("La requête ne renvoie aucune ligne exploitable (date + montant valides)"
                        + (request.externalTenantId != null && !request.externalTenantId.isBlank() ? " pour le tenant « " + request.externalTenantId + " »." : "."));

            SeriesProfileCalculator.CalculateRequest calculateRequest = new SeriesProfileCalculator.CalculateRequest();
            calculateRequest.sql = request.sql;
            calculateRequest.dateColumn = request.dateColumn;
            calculateRequest.amountColumn = request.amountColumn;
            calculateRequest.dimCols = dimCols;
            calculateRequest.dimLabels = dimLabels;
            calculateRequest.tenantColumn = request.tenantColumn;
            calculateRequest.focusCombo = request.focusCombo;
            calculateRequest.lookbackYears = request.lookbackYears;
            calculateRequest.cap = cap;
            calculateRequest.fetch = fetch;
            return calculator.calculate(calculateRequest);
        } catch (Exception e) {
            log.warn("Series profiling failed: {}", e.getMessage());
            return error(String.valueOf(e.getMessage()));
        }
    }

    private static Map<String, Object> error(String message) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("status", "error");
        out.put("message", message);
        return out;
    }

    public static final class ProfileRequest {
        private ErpConnectorDTO connector;
        private String sql;
        private String dateColumn;
        private String amountColumn;
        private List<Map<String, String>> dimensions;
        private String tenantColumn;
        private String externalTenantId;
        private List<String> focusCombo;
        private Integer maxRows;
        private Integer lookbackYears;

        public ProfileRequest connector(ErpConnectorDTO connector) { this.connector = connector; return this; }
        public ProfileRequest sql(String sql) { this.sql = sql; return this; }
        public ProfileRequest dateColumn(String dateColumn) { this.dateColumn = dateColumn; return this; }
        public ProfileRequest amountColumn(String amountColumn) { this.amountColumn = amountColumn; return this; }
        public ProfileRequest dimensions(List<Map<String, String>> dimensions) { this.dimensions = dimensions; return this; }
        public ProfileRequest tenantColumn(String tenantColumn) { this.tenantColumn = tenantColumn; return this; }
        public ProfileRequest externalTenantId(String externalTenantId) { this.externalTenantId = externalTenantId; return this; }
        public ProfileRequest focusCombo(List<String> focusCombo) { this.focusCombo = focusCombo; return this; }
        public ProfileRequest maxRows(Integer maxRows) { this.maxRows = maxRows; return this; }
        public ProfileRequest lookbackYears(Integer lookbackYears) { this.lookbackYears = lookbackYears; return this; }
    }
}
