package com.anomaly.detection.engine.record;

import com.anomaly.detection.pipeline.dto.config.PipelineConfigDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class TypedRecordSupportTest {
    private TypedRecordSupport support;

    @BeforeEach void setUp() { support = new TypedRecordSupport(mock(ObjectMapper.class)); }

    @Nested
    @DisplayName("record identity")
    class RecordIdentity {
        @Test void groupKeyTrimsValuesButCurrentlyPreservesCase() {
            // FINDING #4: TR-1 calls for case-normalized identity, but no case normalization exists.
            PipelineConfigDTO config = new PipelineConfigDTO();
            config.setGroupByCols(List.of("supplier"));
            assertThat(support.buildConfiguredGroupKey(support.caseInsensitiveView(Map.of("SUPPLIER", " Acme ")), config))
                    .isEqualTo("supplier=Acme");
        }

        @Test void documentAndBudgetColumnsAlignByAxisName() {
            PipelineConfigDTO documentConfig = new PipelineConfigDTO();
            documentConfig.setBudgetAxisCols(List.of("centre", "article"));
            documentConfig.setBudgetAxisColumns(Map.of("centre", "sercbu", "article", "serart"));
            PipelineConfigDTO budgetConfig = new PipelineConfigDTO();
            budgetConfig.setBudgetAxisCols(List.of("centre", "article"));
            budgetConfig.setBudgetAxisColumns(Map.of("centre", "ptrcle1", "article", "ptrcle2"));
            String documentKey = support.buildBudgetAxisKey(support.caseInsensitiveView(Map.of("sercbu", "10", "serart", "100")), documentConfig);
            String budgetKey = support.buildBudgetAxisKey(support.caseInsensitiveView(Map.of("ptrcle1", "10", "ptrcle2", "100")), budgetConfig);
            assertThat(documentKey).isEqualTo("centre=10|article=100").isEqualTo(budgetKey);
        }

        @Test void extrasAreExtractedByConfiguredIdentityNotDisplayLabel() throws Exception {
            ObjectMapper mapper = mock(ObjectMapper.class);
            whenReadExtras(mapper);
            TypedRecordSupport parsingSupport = new TypedRecordSupport(mapper);
            assertThat(parsingSupport.groupExtras("ignored-by-mock", List.of("cost_center")))
                    .containsExactly(Map.entry("cost_center", "100"));
        }

        @Test void blankBudgetAxisDoesNotThrowAndReturnsNull() {
            PipelineConfigDTO config = new PipelineConfigDTO();
            config.setBudgetAxisCols(List.of("centre"));
            assertThat(support.buildBudgetAxisKey(support.caseInsensitiveView(Map.of("centre", " ")), config)).isNull();
        }
    }

    @SuppressWarnings("unchecked")
    private void whenReadExtras(ObjectMapper mapper) throws Exception {
        org.mockito.Mockito.when(mapper.readValue(org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.<tools.jackson.core.type.TypeReference<Map<String, String>>>any()))
                .thenReturn(Map.of("cost_center", "100", "display_label", "Different label"));
    }
}
