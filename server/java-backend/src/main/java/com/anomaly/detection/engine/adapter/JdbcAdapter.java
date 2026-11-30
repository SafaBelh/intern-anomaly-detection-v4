package com.anomaly.detection.engine.adapter;

import com.anomaly.detection.pipeline.entity.Pipeline;
import com.anomaly.detection.pipeline.dto.config.PipelineConfigDTO;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

@Component
public class JdbcAdapter implements DataSourceAdapter {

    private static final Logger log = LoggerFactory.getLogger(JdbcAdapter.class);
    private static final long EVICT_IDLE_MINUTES = 60;

    private final ConcurrentHashMap<String, DataSource> dataSourcePools = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Long> lastUsed = new ConcurrentHashMap<>();
    private final JdbcQueryBuilder queryBuilder;
    private final ScheduledExecutorService evictExecutor = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "jdbc-pool-evictor");
        t.setDaemon(true);
        return t;
    });

    public JdbcAdapter(JdbcQueryBuilder queryBuilder) {
        this.queryBuilder = queryBuilder;
        evictExecutor.scheduleAtFixedRate(this::evictIdlePools, EVICT_IDLE_MINUTES, EVICT_IDLE_MINUTES, TimeUnit.MINUTES);
    }

    @Override
    public List<Map<String, String>> fetch(Pipeline pipeline, PipelineConfigDTO config, java.time.LocalDate since) {
        JdbcQueryBuilder.QueryParts queryParts = queryBuilder.buildQuery(config, since);
        log.debug("JDBC adapter query for pipeline {}: {}", pipeline.getId(), queryParts.sql());
        return executeQuery(config, queryParts.sql(), queryParts.params());
    }

    @Override
    public List<Map<String, String>> fetchByKeys(Pipeline pipeline, PipelineConfigDTO config, List<String> sourceKeys) {
        if (sourceKeys == null || sourceKeys.isEmpty()
                || config.getSourceKeyColumn() == null || config.getSourceKeyColumn().isBlank()) {
            return Collections.emptyList();
        }
        List<Map<String, String>> all = new ArrayList<>();
        final int batch = 500;
        for (int i = 0; i < sourceKeys.size(); i += batch) {
            List<String> chunk = sourceKeys.subList(i, Math.min(i + batch, sourceKeys.size()));
            JdbcQueryBuilder.QueryParts queryParts = queryBuilder.buildKeyQuery(config, chunk);
            all.addAll(executeQuery(config, queryParts.sql(), queryParts.params()));
        }
        return all;
    }

    @Override
    public PreviewResult preview(PipelineConfigDTO config) {
        JdbcQueryBuilder.QueryParts queryParts = queryBuilder.buildQuery(config, null);
        List<Map<String, String>> rows = executeQuery(config, queryParts.sql(), queryParts.params(), 5);
        List<String> columns = rows.isEmpty() ? Collections.emptyList() : new ArrayList<>(rows.get(0).keySet());
        return new PreviewResult(columns, rows);
    }

    public String validate(PipelineConfigDTO config) {
        JdbcQueryBuilder.QueryParts queryParts;
        try {
            queryParts = queryBuilder.buildQuery(config, null);
        } catch (IllegalArgumentException e) {
            return e.getMessage();
        }
        DataSource ds = getDataSource(config);
        try (Connection conn = readOnly(ds.getConnection());
             PreparedStatement stmt = conn.prepareStatement(queryParts.sql())) {
            stmt.setMaxRows(1);
            for (int i = 0; i < queryParts.params().size(); i++) {
                stmt.setObject(i + 1, queryParts.params().get(i));
            }
            try (ResultSet rs = stmt.executeQuery()) {
                rs.next();
            }
            return null;
        } catch (SQLException e) {
            return e.getMessage();
        }
    }

    public void closeDataSource(UUID pipelineId, PipelineConfigDTO config) {
        String poolKey = config.getJdbcUrl() + "|" + config.getJdbcUsername();
        DataSource ds = dataSourcePools.remove(poolKey);
        lastUsed.remove(poolKey);
        if (ds instanceof HikariDataSource hikariDs) {
            hikariDs.close();
            log.info("Closed unused HikariCP pool for pipeline {}", pipelineId);
        }
    }

    private DataSource getDataSource(PipelineConfigDTO config) {
        String poolKey = config.getJdbcUrl() + "|" + config.getJdbcUsername();
        lastUsed.put(poolKey, System.currentTimeMillis());
        return dataSourcePools.computeIfAbsent(poolKey, k -> {
            HikariConfig hc = new HikariConfig();
            hc.setJdbcUrl(config.getJdbcUrl());
            hc.setUsername(config.getJdbcUsername());
            hc.setPassword(config.getJdbcPassword());
            hc.setDriverClassName(config.getJdbcDriverClassName() != null
                    ? config.getJdbcDriverClassName() : "org.postgresql.Driver");
            hc.setMaximumPoolSize(5);
            return new HikariDataSource(hc);
        });
    }

    private void evictIdlePools() {
        long now = System.currentTimeMillis();
        long idleThreshold = TimeUnit.MINUTES.toMillis(EVICT_IDLE_MINUTES);
        for (Map.Entry<String, Long> entry : lastUsed.entrySet()) {
            if ((now - entry.getValue()) > idleThreshold) {
                DataSource ds = dataSourcePools.remove(entry.getKey());
                lastUsed.remove(entry.getKey());
                if (ds instanceof HikariDataSource hikariDs) {
                    hikariDs.close();
                    log.info("Evicted idle HikariCP pool: {}", entry.getKey());
                }
            }
        }
    }

    private List<Map<String, String>> executeQuery(PipelineConfigDTO config, String sql,
                                                   List<Object> params) {
        return executeQuery(config, sql, params, 0);
    }

    private List<Map<String, String>> executeQuery(PipelineConfigDTO config, String sql,
                                                   List<Object> params, int maxRows) {
        List<Map<String, String>> rows = new ArrayList<>();
        DataSource ds = getDataSource(config);
        try (Connection conn = readOnly(ds.getConnection());
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            // Stream large result sets instead of buffering them all client-side: a per-tenant import
            // is already bounded (JdbcQueryBuilder injects the tenant filter), but a big first import
            // can still be sizeable. autoCommit(false) + a fetch size lets the driver page rows.
            // NOTE: rows are still materialized into the List below, so this bounds driver-side
            // buffering, not our own; a fully-streaming (batched-callback) import is a future refactor.
            if (maxRows > 0) {
                stmt.setMaxRows(maxRows);
            } else {
                conn.setAutoCommit(false);
                stmt.setFetchSize(1000);
            }
            for (int i = 0; i < params.size(); i++) {
                stmt.setObject(i + 1, params.get(i));
            }
            try (ResultSet rs = stmt.executeQuery()) {
                ResultSetMetaData meta = rs.getMetaData();
                int colCount = meta.getColumnCount();
                List<String> labels = new ArrayList<>();
                for (int i = 1; i <= colCount; i++) {
                    labels.add(meta.getColumnLabel(i));
                }
                while (rs.next()) {
                    Map<String, String> row = new LinkedHashMap<>();
                    for (int i = 1; i <= colCount; i++) {
                        Object val = rs.getObject(i);
                        row.put(labels.get(i - 1), val != null ? val.toString() : null);
                    }
                    rows.add(row);
                }
                log.debug("JDBC query returned {} rows", rows.size());
            }
        } catch (SQLException e) {
            log.error("JDBC query failed: {}\nSQL: {}", e.getMessage(), sql);
        }
        return rows;
    }

    // Defense-in-depth on top of SqlSelectGuard: mark the source connection read-only so the JDBC
    // driver / DB rejects any write even if a write query ever slipped past the guard. The strongest
    // control remains a read-only DB user (SELECT-only grants) — see ADAPTER_README.
    private static Connection readOnly(Connection connection) throws SQLException {
        connection.setReadOnly(true);
        return connection;
    }
}
