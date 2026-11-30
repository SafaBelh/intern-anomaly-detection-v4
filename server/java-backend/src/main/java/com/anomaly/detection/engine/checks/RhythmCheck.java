package com.anomaly.detection.engine.checks;

import com.anomaly.detection.series.entity.Anomaly;
import com.anomaly.detection.document.entity.Document;
import com.anomaly.detection.series.entity.Series;
import com.anomaly.detection.series.enums.AnomalyType;
import com.anomaly.detection.document.enums.DocumentStatus;
import com.anomaly.detection.series.enums.Severity;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

@Component
public class RhythmCheck implements DetectionCheck {

    private record RhythmContext(Series series, UUID tenantId, List<Anomaly> anomalies,
            int gap, int toleranceDays, long minSpacingDays, Set<UUID> alreadyAnomaly) {}

    @Override
    public String name() {
        return "RHYTHM";
    }

    @Override
    public Category category() {
        return Category.SERIES_PERIOD;
    }

    // Pure/in-memory: dedup against the caller-supplied set of document ids that already have an
    // anomaly (loaded in ONE query by the caller) and mark flagged docs' status in memory — the
    // caller batch-saves the anomalies AND the flagged documents. No per-document DB call here
    // (a per-doc existsByDocumentId + save was an N+1 that made a dense series take minutes).
    public List<Anomaly> evaluate(Series series, List<Document> documents, UUID tenantId, Set<UUID> alreadyAnomaly) {
        List<Anomaly> rhythmAnomalies = new ArrayList<>();
        int gap = series.getMedianGapDays() != null && series.getMedianGapDays() > 0 ? series.getMedianGapDays() : 30;
        int toleranceDays = series.getToleranceDays() != null ? series.getToleranceDays() : 10;
        long minSpacingDays = (long) gap - toleranceDays;
        List<Document> sorted = datedDocuments(documents);
        RhythmContext context = new RhythmContext(series, tenantId, rhythmAnomalies, gap, toleranceDays, minSpacingDays, alreadyAnomaly);

        Document prevKept = null;
        for (Document doc : sorted) {
            if (prevKept == null) {
                prevKept = doc;
            } else {
                prevKept = evaluateRhythmDocument(context, prevKept, doc);
            }
        }
        return rhythmAnomalies;
    }

    private Document evaluateRhythmDocument(RhythmContext context, Document prevKept, Document doc) {
        long daysApart = java.time.temporal.ChronoUnit.DAYS.between(prevKept.getDate(), doc.getDate());
        if (daysApart >= context.minSpacingDays() || isExactDuplicate(doc, prevKept)) return doc;
        if (!context.alreadyAnomaly().contains(doc.getId())) {
            context.anomalies().add(buildRhythmAnomaly(context.series(), doc, context.tenantId(), daysApart,
                    context.gap(), context.toleranceDays()));
            // Mark in memory only; the caller persists the flagged docs in one batch.
            if (doc.getStatus() != DocumentStatus.ANOMALY) doc.setStatus(DocumentStatus.ANOMALY);
        }
        return prevKept;
    }

    private List<Document> datedDocuments(List<Document> documents) {
        List<Document> sorted = new ArrayList<>();
        for (Document d : documents) if (d.getDate() != null) sorted.add(d);
        sorted.sort(java.util.Comparator.comparing(Document::getDate));
        return sorted;
    }

    private boolean isExactDuplicate(Document doc, Document prevKept) {
        return Objects.equals(doc.getGroupKey(), prevKept.getGroupKey())
                && Objects.equals(doc.getAmount(), prevKept.getAmount())
                && Objects.equals(doc.getDate(), prevKept.getDate());
    }

    private Anomaly buildRhythmAnomaly(Series series, Document doc, UUID tenantId, long daysApart, int gap, int toleranceDays) {
        Anomaly a = new Anomaly();
        a.setTenantId(tenantId);
        a.setDocumentId(doc.getId());
        a.setSeriesId(series.getId());
        a.setAnomalyType(AnomalyType.RHYTHM_EXTRA);
        a.setScore(90.0);
        a.setSeverity(Severity.CRITIQUE);
        a.setReferenceMu(series.getMu());
        a.setExplanation("Document reçu " + daysApart + " j après le précédent — cadence attendue ~"
                + gap + " j (± " + toleranceDays + " j de tolérance, rythme " + rhythmLabelFr(gap)
                + "), arrivé trop tôt pour être l'échéance suivante.");
        return a;
    }

    private String rhythmLabelFr(int gap) {
        if (gap <= 12) return "hebdomadaire";
        if (gap <= 45) return "mensuelle";
        if (gap <= 135) return "trimestrielle";
        return "annuelle";
    }
}
