package com.anomaly.detection.budget.service.simulation;

import com.anomaly.detection.alert.dto.AlertDTO;
import com.anomaly.detection.series.enums.AnomalyType;
import com.anomaly.detection.series.entity.Series;
import com.anomaly.detection.series.enums.Severity;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class BudgetSimulationAlertCalculator {

    List<AlertDTO> computeSimulationAlerts(SimulationAlertRequest request) {

        List<AlertDTO> alerts = new ArrayList<>();
        Series series = request.series;
        UUID seriesId = series.getId();
        LocalDate today = LocalDate.now(ZoneId.systemDefault());
        int currentMonth = today.getMonthValue();

        for (int month = 1; month <= 12; month++) {
            boolean isCompleted = (request.year < today.getYear()) || (request.year == today.getYear() && month < currentMonth);
            if (!isCompleted) break;
            AlertDTO alert = monthlyAlert(request, seriesId, today, month);
            if (alert != null) alerts.add(alert);
        }

        if (request.probableOverrun > 0) {
            alerts.add(annualAlert(request, seriesId, today));
        }
        return alerts;
    }

    private AlertDTO monthlyAlert(SimulationAlertRequest request, UUID seriesId, LocalDate today, int month) {
        double real = request.realAmounts[month];
        double expected = request.expectedAmounts[month];
        double variance = real - expected;
        if (variance <= expected * request.tolerancePct / 100.0) return null;
        AlertDTO alert = baseAlert(seriesId, AnomalyType.BUDGET_MONTHLY_OVERRUN, 80.0, expected, today);
        alert.setMaxAcceptable(expected * (1 + request.tolerancePct / 100.0));
        alert.setActualAmount(real);
        alert.setExplanation(monthlyExplanation(request, month, real, expected, variance));
        return alert;
    }

    private AlertDTO annualAlert(SimulationAlertRequest request, UUID seriesId, LocalDate today) {
        AlertDTO alert = baseAlert(seriesId, AnomalyType.BUDGET_ANNUAL_OVERRUN, 90.0, request.annualBudget, today);
        alert.setMaxAcceptable(request.annualBudget);
        alert.setActualAmount(request.projectedYearEnd);
        String yearTag = String.format("[Année: %04d]", request.year);
        alert.setExplanation(String.format("%s Dépassement budgétaire annuel probable pour la série %s%s. Budget: %.2f €, Projection fin d'année: %.2f € (Dépassement estimé: %.2f €)",
                yearTag, request.series.getGroupKey(), labelSuffix(request.series), request.annualBudget, request.projectedYearEnd, request.probableOverrun));
        return alert;
    }

    private AlertDTO baseAlert(UUID seriesId, AnomalyType type, double score, double referenceMu, LocalDate today) {
        AlertDTO alert = new AlertDTO();
        alert.setSeriesId(seriesId);
        alert.setAnomalyType(type);
        alert.setScore(score);
        alert.setSeverity(Severity.CRITIQUE);
        alert.setReferenceMu(referenceMu);
        alert.setDetectionDate(today);
        return alert;
    }

    private String monthlyExplanation(SimulationAlertRequest request, int month, double real, double expected, double variance) {
        String monthTag = String.format("[Mois: %04d-%02d]", request.year, month);
        double varPct = expected > 0 ? (variance / expected) * 100.0 : 0.0;
        return String.format("%s Dépassement budgétaire mensuel critique pour la série %s%s. Réel: %.2f €, Attendu: %.2f € (Tolérance: %.1f %%, Écart: +%.1f %%)",
                monthTag, request.series.getGroupKey(), labelSuffix(request.series), real, expected, request.tolerancePct, varPct);
    }

    private String labelSuffix(Series series) {
        return series.getGroupLabel() != null && !series.getGroupLabel().isBlank() ? " (" + series.getGroupLabel() + ")" : "";
    }

    static final class SimulationAlertRequest {
        Series series;
        int year;
        double annualBudget;
        double[] expectedAmounts;
        double[] realAmounts;
        double tolerancePct;
        double probableOverrun;
        double projectedYearEnd;
    }
}
