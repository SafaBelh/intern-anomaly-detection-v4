package com.anomaly.detection.engine.run;

import com.anomaly.detection.document.entity.Document;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static com.anomaly.detection.support.DocumentBuilder.aDocument;
import static org.assertj.core.api.Assertions.assertThat;

class DeduplicationIndexTest {
    @Nested
    @DisplayName("source key index")
    class SourceKeyIndex {
        @Test void newSourceKeyIsNotInExistingIndex() {
            DeduplicationIndex index = DeduplicationIndex.fromExisting(List.of());
            assertThat(index.existingSourceKeys).doesNotContain("NEW-1");
        }

        @Test void secondSourceKeyInSameBatchIsRejectedBySet() {
            DeduplicationIndex index = new DeduplicationIndex();
            assertThat(index.seenSourceKeysInBatch.add("ERP-1")).isTrue();
            assertThat(index.seenSourceKeysInBatch.add("ERP-1")).isFalse();
        }

        @Test void storedUnchangedSourceKeyIsIndexed() {
            Document existing = aDocument().sourceKey(" ERP-1 ").build();
            DeduplicationIndex index = DeduplicationIndex.fromExisting(List.of(existing));
            assertThat(index.existingSourceKeys).containsExactly("ERP-1");
            assertThat(index.existingBySourceKey.get("ERP-1")).isSameAs(existing);
        }

        @Test void changedDocumentCanBeComparedWithIndexedOriginalForReconcile() {
            Document existing = aDocument().sourceKey("ERP-1").amount(1000).build();
            Document incoming = aDocument().sourceKey("ERP-1").amount(1200).build();
            DeduplicationIndex index = DeduplicationIndex.fromExisting(List.of(existing));
            assertThat(index.existingBySourceKey.get(incoming.getSourceKey()).getAmount()).isNotEqualTo(incoming.getAmount());
        }

        @Test void absentNaturalKeyUsesGroupAmountDateFingerprint() {
            String fingerprint = Document.fingerprint("A", 1000.0, LocalDate.of(2026, 7, 10));
            assertThat(fingerprint).isEqualTo(Document.fingerprint("A", 1000.0, LocalDate.of(2026, 7, 10)));
            assertThat(DeduplicationIndex.normalize(null)).isNull();
        }

        @Test void sameAmountAndDateInDifferentGroupsHaveDifferentFingerprints() {
            String first = Document.fingerprint("A", 1000.0, LocalDate.of(2026, 7, 10));
            String second = Document.fingerprint("B", 1000.0, LocalDate.of(2026, 7, 10));
            assertThat(first).isNotEqualTo(second);
        }
    }
}
