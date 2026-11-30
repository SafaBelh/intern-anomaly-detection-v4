package com.anomaly.detection.engine.adapter;

import com.anomaly.detection.pipeline.enums.SourceType;
import org.springframework.stereotype.Component;

@Component
public class AdapterContext {

    private final CsvAdapter csvAdapter;
    private final JdbcAdapter jdbcAdapter;
    private final ApiAdapter apiAdapter;

    public AdapterContext(CsvAdapter csvAdapter, JdbcAdapter jdbcAdapter, ApiAdapter apiAdapter) {
        this.csvAdapter = csvAdapter;
        this.jdbcAdapter = jdbcAdapter;
        this.apiAdapter = apiAdapter;
    }

    public DataSourceAdapter getAdapter(SourceType type) {
        return switch (type) {
            case CSV  -> csvAdapter;
            case JDBC -> jdbcAdapter;
            case API  -> apiAdapter;
        };
    }
}
