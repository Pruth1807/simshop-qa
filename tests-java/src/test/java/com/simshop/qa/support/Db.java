package com.simshop.qa.support;

import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Read-only access to the shop's database. */
public final class Db {
    private Db() {
    }

    public static List<Map<String, Object>> query(String sql, Object... params) {
        try (var connection = DriverManager.getConnection(Config.DB_URL, Config.DB_USER, Config.DB_PASSWORD)) {
            connection.setAutoCommit(false);
            connection.setReadOnly(true);
            try (var statement = connection.prepareStatement(sql)) {
                for (int i = 0; i < params.length; i++) {
                    statement.setObject(i + 1, params[i]);
                }
                var rows = new ArrayList<Map<String, Object>>();
                try (var result = statement.executeQuery()) {
                    var columns = result.getMetaData();
                    while (result.next()) {
                        var row = new LinkedHashMap<String, Object>();
                        for (int c = 1; c <= columns.getColumnCount(); c++) {
                            row.put(columns.getColumnLabel(c), result.getObject(c));
                        }
                        rows.add(row);
                    }
                }
                return rows;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Query failed: " + sql, e);
        }
    }
}
