package com.anomaly.detection.support;

import com.anomaly.detection.document.entity.Document;
import com.anomaly.detection.document.enums.DocumentStatus;
import com.anomaly.detection.document.enums.RecordType;

import java.time.LocalDate;
import java.util.UUID;

public final class DocumentBuilder {
    private final Document document = new Document();

    public DocumentBuilder() {
        document.setId(UUID.randomUUID());
        document.setTenantId(TenantFixtures.TENANT_A);
        document.setPipelineId(TenantFixtures.PIPELINE_ID);
        document.setSeriesId(TenantFixtures.SERIES_ID);
        document.setGroupKey("supplier=A");
        document.setSourceKey("ERP-1");
        document.setAmount(1_000.0);
        document.setDate(LocalDate.of(2026, 1, 1));
        document.setStatus(DocumentStatus.ACTIVE);
        document.setRecordType(RecordType.INVOICE);
    }

    public static DocumentBuilder aDocument() {
        return new DocumentBuilder();
    }

    public DocumentBuilder id(UUID id) { document.setId(id); return this; }
    public DocumentBuilder groupKey(String value) { document.setGroupKey(value); return this; }
    public DocumentBuilder sourceKey(String value) { document.setSourceKey(value); return this; }
    public DocumentBuilder amount(double value) { document.setAmount(value); return this; }
    public DocumentBuilder date(LocalDate value) { document.setDate(value); return this; }
    public DocumentBuilder finalDocument(boolean value) { document.setFinal(value); return this; }
    public DocumentBuilder ignored(boolean value) { document.setIgnored(value); return this; }
    public DocumentBuilder status(DocumentStatus value) { document.setStatus(value); return this; }
    public DocumentBuilder recordType(RecordType value) { document.setRecordType(value); return this; }
    public Document build() { return document; }
}
