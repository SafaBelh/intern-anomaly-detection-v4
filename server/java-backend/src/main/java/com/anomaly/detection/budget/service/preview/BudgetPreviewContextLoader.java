package com.anomaly.detection.budget.service.preview;

import com.anomaly.detection.budget.entity.BudgetAllocation;
import com.anomaly.detection.budget.dto.BudgetAxisDTO;
import com.anomaly.detection.budget.dto.BudgetConsumptionSourceDTO;
import com.anomaly.detection.budget.dto.BudgetTemplateDTO;
import com.anomaly.detection.budget.repository.BudgetAllocationRepository;
import com.anomaly.detection.budget.service.core.BudgetConsumptionData;
import com.anomaly.detection.budget.service.shared.BudgetKeys;
import com.anomaly.detection.budget.service.config.FiscalPeriodResolver;
import com.anomaly.detection.connector.entity.ErpConnector;
import com.anomaly.detection.document.entity.Document;
import com.anomaly.detection.document.enums.RecordType;
import com.anomaly.detection.document.repository.DocumentRepository;
import com.anomaly.detection.series.entity.Series;
import com.anomaly.detection.series.repository.SeriesRepository;
import com.anomaly.detection.tenant.entity.TenantErpConnection;
import com.anomaly.detection.tenant.repository.TenantErpConnectionRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static com.anomaly.detection.common.util.NumberUtil.round2;
import static com.anomaly.detection.common.util.StringUtil.firstNonBlank;

@Service
public class BudgetPreviewContextLoader {

    private static final String KEY_ALLOCATED = "allocated";

    private static final int DETAILS_PER_KEY = 12;

    private final SeriesRepository seriesRepository;
    private final FiscalPeriodResolver fiscalPeriodResolver;
    private final BudgetAllocationRepository allocationRepository;
    private final DocumentRepository documentRepository;
    private final TenantErpConnectionRepository tenantErpConnectionRepository;

    private record PeriodContext(LocalDate periodStart, LocalDate periodEnd, int fiscalYear,
            LocalDate target, LocalDate consumedUntil) {}

    private static final class ContextData {
        boolean byAxes;
        List<BudgetAxisDTO> axes;
        List<BudgetConsumptionSourceDTO> sources;
        java.util.Set<Integer> ignoredYears;
        Map<String, Map<String, Object>> budgetRows;
        Map<String, BudgetConsumptionData> consumption;
        java.util.Set<String> allKeys;
    }

    public BudgetPreviewContextLoader(SeriesRepository seriesRepository,
                                      FiscalPeriodResolver fiscalPeriodResolver,
                                      BudgetAllocationRepository allocationRepository,
                                      DocumentRepository documentRepository,
                                      TenantErpConnectionRepository tenantErpConnectionRepository) {
        this.seriesRepository = seriesRepository;
        this.fiscalPeriodResolver = fiscalPeriodResolver;
        this.allocationRepository = allocationRepository;
        this.documentRepository = documentRepository;
        this.tenantErpConnectionRepository = tenantErpConnectionRepository;
    }

    BudgetPreviewContext loadContext(ErpConnector erp, BudgetTemplateDTO cfg, LocalDate targetDate,
                                     String externalTenantId, List<String> warnings) {
        LocalDate today = LocalDate.now(ZoneId.systemDefault());
        TenantErpConnection link = resolveTenantLink(erp, externalTenantId);
        Integer fyStart = cfg.getBudgetSource() != null ? cfg.getBudgetSource().getFiscalYearStartMonth() : null;
        PeriodContext period = periodContext(cfg, targetDate, today, link, fyStart);

        boolean byAxes = !"GLOBAL".equalsIgnoreCase(String.valueOf(cfg.getMode()))
                && cfg.getAxes() != null && !cfg.getAxes().isEmpty();
        List<BudgetAxisDTO> axes = byAxes ? cfg.getAxes() : List.of();
        List<BudgetConsumptionSourceDTO> sources = enabledSources(cfg);

        java.util.Set<Integer> ignoredYears = ignoredYears(cfg);
        warnIgnoredYears(ignoredYears, warnings);

        Map<String, Map<String, Object>> budgetRows = loadAllocations(link, period.fiscalYear(), warnings);
        Map<String, BudgetConsumptionData> consumption = loadConsumption(link, sources,
                period.periodStart().minusYears(4), period.periodEnd(), period.periodStart());

        java.util.Set<String> allKeys = allKeys(budgetRows, consumption);
        if (allKeys.isEmpty()) warnings.add("Aucune allocation ou consommation moteur trouvée pour la période " + period.fiscalYear() + ".");

        ContextData data = new ContextData();
        data.byAxes = byAxes;
        data.axes = axes;
        data.sources = sources;
        data.ignoredYears = ignoredYears;
        data.budgetRows = budgetRows;
        data.consumption = consumption;
        data.allKeys = allKeys;
        return buildContext(erp, period, data);
    }

    private PeriodContext periodContext(BudgetTemplateDTO cfg, LocalDate targetDate, LocalDate today,
            TenantErpConnection link, Integer fyStart) {
        LocalDate anchor = targetDate != null ? targetDate : latestDataAnchor(link, today, fyStart);
        FiscalPeriodResolver.FiscalPeriod fp = fiscalPeriodResolver.resolve(fyStart, anchor);
        LocalDate periodStart = fp.start();
        LocalDate periodEnd = fp.endExclusive().minusDays(1);
        LocalDate target = clamp(targetDate != null ? targetDate : defaultTargetDate(cfg, today, periodEnd), periodStart, periodEnd);
        LocalDate consumedUntil = clamp(today.isBefore(target) ? today : target, periodStart, periodEnd);
        return new PeriodContext(periodStart, periodEnd, fp.fiscalYear(), target, consumedUntil);
    }

    private LocalDate clamp(LocalDate value, LocalDate min, LocalDate max) {
        if (value.isBefore(min)) return min;
        if (value.isAfter(max)) return max;
        return value;
    }

    private java.util.Set<Integer> ignoredYears(BudgetTemplateDTO cfg) {
        java.util.Set<Integer> ignoredYears = new java.util.TreeSet<>();
        if (cfg.getForecast() == null || cfg.getForecast().getIgnoredYears() == null) return ignoredYears;
        for (Integer y : cfg.getForecast().getIgnoredYears()) {
            if (y != null) ignoredYears.add(y);
        }
        return ignoredYears;
    }

    private void warnIgnoredYears(java.util.Set<Integer> ignoredYears, List<String> warnings) {
        if (!ignoredYears.isEmpty()) warnings.add("Années exclues des prévisions : " + ignoredYears);
    }

    private java.util.Set<String> allKeys(Map<String, Map<String, Object>> budgetRows,
            Map<String, BudgetConsumptionData> consumption) {
        java.util.Set<String> allKeys = new LinkedHashSet<>(budgetRows.keySet());
        for (BudgetConsumptionData sd : consumption.values()) allKeys.addAll(sd.months.keySet());
        return allKeys;
    }

    private BudgetPreviewContext buildContext(ErpConnector erp, PeriodContext period, ContextData data) {
        BudgetPreviewContext ctx = new BudgetPreviewContext();
        ctx.setPeriodStart(period.periodStart());
        ctx.setPeriodEnd(period.periodEnd());
        ctx.setFiscalYear(period.fiscalYear());
        ctx.setTarget(period.target());
        ctx.setConsumedUntil(period.consumedUntil());
        ctx.setByAxes(data.byAxes);
        ctx.setAxes(data.axes);
        ctx.setSources(data.sources);
        ctx.setIgnoredYears(data.ignoredYears);
        ctx.setErpFiscal(false);
        ctx.setBudgetRows(data.budgetRows);
        ctx.setConsumption(data.consumption);
        ctx.setAllKeys(data.allKeys);
        ctx.setConnectorSeries(loadSeries(erp));
        return ctx;
    }

    private LocalDate latestDataAnchor(TenantErpConnection link, LocalDate today, Integer fiscalYearStartMonth) {
        if (link == null) return today;
        try {
            LocalDate maxDate = documentRepository.findMaxDocumentDateForLink(
                    link.getTenantId(), link.getConnectorId(), link.getExternalId());
            if (maxDate != null) return maxDate.isBefore(today) ? maxDate : today;
            Integer fiscalYear = allocationRepository.findMaxFiscalYearForLink(
                    link.getTenantId(), link.getConnectorId(), link.getExternalId());
            if (fiscalYear != null) return LocalDate.of(fiscalYear, normMonth(fiscalYearStartMonth), 1);
            return today;
        } catch (Exception _) {
            return today;
        }
    }

    private int normMonth(Integer fiscalYearStartMonth) {
        return fiscalYearStartMonth != null && fiscalYearStartMonth >= 1 && fiscalYearStartMonth <= 12
                ? fiscalYearStartMonth : 1;
    }

    private TenantErpConnection resolveTenantLink(ErpConnector erp, String externalTenantId) {
        if (erp == null || erp.getId() == null) return null;
        if (externalTenantId != null && !externalTenantId.isBlank()) {
            return tenantErpConnectionRepository.findByConnectorIdAndExternalId(erp.getId(), externalTenantId).orElse(null);
        }
        return tenantErpConnectionRepository.findByConnectorId(erp.getId()).stream()
                .filter(l -> Boolean.TRUE.equals(l.getActive()))
                .findFirst()
                .orElse(null);
    }

    private Map<String, Map<String, Object>> loadAllocations(TenantErpConnection link, int fiscalYear,
                                                             List<String> warnings) {
        Map<String, Map<String, Object>> out = new LinkedHashMap<>();
        if (link == null) {
            warnings.add("Aucune connexion tenant trouvée pour lire les allocations budget moteur.");
            return out;
        }
        List<BudgetAllocation> allocations = allocationRepository
                .findAllByTenantIdAndConnectorIdAndExternalIdAndFiscalYear(
                        link.getTenantId(), link.getConnectorId(), link.getExternalId(), fiscalYear);
        if (allocations.isEmpty()) {
            warnings.add("Aucune allocation budget moteur importée pour l'exercice " + fiscalYear + ".");
        }
        for (BudgetAllocation allocation : allocations) {
            String key = allocation.getBudgetAxisKey() != null && !allocation.getBudgetAxisKey().isBlank()
                    ? allocation.getBudgetAxisKey() : BudgetKeys.GLOBAL;
            Map<String, Object> row = out.computeIfAbsent(key, k -> {
                Map<String, Object> r = new LinkedHashMap<>();
                r.put(KEY_ALLOCATED, 0d);
                return r;
            });
            row.put(KEY_ALLOCATED, ((Number) row.get(KEY_ALLOCATED)).doubleValue()
                    + (allocation.getAllocatedAmount() != null ? allocation.getAllocatedAmount() : 0.0));
            if (row.get("label") == null && allocation.getLabel() != null) row.put("label", allocation.getLabel());
            if (row.get("currency") == null && allocation.getCurrency() != null) row.put("currency", allocation.getCurrency());
        }
        return out;
    }

    private Map<String, BudgetConsumptionData> loadConsumption(TenantErpConnection link,
            List<BudgetConsumptionSourceDTO> sources, LocalDate from, LocalDate to, LocalDate periodStart) {
        Map<String, BudgetConsumptionData> out = initialConsumption(sources);
        if (link == null) return out;

        for (Document document : budgetDocuments(link, from, to)) {
            addConsumptionDocument(out, sources, document, periodStart);
        }
        return out;
    }

    private Map<String, BudgetConsumptionData> initialConsumption(List<BudgetConsumptionSourceDTO> sources) {
        Map<String, BudgetConsumptionData> out = new LinkedHashMap<>();
        for (BudgetConsumptionSourceDTO source : sources) out.put(source.getKind(), new BudgetConsumptionData());
        return out;
    }

    private List<Document> budgetDocuments(TenantErpConnection link, LocalDate from, LocalDate to) {
        return documentRepository
                .findAllByTenantIdAndConnectorIdAndExternalIdAndIgnoredFalseAndDateBetween(
                        link.getTenantId(), link.getConnectorId(), link.getExternalId(), from, to)
                .stream()
                .filter(d -> d.getDate() != null && d.getAmount() != null)
                .sorted(Comparator.comparing(Document::getDate).reversed())
                .toList();
    }

    private void addConsumptionDocument(Map<String, BudgetConsumptionData> out, List<BudgetConsumptionSourceDTO> sources,
            Document document, LocalDate periodStart) {
        for (BudgetConsumptionSourceDTO source : sources) {
            if (matchesSource(document, source.getKind())) {
                addSourceConsumption(out, source, document, periodStart);
            }
        }
    }

    private void addSourceConsumption(Map<String, BudgetConsumptionData> out, BudgetConsumptionSourceDTO source,
            Document document, LocalDate periodStart) {
        BudgetConsumptionData data = out.computeIfAbsent(source.getKind(), k -> new BudgetConsumptionData());
        String key = document.getBudgetAxisKey() != null && !document.getBudgetAxisKey().isBlank()
                ? document.getBudgetAxisKey() : BudgetKeys.GLOBAL;
        double amount = document.getAmount() != null ? document.getAmount() : 0.0;
        data.months.computeIfAbsent(key, k -> new TreeMap<>())
                .merge(YearMonth.from(document.getDate()), amount, Double::sum);
        if (!document.getDate().isBefore(periodStart)) {
            addCurrentPeriodConsumption(data, source, document, key, amount);
        }
    }

    private void addCurrentPeriodConsumption(BudgetConsumptionData data, BudgetConsumptionSourceDTO source,
            Document document, String key, double amount) {
        String groupLabel = firstNonBlank(document.getGroupLabel(), document.getGroupKey());
        if (groupLabel != null) {
            data.groupBreakdown.computeIfAbsent(key, k -> new LinkedHashMap<>()).merge(groupLabel, amount, Double::sum);
        }
        List<Map<String, Object>> bucket = data.details.computeIfAbsent(key, k -> new ArrayList<>());
        if (bucket.size() < DETAILS_PER_KEY) bucket.add(detailRow(source, document, amount, groupLabel));
    }

    private Map<String, Object> detailRow(BudgetConsumptionSourceDTO source, Document document, double amount, String groupLabel) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("kind", source.getKind());
        row.put("date", document.getDate().toString());
        row.put("month", document.getDate().getMonthValue());
        row.put("year", document.getDate().getYear());
        row.put("amount", round2(amount));
        row.put("status", document.getSourceStatus());
        row.put("group", groupLabel);
        row.put("id", document.getSourceKey());
        return row;
    }

    private boolean matchesSource(Document document, String kind) {
        String k = kind != null ? kind.toUpperCase() : "";
        boolean isCommande = document.getRecordType() == RecordType.COMMANDE;
        boolean isInvoice = document.getRecordType() == RecordType.INVOICE;
        if (BudgetPreviewService.KIND_COMMANDE.equals(k)) return isCommande && !document.isFinal();
        if (BudgetPreviewService.KIND_COMMANDE_CLOSED.equals(k)) return isCommande && document.isFinal();
        if (BudgetPreviewService.KIND_FACTURE.equals(k) || "INVOICE".equals(k)) return isInvoice && document.isFinal();
        if (BudgetPreviewService.KIND_FACTURE_EN_COURS.equals(k)) return isInvoice && !document.isFinal();
        try {
            return document.getRecordType() == RecordType.valueOf(k);
        } catch (Exception _) {
            return false;
        }
    }

    private List<BudgetConsumptionSourceDTO> enabledSources(BudgetTemplateDTO cfg) {
        List<BudgetConsumptionSourceDTO> out = new ArrayList<>();
        if (cfg.getConsumptionSources() == null || cfg.getConsumptionSources().isEmpty()) return defaultSources();
        for (BudgetConsumptionSourceDTO s : cfg.getConsumptionSources()) {
            String kind = canonicalKind(s.getKind());
            if (Boolean.TRUE.equals(s.getEnabled()) && kind != null) {
                s.setKind(kind);
                out.add(s);
            }
        }
        return out.isEmpty() ? defaultSources() : out;
    }

    private List<BudgetConsumptionSourceDTO> defaultSources() {
        return List.of(defaultSource(BudgetPreviewService.KIND_COMMANDE), defaultSource(BudgetPreviewService.KIND_COMMANDE_CLOSED),
                defaultSource(BudgetPreviewService.KIND_FACTURE), defaultSource(BudgetPreviewService.KIND_FACTURE_EN_COURS));
    }

    private BudgetConsumptionSourceDTO defaultSource(String kind) {
        BudgetConsumptionSourceDTO source = new BudgetConsumptionSourceDTO();
        source.setKind(kind);
        source.setEnabled(true);
        return source;
    }

    private String canonicalKind(String kind) {
        String k = kind != null ? kind.toUpperCase() : "";
        if (BudgetPreviewService.KIND_COMMANDE.equals(k)) return BudgetPreviewService.KIND_COMMANDE;
        if (BudgetPreviewService.KIND_COMMANDE_CLOSED.equals(k)) return BudgetPreviewService.KIND_COMMANDE_CLOSED;
        if (BudgetPreviewService.KIND_FACTURE.equals(k) || "INVOICE".equals(k)) return BudgetPreviewService.KIND_FACTURE;
        if (BudgetPreviewService.KIND_FACTURE_EN_COURS.equals(k)) return BudgetPreviewService.KIND_FACTURE_EN_COURS;
        return null;
    }

    private LocalDate defaultTargetDate(BudgetTemplateDTO cfg, LocalDate today, LocalDate periodEnd) {
        String mode = cfg.getForecast() != null ? String.valueOf(cfg.getForecast().getDefaultTargetDateMode()) : "END_OF_YEAR";
        return switch (mode) {
            case "TODAY" -> today;
            case "END_OF_MONTH" -> today.withDayOfMonth(today.lengthOfMonth());
            default -> periodEnd;
        };
    }

    private List<Series> loadSeries(ErpConnector erp) {
        if (erp.getId() == null) return List.of();
        try {
            return seriesRepository.findAllByConnectorIdAndActiveTrue(erp.getId());
        } catch (Exception _) {
            return List.of();
        }
    }
}
