package com.anomaly.detection.budget.service.analysis;

import com.anomaly.detection.budget.service.core.BudgetConsumptionData;
import com.anomaly.detection.budget.service.preview.BudgetPreviewService;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.anomaly.detection.common.util.NumberUtil.round2;

@Service
public class BudgetGroupBreakdownService {

    private static final String KEY_TOTAL = "total";

    public List<Map<String, Object>> topGroupsFor(String key, Map<String, BudgetConsumptionData> consumption) {
        Map<String, double[]> merged = new LinkedHashMap<>();
        for (Map.Entry<String, BudgetConsumptionData> e : consumption.entrySet()) {
            int idx;
            if (BudgetPreviewService.KIND_COMMANDE.equals(e.getKey())) idx = 0;
            else if (BudgetPreviewService.KIND_FACTURE_EN_COURS.equals(e.getKey())) idx = 1;
            else idx = 2;
            Map<String, Double> byGroup = e.getValue().groupBreakdown.get(key);
            if (byGroup == null) continue;
            for (Map.Entry<String, Double> se : byGroup.entrySet()) {
                merged.computeIfAbsent(se.getKey(), k -> new double[3])[idx] += se.getValue();
            }
        }
        if (merged.isEmpty()) return List.of();
        double grandTotal = merged.values().stream().mapToDouble(v -> v[0] + v[1] + v[2]).sum();
        return merged.entrySet().stream()
                .map(e -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("group", e.getKey());
                    m.put("engage", round2(e.getValue()[0]));
                    m.put("factureEnCours", round2(e.getValue()[1]));
                    m.put("liquide", round2(e.getValue()[2]));
                    double total = e.getValue()[0] + e.getValue()[1] + e.getValue()[2];
                    m.put(KEY_TOTAL, round2(total));
                    m.put("sharePct", grandTotal > 0 ? round2(total / grandTotal * 100) : 0d);
                    return m;
                })
                .sorted((a, b) -> Double.compare(((Number) b.get(KEY_TOTAL)).doubleValue(), ((Number) a.get(KEY_TOTAL)).doubleValue()))
                .limit(5)
                .toList();
    }
}
