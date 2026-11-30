package com.anomaly.detection.connector.service;

import com.anomaly.detection.pipeline.dto.config.ExtraFieldDTO;
import com.anomaly.detection.pipeline.dto.config.FieldMappingDTO;
import com.anomaly.detection.pipeline.dto.config.JoinConfigDTO;
import com.anomaly.detection.pipeline.dto.config.PipelineConfigDTO;
import com.anomaly.detection.pipeline.dto.config.TableConfigDTO;
import com.anomaly.detection.connector.entity.ErpConnector;
import org.springframework.stereotype.Service;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class JoinReconciliationService {

    private final ObjectMapper objectMapper;

    public JoinReconciliationService(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public void reconcileJoinsAndTables(PipelineConfigDTO config, ErpConnector erp) {
        if (config.getTables() == null || config.getTables().isEmpty()) return;
        Map<String, TableConfigDTO> byName = tablesByName(config);
        String base = config.getTables().get(0).getName();

        if (config.getJoins() == null) config.setJoins(new ArrayList<>());
        Set<String> joined = joinedTables(config, byName);

        Set<String> referenced = new LinkedHashSet<>();
        collectReferencedTables(referenced, config);
        List<JoinConfigDTO> rels = readSchemaJoins(erp);

        for (String t : referenced) {
            ensureReferencedTable(config, byName, joined, base, rels, t);
        }
    }

    private Map<String, TableConfigDTO> tablesByName(PipelineConfigDTO config) {
        Map<String, TableConfigDTO> byName = new LinkedHashMap<>();
        for (TableConfigDTO t : config.getTables()) if (t.getName() != null) byName.putIfAbsent(t.getName().toLowerCase(), t);
        return byName;
    }

    private Set<String> joinedTables(PipelineConfigDTO config, Map<String, TableConfigDTO> byName) {
        Set<String> joined = new HashSet<>();
        for (JoinConfigDTO j : config.getJoins()) {
            String ref = j.resolveToRef();
            if (ref != null) {
                ensureTable(config, byName, ref);
                joined.add(ref.toLowerCase());
            }
        }
        return joined;
    }

    private void ensureReferencedTable(PipelineConfigDTO config, Map<String, TableConfigDTO> byName,
            Set<String> joined, String base, List<JoinConfigDTO> rels, String table) {
        if (table.equalsIgnoreCase(base) || joined.contains(table.toLowerCase())) {
            ensureTable(config, byName, table);
            return;
        }
        JoinConfigDTO derived = deriveJoin(base, table, rels);
        if (derived == null) throw missingJoin(base, table);
        config.getJoins().add(derived);
        ensureTable(config, byName, table);
        joined.add(table.toLowerCase());
    }

    private void ensureTable(PipelineConfigDTO config, Map<String, TableConfigDTO> byName, String name) {
        if (name == null) return;
        byName.computeIfAbsent(name.toLowerCase(), k -> {
            TableConfigDTO t = new TableConfigDTO();
            t.setName(name);
            t.setAlias(name.toLowerCase());
            config.getTables().add(t);
            return t;
        });
    }

    private IllegalArgumentException missingJoin(String base, String table) {
        return new IllegalArgumentException("Le mapping référence la table « " + table
                + " » non jointe à « " + base + " » — ajoutez une jointure dans l'étape Pipelines "
                + "(ou la relation n'a pas été détectée lors de la découverte du schéma).");
    }

    private List<JoinConfigDTO> readSchemaJoins(ErpConnector erp) {
        try {
            if (erp.getSchemaJoinsJson() != null)
                return objectMapper.readValue(erp.getSchemaJoinsJson(),
                        new TypeReference<List<JoinConfigDTO>>() {});
        } catch (Exception _) { /* malformed joins JSON; treat as no declared relations */ }
        return List.of();
    }

    private void collectReferencedTables(Set<String> out, PipelineConfigDTO config) {
        FieldMappingDTO m = config.getFieldMapping();
        if (m != null) {
            for (String v : new String[]{ m.getAmount(), m.getDate(), m.getStatus() }) {
                addTablePrefix(out, v);
            }
        }
        if (config.getExtraFields() != null) {
            for (ExtraFieldDTO ef : config.getExtraFields()) addTablePrefix(out, ef.getColumn());
        }
        addTablePrefix(out, config.getSourceKeyColumn());
        addTablePrefix(out, config.getImportStatusColumn());
        addConfiguredTablePrefixes(out, config.getGroupByCols());
        addConfiguredTablePrefixes(out, config.getGroupCols());

        if (config.getBudgetAxisColumns() != null && !config.getBudgetAxisColumns().isEmpty()) {
            addConfiguredTablePrefixes(out, config.getBudgetAxisColumns().values());
        } else {
            addConfiguredTablePrefixes(out, config.getBudgetAxisCols());
        }
    }

    private void addConfiguredTablePrefixes(Set<String> out, java.util.Collection<String> cols) {
        if (cols == null) return;
        for (String col : cols) addTablePrefix(out, col);
    }

    private void addTablePrefix(Set<String> out, String ref) {
        if (ref == null) return;
        int dot = ref.indexOf('.');
        if (dot > 0) out.add(ref.substring(0, dot));
    }

    private JoinConfigDTO deriveJoin(String base, String target, List<JoinConfigDTO> rels) {
        for (JoinConfigDTO r : rels) {
            String from = r.getFromAlias();
            String to = r.resolveToRef();
            String cond = r.resolveCondition();
            if (cond == null) continue;
            boolean match = (eq(from, base) && eq(to, target)) || (eq(from, target) && eq(to, base));
            if (match) {
                JoinConfigDTO j = new JoinConfigDTO();
                j.setType("LEFT");
                j.setFromAlias(base);
                j.setToAlias(target);
                j.setCondition(cond);
                return j;
            }
        }
        return null;
    }

    private static boolean eq(String a, String b) { return a != null && b != null && a.equalsIgnoreCase(b); }
}
