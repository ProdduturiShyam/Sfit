package com.sfit;

import com.sfit.config.TryOnTokenResolver;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class TryOnTokenResolverTest {

    @TempDir
    Path tempDir;

    @Test
    void prefersHuggingFaceWhenHfTokenLoadedFromDotenv() throws Exception {
        Path envFile = tempDir.resolve(".env");
        Files.writeString(envFile, "\uFEFFHF_TOKEN=\"hf_example_token_123456\" # demo comment\n");

        TryOnTokenResolver resolver = new TryOnTokenResolver(
                "auto",
                "",
                "",
                false,
                true,
                envFile.toString()
        );

        assertEquals(TryOnTokenResolver.PROVIDER_HUGGINGFACE, resolver.resolveProvider());
        assertTrue(resolver.isHuggingFaceConfigured());
        assertEquals("hf_example_token_123456", resolver.getHuggingFaceToken());
        assertEquals("hf_ex...3456", resolver.maskToken(resolver.getHuggingFaceToken()));
    }

    @Test
    void mockModeTakesPrecedenceOverConfiguredTokens() {
        TryOnTokenResolver resolver = new TryOnTokenResolver(
                "auto",
                "hf_real_token_987654",
                "r8_real_token_123456",
                true,
                false,
                ""
        );

        assertEquals(TryOnTokenResolver.PROVIDER_MOCK, resolver.resolveProvider());
        assertTrue(resolver.isMockEnabled());
    }

    @Test
    void explicitEnvPropertyOverridesDotenvAndFallsBackToReplicateWhenHfMissing() throws Exception {
        Path envFile = tempDir.resolve(".env");
        Files.writeString(envFile, "REPLICATE_API_TOKEN=r8_from_dotenv_9999\n");

        TryOnTokenResolver resolver = new TryOnTokenResolver(
                "auto",
                "",
                "r8_from_env_1234",
                false,
                true,
                envFile.toString()
        );

        assertEquals(TryOnTokenResolver.PROVIDER_REPLICATE, resolver.resolveProvider());
        assertEquals("r8_from_env_1234", resolver.getReplicateToken());
    }

    @Test
    void rejectsPlaceholderTokensAndReturnsNone() {
        TryOnTokenResolver resolver = new TryOnTokenResolver(
                "auto",
                "your_hf_token_here",
                "your_replicate_token_here",
                false,
                false,
                ""
        );

        assertFalse(resolver.isHuggingFaceConfigured());
        assertFalse(resolver.isReplicateConfigured());
        assertEquals(TryOnTokenResolver.PROVIDER_NONE, resolver.resolveProvider());
    }
}
