package com.anomaly.detection.budget.service.config;

import com.anomaly.detection.budget.dto.BudgetAxisDTO;
import com.anomaly.detection.budget.dto.BudgetConsumptionSourceDTO;
import com.anomaly.detection.budget.dto.BudgetSourceDTO;
import com.anomaly.detection.budget.dto.BudgetTemplateDTO;
import com.anomaly.detection.budget.service.allocation.BudgetAllocationImporter;
import com.anomaly.detection.budget.service.preview.BudgetPreviewService;
import com.anomaly.detection.budget.service.tenant.TenantBudgetAnalysisService;
import com.anomaly.detection.pipeline.dto.config.JoinConfigDTO;
import com.anomaly.detection.pipeline.dto.config.PipelineTemplateDTO;
import com.anomaly.detection.connector.entity.ErpConnector;
import com.anomaly.detection.tenant.entity.TenantErpConnection;
import com.anomaly.detection.pipeline.enums.PipelineKind;
import com.anomaly.detection.connector.repository.ErpConnectorRepository;
import com.anomaly.detection.tenant.repository.TenantErpConnectionRepository;
import com.anomaly.detection.common.util.JoinConditionValidator;
import com.anomaly.detection.common.util.JsonUtil;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class BudgetMappingService {

    private static final String RECORD_TYPE_COMMANDE = "COMMANDE";
    private static final String RECORD_TYPE_FACTURE = "FACTURE";
    private static final String AXE_LABEL_PREFIX = "axe '";

    private final ErpConnectorRepository repository;
    private final TenantErpConnectionRepository tenantErpConnectionRepository;
    private final ObjectMapper objectMapper;
    private final TenantBudgetAnalysisService tenantBudgetAnalysisService;
    private final BudgetAllocationImporter budgetAllocationImporter;

    public BudgetMappingService(ErpConnectorRepository repository,
                                  TenantErpConnectionRepository tenantErpConnectionRepository,
                                  ObjectMapper objectMapper,
                                  TenantBudgetAnalysisService tenantBudgetAnalysisService,
                                  BudgetAllocationImporter budgetAllocationImporter) {
        this.repository = repository;
        this.tenantErpConnectionRepository = tenantErpConnectionRepository;
        this.objectMapper = objectMapper;
        this.tenantBudgetAnalysisService = tenantBudgetAnalysisService;
        this.budgetAllocationImporter = budgetAllocationImporter;
    }

    public BudgetTemplateDTO getBudgetTemplate(UUID id) {
        ErpConnector erp = getConnector(id);
        try {
            if (erp.getBudgetTemplateJson() != null)
                return objectMapper.readValue(erp.getBudgetTemplateJson(), BudgetTemplateDTO.class);
        } catch (Exception _) { /* no valid mapping configured; fall back to defaults */ }
        return new BudgetTemplateDTO();
    }

    @Transactional
    public BudgetTemplateDTO updateBudgetTemplate(UUID id, BudgetTemplateDTO template) {
        ErpConnector erp = getConnector(id);
        long activeTenants = tenantErpConnectionRepository.findByConnectorId(id).stream()
                .filter(l -> Boolean.TRUE.equals(l.getActive())).count();
        if (activeTenants > 1) {
            String gap = budgetTenantScopingGap(template);
            if (gap != null) {
                throw new IllegalArgumentException("Ce connecteur est partagé par " + activeTenants
                        + " tenants : " + gap + " — définissez la colonne tenant (tenantColumn) sur chaque "
                        + "source budgétaire pour éviter toute fuite inter-tenant.");
            }
        }
        String axisGap = budgetAxisMappingGap(template, erp);
        if (axisGap != null) {
            throw new IllegalArgumentException("Mapping budgétaire incomplet : " + axisGap
                    + " — chaque axe budgétaire doit être aligné avec les allocations et les pipelines Documents.");
        }
        JsonUtil.writeTo(objectMapper, template, erp::setBudgetTemplateJson, "Invalid connector JSON payload");
        erp = repository.save(erp);
        refreshAllocationsForActiveLinks(erp, template);
        return template;
    }

    public BudgetTemplateDTO tenantBudgetTemplate(UUID tenantId, UUID connectorId) {
        TenantErpConnection link = resolveTenantLink(tenantId, connectorId);
        if (link == null) return new BudgetTemplateDTO();
        ErpConnector erp = repository.findById(link.getConnectorId()).orElse(null);
        BudgetTemplateDTO t = effectiveBudgetTemplate(link, erp);
        return t != null ? t : new BudgetTemplateDTO();
    }

    @Transactional
    public BudgetTemplateDTO saveTenantBudgetTemplate(UUID tenantId, UUID connectorId, BudgetTemplateDTO template) {
        TenantErpConnection link = resolveTenantLink(tenantId, connectorId);
        if (link == null) throw new IllegalArgumentException("Aucune connexion ERP active pour ce tenant.");
        ErpConnector erp = repository.findById(link.getConnectorId()).orElse(null);
        String axisGap = budgetAxisMappingGap(template, erp);
        if (axisGap != null) {
            throw new IllegalArgumentException("Mapping budgétaire incomplet : " + axisGap
                    + " — chaque axe budgétaire doit être aligné avec les allocations et les pipelines Documents.");
        }
        JsonUtil.writeTo(objectMapper, template, link::setBudgetTemplateJson, "Invalid connector JSON payload");
        link = tenantErpConnectionRepository.save(link);
        if (erp != null) budgetAllocationImporter.refresh(erp, link, template);
        return template;
    }

    public Map<String, Object> budgetAnalysisForTenant(UUID tenantId, java.time.LocalDate targetDate,
            UUID connectorId) {
        return tenantBudgetAnalysisService.budgetAnalysisForTenant(tenantId, targetDate, connectorId);
    }

    public Map<String, Object> budgetConnectorsForTenant(UUID tenantId) {
        return tenantBudgetAnalysisService.budgetConnectorsForTenant(tenantId);
    }

    private String budgetAxisMappingGap(BudgetTemplateDTO template, ErpConnector erp) {
        if (template == null) return null;
        if (!"BY_AXES".equalsIgnoreCase(String.valueOf(template.getMode()))) return null;
        List<BudgetAxisDTO> axes = template.getAxes();
        if (axes == null || axes.isEmpty()) return null;

        List<String> problems = new ArrayList<>();
        List<String> axisKeys = new ArrayList<>();
        for (BudgetAxisDTO axis : axes) {
            if (axis == null) continue;
            if (isStrBlank(axis.getKey())) {
                problems.add(AXE_LABEL_PREFIX + axisName(axis) + "' sans clé technique");
            } else {
                axisKeys.add(axis.getKey().trim());
            }
        }

        validateAllocationAxisMappings(template.getBudgetSource(), axes, problems);
        validatePipelineAxisAlignment(erp, axisKeys, problems);
        return problems.isEmpty() ? null : String.join(" ; ", problems);
    }

    private void validateAllocationAxisMappings(BudgetSourceDTO source, List<BudgetAxisDTO> axes,
                                                List<String> problems) {
        for (BudgetAxisDTO axis : axes) {
            if (axis == null) continue;
            if (source == null || isStrBlank(axis.getBudgetColumn())) {
                problems.add(AXE_LABEL_PREFIX + axisName(axis) + "' non mappé sur la source budget alloué");
            } else if (!allocationColumnReachable(source, axis.getBudgetColumn())) {
                problems.add(AXE_LABEL_PREFIX + axisName(axis) + "' réside dans une table non jointe — complétez la chaîne de jointures");
            }
        }
    }

    private void validatePipelineAxisAlignment(ErpConnector erp, List<String> axisKeys, List<String> problems) {
        if (axisKeys.isEmpty()) return;
        Map<String, PipelineTemplateDTO> templates = readPipelineTemplates(erp);
        for (String kind : List.of(RECORD_TYPE_FACTURE, RECORD_TYPE_COMMANDE)) {
            PipelineTemplateDTO pipeline = findPipelineTemplate(templates, kind);
            if (pipeline == null || !Boolean.TRUE.equals(pipeline.getEnabled())) {
                problems.add(AXE_LABEL_PREFIX + axisKeys.get(0) + "' non aligné : pipeline " + kind + " introuvable ou désactivée");
                continue;
            }
            List<String> actual = normalizedList(pipeline.getBudgetAxisCols());
            if (!actual.equals(axisKeys)) {
                problems.add(AXE_LABEL_PREFIX + firstAlignmentMismatch(axisKeys, actual)
                        + "' non aligné sur la pipeline " + kind
                        + " : budgetAxisCols doit suivre exactement " + axisKeys);
            }
        }
    }

    private Map<String, PipelineTemplateDTO> readPipelineTemplates(ErpConnector erp) {
        if (erp == null || erp.getPipelineTemplatesJson() == null || erp.getPipelineTemplatesJson().isBlank()) {
            return Collections.emptyMap();
        }
        try {
            Map<String, PipelineTemplateDTO> templates = objectMapper.readValue(erp.getPipelineTemplatesJson(),
                    new TypeReference<Map<String, PipelineTemplateDTO>>() {});
            return templates != null ? templates : Collections.emptyMap();
        } catch (Exception _) {
            return Collections.emptyMap();
        }
    }

    private PipelineTemplateDTO findPipelineTemplate(Map<String, PipelineTemplateDTO> templates, String kind) {
        for (Map.Entry<String, PipelineTemplateDTO> entry : templates.entrySet()) {
            PipelineTemplateDTO template = entry.getValue();
            if (template == null) continue;
            if (kind.equals(pipelineKind(entry.getKey(), template))) return template;
        }
        return null;
    }

    private String pipelineKind(String templateKey, PipelineTemplateDTO template) {
        if (template.getKind() == PipelineKind.COMMANDE) return RECORD_TYPE_COMMANDE;
        if (template.getKind() == PipelineKind.FACTURE) return RECORD_TYPE_FACTURE;
        String key = templateKey != null ? templateKey.toLowerCase(Locale.ROOT) : "";
        return key.contains("commande") || key.contains("cmd") ? RECORD_TYPE_COMMANDE : RECORD_TYPE_FACTURE;
    }

    private boolean allocationColumnReachable(BudgetSourceDTO source, String columnRef) {
        String tableRef = tableQualifier(columnRef);
        if (isStrBlank(tableRef)) return true;
        return allocationReachableTables(source).contains(normalizeRef(tableRef));
    }

    private Set<String> allocationReachableTables(BudgetSourceDTO source) {
        Set<String> reachable = new LinkedHashSet<>();
        if (source == null || isStrBlank(source.getTable())) return reachable;
        reachable.add(normalizeRef(source.getTable()));

        List<JoinConfigDTO> joins = source.getJoins() != null ? source.getJoins() : List.of();
        boolean changed;
        do {
            changed = false;
            for (JoinConfigDTO join : joins) {
                changed |= addReachableJoinTarget(reachable, join);
            }
        } while (changed);
        return reachable;
    }

    private boolean addReachableJoinTarget(Set<String> reachable, JoinConfigDTO join) {
        if (join == null || isStrBlank(join.resolveToRef())) return false;
        String target = normalizeRef(join.resolveToRef());
        if (reachable.contains(target)) return false;
        Set<String> refs = joinRefs(join.resolveCondition());
        if (refs.stream().noneMatch(reachable::contains)) return false;
        return reachable.add(target);
    }

    private Set<String> joinRefs(String condition) {
        Set<String> refs = new LinkedHashSet<>();
        if (isStrBlank(condition)) return refs;
        try {
            String validated = JoinConditionValidator.validateEquiJoin(condition);
            for (String part : validated.split("(?i)\\s+AND\\s+")) {
                int eq = part.indexOf('=');
                if (eq < 0) continue;
                addJoinRef(refs, part.substring(0, eq).trim());
                addJoinRef(refs, part.substring(eq + 1).trim());
            }
        } catch (IllegalArgumentException _) {
            return Collections.emptySet();
        }
        return refs;
    }

    private void addJoinRef(Set<String> refs, String columnRef) {
        String table = tableQualifier(columnRef);
        if (!isStrBlank(table)) refs.add(normalizeRef(table));
    }

    private String tableQualifier(String columnRef) {
        if (isStrBlank(columnRef)) return null;
        int dot = columnRef.lastIndexOf('.');
        return dot < 0 ? null : columnRef.substring(0, dot).trim();
    }

    private String normalizeRef(String ref) {
        return ref != null ? ref.trim().toLowerCase(Locale.ROOT) : "";
    }

    private List<String> normalizedList(List<String> values) {
        if (values == null) return List.of();
        List<String> out = new ArrayList<>();
        for (String value : values) {
            if (value != null) out.add(value.trim());
        }
        return out;
    }

    private String firstAlignmentMismatch(List<String> expected, List<String> actual) {
        for (int i = 0; i < expected.size(); i++) {
            if (i >= actual.size() || !expected.get(i).equals(actual.get(i))) return expected.get(i);
        }
        return expected.isEmpty() ? "configuration" : expected.get(0);
    }

    private String axisName(BudgetAxisDTO axis) {
        if (axis == null) return "inconnu";
        if (!isStrBlank(axis.getKey())) return axis.getKey().trim();
        if (!isStrBlank(axis.getLabel())) return axis.getLabel().trim();
        if (!isStrBlank(axis.getBudgetColumn())) return axis.getBudgetColumn().trim();
        return "inconnu";
    }

    private String budgetTenantScopingGap(BudgetTemplateDTO template) {
        if (template == null) return null;
        List<String> missing = new ArrayList<>();
        if (template.getBudgetSource() != null && isStrBlank(template.getBudgetSource().getTenantColumn())) {
            missing.add("budget alloué");
        }
        if (template.getConsumptionSources() != null) {
            for (BudgetConsumptionSourceDTO s : template.getConsumptionSources()) {
                if (s != null && Boolean.TRUE.equals(s.getEnabled()) && isStrBlank(s.getTenantColumn())) {
                    missing.add(s.getKind() != null ? s.getKind() : "consommation");
                }
            }
        }
        return missing.isEmpty() ? null : String.join(", ", missing);
    }

    private static boolean isStrBlank(String s) { return s == null || s.isBlank(); }

    private void refreshAllocationsForActiveLinks(ErpConnector erp, BudgetTemplateDTO fallbackTemplate) {
        for (TenantErpConnection link : tenantErpConnectionRepository.findByConnectorId(erp.getId())) {
            if (!Boolean.TRUE.equals(link.getActive())) continue;
            BudgetTemplateDTO effective = effectiveBudgetTemplate(link, erp);
            budgetAllocationImporter.refresh(erp, link, effective != null ? effective : fallbackTemplate);
        }
    }

    private BudgetTemplateDTO effectiveBudgetTemplate(TenantErpConnection link, ErpConnector erp) {
        String json = null;
        if (link != null && link.getBudgetTemplateJson() != null && !link.getBudgetTemplateJson().isBlank()) {
            json = link.getBudgetTemplateJson();
        } else if (erp != null) {
            json = erp.getBudgetTemplateJson();
        }
        if (json == null || json.isBlank()) return null;
        try { return objectMapper.readValue(json, BudgetTemplateDTO.class); }
        catch (Exception _) { return null; }
    }

    private TenantErpConnection resolveTenantLink(UUID tenantId, UUID connectorId) {
        List<TenantErpConnection> links =
                tenantErpConnectionRepository.findByTenantId(tenantId).stream()
                        .filter(l -> Boolean.TRUE.equals(l.getActive()))
                        .filter(l -> connectorId == null || connectorId.equals(l.getConnectorId()))
                        .toList();
        if (links.isEmpty()) return null;
        if (connectorId == null && links.size() > 1) {
            for (TenantErpConnection l : links) {
                ErpConnector erp = repository.findById(l.getConnectorId()).orElse(null);
                if (erp != null && erp.getBudgetTemplateJson() != null) return l;
            }
        }
        return links.get(0);
    }

    private ErpConnector getConnector(UUID id) {
        return repository.findById(id)
            .orElseThrow(() -> new IllegalArgumentException("Connecteur introuvable: " + id));
    }

}
