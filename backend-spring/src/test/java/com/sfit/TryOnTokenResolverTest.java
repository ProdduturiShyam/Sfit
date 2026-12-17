package com.sfit;

import com.sfit.config.TryOnTokenResolver;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TryOnTokenResolverTest {

    @TempDir
    Path tempDir;

    @Test
    void prefersHuggingFaceWhenHfTokenLoadedFromDotenv() throws Exception {
        Path envFile = tempDir.resolve(".env");
        Files.writeString(envFile, "\uFEFFHF_TOKEN=\"hf_example_token_123456\" # demo comment\n");

        TryOnTokenResolver resolver = new TryOnTokenResolver(
                "",
                true,
                envFile.toString()
        );

        assertEquals(TryOnTokenResolver.PROVIDER_HUGGINGFACE, resolver.resolveProvider());
        assertTrue(resolver.isHuggingFaceConfigured());
        assertEquals("hf_example_token_123456", resolver.getHuggingFaceToken());
        assertEquals("hf_ex...3456", resolver.maskToken(resolver.getHuggingFaceToken()));
    }

    @Test
    void adminTokenOverridesEnvironmentToken() {
        TryOnTokenResolver resolver = new TryOnTokenResolver(
                "hf_real_token_987654",
                false,
                ""
        );

        resolver.setAdminHuggingFaceToken("hf_admin_token_123456");

        assertEquals(TryOnTokenResolver.PROVIDER_HUGGINGFACE, resolver.resolveProvider());
        assertEquals("hf_admin_token_123456", resolver.getHuggingFaceToken());
    }

    @Test
    void ignoresLegacyReplicateTokenWhenHuggingFaceIsMissing() throws Exception {
        Path envFile = tempDir.resolve(".env");
        Files.writeString(envFile, "REPLICATE_API_TOKEN=r8_from_dotenv_9999\n");

        TryOnTokenResolver resolver = new TryOnTokenResolver(
                "",
                true,
                envFile.toString()
        );

        assertEquals(TryOnTokenResolver.PROVIDER_NONE, resolver.resolveProvider());
        assertFalse(resolver.isHuggingFaceConfigured());
    }

    @Test
    void rejectsPlaceholderTokensAndReturnsNone() {
        TryOnTokenResolver resolver = new TryOnTokenResolver(
                "your_hf_token_here",
                false,
                ""
        );

        assertFalse(resolver.isHuggingFaceConfigured());
        assertEquals(TryOnTokenResolver.PROVIDER_NONE, resolver.resolveProvider());
    }

    @Test
    void rotatesFirstFiveTokensHourlyAndUsesExtraTokensAsTimedBackups() {
        MutableClock clock = new MutableClock(Instant.parse("2025-01-01T00:00:00Z"));
        TryOnTokenResolver resolver = new TryOnTokenResolver("", false, "", clock);
        resolver.setAdminHuggingFaceTokens(List.of(
                "hf_primary_1", "hf_primary_2", "hf_primary_3", "hf_primary_4", "hf_primary_5",
                "hf_backup_6", "hf_backup_7"));

        TryOnTokenResolver.TokenSelection first = resolver.resolveCurrentToken();
        assertEquals("hf_primary_1", first.token());
        assertEquals(TryOnTokenResolver.TokenRole.PRIMARY, first.role());
        assertEquals(3600, first.secondsRemaining());

        resolver.markTokenRateLimited(first);
        TryOnTokenResolver.TokenSelection sixth = resolver.resolveCurrentToken();
        assertEquals("hf_backup_6", sixth.token());
        assertEquals(TryOnTokenResolver.TokenRole.BACKUP, sixth.role());

        resolver.markTokenRateLimited(sixth);
        assertEquals("hf_backup_7", resolver.resolveCurrentToken().token());

        clock.advance(Duration.ofHours(1));
        TryOnTokenResolver.TokenSelection second = resolver.resolveCurrentToken();
        assertEquals("hf_primary_2", second.token());
        assertEquals(TryOnTokenResolver.TokenRole.PRIMARY, second.role());

        clock.advance(Duration.ofHours(4));
        assertEquals("hf_primary_1", resolver.resolveCurrentToken().token());
    }

    private static final class MutableClock extends Clock {
        private Instant now;

        private MutableClock(Instant now) {
            this.now = now;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }

        private void advance(Duration duration) {
            now = now.plus(duration);
        }
    }
}
