package com.anomaly.detection.series.service;

import com.anomaly.detection.common.util.JsonUtil;
import com.anomaly.detection.document.dto.DocumentDTO;
import com.anomaly.detection.engine.python.SeriesComputeRequest;
import com.anomaly.detection.engine.python.SeriesComputeResponse;
import com.anomaly.detection.pipeline.repository.PipelineRepository;
import com.anomaly.detection.series.entity.Series;
import com.anomaly.detection.series.dto.SeriesDTO;
import org.springframework.stereotype.Service;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

import static com.anomaly.detection.common.util.NumberUtil.round2;

@Service
public class SeriesGroupingSupport {

    private static final String KEY_GROUP_KEY = "group_key";
    private static final String KEY_GROUP_LABEL = "group_label";
    private static final List<RhythmRange> RHYTHM_RANGES = List.of(
            new RhythmRange(360, Integer.MAX_VALUE, "Yearly"),
            new RhythmRange(170, 190, "Semi-Annually"),
            new RhythmRange(80, 100, "Quarterly"),
            new RhythmRange(46, 75, "Bi-Monthly"),
            new RhythmRange(25, 35, "Monthly"),
            new RhythmRange(12, 16, "Bi-Weekly"),
            new RhythmRange(6, 8, "Weekly"),
            new RhythmRange(1, 1, "Daily"));

    private record RhythmRange(int min, int max, String label) {
        private boolean matches(int days) {
            return days >= min && days <= max;
        }
    }

    private record NeighborMu(Double previous, Double next, int previousDistance, int nextDistance) {}

    private final PipelineRepository pipelineRepository;
    private final ObjectMapper objectMapper;

    public SeriesGroupingSupport(PipelineRepository pipelineRepository,
            ObjectMapper objectMapper) {
        this.pipelineRepository = pipelineRepository;
        this.objectMapper = objectMapper;
    }

    List<String> normalizeGroupCols(List<String> groupCols) {
        if (groupCols == null) return null;
        List<String> out = new ArrayList<>();
        for (String col : groupCols) {
            if (col == null || col.isBlank()) continue;
            String c = col.toLowerCase().replace(" ", "");
            String mapped;
            if (c.contains(KEY_GROUP_KEY) || c.contains("groupkey") || c.contains("fournisseur")) mapped = KEY_GROUP_KEY;
            else if (c.contains(KEY_GROUP_LABEL) || c.contains("grouplabel") || c.contains("label") || c.contains("libel") || c.contains("article") || c.contains("categ")) mapped = KEY_GROUP_LABEL;
            else mapped = col;
            if (!out.contains(mapped)) out.add(mapped);
        }
        return out;
    }

    String buildGroupKeyExtrasJson(Map<String, String> extraFields, List<String> groupCols) {
        Map<String, String> extras = buildGroupKeyExtrasMap(extraFields, groupCols);
        return extras.isEmpty() ? null : JsonUtil.write(objectMapper, extras);
    }

    Map<String, String> buildGroupKeyExtrasMap(Map<String, String> extraFields, List<String> groupCols) {
        Map<String, String> extras = new TreeMap<>();
        if (groupCols == null || groupCols.isEmpty())
            return extras;

        for (String col : groupCols) {
            if (col.equals(KEY_GROUP_KEY) || col.equals(KEY_GROUP_LABEL))
                continue;
            String value = (extraFields != null) ? extraFields.getOrDefault(col, "") : "";
            extras.put(col, value);
        }
        return extras;
    }

    SeriesComputeRequest buildComputeRequest(
            List<DocumentDTO> documentDTOs, List<String> groupCols) {

        List<SeriesComputeRequest.DocumentRow> rows = documentDTOs.stream()
                .map(dto -> {
                    SeriesComputeRequest.DocumentRow row = new SeriesComputeRequest.DocumentRow();
                    row.setId(dto.getId() != null ? dto.getId().toString() : null);
                    row.setGroupKey(dto.getGroupKey());
                    row.setGroupLabel(dto.getGroupLabel());
                    row.setGroupKeyExtras(buildGroupKeyExtrasMap(dto.getExtraFields(), groupCols));
                    row.setAmount(dto.getAmount());
                    row.setDate(dto.getDate().toString());
                    row.setExtraFields(dto.getExtraFields());
                    return row;
                })
                .toList();

        SeriesComputeRequest request = new SeriesComputeRequest();
        request.setGroupCols(groupCols);
        request.setDocuments(rows);
        return request;
    }

    List<SeriesDTO> mapResponseToDTOs(SeriesComputeResponse response, List<String> groupCols) {
        if (response.getSeries() == null)
            return Collections.emptyList();
        return response.getSeries().stream().map(r -> {
            SeriesDTO dto = new SeriesDTO();
            dto.setGroupKey(r.getGroupKey());
            dto.setGroupLabel(r.getGroupLabel());
            dto.setGroupCols(groupCols);
            dto.setN(r.getN());
            dto.setMu(r.getMu());
            dto.setSigma(r.getSigma());
            dto.setCv(r.getCv());
            dto.setMedianGapDays(r.getMedianGapDays());
            dto.setLastDate(r.getLastDate() != null
                    ? LocalDate.parse(r.getLastDate(), DateTimeFormatter.ISO_LOCAL_DATE)
                    : null);
            dto.setMonthlyMuMap(r.getMonthlyMu());
            dto.setLowVolume(r.getLowVolume());
            dto.setHighCv(r.getHighCv());
            dto.setClusterDetected(r.getClusterDetected());
            dto.setClusterMessage(r.getClusterMessage());
            if (r.getIgnoredDocumentIds() != null) {
                dto.setIgnoredDocumentIds(r.getIgnoredDocumentIds().stream()
                        .map(UUID::fromString)
                        .toList());
            }
            if (r.getActiveDocumentIds() != null) {
                dto.setActiveDocumentIds(r.getActiveDocumentIds().stream()
                        .map(UUID::fromString)
                        .toList());
            }
            if (r.getNoiseDetails() != null) {
                dto.setNoiseDetails(r.getNoiseDetails().stream().map(nd -> {
                    SeriesDTO.NoiseDetailDTO noise = new SeriesDTO.NoiseDetailDTO();
                    noise.setId(nd.getId());
                    noise.setAmount(nd.getAmount());
                    noise.setDate(nd.getDate());
                    return noise;
                }).toList());
            }
            dto.setFlagged(r.getFlagged());

            if (r.getGroupKeyExtras() != null) {
                dto.setGroupKeyExtras(r.getGroupKeyExtras().entrySet().stream()
                        .collect(java.util.stream.Collectors.toMap(
                                Map.Entry::getKey,
                                e -> e.getValue() != null ? e.getValue() : "")));
            }

            dto.setTolerancePct(10.0);
            dto.setToleranceDays(10);
            dto.setUseSeasonality(Boolean.TRUE.equals(r.getUseSeasonality()));
            dto.setActive(true);
            dto.setRhythm(calculateRhythm(dto.getMedianGapDays()));
            return dto;
        }).toList();
    }

    SeriesDTO enrichDTO(SeriesDTO dto, Series entity) {
        enrichPipelineFields(dto, entity);
        enrichGroupFields(dto, entity);
        Map<Integer, Double> monthlyMu = monthlyMuMap(dto, entity);
        dto.setRhythm(calculateRhythm(dto.getMedianGapDays()));
        enrichMonthlyProfile(dto, entity, monthlyMu);
        return dto;
    }

    private void enrichPipelineFields(SeriesDTO dto, Series entity) {
        pipelineRepository.findById(entity.getPipelineId()).ifPresent(p -> {
            dto.setKind(p.getKind());
            dto.setTemplateKey(p.getTemplateKey());
            if (p.getKind() == com.anomaly.detection.pipeline.enums.PipelineKind.COMMANDE) {
                dto.setBudgetCode(entity.getGroupKey());
                dto.setBudgetLabel(entity.getGroupLabel());
            }
            dto.setDisplayName(buildSeriesDisplayName(entity));
        });
    }

    private void enrichGroupFields(SeriesDTO dto, Series entity) {
        if (entity.getGroupCols() != null) {
            dto.setGroupCols(JsonUtil.read(objectMapper, entity.getGroupCols(),
                    new TypeReference<List<String>>() {}, null));
        }
        if (entity.getGroupKeyExtras() != null) {
            dto.setGroupKeyExtras(JsonUtil.read(objectMapper, entity.getGroupKeyExtras(),
                    new TypeReference<Map<String, String>>() {}, null));
        }
    }

    private Map<Integer, Double> monthlyMuMap(SeriesDTO dto, Series entity) {
        if (entity.getMonthlyMu() == null) return null;
        Map<Integer, Double> monthlyMu = JsonUtil.read(objectMapper, entity.getMonthlyMu(),
                new TypeReference<Map<Integer, Double>>() {}, null);
        dto.setMonthlyMuMap(monthlyMu);
        return monthlyMu;
    }

    private void enrichMonthlyProfile(SeriesDTO dto, Series entity, Map<Integer, Double> monthlyMu) {
        if (monthlyMu == null || monthlyMu.isEmpty()) return;
        double mu = entity.getMu() != null ? entity.getMu() : 0.0;
        if (Boolean.TRUE.equals(entity.getUseSeasonality())) {
            setSeasonalProfile(dto, entity, monthlyMu, mu);
        } else {
            dto.setMonthlyProfile(monthlyProfile(month -> monthlyMu.getOrDefault(month, mu)));
        }
    }

    private void setSeasonalProfile(SeriesDTO dto, Series entity, Map<Integer, Double> monthlyMu, double mu) {
        double tol = entity.getTolerancePct() != null ? entity.getTolerancePct() : 10.0;
        double lo = monthlyMu.values().stream().filter(v -> v != null && v > 0).mapToDouble(Double::doubleValue).min().orElse(mu);
        double hi = monthlyMu.values().stream().filter(v -> v != null && v > 0).mapToDouble(Double::doubleValue).max().orElse(mu);
        dto.setSeasonalLow(round2(lo * (1 - tol / 100)));
        dto.setSeasonalHigh(round2(hi * (1 + tol / 100)));
        dto.setMonthlyProfile(monthlyProfile(month -> seasonalMonthMu(monthlyMu, month, mu)));
    }

    private List<Double> monthlyProfile(java.util.function.IntToDoubleFunction valueForMonth) {
        List<Double> profile = new ArrayList<>(12);
        for (int m = 1; m <= 12; m++) profile.add(round2(valueForMonth.applyAsDouble(m)));
        return profile;
    }

    String buildGroupKeyExtrasJsonFromDTO(SeriesDTO dto, List<String> groupCols) {
        Map<String, String> extras = new TreeMap<>();
        for (String col : groupCols) {
            if (col.equals(KEY_GROUP_KEY) || col.equals(KEY_GROUP_LABEL))
                continue;

            String value = (dto.getGroupKeyExtras() != null)
                    ? dto.getGroupKeyExtras().getOrDefault(col, "")
                    : "";
            extras.put(col, value);
        }
        return extras.isEmpty() ? null : JsonUtil.write(objectMapper, extras);
    }

    private String buildSeriesDisplayName(Series entity) {
        java.util.LinkedHashSet<String> parts = new java.util.LinkedHashSet<>();
        addDisplayPartsFromGroupKey(parts, entity.getGroupKey());
        if (parts.isEmpty() && entity.getGroupKeyExtras() != null) {
            addDisplayPartsFromExtras(parts, entity.getGroupKeyExtras());
        }
        if (parts.isEmpty()) addDisplayPart(parts, entity.getGroupLabel());
        if (!parts.isEmpty()) return String.join(" · ", parts);
        return fallbackDisplayName(entity);
    }

    private String fallbackDisplayName(Series entity) {
        return entity.getGroupKey() != null ? entity.getGroupKey() : "";
    }

    private void addDisplayPartsFromGroupKey(java.util.Set<String> parts, String groupKey) {
        if (groupKey == null || groupKey.isBlank() || groupKey.indexOf('=') < 0) return;
        for (String seg : groupKey.split("\\|")) {
            int eq = seg.indexOf('=');
            addDisplayPart(parts, eq >= 0 ? seg.substring(eq + 1) : seg);
        }
    }

    private void addDisplayPartsFromExtras(java.util.Set<String> parts, String extrasJson) {
        Map<String, String> extras = JsonUtil.read(objectMapper, extrasJson,
                new TypeReference<Map<String, String>>() {}, null);
        if (extras == null) return;
        for (String v : extras.values()) addDisplayPart(parts, v);
    }

    private void addDisplayPart(java.util.Set<String> parts, String value) {
        if (value != null && !value.isBlank()) parts.add(value.trim());
    }

    private static double seasonalMonthMu(Map<Integer, Double> monthlyMu, int month, double globalMu) {
        if (monthlyMu == null || monthlyMu.isEmpty()) return globalMu;
        Double exact = monthlyMu.get(month);
        if (exact != null && exact > 0) return exact;
        NeighborMu neighbor = neighborMu(monthlyMu, month);
        return interpolatedMonthMu(monthlyMu, globalMu, neighbor);
    }

    private static NeighborMu neighborMu(Map<Integer, Double> monthlyMu, int month) {
        Double previous = null;
        Double next = null;
        int previousDistance = 0;
        int nextDistance = 0;
        for (int d = 1; d <= 6; d++) {
            int pm = ((month - 1 - d + 12) % 12) + 1;
            int nm = ((month - 1 + d) % 12) + 1;
            if (previous == null && validMonthMu(monthlyMu, pm)) { previous = monthlyMu.get(pm); previousDistance = d; }
            if (next == null && validMonthMu(monthlyMu, nm)) { next = monthlyMu.get(nm); nextDistance = d; }
            if (previous != null && next != null) break;
        }
        return new NeighborMu(previous, next, previousDistance, nextDistance);
    }

    private static boolean validMonthMu(Map<Integer, Double> monthlyMu, int month) {
        Double value = monthlyMu.get(month);
        return value != null && value > 0;
    }

    private static double interpolatedMonthMu(Map<Integer, Double> monthlyMu, double globalMu, NeighborMu neighbor) {
        if (neighbor.previous() != null && neighbor.next() != null) {
            double w = (double) neighbor.previousDistance() / (neighbor.previousDistance() + neighbor.nextDistance());
            return neighbor.previous() + (neighbor.next() - neighbor.previous()) * w;
        }
        if (neighbor.previous() != null) return neighbor.previous();
        if (neighbor.next() != null) return neighbor.next();
        double mean = monthlyMu.values().stream().filter(v -> v != null && v > 0).mapToDouble(Double::doubleValue).average().orElse(globalMu);
        return mean > 0 ? mean : globalMu;
    }

    String calculateRhythm(Integer days) {
        if (days == null || days <= 0)
            return "Unknown";
        for (RhythmRange range : RHYTHM_RANGES) {
            if (range.matches(days)) return range.label();
        }
        return "Custom (" + days + " days)";
    }
}
