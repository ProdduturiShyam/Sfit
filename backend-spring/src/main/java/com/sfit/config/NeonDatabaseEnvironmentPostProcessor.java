package com.sfit.config;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Normalizes Neon/Render {@code postgres://} or {@code postgresql://} connection strings
 * ({@code DATABASE_URL}, {@code NEON_DATABASE_URL}, or {@code SPRING_DATASOURCE_URL}) into
 * standard Spring Boot PostgreSQL JDBC properties before DataSource initialization.
 */
public class NeonDatabaseEnvironmentPostProcessor implements EnvironmentPostProcessor, Ordered {

    static final String PROPERTY_SOURCE_NAME = "neonDatabaseProperties";

    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE;
    }

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        Map<String, Object> parsed = resolveDataSourceProperties(environment);
        if (!parsed.isEmpty()) {
            environment.getPropertySources().addFirst(new MapPropertySource(PROPERTY_SOURCE_NAME, parsed));
        }
    }

    static Map<String, Object> resolveDataSourceProperties(ConfigurableEnvironment environment) {
        String explicitJdbc = firstNonBlank(environment, "SPRING_DATASOURCE_URL");
        if (!explicitJdbc.isEmpty()) {
            return parseCandidateUrl(explicitJdbc, environment);
        }
        String neonOrRenderUrl = firstNonBlank(environment, "NEON_DATABASE_URL", "DATABASE_URL");
        if (!neonOrRenderUrl.isEmpty()) {
            return parseCandidateUrl(neonOrRenderUrl, environment);
        }
        return Map.of();
    }

    public static Map<String, Object> parseConnectionUrl(String rawUrl) {
        return parseCandidateUrl(rawUrl, null);
    }

    private static Map<String, Object> parseCandidateUrl(String rawUrl, ConfigurableEnvironment environment) {
        if (rawUrl == null || rawUrl.isBlank()) {
            return Map.of();
        }
        String trimmed = TryOnTokenResolver.normalizeToken(rawUrl);
        if (trimmed.isEmpty()) {
            return Map.of();
        }

        Map<String, Object> props = new LinkedHashMap<>();
        if (trimmed.startsWith("jdbc:")) {
            props.put("spring.datasource.url", trimmed);
            if (trimmed.startsWith("jdbc:postgresql:")) {
                props.put("spring.datasource.driver-class-name", "org.postgresql.Driver");
            }
            return props;
        }

        String lower = trimmed.toLowerCase(Locale.ROOT);
        if (!lower.startsWith("postgres://") && !lower.startsWith("postgresql://")) {
            return Map.of();
        }

        URI uri = URI.create(trimmed);
        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            throw new IllegalArgumentException("Invalid PostgreSQL connection URL: missing host.");
        }

        int port = uri.getPort();
        String database = uri.getPath() != null ? uri.getPath().replaceFirst("^/+", "") : "";
        String rawQuery = uri.getRawQuery() != null ? uri.getRawQuery().trim() : "";

        boolean isLocal = "localhost".equalsIgnoreCase(host) || "127.0.0.1".equals(host);
        String effectiveQuery = rawQuery;
        if (!isLocal && !effectiveQuery.toLowerCase(Locale.ROOT).contains("sslmode=")) {
            effectiveQuery = effectiveQuery.isEmpty() ? "sslmode=require" : effectiveQuery + "&sslmode=require";
        }

        StringBuilder jdbcUrl = new StringBuilder("jdbc:postgresql://").append(host);
        if (port > 0) {
            jdbcUrl.append(":").append(port);
        }
        jdbcUrl.append("/").append(database);
        if (!effectiveQuery.isEmpty()) {
            jdbcUrl.append("?").append(effectiveQuery);
        }

        props.put("spring.datasource.url", jdbcUrl.toString());
        props.put("spring.datasource.driver-class-name", "org.postgresql.Driver");

        String rawUserInfo = uri.getRawUserInfo();
        if (rawUserInfo != null && !rawUserInfo.isBlank()) {
            int colon = rawUserInfo.indexOf(':');
            String user = colon >= 0 ? rawUserInfo.substring(0, colon) : rawUserInfo;
            String pass = colon >= 0 ? rawUserInfo.substring(colon + 1) : "";

            String existingUser = firstNonBlank(environment, "SPRING_DATASOURCE_USERNAME");
            String existingPass = firstNonBlank(environment, "SPRING_DATASOURCE_PASSWORD");

            if (existingUser.isEmpty() && !user.isEmpty()) {
                props.put("spring.datasource.username", decodePercent(user));
            }
            if (existingPass.isEmpty() && !pass.isEmpty()) {
                props.put("spring.datasource.password", decodePercent(pass));
            }
        }
        return props;
    }

    private static String firstNonBlank(ConfigurableEnvironment env, String... keys) {
        if (env == null) {
            return "";
        }
        for (String key : keys) {
            String value = env.getProperty(key);
            if (value != null && !value.isBlank()) {
                return value.trim();
            }
        }
        return "";
    }

    private static String decodePercent(String value) {
        return URLDecoder.decode(value.replace("+", "%2B"), StandardCharsets.UTF_8);
    }
}
