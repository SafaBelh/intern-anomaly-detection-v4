package com.anomaly.detection.budget.service.allocation;

import com.anomaly.detection.budget.entity.BudgetAllocation;
import com.anomaly.detection.budget.dto.BudgetAxisDTO;
import com.anomaly.detection.budget.dto.BudgetSourceDTO;
import com.anomaly.detection.budget.service.shared.BudgetKeys;
import com.anomaly.detection.budget.service.config.FiscalPeriodResolver;
import com.anomaly.detection.common.util.NumberUtil;
import com.anomaly.detection.engine.record.TypedRecordSupport;
import com.anomaly.detection.tenant.entity.TenantErpConnection;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

@Service
public class BudgetAllocationRowMapper {

    private static final List<DateTimeFormatter> DATE_FORMATS = List.of(
            DateTimeFormatter.ofPattern("yyyy-MM-dd"),
            DateTimeFormatter.ofPattern("dd/MM/yyyy"),
            DateTimeFormatter.ofPattern("MM/dd/yyyy"),
            DateTimeFormatter.ofPattern("dd-MM-yyyy"),
            DateTimeFormatter.ofPattern("yyyy/MM/dd"),
            DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH),
            DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH)
    );

    private final FiscalPeriodResolver fiscalPeriodResolver;
    private final TypedRecordSupport typedRecordSupport;
    private final ObjectMapper objectMapper;

    public BudgetAllocationRowMapper(FiscalPeriodResolver fiscalPeriodResolver,
                                     TypedRecordSupport typedRecordSupport,
                                     ObjectMapper objectMapper) {
        this.fiscalPeriodResolver = fiscalPeriodResolver;
        this.typedRecordSupport = typedRecordSupport;
        this.objectMapper = objectMapper;
    }

    BudgetAllocation toAllocation(Map<String, String> raw, TenantErpConnection link,
                                  BudgetSourceDTO source, List<BudgetAxisDTO> axes) {
        Map<String, String> row = typedRecordSupport.caseInsensitiveView(raw);
        if (!tenantMatches(row, source, link.getExternalId())) return null;

        String amountRaw = typedRecordSupport.resolve(row, BudgetAllocationImporter.AMOUNT_ALIAS, source.getAllocatedAmountColumn());
        Double amount = NumberUtil.parseFlexibleAmount(amountRaw);
        if (amount == null) return null;

        ImportPeriod period = resolvePeriod(row, source);
        if (period == null) return null;

        Set<String> used = usedColumns(source, axes);
        BudgetAllocation allocation = new BudgetAllocation();
        allocation.setTenantId(link.getTenantId());
        allocation.setConnectorId(link.getConnectorId());
        allocation.setExternalId(link.getExternalId());
        allocation.setBudgetAxisKey(axisKey(row, axes));
        allocation.setFiscalYear(period.fiscalYear());
        allocation.setPeriodStart(period.start());
        allocation.setPeriodEnd(period.endInclusive());
        allocation.setAllocatedAmount(amount);
        allocation.setLabel(typedRecordSupport.resolve(row, BudgetAllocationImporter.LABEL_ALIAS, source.getLabelColumn()));
        allocation.setCurrency(typedRecordSupport.resolve(row, BudgetAllocationImporter.CURRENCY_ALIAS, source.getCurrencyColumn()));
        allocation.setSourceKey(sourceKey(allocation));
        allocation.setExtraData(extraData(raw, used));
        return allocation;
    }

    void copy(BudgetAllocation source, BudgetAllocation target) {
        target.setTenantId(source.getTenantId());
        target.setConnectorId(source.getConnectorId());
        target.setExternalId(source.getExternalId());
        target.setBudgetAxisKey(source.getBudgetAxisKey());
        target.setFiscalYear(source.getFiscalYear());
        target.setPeriodStart(source.getPeriodStart());
        target.setPeriodEnd(source.getPeriodEnd());
        target.setAllocatedAmount(source.getAllocatedAmount());
        target.setLabel(source.getLabel());
        target.setCurrency(source.getCurrency());
        target.setSourceKey(source.getSourceKey());
        target.setExtraData(source.getExtraData());
    }

    private boolean tenantMatches(Map<String, String> row, BudgetSourceDTO source, String externalId) {
        if (isBlank(source.getTenantColumn())) return true;
        if (isBlank(externalId)) return false;
        String tenant = typedRecordSupport.resolve(row, BudgetAllocationImporter.TENANT_ALIAS, source.getTenantColumn());
        return tenant != null && tenant.trim().equals(externalId.trim());
    }

    private ImportPeriod resolvePeriod(Map<String, String> row, BudgetSourceDTO source) {
        String mode = source.getDateMode() != null ? source.getDateMode() : "NO_DATE";
        Integer startMonth = source.getFiscalYearStartMonth();
        if ("YEAR_COLUMN".equalsIgnoreCase(mode)) {
            Integer year = parseInteger(typedRecordSupport.resolve(row, BudgetAllocationImporter.YEAR_ALIAS, source.getYearColumn()));
            return year != null ? periodForYear(startMonth, year) : null;
        }
        if ("START_END_COLUMNS".equalsIgnoreCase(mode)) {
            LocalDate start = parseDate(typedRecordSupport.resolve(row, BudgetAllocationImporter.START_ALIAS, source.getStartDateColumn()));
            LocalDate end = parseDate(typedRecordSupport.resolve(row, BudgetAllocationImporter.END_ALIAS, source.getEndDateColumn()));
            if (start == null || end == null || end.isBefore(start)) return null;
            int fiscalYear = fiscalPeriodResolver.resolve(startMonth, start).fiscalYear();
            return new ImportPeriod(fiscalYear, start, end);
        }
        if ("DATE_COLUMN".equalsIgnoreCase(mode)) {
            LocalDate date = parseDate(typedRecordSupport.resolve(row, BudgetAllocationImporter.DATE_ALIAS, source.getDateColumn()));
            return date != null ? periodForDate(startMonth, date) : null;
        }
        return periodForDate(startMonth, LocalDate.now(ZoneId.systemDefault()));
    }

    private ImportPeriod periodForYear(Integer startMonth, Integer year) {
        FiscalPeriodResolver.FiscalPeriod fp = fiscalPeriodResolver.resolveForYear(startMonth, year);
        return new ImportPeriod(fp.fiscalYear(), fp.start(), fp.endExclusive().minusDays(1));
    }

    private ImportPeriod periodForDate(Integer startMonth, LocalDate date) {
        FiscalPeriodResolver.FiscalPeriod fp = fiscalPeriodResolver.resolve(startMonth, date);
        return new ImportPeriod(fp.fiscalYear(), fp.start(), fp.endExclusive().minusDays(1));
    }

    private String axisKey(Map<String, String> row, List<BudgetAxisDTO> axes) {
        if (axes == null || axes.isEmpty()) return BudgetKeys.GLOBAL;
        List<String> labels = new ArrayList<>();
        List<String> values = new ArrayList<>();
        for (int i = 0; i < axes.size(); i++) {
            BudgetAxisDTO axis = axes.get(i);
            if (axis == null) continue;
            labels.add(axisLabel(axis));
            String value = typedRecordSupport.resolve(row, BudgetAllocationImporter.axisAlias(i), axis.getBudgetColumn());
            values.add(value != null ? value.trim() : "");
        }
        boolean any = values.stream().anyMatch(v -> v != null && !v.isBlank());
        return any ? BudgetKeys.join(labels, values) : BudgetKeys.GLOBAL;
    }

    private String axisLabel(BudgetAxisDTO axis) {
        return labelOf(firstNonBlank(axis.getKey(), axis.getLabel(), axis.getBudgetColumn()));
    }

    private Set<String> usedColumns(BudgetSourceDTO source, List<BudgetAxisDTO> axes) {
        Set<String> used = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        addUsed(used, BudgetAllocationImporter.AMOUNT_ALIAS, source.getAllocatedAmountColumn());
        addUsed(used, BudgetAllocationImporter.YEAR_ALIAS, source.getYearColumn());
        addUsed(used, BudgetAllocationImporter.START_ALIAS, source.getStartDateColumn());
        addUsed(used, BudgetAllocationImporter.END_ALIAS, source.getEndDateColumn());
        addUsed(used, BudgetAllocationImporter.DATE_ALIAS, source.getDateColumn());
        addUsed(used, BudgetAllocationImporter.CURRENCY_ALIAS, source.getCurrencyColumn());
        addUsed(used, BudgetAllocationImporter.LABEL_ALIAS, source.getLabelColumn());
        addUsed(used, BudgetAllocationImporter.TENANT_ALIAS, source.getTenantColumn());
        if (axes != null) {
            for (int i = 0; i < axes.size(); i++) {
                BudgetAxisDTO axis = axes.get(i);
                if (axis != null) addUsed(used, BudgetAllocationImporter.axisAlias(i), axis.getBudgetColumn());
            }
        }
        return used;
    }

    private void addUsed(Set<String> used, String alias, String sourceRef) {
        if (!isBlank(alias)) used.add(alias);
        if (!isBlank(sourceRef)) {
            used.add(sourceRef);
            used.add(labelOf(sourceRef));
        }
    }

    private String extraData(Map<String, String> raw, Set<String> used) {
        Map<String, String> extra = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : raw.entrySet()) {
            if (used.contains(entry.getKey())) continue;
            if (entry.getValue() != null && !entry.getValue().isBlank()) extra.put(entry.getKey(), entry.getValue().trim());
        }
        try {
            return objectMapper.writeValueAsString(extra);
        } catch (Exception _) {
            return "{}";
        }
    }

    private String sourceKey(BudgetAllocation allocation) {
        return allocation.getBudgetAxisKey() + ":" + allocation.getFiscalYear();
    }

    private LocalDate parseDate(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String trimmed = raw.trim();
        for (DateTimeFormatter fmt : DATE_FORMATS) {
            try {
                return LocalDate.parse(trimmed, fmt);
            } catch (DateTimeParseException _) { /* unparseable with this formatter; try the next date format */ }
        }
        if (trimmed.length() > 10) return parseDate(trimmed.substring(0, 10));
        return null;
    }

    private Integer parseInteger(String raw) {
        if (raw == null || raw.isBlank()) return null;
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException _) {
            return null;
        }
    }

    private String labelOf(String ref) {
        if (ref == null) return "";
        String value = ref.contains(".") ? ref.substring(ref.lastIndexOf('.') + 1) : ref;
        return value.trim();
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

    private record ImportPeriod(int fiscalYear, LocalDate start, LocalDate endInclusive) {}
}
