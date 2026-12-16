package com.sfit;

import com.sfit.config.NeonDatabaseEnvironmentPostProcessor;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.mock.env.MockEnvironment;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class NeonDatabaseEnvironmentPostProcessorTest {

    @Test
    void parsesNeonPostgresqlUrlWithEncodedPassword() {
        MockEnvironment env = new MockEnvironment()
                .withProperty("DATABASE_URL", "postgresql://neondb_owner:p%40ss%2Fword@ep-rain-123.us-east-2.aws.neon.tech/neondb?sslmode=require");

        new NeonDatabaseEnvironmentPostProcessor().postProcessEnvironment(env, new SpringApplication());

        assertEquals(
                "jdbc:postgresql://ep-rain-123.us-east-2.aws.neon.tech/neondb?sslmode=require",
                env.getProperty("spring.datasource.url")
        );
        assertEquals("org.postgresql.Driver", env.getProperty("spring.datasource.driver-class-name"));
        assertEquals("neondb_owner", env.getProperty("spring.datasource.username"));
        assertEquals("p@ss/word", env.getProperty("spring.datasource.password"));
    }

    @Test
    void appendsSslModeRequireForRemotePostgresSchemeWithoutSslParam() {
        Map<String, Object> props = NeonDatabaseEnvironmentPostProcessor.parseConnectionUrl(
                "postgres://render_user:secret@ep-demo.aws.neon.tech:5432/sfit"
        );

        assertEquals(
                "jdbc:postgresql://ep-demo.aws.neon.tech:5432/sfit?sslmode=require",
                props.get("spring.datasource.url")
        );
        assertEquals("org.postgresql.Driver", props.get("spring.datasource.driver-class-name"));
        assertEquals("render_user", props.get("spring.datasource.username"));
        assertEquals("secret", props.get("spring.datasource.password"));
    }

    @Test
    void doesNotOverrideExplicitJdbcUrl() {
        MockEnvironment env = new MockEnvironment()
                .withProperty("SPRING_DATASOURCE_URL", "jdbc:h2:mem:explicit_db")
                .withProperty("DATABASE_URL", "postgresql://user:pass@ep-demo.neon.tech/db");

        new NeonDatabaseEnvironmentPostProcessor().postProcessEnvironment(env, new SpringApplication());

        assertEquals("jdbc:h2:mem:explicit_db", env.getProperty("spring.datasource.url"));
        assertNull(env.getProperty("spring.datasource.driver-class-name"));
    }
}
