package com.anomaly.detection.budget.service.preview;

import com.anomaly.detection.budget.dto.BudgetSourceDTO;
import com.anomaly.detection.budget.dto.BudgetTemplateDTO;
import com.anomaly.detection.budget.service.analysis.BudgetAnalysisService;
import com.anomaly.detection.connector.entity.ErpConnector;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class BudgetPreviewService {

    private static final String KEY_ERROR = "error";
    private static final String KEY_MESSAGE = "message";
    private static final String KEY_STATUS = "status";

    private static final Logger log = LoggerFactory.getLogger(BudgetPreviewService.class);

    public static final String KIND_COMMANDE = "COMMANDE";
    public static final String KIND_COMMANDE_CLOSED = "COMMANDE_CLOSED";
    public static final String KIND_FACTURE = "FACTURE";
    public static final String KIND_FACTURE_EN_COURS = "FACTURE_EN_COURS";

    private final BudgetPreviewContextLoader contextLoader;
    private final BudgetAnalysisService budgetAnalysisService;

    public BudgetPreviewService(BudgetPreviewContextLoader contextLoader,
                                BudgetAnalysisService budgetAnalysisService) {
        this.contextLoader = contextLoader;
        this.budgetAnalysisService = budgetAnalysisService;
    }

    public Map<String, Object> analysis(ErpConnector erp, BudgetTemplateDTO cfg, LocalDate targetDate,
            String externalTenantId) {
        Map<String, Object> out = new LinkedHashMap<>();
        List<String> warnings = new ArrayList<>();
        try {
            String error = validate(cfg);
            if (error != null) {
                out.put(KEY_STATUS, KEY_ERROR);
                out.put(KEY_MESSAGE, error);
                return out;
            }

            BudgetPreviewContext ctx = contextLoader.loadContext(erp, cfg, targetDate, externalTenantId, warnings);
            return budgetAnalysisService.analysis(cfg, ctx, warnings, LocalDate.now(ZoneId.systemDefault()));
        } catch (Exception e) {
            log.warn("Budget analysis failed: {}", e.getMessage());
            out.put(KEY_STATUS, KEY_ERROR);
            out.put(KEY_MESSAGE, e.getMessage() != null ? e.getMessage() : "Budget analysis failed");
            out.put("warnings", warnings);
            return out;
        }
    }

    private String validate(BudgetTemplateDTO cfg) {
        if (cfg == null) return "Aucune configuration budget fournie.";
        BudgetSourceDTO src = cfg.getBudgetSource();
        if (src != null) {
            String mode = String.valueOf(src.getDateMode());
            if ("YEAR_COLUMN".equals(mode) && isBlank(src.getYearColumn())) return "Colonne année manquante.";
            if ("START_END_COLUMNS".equals(mode) && (isBlank(src.getStartDateColumn()) || isBlank(src.getEndDateColumn())))
                return "Colonnes début/fin manquantes.";
            if ("DATE_COLUMN".equals(mode) && isBlank(src.getDateColumn())) return "Colonne date manquante.";
        }
        return null;
    }

    private boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
