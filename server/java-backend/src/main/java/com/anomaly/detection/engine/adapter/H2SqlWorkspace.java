package com.anomaly.detection.engine.adapter;

import com.anomaly.detection.common.util.SqlSelectGuard;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Component
public class H2SqlWorkspace {

    private static final Logger log = LoggerFactory.getLogger(H2SqlWorkspace.class);
    private static final int QUERY_TIMEOUT_SECONDS = 30;
    private static final int INSERT_BATCH = 1000;

    public List<Map<String, String>> run(Map<String, List<Map<String, String>>> tables, String sql) {
        String safeSql = SqlSelectGuard.assertReadOnlySelect(sql);
        String url = "jdbc:h2:mem:adapterws_" + UUID.randomUUID().toString().replace("-", "")
                + ";DB_CLOSE_DELAY=0;CASE_INSENSITIVE_IDENTIFIERS=TRUE";
        String password = UUID.randomUUID().toString();
        try (Connection conn = DriverManager.getConnection(url, "sa", password)) {
            if (tables != null) {
                for (Map.Entry<String, List<Map<String, String>>> entry : tables.entrySet()) {
                    stageTable(conn, entry.getKey(), entry.getValue());
                }
            }
            return query(conn, safeSql);
        } catch (SQLException e) {
            throw new IllegalStateException(
                    "Échec de l'exécution SQL sur les données CSV/API : " + rootMessage(e), e);
        }
    }

    private void stageTable(Connection conn, String rawName, List<Map<String, String>> rows) throws SQLException {
        String table = quote(rawName == null || rawName.isBlank() ? "t" : rawName.trim());
        List<String> colList = collectColumns(rows);
        createTable(conn, table, colList);
        if (rows == null || rows.isEmpty()) return;
        insertRows(conn, table, colList, rows);
        log.debug("Staged CSV/API table {} ({} rows, {} cols) in H2", rawName, rows.size(), colList.size());
    }

    private List<String> collectColumns(List<Map<String, String>> rows) {
        LinkedHashSet<String> cols = new LinkedHashSet<>();
        if (rows != null) {
            for (Map<String, String> row : rows) {
                if (row != null) cols.addAll(row.keySet());
            }
        }
        if (cols.isEmpty()) cols.add("_empty");
        return new ArrayList<>(cols);
    }

    private void createTable(Connection conn, String table, List<String> colList) throws SQLException {
        StringBuilder create = new StringBuilder("CREATE TABLE ").append(table).append(" (");
        for (int i = 0; i < colList.size(); i++) {
            if (i > 0) create.append(", ");
            create.append(quote(colList.get(i))).append(" VARCHAR");
        }
        create.append(")");
        try (Statement st = conn.createStatement()) {
            st.execute(create.toString());
        }
    }

    private String insertSql(String table, List<String> colList) {
        StringBuilder insert = new StringBuilder("INSERT INTO ").append(table).append(" (");
        for (int i = 0; i < colList.size(); i++) {
            if (i > 0) insert.append(", ");
            insert.append(quote(colList.get(i)));
        }
        insert.append(") VALUES (");
        for (int i = 0; i < colList.size(); i++) {
            if (i > 0) insert.append(", ");
            insert.append("?");
        }
        insert.append(")");
        return insert.toString();
    }

    private void insertRows(Connection conn, String table, List<String> colList, List<Map<String, String>> rows) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(insertSql(table, colList))) {
            int pending = 0;
            for (Map<String, String> row : rows) {
                for (int i = 0; i < colList.size(); i++) {
                    ps.setString(i + 1, row == null ? null : row.get(colList.get(i)));
                }
                ps.addBatch();
                if (++pending % INSERT_BATCH == 0) ps.executeBatch();
            }
            ps.executeBatch();
        }
    }

    private List<Map<String, String>> query(Connection conn, String sql) throws SQLException {
        List<Map<String, String>> out = new ArrayList<>();
        try (Statement st = conn.createStatement()) {
            st.setQueryTimeout(QUERY_TIMEOUT_SECONDS);
            try (ResultSet rs = st.executeQuery(sql)) {
                ResultSetMetaData md = rs.getMetaData();
                int n = md.getColumnCount();
                List<String> labels = new ArrayList<>(n);
                for (int i = 1; i <= n; i++) labels.add(md.getColumnLabel(i));
                while (rs.next()) {
                    Map<String, String> row = new LinkedHashMap<>();
                    for (int i = 1; i <= n; i++) row.put(labels.get(i - 1), rs.getString(i));
                    out.add(row);
                }
            }
        }
        return out;
    }

    private String quote(String identifier) {
        return "\"" + identifier.replace("\"", "\"\"") + "\"";
    }

    private String rootMessage(Throwable t) {
        Throwable cur = t;
        while (cur.getCause() != null && cur.getCause() != cur) cur = cur.getCause();
        return cur.getMessage() != null ? cur.getMessage() : cur.toString();
    }
}
