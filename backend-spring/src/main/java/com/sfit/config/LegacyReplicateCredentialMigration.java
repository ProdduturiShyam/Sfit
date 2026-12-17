package com.sfit.config;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

@Component
public class LegacyReplicateCredentialMigration implements ApplicationRunner {
    private static final String TABLE_NAME = "provider_credentials";
    private static final String COLUMN_NAME = "encrypted_replicate_token";

    private final JdbcTemplate jdbcTemplate;

    public LegacyReplicateCredentialMigration(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void run(ApplicationArguments args) {
        jdbcTemplate.execute((ConnectionCallback<Void>) connection -> {
            DatabaseMetaData metadata = connection.getMetaData();
            String tableName = null;
            String columnName = null;
            String huggingFaceColumnName = null;

            for (String schema : new String[]{connection.getSchema(), null}) {
                try (ResultSet columns = metadata.getColumns(
                        connection.getCatalog(),
                        schema,
                        null,
                        null)) {
                    while (columns.next()) {
                        if (TABLE_NAME.equalsIgnoreCase(columns.getString("TABLE_NAME"))
                                && COLUMN_NAME.equalsIgnoreCase(columns.getString("COLUMN_NAME"))) {
                            tableName = columns.getString("TABLE_NAME");
                            columnName = columns.getString("COLUMN_NAME");
                        } else if (TABLE_NAME.equalsIgnoreCase(columns.getString("TABLE_NAME"))
                                && "encrypted_hugging_face_token".equalsIgnoreCase(columns.getString("COLUMN_NAME"))) {
                            huggingFaceColumnName = columns.getString("COLUMN_NAME");
                        }
                    }
                }
                if (tableName != null) {
                    break;
                }
            }

            if (tableName != null) {
                String quote = metadata.getIdentifierQuoteString().trim();
                String quotedTable = quoteIdentifier(tableName, quote);
                String quotedColumn = quoteIdentifier(columnName, quote);
                try (Statement statement = connection.createStatement()) {
                    statement.execute("ALTER TABLE " + quotedTable + " DROP COLUMN " + quotedColumn);
                    if (huggingFaceColumnName != null) {
                        statement.executeUpdate("DELETE FROM " + quotedTable + " WHERE "
                                + quoteIdentifier(huggingFaceColumnName, quote) + " IS NULL");
                    }
                }
            }
            return null;
        });
    }

    private static String quoteIdentifier(String identifier, String quote) throws SQLException {
        if (quote.isEmpty()) {
            return identifier;
        }
        return quote + identifier.replace(quote, quote + quote) + quote;
    }
}
