package com.anomaly.detection.budget.service.shared;

import org.springframework.stereotype.Component;

import java.time.LocalDate;

@Component
public class BudgetFormat {

    public String frAmount(double v) {
        return String.format(java.util.Locale.FRANCE, "%,.0f €", v);
    }

    public String frDate(LocalDate d) {
        return d.format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy"));
    }

    public String displayKey(String key) {
        return BudgetKeys.display(key);
    }
}
