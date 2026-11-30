package com.anomaly.detection.budget.service.core;

import com.anomaly.detection.alert.service.AlertService;
import com.anomaly.detection.budget.dto.BudgetDTO;
import com.anomaly.detection.budget.dto.BudgetDTO.MonthBudgetDTO;
import com.anomaly.detection.common.exception.SeriesNotFoundException;
import com.anomaly.detection.config.TenantContext;
import com.anomaly.detection.series.entity.Anomaly;
import com.anomaly.detection.series.enums.AnomalyType;
import com.anomaly.detection.series.entity.Series;
import com.anomaly.detection.series.enums.Severity;
import com.anomaly.detection.series.repository.AnomalyRepository;
import com.anomaly.detection.series.repository.SeriesRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

@Service
public class BudgetAlertService {

    private static final Logger log = LoggerFactory.getLogger(BudgetAlertService.class);

    private final SeriesRepository seriesRepository;
    private final AnomalyRepository anomalyRepository;
    private final AlertService alertService;
    private final BudgetDetailsService detailsService;

    public BudgetAlertService(SeriesRepository seriesRepository,
                              AnomalyRepository anomalyRepository,
                              AlertService alertService,
                              BudgetDetailsService detailsService) {
        this.seriesRepository = seriesRepository;
        this.anomalyRepository = anomalyRepository;
        this.alertService = alertService;
        this.detailsService = detailsService;
    }

    void checkAndGenerateAlerts(UUID tenantId, Series series, int year) {
        TenantContext.TenantScope tenantScope = TenantContext.withTenant(tenantId);
        try (tenantScope) {
            BudgetDTO details = detailsService.getBudgetDetails(series.getId(), year);
            double tolerancePct = series.getTolerancePct() != null ? series.getTolerancePct() : 10.0;

            List<Anomaly> existingAnomalies = anomalyRepository.findAllByTenantIdAndAnomalyType(tenantId, AnomalyType.BUDGET_MONTHLY_OVERRUN);
            List<Anomaly> existingAnnual = anomalyRepository.findAllByTenantIdAndAnomalyType(tenantId, AnomalyType.BUDGET_ANNUAL_OVERRUN);

            for (MonthBudgetDTO m : details.getMonths()) {
                createMonthlyAlertIfNeeded(tenantId, series, year, tolerancePct, existingAnomalies, m);
            }

            createAnnualAlertIfNeeded(tenantId, series, year, details, existingAnnual);
        }
    }

    private void createMonthlyAlertIfNeeded(UUID tenantId, Series series, int year, double tolerancePct,
            List<Anomaly> existingAnomalies, MonthBudgetDTO month) {
        if (!"CRITICAL".equals(month.getStatus())) return;
        String monthTag = String.format("[Mois: %04d-%02d]", year, month.getMonth());
        if (alreadyAlerted(existingAnomalies, series.getId(), monthTag)) return;
        Anomaly anomaly = new Anomaly();
        anomaly.setTenantId(tenantId);
        anomaly.setSeriesId(series.getId());
        anomaly.setAnomalyType(AnomalyType.BUDGET_MONTHLY_OVERRUN);
        anomaly.setScore(80.0);
        anomaly.setSeverity(Severity.CRITIQUE);
        anomaly.setReferenceMu(month.getExpectedAmount());
        anomaly.setMaxAcceptable(month.getExpectedAmount() * (1 + tolerancePct / 100.0));
        anomaly.setExplanation(monthlyExplanation(series, tolerancePct, month, monthTag));
        Anomaly saved = anomalyRepository.save(anomaly);
        alertService.createIfNeeded(saved, null, month.getRealAmount(), tenantId, series.getPipelineId());
        log.info("Raised BUDGET_MONTHLY_OVERRUN alert for series {} month {}-{}", series.getId(), year, month.getMonth());
    }

    private boolean alreadyAlerted(List<Anomaly> anomalies, UUID seriesId, String tag) {
        return anomalies.stream().anyMatch(a -> a.getSeriesId().equals(seriesId)
                && a.getExplanation() != null && a.getExplanation().contains(tag));
    }

    private String monthlyExplanation(Series series, double tolerancePct, MonthBudgetDTO month, String monthTag) {
        return String.format("%s Dépassement budgétaire mensuel critique pour la série %s%s. Réel: %.2f €, Attendu: %.2f € (Tolérance: %.1f %%, Écart: +%.1f %%)",
                monthTag, series.getGroupKey(), labelSuffix(series), month.getRealAmount(), month.getExpectedAmount(), tolerancePct, month.getVariancePct());
    }

    private void createAnnualAlertIfNeeded(UUID tenantId, Series series, int year, BudgetDTO details, List<Anomaly> existingAnnual) {
        if (details.getProbableOverrun() <= 0) return;
        String yearTag = String.format("[Année: %04d]", year);
        if (alreadyAlerted(existingAnnual, series.getId(), yearTag)) return;
        Anomaly anomaly = new Anomaly();
        anomaly.setTenantId(tenantId);
        anomaly.setSeriesId(series.getId());
        anomaly.setAnomalyType(AnomalyType.BUDGET_ANNUAL_OVERRUN);
        anomaly.setScore(90.0);
        anomaly.setSeverity(Severity.CRITIQUE);
        anomaly.setReferenceMu(details.getAnnualBudget());
        anomaly.setMaxAcceptable(details.getAnnualBudget());
        anomaly.setExplanation(annualExplanation(series, details, yearTag));
        Anomaly saved = anomalyRepository.save(anomaly);
        alertService.createIfNeeded(saved, null, details.getProjectedYearEnd(), tenantId, series.getPipelineId());
        log.info("Raised BUDGET_ANNUAL_OVERRUN alert for series {} year {}", series.getId(), year);
    }

    private String annualExplanation(Series series, BudgetDTO details, String yearTag) {
        String overrunMonthStr = details.getEstimatedOverrunMonth() != null ? ", dépassement estimé en " + details.getEstimatedOverrunMonth() : "";
        return String.format("%s Dépassement budgétaire annuel probable pour la série %s%s. Budget: %.2f €, Projection fin d'année: %.2f € (Dépassement estimé: %.2f €%s)",
                yearTag, series.getGroupKey(), labelSuffix(series), details.getAnnualBudget(), details.getProjectedYearEnd(), details.getProbableOverrun(), overrunMonthStr);
    }

    private String labelSuffix(Series series) {
        return series.getGroupLabel() != null && !series.getGroupLabel().isBlank() ? " (" + series.getGroupLabel() + ")" : "";
    }

    void checkAndGenerateAlertsForSeries(UUID seriesId, int year) {
        UUID tenantId = TenantContext.getTenantId();
        Series series = seriesRepository.findByIdAndTenantId(seriesId, tenantId)
                .orElseThrow(() -> new SeriesNotFoundException(seriesId.toString()));
        checkAndGenerateAlerts(tenantId, series, year);
    }

    int refreshAllBudgetsBatched(UUID pipelineId, int year) {
        UUID tenantId = TenantContext.getTenantId();
        int batchSize = 100;
        int page = 0;
        int totalProcessed = 0;
        Page<Series> seriesPage;

        do {
            seriesPage = seriesRepository.findAllByTenantIdAndPipelineIdAndActiveTrue(
                    tenantId, pipelineId, PageRequest.of(page, batchSize));

            for (Series series : seriesPage.getContent()) {
                checkAndGenerateAlerts(tenantId, series, year);
                totalProcessed++;
            }
            page++;
        } while (seriesPage.hasNext());
        return totalProcessed;
    }
}
