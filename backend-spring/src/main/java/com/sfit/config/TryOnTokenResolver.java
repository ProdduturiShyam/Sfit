package com.sfit.config;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Resolves virtual try-on provider configuration and credentials from Spring properties,
 * environment variables, and optional local {@code .env} files without logging secrets.
 */
@Component
public class TryOnTokenResolver {

    public static final String PROVIDER_HUGGINGFACE = "HUGGINGFACE";
    public static final String PROVIDER_NONE = "NONE";
    public static final int PRIMARY_TOKEN_LIMIT = 5;
    private static final long TOKEN_SLOT_SECONDS = 60 * 60;

    private final String configuredHfToken;
    private final boolean dotenvEnabled;
    private final List<String> dotenvPaths;
    private final Clock clock;
    private volatile List<String> adminHuggingFaceTokens = List.of();
    private Instant cycleStartedAt;
    private final Set<Integer> limitedPrimaryIndexes = new HashSet<>();
    private final Set<Integer> usedBackupIndexes = new HashSet<>();
    private Integer activeBackupIndex;
    private Instant activeBackupUntil;

    @Autowired
    public TryOnTokenResolver(
            @Value("${huggingface.api.token:}") String configuredHfToken,
            @Value("${sfit.dotenv.enabled:true}") boolean dotenvEnabled,
            @Value("${sfit.dotenv.paths:.env,backend-spring/.env}") String dotenvPathsCsv) {
        this(configuredHfToken, dotenvEnabled, dotenvPathsCsv, Clock.systemUTC());
    }

    public TryOnTokenResolver(
            String configuredHfToken,
            boolean dotenvEnabled,
            String dotenvPathsCsv,
            Clock clock) {
        this.configuredHfToken = normalizeToken(configuredHfToken);
        this.dotenvEnabled = dotenvEnabled;
        this.clock = clock;
        this.dotenvPaths = dotenvPathsCsv == null || dotenvPathsCsv.isBlank()
                ? List.of()
                : Arrays.stream(dotenvPathsCsv.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
    }

    public String getHuggingFaceToken() {
        List<String> tokens = effectiveTokens();
        return tokens.isEmpty() ? "" : tokens.get(0);
    }

    public boolean isHuggingFaceConfigured() {
        return !effectiveTokens().isEmpty();
    }

    public void setAdminHuggingFaceToken(String huggingFaceToken) {
        setAdminHuggingFaceTokens(huggingFaceToken == null || huggingFaceToken.isBlank()
                ? List.of()
                : List.of(huggingFaceToken.trim()));
    }

    public synchronized void setAdminHuggingFaceTokens(List<String> huggingFaceTokens) {
        List<String> tokens = huggingFaceTokens == null
                ? List.of()
                : huggingFaceTokens.stream()
                        .map(TryOnTokenResolver::normalizeToken)
                        .filter(TryOnTokenResolver::isValidHfToken)
                        .toList();
        if (!adminHuggingFaceTokens.equals(tokens)) {
            adminHuggingFaceTokens = List.copyOf(tokens);
            resetRotation();
        }
    }

    public List<String> getAdminHuggingFaceTokens() {
        return adminHuggingFaceTokens;
    }

    public synchronized TokenSelection resolveCurrentToken() {
        List<String> tokens = effectiveTokens();
        if (tokens.isEmpty()) {
            return null;
        }

        int primaryCount = Math.min(PRIMARY_TOKEN_LIMIT, tokens.size());
        Instant now = clock.instant();
        advanceCycle(now, primaryCount);

        if (activeBackupIndex != null) {
            if (now.isBefore(activeBackupUntil)) {
                return selection(tokens, activeBackupIndex, TokenRole.BACKUP,
                        secondsUntil(now, activeBackupUntil));
            }
            activeBackupIndex = null;
            activeBackupUntil = null;
        }

        long cycleElapsed = Duration.between(cycleStartedAt, now).getSeconds();
        long slotElapsed = cycleElapsed % TOKEN_SLOT_SECONDS;
        int primaryIndex = (int) ((cycleElapsed / TOKEN_SLOT_SECONDS) % primaryCount);
        if (limitedPrimaryIndexes.contains(primaryIndex)) {
            return null;
        }
        return selection(tokens, primaryIndex, TokenRole.PRIMARY,
                Math.max(1, TOKEN_SLOT_SECONDS - slotElapsed));
    }

    public synchronized void markTokenRateLimited(TokenSelection selection) {
        if (selection == null) {
            return;
        }
        List<String> tokens = effectiveTokens();
        int primaryCount = Math.min(PRIMARY_TOKEN_LIMIT, tokens.size());
        if (primaryCount == 0) {
            return;
        }
        Instant now = clock.instant();
        advanceCycle(now, primaryCount);

        int tokenIndex = selection.index() - 1;
        if (tokenIndex < 0 || tokenIndex >= tokens.size()
                || !tokens.get(tokenIndex).equals(selection.token())) {
            return;
        }
        if (selection.role() == TokenRole.PRIMARY) {
            long cycleElapsed = Duration.between(cycleStartedAt, now).getSeconds();
            int currentPrimaryIndex = (int) ((cycleElapsed / TOKEN_SLOT_SECONDS) % primaryCount);
            if (tokenIndex != currentPrimaryIndex) {
                return;
            }
            limitedPrimaryIndexes.add(tokenIndex);
        } else if (tokenIndex >= primaryCount
                && activeBackupIndex != null
                && activeBackupIndex == tokenIndex
                && activeBackupUntil != null
                && now.isBefore(activeBackupUntil)) {
            usedBackupIndexes.add(tokenIndex);
            activeBackupIndex = null;
            activeBackupUntil = null;
        } else {
            return;
        }

        if (activeBackupIndex == null) {
            activateNextBackup(tokens, primaryCount, now);
        }
    }

    public synchronized int getRotationTokenCount() {
        return Math.min(PRIMARY_TOKEN_LIMIT, effectiveTokens().size());
    }

    public synchronized int getBackupTokenCount() {
        return Math.max(0, effectiveTokens().size() - PRIMARY_TOKEN_LIMIT);
    }

    public synchronized int getConfiguredTokenCount() {
        return effectiveTokens().size();
    }

    public String resolveProvider() {
        return isHuggingFaceConfigured() ? PROVIDER_HUGGINGFACE : PROVIDER_NONE;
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

    private synchronized List<String> effectiveTokens() {
        if (!adminHuggingFaceTokens.isEmpty()) {
            return adminHuggingFaceTokens;
        }
        if (isValidHfToken(configuredHfToken)) {
            return List.of(configuredHfToken);
        }
        return readFromDotenv("HF_TOKEN")
                .filter(TryOnTokenResolver::isValidHfToken)
                .map(List::of)
                .orElseGet(List::of);
    }

    private void advanceCycle(Instant now, int primaryCount) {
        if (cycleStartedAt == null) {
            cycleStartedAt = now;
            return;
        }
        long cycleLength = TOKEN_SLOT_SECONDS * primaryCount;
        long elapsed = Duration.between(cycleStartedAt, now).getSeconds();
        if (elapsed < 0) {
            resetRotation();
            return;
        }
        long completedCycles = elapsed / cycleLength;
        if (completedCycles > 0) {
            cycleStartedAt = cycleStartedAt.plusSeconds(completedCycles * cycleLength);
            limitedPrimaryIndexes.clear();
            usedBackupIndexes.clear();
        }
    }

    private void activateNextBackup(List<String> tokens, int primaryCount, Instant now) {
        for (int index = primaryCount; index < tokens.size(); index++) {
            if (!usedBackupIndexes.contains(index)) {
                usedBackupIndexes.add(index);
                activeBackupIndex = index;
                activeBackupUntil = now.plusSeconds(TOKEN_SLOT_SECONDS);
                return;
            }
        }
    }

    private TokenSelection selection(
            List<String> tokens,
            int zeroBasedIndex,
            TokenRole role,
            long secondsRemaining) {
        return new TokenSelection(tokens.get(zeroBasedIndex), zeroBasedIndex + 1, role, secondsRemaining);
    }

    private static long secondsUntil(Instant now, Instant until) {
        long seconds = Duration.between(now, until).getSeconds();
        return Math.max(1, seconds);
    }

    private void resetRotation() {
        cycleStartedAt = clock.instant();
        limitedPrimaryIndexes.clear();
        usedBackupIndexes.clear();
        activeBackupIndex = null;
        activeBackupUntil = null;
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

    public static boolean isValidHfToken(String token) {
        return token != null
                && !token.isBlank()
                && !token.contains("your_hf")
                && !token.contains("placeholder");
    }

    public enum TokenRole {
        PRIMARY,
        BACKUP
    }

    public record TokenSelection(String token, int index, TokenRole role, long secondsRemaining) {}

}
