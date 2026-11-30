package com.anomaly.detection.connector.service;

import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

@Service
public class SeriesProfileCalculator {

    private static final String KEY_COLUMNS = "columns";
    private static final String KEY_LABEL = "label";
    private static final String KEY_SCORE = "score";

    private final SeriesProfileGroupingCalculator groupingCalculator;
    private final SeriesProfileMath math;

    public SeriesProfileCalculator(SeriesProfileGroupingCalculator groupingCalculator,
            SeriesProfileMath math) {
        this.groupingCalculator = groupingCalculator;
        this.math = math;
    }

    static final class CalculateRequest {
        String sql;
        String dateColumn;
        String amountColumn;
        List<String> dimCols;
        Map<String, String> dimLabels;
        String tenantColumn;
        List<String> focusCombo;
        Integer lookbackYears;
        int cap;
        SeriesProfileDataFetcher.FetchResult fetch;
    }

    Map<String, Object> calculate(CalculateRequest request) {
        Map<String, Object> windowInfo = new LinkedHashMap<>();
        windowInfo.put("lookbackYears", request.lookbackYears);
        List<SeriesProfileDataFetcher.Row> rows = applyLookbackWindow(request, windowInfo);
        if (rows.isEmpty())
            return error("Aucune ligne dans la fenêtre des " + request.lookbackYears + " dernières années.");

        List<List<String>> combos = groupingCalculator.buildCombos(request.dimCols);
        List<Map<String, Object>> ranked = new ArrayList<>();
        for (List<String> combo : combos) {
            ranked.add(groupingCalculator.fastGroupingStats(rows, request.dimCols, combo, request.dimLabels));
        }
        ranked.sort((a, b) -> Double.compare((double) b.get(KEY_SCORE), (double) a.get(KEY_SCORE)));

        List<String> focus = resolveFocus(request, ranked);
        Map<String, Object> focusDetail = groupingCalculator.detailedGrouping(rows, request.dimCols, focus, request.dimLabels);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("status", "ok");
        out.put("rowsAnalyzed", rows.size());
        out.put("rowsInvalid", request.fetch.invalid());
        out.put("window", windowInfo);
        out.put("sampled", request.fetch.rows().size() >= request.cap);
        out.put("dateSpan", dateSpan(rows));
        out.put("dimensions", dimensionCards(rows, request.dimCols, request.dimLabels));
        out.put("combos", ranked);
        out.put("focus", focusDetail);
        out.put("timeline", timeline(rows));
        out.put("recommendation", recommendation(ranked, focus));
        out.put("provenance", provenance(request.sql, request.dateColumn, request.amountColumn, request.dimCols, request.dimLabels, request.tenantColumn));
        out.put("scoreFormula", "SeriesQuality = 100·(0.30·S_montant + 0.20·S_support + 0.20·S_signal + 0.15·S_rythme + 0.10·S_saison + 0.05·S_stat) · GroupingScore = qualité pondérée × (0.5 + 0.5·couverture)");
        return out;
    }

    private static List<SeriesProfileDataFetcher.Row> applyLookbackWindow(CalculateRequest request,
                                                                          Map<String, Object> windowInfo) {
        List<SeriesProfileDataFetcher.Row> rows = request.fetch.rows();
        if (request.lookbackYears == null || request.lookbackYears <= 0) return rows;

        int maxDay = Integer.MIN_VALUE;
        for (SeriesProfileDataFetcher.Row row : rows) {
            if (row.epochDay() > maxDay) maxDay = row.epochDay();
        }
        int cutoff = (int) LocalDate.ofEpochDay(maxDay).minusYears(request.lookbackYears).toEpochDay();
        List<SeriesProfileDataFetcher.Row> windowed = new ArrayList<>();
        for (SeriesProfileDataFetcher.Row row : rows) {
            if (row.epochDay() >= cutoff) windowed.add(row);
        }
        windowInfo.put("from", LocalDate.ofEpochDay(cutoff).toString());
        windowInfo.put("droppedRows", rows.size() - windowed.size());
        windowInfo.put("totalRows", rows.size());
        return windowed;
    }

    private static List<String> resolveFocus(CalculateRequest request, List<Map<String, Object>> ranked) {
        if (request.focusCombo != null && !request.focusCombo.isEmpty() && request.dimCols.containsAll(request.focusCombo)) {
            return request.focusCombo;
        }
        return castColumns(ranked.get(0).get(KEY_COLUMNS));
    }

    private static Map<String, Object> error(String message) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("status", "error");
        out.put("message", message);
        return out;
    }

    @SuppressWarnings("unchecked")
    private static List<String> castColumns(Object columns) {
        return (List<String>) columns;
    }

    private Map<String, Object> dateSpan(List<SeriesProfileDataFetcher.Row> rows) {
        int min = Integer.MAX_VALUE;
        int max = Integer.MIN_VALUE;
        for (SeriesProfileDataFetcher.Row r : rows) { min = Math.min(min, r.epochDay()); max = Math.max(max, r.epochDay()); }
        LocalDate from = LocalDate.ofEpochDay(min);
        LocalDate to = LocalDate.ofEpochDay(max);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("from", from.toString());
        out.put("to", to.toString());
        out.put("months", (int) java.time.temporal.ChronoUnit.MONTHS.between(YearMonth.from(from), YearMonth.from(to)) + 1);
        return out;
    }

    private List<Map<String, Object>> dimensionCards(List<SeriesProfileDataFetcher.Row> rows, List<String> dims, Map<String, String> labels) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (int i = 0; i < dims.size(); i++) {
            java.util.Set<String> distinct = new java.util.HashSet<>();
            int empty = 0;
            for (SeriesProfileDataFetcher.Row r : rows) {
                if ("∅".equals(r.dims()[i])) empty++;
                distinct.add(r.dims()[i]);
            }
            Map<String, Object> card = new LinkedHashMap<>();
            card.put("column", dims.get(i));
            card.put(KEY_LABEL, labels.getOrDefault(dims.get(i), dims.get(i)));
            card.put("cardinality", distinct.size());
            card.put("emptyPct", math.round(100.0 * empty / Math.max(1, rows.size()), 1));
            out.add(card);
        }
        return out;
    }

    private List<Map<String, Object>> timeline(List<SeriesProfileDataFetcher.Row> rows) {
        TreeMap<YearMonth, double[]> byMonth = new TreeMap<>();
        for (SeriesProfileDataFetcher.Row r : rows) {
            YearMonth ym = YearMonth.from(LocalDate.ofEpochDay(r.epochDay()));
            byMonth.computeIfAbsent(ym, k -> new double[2]);
            byMonth.get(ym)[0] += 1;
            byMonth.get(ym)[1] += r.amount();
        }
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map.Entry<YearMonth, double[]> e : byMonth.entrySet()) {
            Map<String, Object> point = new LinkedHashMap<>();
            point.put("month", e.getKey().toString());
            point.put("docs", (int) e.getValue()[0]);
            point.put("amount", math.round(e.getValue()[1], 2));
            out.add(point);
        }
        return out.size() > 72 ? out.subList(out.size() - 72, out.size()) : out;
    }

    private Map<String, Object> recommendation(List<Map<String, Object>> ranked, List<String> focus) {
        Map<String, Object> best = ranked.get(0);
        double bestScore = (double) best.get(KEY_SCORE);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("comboId", best.get("id"));
        out.put(KEY_COLUMNS, best.get(KEY_COLUMNS));
        out.put(KEY_LABEL, best.get(KEY_LABEL));
        out.put(KEY_SCORE, best.get(KEY_SCORE));
        String sentence = "Regroupement recommandé : " + best.get(KEY_LABEL)
                + " — score " + best.get(KEY_SCORE)
                + " (" + best.get("viableSeriesCount") + " séries viables, couverture " + best.get("coverage") + " %).";
        List<String> advice = new ArrayList<>();
        advice.add(sentence);
        if ((double) best.get("coverage") < 50)
            advice.add("Couverture faible : moins de la moitié des documents tombent dans des séries suivies — surveillez le reste via les contrôles globaux (volume).");
        Object mcv = best.get("medianRobustCv");
        if (mcv instanceof Number num && num.doubleValue() > 0.5)
            advice.add("Les montants restent dispersés (CV robuste médian " + mcv + ") — attendez-vous à des tolérances larges sur ces séries.");
        if (ranked.size() > 1) {
            Map<String, Object> second = ranked.get(1);
            double delta = bestScore - (double) second.get(KEY_SCORE);
            if (delta < 3)
                advice.add("Alternative quasi équivalente : " + second.get(KEY_LABEL) + " (score " + second.get(KEY_SCORE) + ") — préférez la dimension la plus stable métier.");
        }
        out.put("advice", advice);
        out.put("focusIsBest", String.join("+", focus).equals(best.get("id")));
        return out;
    }

    private static Map<String, Object> provenance(String sql, String dateColumn, String amountColumn,
                                                  List<String> dimCols, Map<String, String> dimLabels,
                                                  String tenantColumn) {
        List<String> tables = extractTables(sql);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("tables", tables);
        Map<String, Object> roles = new LinkedHashMap<>();
        roles.put("date", dateColumn);
        roles.put("amount", amountColumn);
        if (tenantColumn != null && !tenantColumn.isBlank()) roles.put("tenant", tenantColumn);
        out.put("roles", roles);
        List<Map<String, String>> dims = new ArrayList<>();
        for (String c : dimCols) {
            Map<String, String> d = new LinkedHashMap<>();
            d.put("column", c);
            d.put(KEY_LABEL, dimLabels.getOrDefault(c, c));
            dims.add(d);
        }
        out.put("dimensions", dims);
        return out;
    }

    private static List<String> extractTables(String sql) {
        List<String> tables = new ArrayList<>();
        String text = sql != null ? sql : "";
        int index = 0;
        while (index < text.length()) {
            char ch = text.charAt(index);
            if (!isIdentifierStart(ch)) {
                index++;
                continue;
            }

            int wordEnd = readIdentifierPartEnd(text, index + 1);
            String word = text.substring(index, wordEnd);
            if ("from".equalsIgnoreCase(word) || "join".equalsIgnoreCase(word)) {
                index = addNextTable(text, wordEnd, tables);
            } else {
                index = wordEnd;
            }
        }
        return tables;
    }

    private static int addNextTable(String text, int index, List<String> tables) {
        int tableStart = skipWhitespace(text, index);
        int tableEnd = readTableNameEnd(text, tableStart);
        if (tableEnd > tableStart) {
            String table = text.substring(tableStart, tableEnd);
            if (!tables.contains(table)) tables.add(table);
            return tableEnd;
        }
        return tableStart;
    }

    private static int skipWhitespace(String text, int index) {
        int pos = index;
        while (pos < text.length() && Character.isWhitespace(text.charAt(pos))) pos++;
        return pos;
    }

    private static int readTableNameEnd(String text, int index) {
        int pos = index;
        if (pos >= text.length() || !isIdentifierStart(text.charAt(pos))) return index;

        pos = readIdentifierPartEnd(text, pos + 1);
        while (pos + 1 < text.length() && text.charAt(pos) == '.' && isIdentifierStart(text.charAt(pos + 1))) {
            pos = readIdentifierPartEnd(text, pos + 2);
        }
        return pos;
    }

    private static int readIdentifierPartEnd(String text, int index) {
        int pos = index;
        while (pos < text.length() && isIdentifierPart(text.charAt(pos))) pos++;
        return pos;
    }

    private static boolean isIdentifierStart(char ch) {
        return ch == '_' || (ch >= 'A' && ch <= 'Z') || (ch >= 'a' && ch <= 'z');
    }

    private static boolean isIdentifierPart(char ch) {
        return isIdentifierStart(ch) || (ch >= '0' && ch <= '9');
    }
}
