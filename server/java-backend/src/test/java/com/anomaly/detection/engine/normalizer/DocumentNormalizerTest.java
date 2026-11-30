package com.anomaly.detection.engine.normalizer;

import com.anomaly.detection.document.dto.DocumentDTO;
import com.anomaly.detection.document.entity.Document;
import com.anomaly.detection.engine.record.TypedRecordSupport;
import com.anomaly.detection.pipeline.dto.config.ExtraFieldDTO;
import com.anomaly.detection.pipeline.dto.config.PipelineConfigDTO;
import com.anomaly.detection.pipeline.enums.PipelineKind;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.anomaly.detection.support.PipelineConfigBuilder.aPipelineConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

class DocumentNormalizerTest {
    private DocumentNormalizer normalizer;
    private PipelineConfigDTO config;

    @BeforeEach void setUp() {
        normalizer = new DocumentNormalizer(new TypedRecordSupport(mock(ObjectMapper.class)));
        config = aPipelineConfig().build();
    }

    private Map<String, String> validRow() {
        Map<String, String> row = new LinkedHashMap<>();
        row.put("supplier", "ACME");
        row.put("amount_col", "1000");
        row.put("date_col", "2026-07-10");
        row.put("status_col", "FINAL");
        row.put("erp_id", "INV-42");
        return row;
    }

    private String skipReason(Map<String, String> row) {
        NormalizationResult result = normalizer.normalizeAll(List.of(row), config);
        assertThat(result.getValidDocuments()).isEmpty();
        return result.getSkippedRows().getFirst().getReason();
    }

    @Nested
    @DisplayName("valid normalization")
    class ValidNormalization {
        @Test void validRowProducesTypedDocumentAndIdentityFields() {
            config.setSourceKeyColumn("erp_id");
            config.setBudgetAxisCols(List.of("centre"));
            config.getBudgetAxisColumns().put("centre", "supplier");
            DocumentDTO result = normalizer.normalize(validRow(), config);
            assertThat(result.getGroupKey()).isEqualTo("supplier=ACME");
            assertThat(result.getBudgetAxisKey()).isEqualTo("centre=ACME");
            assertThat(result.getSourceKey()).isEqualTo("INV-42");
            assertThat(result.getAmount()).isEqualTo(1000.0);
            assertThat(result.getDate()).isEqualTo(LocalDate.of(2026, 7, 10));
            assertThat(result.getSourceStatus()).isEqualTo("FINAL");
        }

        @Test void europeanAndUsAmountsParseToSameNumber() {
            Map<String, String> european = validRow();
            european.put("amount_col", "1 234,56");
            Map<String, String> us = validRow();
            us.put("amount_col", "1,234.56");
            assertThat(normalizer.normalize(european, config).getAmount()).isEqualTo(1234.56);
            assertThat(normalizer.normalize(us, config).getAmount()).isEqualTo(1234.56);
        }

        @Test void allSevenDocumentedDateFormatsParse() {
            Map<String, LocalDate> cases = Map.of(
                    "2026-07-10", LocalDate.of(2026, 7, 10),
                    "10/07/2026", LocalDate.of(2026, 7, 10),
                    "07/10/2026", LocalDate.of(2026, 10, 7),
                    "10-07-2026", LocalDate.of(2026, 7, 10),
                    "2026/07/10", LocalDate.of(2026, 7, 10),
                    "10 Jul 2026", LocalDate.of(2026, 7, 10),
                    "Jul 10, 2026", LocalDate.of(2026, 7, 10));
            cases.forEach((rawDate, expected) -> {
                Map<String, String> row = validRow();
                row.put("date_col", rawDate);
                assertThat(normalizer.normalize(row, config).getDate()).isEqualTo(expected);
            });
        }

        @Test void nullWindowBoundsDoNotFilterDocument() {
            config.setImportStartDate(null);
            config.setImportEndDate(null);
            assertThat(normalizer.normalize(validRow(), config).getDate()).isEqualTo(LocalDate.of(2026, 7, 10));
        }

        @Test void groupKeyIgnoresRawMapOrderAndTrimsValues() {
            config.setGroupByCols(List.of("supplier", "cost_center"));
            Map<String, String> first = validRow();
            first.put("supplier", " ACME ");
            first.put("cost_center", " 100 ");
            Map<String, String> second = new LinkedHashMap<>();
            second.put("cost_center", "100");
            second.putAll(validRow());
            assertThat(normalizer.normalize(first, config).getGroupKey())
                    .isEqualTo(normalizer.normalize(second, config).getGroupKey());
        }

        @Test void budgetPointerCanResolveAxisFromExtraFieldAlias() {
            ExtraFieldDTO centre = new ExtraFieldDTO();
            centre.setAlias("centre");
            centre.setColumn("sercbu");
            config.setExtraFields(List.of(centre));
            config.setBudgetAxisCols(List.of("centre"));
            Map<String, String> row = validRow();
            row.put("sercbu", "100");
            assertThat(normalizer.normalize(row, config).getBudgetAxisKey()).isEqualTo("centre=100");
        }

        @Test void erpSourceKeyWinsAndMissingKeyUsesFingerprint() {
            config.setSourceKeyColumn("erp_id");
            DocumentDTO explicit = normalizer.normalize(validRow(), config);
            Map<String, String> withoutKey = validRow();
            withoutKey.remove("erp_id");
            DocumentDTO generated = normalizer.normalize(withoutKey, config);
            assertThat(explicit.getSourceKey()).isEqualTo("INV-42");
            assertThat(generated.getSourceKey()).isEqualTo(Document.fingerprint(generated.getGroupKey(), generated.getAmount(), generated.getDate()));
        }

        @Test void commandeRecordTypeIsCurrentlyNotCarriedByNormalizer() {
            // FINDING #3: NM-15 requires COMMANDE on the normalized DTO.
            config.setKind(PipelineKind.COMMANDE);
            assertThat(normalizer.normalize(validRow(), config).getRecordType()).isNull();
        }
    }

    @Nested
    @DisplayName("skip rules")
    class SkipRules {
        @Test void blankGroupKeyIsSkipped() {
            Map<String, String> row = validRow(); row.put("supplier", " ");
            assertThat(skipReason(row)).contains("group key is null or blank");
        }
        @Test void blankAmountIsSkipped() {
            Map<String, String> row = validRow(); row.put("amount_col", " ");
            assertThat(skipReason(row)).contains("amount is null or blank");
        }
        @Test void zeroAndNegativeAmountsAreSkipped() {
            for (String amount : List.of("0", "-5")) {
                Map<String, String> row = validRow(); row.put("amount_col", amount);
                assertThat(skipReason(row)).contains("amount invalid or <= 0");
            }
        }
        @Test void blankDateIsSkipped() {
            Map<String, String> row = validRow(); row.put("date_col", " ");
            assertThat(skipReason(row)).contains("date is null or blank");
        }
        @Test void unparseableDateIsSkipped() {
            Map<String, String> row = validRow(); row.put("date_col", "2024/13/99");
            assertThat(skipReason(row)).contains("date unparseable");
        }
        @Test void dateBeforeImportStartIsSkipped() {
            config.setImportStartDate(LocalDate.of(2026, 7, 11));
            assertThat(skipReason(validRow())).contains("before configured import start date");
        }
        @Test void dateAfterImportEndIsSkipped() {
            config.setImportEndDate(LocalDate.of(2026, 7, 9));
            assertThat(skipReason(validRow())).contains("after configured import end date");
        }
    }
}
