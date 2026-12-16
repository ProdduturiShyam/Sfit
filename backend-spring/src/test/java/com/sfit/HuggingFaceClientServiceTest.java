package com.sfit;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sfit.config.TryOnTokenResolver;
import com.sfit.exception.ReplicateApiException;
import com.sfit.garment.SafeHttpFetcher;
import com.sfit.service.HuggingFaceClientService;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class HuggingFaceClientServiceTest {

    private HttpServer server;
    private String baseUrl;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final SafeHttpFetcher safeHttpFetcher = new SafeHttpFetcher();

    private final AtomicInteger uploadCount = new AtomicInteger();
    private final AtomicReference<String> lastJoinBody = new AtomicReference<>("");
    private volatile boolean simulateQueueFull = false;
    private volatile boolean simulateUnauthorized = false;

    private static final byte[] TINY_PNG = Base64.getDecoder().decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+ip1sAAAAASUVORK5CYII=");

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();

        server.createContext("/config", exchange -> {
            if (simulateUnauthorized) {
                sendText(exchange, 401, "application/json", "{\"error\":\"Unauthorized\"}");
                return;
            }
            String json = """
                    {
                      "version": "4.24.0",
                      "api_prefix": "",
                      "protocol": "sse_v3",
                      "dependencies": [
                        {"api_name": "load_example", "inputs": [12]},
                        {"api_name": "tryon", "inputs": [5, 14, 17, 7, 10, 28, 29]}
                      ]
                    }
                    """;
            sendText(exchange, 200, "application/json", json);
        });

        server.createContext("/upload", exchange -> {
            String auth = exchange.getRequestHeaders().getFirst("Authorization");
            if (!"Bearer hf_test_secret_token_9999".equals(auth)) {
                sendText(exchange, 401, "application/json", "{\"error\":\"Missing Bearer token\"}");
                return;
            }
            int idx = uploadCount.incrementAndGet();
            exchange.getRequestBody().readAllBytes();
            sendText(exchange, 200, "application/json", "[\"/tmp/gradio/file" + idx + ".png\"]");
        });

        server.createContext("/queue/join", exchange -> {
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            lastJoinBody.set(body);
            if (simulateQueueFull) {
                sendText(exchange, 503, "application/json", "{\"error\":\"Queue full\"}");
                return;
            }
            sendText(exchange, 200, "application/json", "{\"event_id\":\"evt-12345\"}");
        });

        server.createContext("/queue/data", exchange -> {
            String sse = ""
                    + "data: {\"msg\":\"estimation\",\"event_id\":\"evt-12345\",\"rank\":0}\n\n"
                    + "data: {\"msg\":\"process_starts\",\"event_id\":\"evt-12345\"}\n\n"
                    + "data: {\"msg\":\"process_completed\",\"event_id\":\"evt-12345\",\"success\":true,\"output\":{\"data\":[{\"path\":\"/tmp/gradio/out.png\",\"url\":\""
                    + baseUrl + "/file=/tmp/gradio/out.png\"}]}}\n\n";
            sendText(exchange, 200, "text/event-stream", sse);
        });

        server.createContext("/file=/tmp/gradio/out.png", exchange -> {
            exchange.getResponseHeaders().set("Content-Type", "image/png");
            exchange.sendResponseHeaders(200, TINY_PNG.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(TINY_PNG);
            }
        });

        server.start();
    }

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop(0);
        }
    }

    private HuggingFaceClientService createService() {
        TryOnTokenResolver resolver = new TryOnTokenResolver(
                "huggingface",
                "hf_test_secret_token_9999",
                "",
                false,
                false,
                ""
        );
        return new HuggingFaceClientService(
                objectMapper,
                safeHttpFetcher,
                resolver,
                "yisol/IDM-VTON",
                baseUrl + "/api/spaces",
                baseUrl,
                15,
                false
        );
    }

    @Test
    void executesFullGradioTryOnFlowAndDownloadsOutputAsDataUri() {
        String personDataUri = "data:image/png;base64," + Base64.getEncoder().encodeToString(TINY_PNG);
        String garmentDataUri = "data:image/png;base64," + Base64.getEncoder().encodeToString(TINY_PNG);

        String result = createService().runVirtualTryOn(
                personDataUri,
                garmentDataUri,
                "upper_body",
                "White Executive Shirt"
        );

        assertEquals(2, uploadCount.get());
        assertTrue(lastJoinBody.get().contains("\"fn_index\":1"));
        assertTrue(lastJoinBody.get().contains("\"White Executive Shirt\""));
        assertEquals(personDataUri, result);
    }

    @Test
    void rejectsInternalSsrfGarmentUrlBeforeCallingSpace() {
        String personDataUri = "data:image/png;base64," + Base64.getEncoder().encodeToString(TINY_PNG);

        ReplicateApiException ex = assertThrows(ReplicateApiException.class, () ->
                createService().runVirtualTryOn(
                        personDataUri,
                        "http://169.254.169.254/latest/meta-data/",
                        "upper_body",
                        "Shirt"
                ));

        assertTrue(ex.getMessage().toLowerCase().contains("invalid")
                || ex.getMessage().toLowerCase().contains("internal")
                || ex.getMessage().toLowerCase().contains("allowed"));
        assertEquals(0, uploadCount.get());
    }

    @Test
    void surfacesClearErrorWhenQueueIsFullOrUnauthorized() {
        String personDataUri = "data:image/png;base64," + Base64.getEncoder().encodeToString(TINY_PNG);
        String garmentDataUri = "data:image/png;base64," + Base64.getEncoder().encodeToString(TINY_PNG);

        simulateQueueFull = true;
        ReplicateApiException queueEx = assertThrows(ReplicateApiException.class, () ->
                createService().runVirtualTryOn(personDataUri, garmentDataUri, "upper_body", "Shirt"));
        assertTrue(queueEx.getMessage().toLowerCase().contains("queue"));

        simulateQueueFull = false;
        simulateUnauthorized = true;
        ReplicateApiException authEx = assertThrows(ReplicateApiException.class, () ->
                createService().runVirtualTryOn(personDataUri, garmentDataUri, "upper_body", "Shirt"));
        assertTrue(authEx.getMessage().contains("HF_TOKEN"));
    }

    private static void sendText(HttpExchange exchange, int status, String contentType, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", contentType);
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }
}
