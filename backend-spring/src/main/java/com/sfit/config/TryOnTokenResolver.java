package com.sfit.config;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Resolves virtual try-on provider configuration and credentials from Spring properties,
 * environment variables, and optional local {@code .env} files without logging secrets.
 */
@Component
public class TryOnTokenResolver {

    public static final String PROVIDER_MOCK = "MOCK";
    public static final String PROVIDER_HUGGINGFACE = "HUGGINGFACE";
    public static final String PROVIDER_REPLICATE = "REPLICATE";
    public static final String PROVIDER_NONE = "NONE";

    private final String configuredProvider;
    private final String configuredHfToken;
    private final String configuredReplicateToken;
    private final boolean mockEnabled;
    private final boolean dotenvEnabled;
    private final List<String> dotenvPaths;
    private volatile String adminHuggingFaceToken;
    private volatile String adminReplicateToken;

    @Autowired
    public TryOnTokenResolver(
            @Value("${tryon.provider:auto}") String configuredProvider,
            @Value("${huggingface.api.token:}") String configuredHfToken,
            @Value("${replicate.api.token:}") String configuredReplicateToken,
            @Value("${replicate.api.mock-enabled:false}") boolean mockEnabled,
            @Value("${sfit.dotenv.enabled:true}") boolean dotenvEnabled,
            @Value("${sfit.dotenv.paths:.env,backend-spring/.env}") String dotenvPathsCsv) {
        this.configuredProvider = configuredProvider != null ? configuredProvider.trim() : "auto";
        this.configuredHfToken = normalizeToken(configuredHfToken);
        this.configuredReplicateToken = normalizeToken(configuredReplicateToken);
        this.mockEnabled = mockEnabled;
        this.dotenvEnabled = dotenvEnabled;
        this.dotenvPaths = dotenvPathsCsv == null || dotenvPathsCsv.isBlank()
                ? List.of()
                : Arrays.stream(dotenvPathsCsv.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
    }

    public boolean isMockEnabled() {
        return mockEnabled || "mock".equalsIgnoreCase(configuredProvider);
    }

    public String getHuggingFaceToken() {
        if (adminHuggingFaceToken != null) {
            return adminHuggingFaceToken;
        }
        if (isValidHfToken(configuredHfToken)) {
            return configuredHfToken;
        }
        return readFromDotenv("HF_TOKEN")
                .filter(TryOnTokenResolver::isValidHfToken)
                .orElse("");
    }

    public boolean isHuggingFaceConfigured() {
        return !getHuggingFaceToken().isEmpty();
    }

    public String getReplicateToken() {
        if (adminReplicateToken != null) {
            return adminReplicateToken;
        }
        if (isValidReplicateToken(configuredReplicateToken)) {
            return configuredReplicateToken;
        }
        return readFromDotenv("REPLICATE_API_TOKEN")
                .filter(TryOnTokenResolver::isValidReplicateToken)
                .orElse("");
    }

    public boolean isReplicateConfigured() {
        return !getReplicateToken().isEmpty();
    }

    public void setAdminTokens(String huggingFaceToken, String replicateToken) {
        this.adminHuggingFaceToken = huggingFaceToken;
        this.adminReplicateToken = replicateToken;
    }

    /**
     * Selects the active try-on execution provider.
     * In {@code auto} mode, prefers Hugging Face when {@code HF_TOKEN} is configured,
     * falling back to Replicate when {@code REPLICATE_API_TOKEN} is present.
     */
    public String resolveProvider() {
        if (isMockEnabled()) {
            return PROVIDER_MOCK;
        }
        String mode = configuredProvider.toLowerCase(Locale.ROOT);
        if ("huggingface".equals(mode) || "hf".equals(mode)) {
            return PROVIDER_HUGGINGFACE;
        }
        if ("replicate".equals(mode)) {
            return PROVIDER_REPLICATE;
        }
        if (isHuggingFaceConfigured()) {
            return PROVIDER_HUGGINGFACE;
        }
        if (isReplicateConfigured()) {
            return PROVIDER_REPLICATE;
        }
        return PROVIDER_NONE;
    }

    public String maskToken(String token) {
        if (token == null || token.isBlank()) {
            return "NOT CONFIGURED (Placeholder)";
        }
        if (token.length() <= 8) {
            return "****";
        }
        return token.substring(0, Math.min(5, token.length()))
                + "..."
                + token.substring(token.length() - 4);
    }

    private Optional<String> readFromDotenv(String key) {
        if (!dotenvEnabled || dotenvPaths.isEmpty()) {
            return Optional.empty();
        }
        for (String candidatePath : dotenvPaths) {
            Path path = Paths.get(candidatePath).normalize();
            if (!Files.isRegularFile(path)) {
                continue;
            }
            Optional<String> found = parseKeyFromFile(path, key);
            if (found.isPresent()) {
                return found;
            }
        }
        return Optional.empty();
    }

    static Optional<String> parseKeyFromFile(Path path, String targetKey) {
        try {
            List<String> lines = Files.readAllLines(path, StandardCharsets.UTF_8);
            for (String rawLine : lines) {
                String line = rawLine.trim();
                if (!line.isEmpty() && line.charAt(0) == '\uFEFF') {
                    line = line.substring(1).trim();
                }
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }
                if (line.startsWith("export ")) {
                    line = line.substring("export ".length()).trim();
                }
                int eq = line.indexOf('=');
                if (eq <= 0) {
                    continue;
                }
                String key = line.substring(0, eq).trim();
                if (!targetKey.equals(key)) {
                    continue;
                }
                String val = normalizeToken(line.substring(eq + 1));
                if (!val.isEmpty()) {
                    return Optional.of(val);
                }
            }
        } catch (IOException ignored) {
            // Best-effort local .env lookup
        }
        return Optional.empty();
    }

    static String normalizeToken(String raw) {
        if (raw == null) {
            return "";
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return "";
        }
        char first = trimmed.charAt(0);
        if (first == '"' || first == '\'') {
            int closing = trimmed.indexOf(first, 1);
            if (closing > 0) {
                return trimmed.substring(1, closing).trim();
            }
        }
        int commentIdx = trimmed.indexOf(" #");
        if (commentIdx > 0) {
            trimmed = trimmed.substring(0, commentIdx).trim();
        }
        return trimmed;
    }

    private static boolean isValidHfToken(String token) {
        return token != null
                && !token.isBlank()
                && !token.contains("your_hf")
                && !token.contains("placeholder");
    }

    private static boolean isValidReplicateToken(String token) {
        return token != null
                && !token.isBlank()
                && !token.contains("your_replicate")
                && !token.contains("placeholder");
    }
}
