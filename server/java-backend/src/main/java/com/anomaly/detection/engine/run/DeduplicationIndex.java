package com.anomaly.detection.engine.run;

import com.anomaly.detection.document.entity.Document;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class DeduplicationIndex {

    public final Set<String> existingSourceKeys = new HashSet<>();
    public final Map<String, Document> existingBySourceKey = new HashMap<>();
    public final Map<String, Document> provisionalMap = new HashMap<>();
    public final Set<String> seenSourceKeysInBatch = new HashSet<>();

    public static DeduplicationIndex fromExisting(List<Document> existingDocumentsList) {
        DeduplicationIndex index = new DeduplicationIndex();
        for (Document document : existingDocumentsList) {
            String sourceKey = normalize(document.getSourceKey());
            if (sourceKey == null) continue;
            index.existingSourceKeys.add(sourceKey);
            index.existingBySourceKey.putIfAbsent(sourceKey, document);
            if (!document.isFinal() && !document.isIgnored()) {
                index.provisionalMap.put(sourceKey, document);
            }
        }
        return index;
    }

    public static String normalize(String sourceKey) {
        if (sourceKey == null || sourceKey.isBlank()) return null;
        return sourceKey.trim();
    }
}
