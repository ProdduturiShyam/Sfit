package com.sfit;

import com.sfit.config.LegacyReplicateCredentialMigration;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class LegacyReplicateCredentialMigrationTest {
    @Test
    void dropsLegacyReplicateTokenColumnAndPreservesHuggingFaceCredential() throws SQLException {
        JdbcDataSource dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:replicate-credential-migration;DB_CLOSE_DELAY=-1");
        JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);
        jdbcTemplate.execute("""
                CREATE TABLE provider_credentials (
                    id BIGINT PRIMARY KEY,
                    encrypted_hugging_face_token VARCHAR(16384),
                    encrypted_replicate_token VARCHAR(16384)
                )
                """);
        jdbcTemplate.update(
                "INSERT INTO provider_credentials (id, encrypted_hugging_face_token, encrypted_replicate_token) VALUES (1, ?, ?)",
                "encrypted-hf-token",
                "encrypted-replicate-token");

        new LegacyReplicateCredentialMigration(jdbcTemplate).run(null);

        assertFalse(hasReplicateTokenColumn(dataSource));
        assertEquals("encrypted-hf-token",
                jdbcTemplate.queryForObject(
                        "SELECT encrypted_hugging_face_token FROM provider_credentials WHERE id = 1",
                        String.class));
    }

    @Test
    void deletesLegacyCredentialRowWhenItContainsOnlyReplicateToken() {
        JdbcDataSource dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:replicate-only-migration;DB_CLOSE_DELAY=-1");
        JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);
        jdbcTemplate.execute("""
                CREATE TABLE provider_credentials (
                    id BIGINT PRIMARY KEY,
                    encrypted_hugging_face_token VARCHAR(16384),
                    encrypted_replicate_token VARCHAR(16384)
                )
                """);
        jdbcTemplate.update(
                "INSERT INTO provider_credentials (id, encrypted_hugging_face_token, encrypted_replicate_token) VALUES (1, NULL, ?)",
                "encrypted-replicate-token");

        new LegacyReplicateCredentialMigration(jdbcTemplate).run(null);

        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM provider_credentials", Integer.class));
    }

    private static boolean hasReplicateTokenColumn(JdbcDataSource dataSource) throws SQLException {
        try (Connection connection = dataSource.getConnection();
             ResultSet columns = connection.getMetaData().getColumns(
                     connection.getCatalog(),
                     connection.getSchema(),
                     "PROVIDER_CREDENTIALS",
                     "ENCRYPTED_REPLICATE_TOKEN")) {
            return columns.next();
        }
    }
}
