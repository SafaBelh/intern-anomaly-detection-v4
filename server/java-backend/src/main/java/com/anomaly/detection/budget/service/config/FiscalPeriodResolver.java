package com.anomaly.detection.budget.service.config;

import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.ZoneId;

@Component
public class FiscalPeriodResolver {

    public record FiscalPeriod(LocalDate start, LocalDate endExclusive, int fiscalYear) {}

    private static int normMonth(Integer fiscalYearStartMonth) {
        return (fiscalYearStartMonth != null && fiscalYearStartMonth >= 1 && fiscalYearStartMonth <= 12)
                ? fiscalYearStartMonth : 1;
    }

    public FiscalPeriod resolve(Integer fiscalYearStartMonth, LocalDate anchor) {
        int startMonth = normMonth(fiscalYearStartMonth);
        LocalDate a = anchor != null ? anchor : LocalDate.now(ZoneId.systemDefault());
        LocalDate start = LocalDate.of(a.getYear(), startMonth, 1);
        if (a.isBefore(start)) start = start.minusYears(1);
        return new FiscalPeriod(start, start.plusYears(1), start.getYear());
    }

    public FiscalPeriod resolveForYear(Integer fiscalYearStartMonth, Integer year) {
        int startMonth = normMonth(fiscalYearStartMonth);
        int y = year != null ? year : LocalDate.now(ZoneId.systemDefault()).getYear();
        LocalDate start = LocalDate.of(y, startMonth, 1);
        return new FiscalPeriod(start, start.plusYears(1), y);
    }
}
