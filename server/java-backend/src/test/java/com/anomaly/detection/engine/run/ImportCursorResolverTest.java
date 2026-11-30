package com.anomaly.detection.engine.run;

import com.anomaly.detection.document.repository.DocumentRepository;
import com.anomaly.detection.pipeline.dto.config.PipelineConfigDTO;
import com.anomaly.detection.pipeline.entity.Pipeline;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static com.anomaly.detection.support.TenantFixtures.PIPELINE_ID;
import static com.anomaly.detection.support.TenantFixtures.TENANT_A;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ImportCursorResolverTest {
    @Mock DocumentRepository documentRepository;
    private ImportCursorResolver resolver;
    private Pipeline pipeline;
    private PipelineConfigDTO config;

    @BeforeEach void setUp() {
        resolver = new ImportCursorResolver(documentRepository);
        pipeline = new Pipeline();
        pipeline.setId(PIPELINE_ID);
        config = new PipelineConfigDTO();
    }

    @Nested
    @DisplayName("cursor selection")
    class CursorSelection {
        @Test void firstRunCurrentlyDoesNotUseConfiguredImportStart() {
            // FINDING #5: CR-1 requires importStartDate as the first-run cursor.
            config.setImportStartDate(LocalDate.of(2022, 1, 1));
            when(documentRepository.findMaxDocumentDate(TENANT_A, PIPELINE_ID)).thenReturn(null);
            assertThat(resolver.resolve(pipeline, TENANT_A, config).sinceDate()).isNull();
        }

        @Test void sourceKeyIncrementalRunUsesLastPipelineCursor() {
            config.setSourceKeyColumn("erp_id");
            pipeline.setLastCursorDate(LocalDate.of(2026, 6, 30));
            pipeline.setLastCursorKey("INV-99");
            ImportCursorResolver.Result result = resolver.resolve(pipeline, TENANT_A, config);
            assertThat(result.incrementalCursor()).isTrue();
            assertThat(result.sinceDate()).isEqualTo(LocalDate.of(2026, 6, 30));
            assertThat(config.getCursorKey()).isEqualTo("INV-99");
        }

        @Test void oldestProvisionalWidensDateCursorBack() {
            config.setProvisionalStatuses(List.of("OPEN"));
            when(documentRepository.findMaxDocumentDate(TENANT_A, PIPELINE_ID)).thenReturn(LocalDate.of(2026, 7, 1));
            when(documentRepository.findOldestProvisionalDate(TENANT_A, PIPELINE_ID)).thenReturn(LocalDate.of(2026, 5, 1));
            try (MockedStatic<LocalDate> dates = fixedToday()) {
                assertThat(resolver.resolve(pipeline, TENANT_A, config).sinceDate()).isEqualTo(LocalDate.of(2026, 5, 1));
            }
        }

        @Test void provisionalWidenBackIsCappedAtThreeHundredSixtySixDays() {
            config.setProvisionalStatuses(List.of("OPEN"));
            when(documentRepository.findMaxDocumentDate(TENANT_A, PIPELINE_ID)).thenReturn(LocalDate.of(2026, 7, 1));
            when(documentRepository.findOldestProvisionalDate(TENANT_A, PIPELINE_ID)).thenReturn(LocalDate.of(2020, 1, 1));
            try (MockedStatic<LocalDate> dates = fixedToday()) {
                assertThat(resolver.resolve(pipeline, TENANT_A, config).sinceDate()).isEqualTo(LocalDate.of(2025, 7, 9));
            }
        }

        @Test void missingProvisionalDateLeavesCursorAtMaxDocumentDate() {
            config.setProvisionalStatuses(List.of("OPEN"));
            when(documentRepository.findMaxDocumentDate(TENANT_A, PIPELINE_ID)).thenReturn(LocalDate.of(2026, 7, 1));
            when(documentRepository.findOldestProvisionalDate(TENANT_A, PIPELINE_ID)).thenReturn(null);
            assertThat(resolver.resolve(pipeline, TENANT_A, config).sinceDate()).isEqualTo(LocalDate.of(2026, 7, 1));
        }
    }

    private MockedStatic<LocalDate> fixedToday() {
        // Build the fixed "today" BEFORE the static mock exists — otherwise LocalDate.of(...) inside
        // thenReturn is intercepted by the (CALLS_REAL_METHODS) static mock mid-stubbing, which
        // Mockito reports as UnfinishedStubbing (and leaks into the next test).
        LocalDate today = LocalDate.of(2026, 7, 10);
        MockedStatic<LocalDate> dates = mockStatic(LocalDate.class, CALLS_REAL_METHODS);
        dates.when(() -> LocalDate.now(any(ZoneId.class))).thenReturn(today);
        return dates;
    }
}
