package com.anomaly.detection.engine.run;

import com.anomaly.detection.document.dto.DocumentDTO;
import com.anomaly.detection.pipeline.dto.config.PipelineConfigDTO;
import com.anomaly.detection.pipeline.entity.Pipeline;
import com.anomaly.detection.series.entity.Series;
import com.anomaly.detection.series.enums.SeriesState;
import com.anomaly.detection.series.repository.SeriesRepository;
import com.anomaly.detection.common.util.JsonUtil;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;

@Component
public class SeriesResolver {

    private static final String KEY_LABEL = "label";

    private final SeriesRepository seriesRepository;
    private final ObjectMapper objectMapper;

    public SeriesResolver(SeriesRepository seriesRepository, ObjectMapper objectMapper) {
        this.seriesRepository = seriesRepository;
        this.objectMapper = objectMapper;
    }

    public Series createLearningSeries(Pipeline pipeline, UUID tenantId, DocumentDTO dto,
                                        List<String> groupCols, PipelineConfigDTO config) {
        Series series = new Series();
        series.setTenantId(tenantId);
        series.setPipelineId(pipeline.getId());
        series.setConnectorId(pipeline.getConnectorId());
        series.setExternalId(pipeline.getExternalId());
        series.setGroupKey(dto.getGroupKey());
        series.setGroupLabel((groupCols != null && groupCols.contains(KEY_LABEL)) ? dto.getGroupLabel() : null);
        series.setGroupCols(JsonUtil.write(objectMapper, groupCols));

        Map<String, String> extras = buildGroupKeyExtrasMap(dto.getExtraFields(), groupCols);
        extras.values().removeIf(v -> v == null || v.isEmpty());
        if (!extras.isEmpty()) {
            series.setGroupKeyExtras(JsonUtil.write(objectMapper, extras));
        }

        series.setN(0);
        series.setMu(0.0);
        series.setSigma(0.0);
        series.setCv(0.0);
        series.setTolerancePct(config != null && config.getTolerancePct() != null ? config.getTolerancePct() : 10.0);
        series.setToleranceDays(config != null && config.getToleranceDays() != null ? config.getToleranceDays() : 10);
        series.setActive(true);
        series.setState(SeriesState.LEARNING);
        series.setLastDate(dto.getDate());
        series.setLastReceivedDate(dto.getDate());
        return seriesRepository.save(series);
    }

    public Optional<Series> resolveSeriesInMemory(List<Series> allSeries, String groupKey, String groupLabel, Map<String, String> extraFields, List<String> groupCols) {
        String resolvedLabel = (groupCols != null && groupCols.contains(KEY_LABEL)) ? groupLabel : null;
        Map<String, String> wantExtras = buildGroupKeyExtrasMap(extraFields, groupCols);

        for (Series s : allSeries) {
            if (!Objects.equals(s.getGroupKey(), groupKey) || !Objects.equals(s.getGroupLabel(), resolvedLabel)) {
                continue;
            }
            if (extrasMatch(parseExtrasMap(s.getGroupKeyExtras()), wantExtras)) {
                return Optional.of(s);
            }
        }
        return Optional.empty();
    }

    public String dedupGroupKey(String groupKey, String groupLabel, Map<String, String> extraFields, List<String> groupCols) {
        StringBuilder key = new StringBuilder(groupKey == null ? "" : groupKey.trim());
        boolean byLabel = groupCols != null && groupCols.contains(KEY_LABEL);
        String labelPart = "";
        if (byLabel && groupLabel != null) labelPart = groupLabel.trim();
        key.append('\u0001').append(labelPart);

        for (Map.Entry<String, String> dim : buildGroupKeyExtrasMap(extraFields, groupCols).entrySet()) {
            key.append('\u0001').append(dim.getKey()).append('=').append(dim.getValue());
        }
        return key.toString();
    }

    public Map<String, String> buildGroupKeyExtrasMap(Map<String, String> extraFields, List<String> groupCols) {
        Map<String, String> extras = new TreeMap<>();
        if (groupCols != null) {
            for (String col : groupCols) {
                if (col.equals("group_key") || col.equals("group_label")) continue;
                extras.put(col, normExtraVal(extraFields != null ? extraFields.get(col) : null));
            }
        }
        return extras;
    }

    public Map<String, String> parseExtrasMap(String json) {
        if (json == null || json.isBlank()) return Collections.emptyMap();
        try {
            Map<String, String> raw = objectMapper.readValue(json,
                    new tools.jackson.core.type.TypeReference<Map<String, String>>() {});
            Map<String, String> out = new TreeMap<>();
            raw.forEach((k, v) -> out.put(k, normExtraVal(v)));
            return out;
        } catch (Exception _) {
            return Collections.emptyMap();
        }
    }

    public static String normExtraVal(String v) {
        return v == null ? "" : v.trim();
    }

    public boolean extrasMatch(Map<String, String> seriesExtras, Map<String, String> wantExtras) {
        for (Map.Entry<String, String> e : wantExtras.entrySet()) {
            String want = e.getValue();
            if (want == null || want.isEmpty()) continue;
            if (!want.equals(seriesExtras.getOrDefault(e.getKey(), ""))) return false;
        }
        return true;
    }
}
