package com.anomaly.detection.connector.service;

import com.anomaly.detection.common.util.SqlSelectGuard;
import com.anomaly.detection.connector.dto.ErpConnectorDTO;
import org.springframework.stereotype.Service;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

@Service
public class SeriesProfileDataFetcher {

    record Row(int epochDay, double amount, String[] dims) {
        @Override
        public boolean equals(Object obj) {
            if (this == obj) return true;
            if (!(obj instanceof Row(int otherEpochDay, double otherAmount, String[] otherDims))) return false;
            return epochDay == otherEpochDay
                    && Double.compare(amount, otherAmount) == 0
                    && Arrays.equals(dims, otherDims);
        }

        @Override
        public int hashCode() {
            int result = Integer.hashCode(epochDay);
            result = 31 * result + Double.hashCode(amount);
            result = 31 * result + Arrays.hashCode(dims);
            return result;
        }

        @Override
        public String toString() {
            return "Row[epochDay=" + epochDay + ", amount=" + amount + ", dims=" + Arrays.toString(dims) + "]";
        }
    }

    record FetchResult(List<Row> rows, int invalid) {}

    static final class FetchRequest {
        ErpConnectorDTO dto;
        String sql;
        String dateCol;
        String amountCol;
        List<String> dimCols;
        String tenantColumn;
        String externalTenantId;
        int cap;
    }

    FetchResult fetchRows(FetchRequest request) throws SQLException {
        String clean = SqlSelectGuard.assertReadOnlySelect(request.sql);
        boolean tenantFilter = request.tenantColumn != null && !request.tenantColumn.isBlank()
                && request.externalTenantId != null && !request.externalTenantId.isBlank();
        String baseQuery = "SELECT * FROM (" + clean + ") src";
        String query = tenantFilter ? baseQuery + " WHERE src." + safeIdent(request.tenantColumn) + " = ?" : baseQuery;
        List<Row> rows = new ArrayList<>();
        int invalid = 0;
        try (Connection connection = DriverManager.getConnection(request.dto.getJdbcUrl(), request.dto.getJdbcUsername(), request.dto.getJdbcPassword())) {
            connection.setReadOnly(true);
            if (tenantFilter) {
                validateProjectedColumn(connection, clean, request.tenantColumn);
                try (PreparedStatement statement = connection.prepareStatement(query)) {
                    configure(statement, request.cap);
                    statement.setString(1, request.externalTenantId);
                    try (ResultSet rs = statement.executeQuery()) {
                        invalid = readRows(rs, request.dateCol, request.amountCol, request.dimCols, rows);
                    }
                }
            } else {
                try (Statement statement = connection.createStatement()) {
                    configure(statement, request.cap);
                    try (ResultSet rs = statement.executeQuery(query)) {
                        invalid = readRows(rs, request.dateCol, request.amountCol, request.dimCols, rows);
                    }
                }
            }
        }
        return new FetchResult(rows, invalid);
    }

    private static void configure(Statement statement, int cap) throws SQLException {
        statement.setMaxRows(cap);
        statement.setQueryTimeout(180);
        statement.setFetchSize(5_000);
    }

    private static int readRows(ResultSet rs, String dateCol, String amountCol, List<String> dimCols,
                                List<Row> rows) throws SQLException {
        int invalid = 0;
        while (rs.next()) {
            LocalDate date = readDate(rs, dateCol);
            Double amount = readAmount(rs, amountCol);
            if (date == null || amount == null) { invalid++; continue; }
            String[] dims = new String[dimCols.size()];
            for (int i = 0; i < dimCols.size(); i++) {
                String v = rs.getString(dimCols.get(i));
                dims[i] = v == null || v.isBlank() ? "∅" : v.trim();
            }
            rows.add(new Row((int) date.toEpochDay(), amount, dims));
        }
        return invalid;
    }

    private static void validateProjectedColumn(Connection connection, String clean, String column) throws SQLException {
        String expected = safeIdent(column);
        try (Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery("SELECT * FROM (" + clean + ") src WHERE 1 = 0")) {
            ResultSetMetaData meta = rs.getMetaData();
            for (int i = 1; i <= meta.getColumnCount(); i++) {
                if (expected.equalsIgnoreCase(meta.getColumnLabel(i))) return;
            }
        }
        throw new IllegalArgumentException("Unknown tenant column: " + column);
    }

    private static String safeIdent(String identifier) {
        if (!identifier.matches("[A-Za-z_]\\w*"))
            throw new IllegalArgumentException("Invalid SQL identifier: " + identifier);
        return identifier;
    }

    private static LocalDate readDate(ResultSet rs, String column) {
        try {
            Object v = rs.getObject(column);
            if (v == null) return null;
            if (v instanceof java.sql.Date d) return d.toLocalDate();
            if (v instanceof java.sql.Timestamp t) return t.toLocalDateTime().toLocalDate();
            String s = v.toString().trim();
            if (s.length() >= 10 && s.charAt(4) == '-') return LocalDate.parse(s.substring(0, 10));
            return null;
        } catch (Exception _) {
            return null;
        }
    }

    private static Double readAmount(ResultSet rs, String column) {
        try {
            Object v = rs.getObject(column);
            if (v == null) return null;
            if (v instanceof Number n) return n.doubleValue();
            String s = v.toString().trim().replace(" ", "").replace(",", ".");
            if (s.isEmpty()) return null;
            return Double.parseDouble(s);
        } catch (Exception _) {
            return null;
        }
    }
}
