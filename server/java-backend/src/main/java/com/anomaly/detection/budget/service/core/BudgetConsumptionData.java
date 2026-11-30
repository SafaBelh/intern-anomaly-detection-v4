package com.anomaly.detection.budget.service.core;

import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public class BudgetConsumptionData {
    public final Map<String, TreeMap<YearMonth, Double>> months = new LinkedHashMap<>();
    public final Map<String, List<Map<String, Object>>> details = new LinkedHashMap<>();
    public final Map<String, Map<String, Double>> groupBreakdown = new LinkedHashMap<>();
}
