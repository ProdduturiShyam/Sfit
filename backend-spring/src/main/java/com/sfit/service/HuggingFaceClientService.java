package com.sfit.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sfit.config.TryOnTokenResolver;
import com.sfit.exception.TryOnRateLimitException;
import com.sfit.exception.TryOnProviderException;
import com.sfit.garment.SafeHttpFetcher;
import com.sfit.garment.UrlSafety;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Calls the Hugging Face Gradio Space ({@code yisol/IDM-VTON}) using the Gradio 4 SSE queue
 * protocol ({@code /config} -> {@code /upload} -> {@code /queue/join} -> {@code /queue/data})
 * and immediately downloads the temporary result image into a browser-ready data URI.
 */
@Service
public class HuggingFaceClientService {

    private static final Logger log = LoggerFactory.getLogger(HuggingFaceClientService.class);
    private static final String DEFAULT_SPACE_HOST = "https://yisol-idm-vton.hf.space";
    private static final String DEFAULT_GARMENT_URL = "https://pngimg.com/uploads/dress_shirt/dress_shirt_PNG8117.png";
    private static final int MAX_GARMENT_BYTES = 10 * 1024 * 1024;
    private static final int MAX_OUTPUT_BYTES = 15 * 1024 * 1024;

    private final ObjectMapper objectMapper;
    private final SafeHttpFetcher safeHttpFetcher;
    private final TryOnTokenResolver tokenResolver;
    private final HttpClient httpClient;

    @Value("${huggingface.api.space-id:yisol/IDM-VTON}")
    private String spaceId = "yisol/IDM-VTON";

    @Value("${huggingface.api.space-api-base:https://huggingface.co/api/spaces}")
    private String hfSpaceApiBase = "https://huggingface.co/api/spaces";

    @Value("${huggingface.api.space-url:}")
    private String configuredSpaceUrl = "";

    @Value("${huggingface.api.timeout-seconds:90}")
    private int timeoutSeconds = 90;

    @Value("${huggingface.api.allow-private-garment-urls:false}")
    private boolean allowPrivateGarmentUrls = false;

    @Autowired
    public HuggingFaceClientService(
            ObjectMapper objectMapper,
            SafeHttpFetcher safeHttpFetcher,
            TryOnTokenResolver tokenResolver) {
        this.objectMapper = objectMapper;
        this.safeHttpFetcher = safeHttpFetcher;
        this.tokenResolver = tokenResolver;
        this.httpClient = HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.NEVER)
                .connectTimeout(Duration.ofSeconds(15))
                .build();
    }

    public HuggingFaceClientService(
            ObjectMapper objectMapper,
            SafeHttpFetcher safeHttpFetcher,
            TryOnTokenResolver tokenResolver,
            String spaceId,
            String hfSpaceApiBase,
            String configuredSpaceUrl,
            int timeoutSeconds,
            boolean allowPrivateGarmentUrls) {
        this(objectMapper, safeHttpFetcher, tokenResolver);
        this.spaceId = spaceId;
        this.hfSpaceApiBase = hfSpaceApiBase;
        this.configuredSpaceUrl = configuredSpaceUrl;
        this.timeoutSeconds = timeoutSeconds;
        this.allowPrivateGarmentUrls = allowPrivateGarmentUrls;
    }

    public String runVirtualTryOn(
            String humanImageInput,
            String garmentImageInput,
            String category,
            String garmentDescription) {
        TryOnRateLimitException lastLimit = null;
        java.util.Set<Integer> attemptedTokenIndexes = new java.util.HashSet<>();
        int maxAttempts = tokenResolver.getConfiguredTokenCount();
        for (int attempt = 0; attempt < maxAttempts; attempt++) {
            TryOnTokenResolver.TokenSelection selection = tokenResolver.resolveCurrentToken();
            if (selection == null || !attemptedTokenIndexes.add(selection.index())) {
                break;
            }
            try {
                return runVirtualTryOnWithToken(
                        humanImageInput,
                        garmentImageInput,
                        category,
                        garmentDescription,
                        selection.token());
            } catch (TryOnRateLimitException ex) {
                lastLimit = ex;
                tokenResolver.markTokenRateLimited(selection);
                log.warn("Hugging Face token {} reached a limit; trying the next available token.",
                        tokenResolver.maskToken(selection.token()));
            }
        }
        if (lastLimit != null) {
            throw lastLimit;
        }
        throw new TryOnProviderException(
                "No Hugging Face token is currently available. Try again after the next rotation window.");
    }

    private String runVirtualTryOnWithToken(
            String humanImageInput,
            String garmentImageInput,
            String category,
            String garmentDescription,
            String hfToken) {
        log.info("=================== [HUGGING FACE IDM-VTON START] ===================");
        log.info("Loaded HF Token (Masked): {}", tokenResolver.maskToken(hfToken));
        String spaceRoot = resolveSpaceRootUrl(hfToken);
        SpaceConfig spaceConfig = fetchSpaceConfig(spaceRoot, hfToken);
        String spaceJwt = fetchSpaceJwt(hfToken);

        DecodedImage personImage = decodeDataUriImage(humanImageInput, "person");
        DecodedImage garmentImage = prepareGarmentImage(garmentImageInput);

        String apiBase = spaceRoot + spaceConfig.apiPrefix();
        Map<String, Object> personFileData = uploadToGradio(apiBase, hfToken, personImage);
        Map<String, Object> garmentFileData = uploadToGradio(apiBase, hfToken, garmentImage);

        String sessionHash = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        String eventId = joinQueue(
                apiBase,
                hfToken,
                spaceConfig.tryOnFnIndex(),
                sessionHash,
                personFileData,
                garmentFileData,
                garmentDescription
        );

        String temporaryOutputUrl = awaitResultUrlFromSse(
                spaceRoot,
                apiBase,
                hfToken,
                spaceJwt,
                sessionHash,
                eventId
        );

        String dataUri = downloadGeneratedImageAsDataUrl(temporaryOutputUrl, spaceRoot, hfToken);
        log.info("Hugging Face IDM-VTON succeeded; returning composited data URI ({} chars).", dataUri.length());
        log.info("=================== [HUGGING FACE IDM-VTON END] ===================");
        return dataUri;
    }

    private String resolveSpaceRootUrl(String hfToken) {
        if (configuredSpaceUrl != null && !configuredSpaceUrl.isBlank()) {
            return stripTrailingSlash(configuredSpaceUrl.trim());
        }
        String cleanSpace = spaceId != null ? spaceId.trim().replaceAll("^/+|/+$", "") : "yisol/IDM-VTON";
        URI hostUri = URI.create(stripTrailingSlash(hfSpaceApiBase) + "/" + cleanSpace + "/host");
        try {
            HttpRequest req = HttpRequest.newBuilder(hostUri)
                    .timeout(Duration.ofSeconds(15))
                    .header("Authorization", "Bearer " + hfToken)
                    .header("Accept", "application/json")
                    .GET()
                    .build();
            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (resp.statusCode() == 401 || resp.statusCode() == 403) {
                throw new TryOnProviderException("Invalid HF_TOKEN or unauthorized access to Hugging Face Space " + cleanSpace);
            }
            if (resp.statusCode() == 402 || resp.statusCode() == 429) {
                throw providerExceptionForStatus(resp.statusCode(), "Hugging Face token rate or quota limit reached.");
            }
            if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                JsonNode node = objectMapper.readTree(resp.body());
                String host = node.path("host").asText("").trim();
                if (!host.isEmpty()) {
                    return stripTrailingSlash(host);
                }
            }
        } catch (TryOnProviderException ex) {
            throw ex;
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            throw new TryOnProviderException("Hugging Face Space lookup interrupted", ie);
        } catch (Exception ex) {
            log.warn("Could not query HF Space host API ({}); falling back to {}", ex.getMessage(), DEFAULT_SPACE_HOST);
        }
        return DEFAULT_SPACE_HOST;
    }

    private String fetchSpaceJwt(String hfToken) {
        if (configuredSpaceUrl != null && !configuredSpaceUrl.isBlank()) {
            return null;
        }
        String cleanSpace = spaceId != null ? spaceId.trim().replaceAll("^/+|/+$", "") : "yisol/IDM-VTON";
        URI jwtUri = URI.create(stripTrailingSlash(hfSpaceApiBase) + "/" + cleanSpace + "/jwt");
        try {
            HttpRequest req = HttpRequest.newBuilder(jwtUri)
                    .timeout(Duration.ofSeconds(10))
                    .header("Authorization", "Bearer " + hfToken)
                    .header("Accept", "application/json")
                    .GET()
                    .build();
            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (resp.statusCode() == 402 || resp.statusCode() == 429) {
                throw providerExceptionForStatus(resp.statusCode(), "Hugging Face token rate or quota limit reached.");
            }
            if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                String jwt = objectMapper.readTree(resp.body()).path("token").asText("").trim();
                return jwt.isEmpty() ? null : jwt;
            }
        } catch (TryOnProviderException ex) {
            throw ex;
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            throw new TryOnProviderException("Hugging Face Space JWT request interrupted", ie);
        } catch (Exception ex) {
            log.debug("Optional Space JWT lookup skipped: {}", ex.getMessage());
        }
        return null;
    }

    private SpaceConfig fetchSpaceConfig(String spaceRoot, String hfToken) {
        URI configUri = URI.create(spaceRoot + "/config");
        try {
            HttpRequest req = HttpRequest.newBuilder(configUri)
                    .timeout(Duration.ofSeconds(15))
                    .header("Authorization", "Bearer " + hfToken)
                    .header("Accept", "application/json")
                    .GET()
                    .build();
            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (resp.statusCode() == 401 || resp.statusCode() == 403) {
                throw new TryOnProviderException("Invalid HF_TOKEN or unauthorized access to Hugging Face Space.");
            }
            if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
                throw providerExceptionForStatus(
                        resp.statusCode(),
                        "Hugging Face Space /config returned HTTP " + resp.statusCode());
            }

            JsonNode rootNode = objectMapper.readTree(resp.body());
            String apiPrefix = normalizeApiPrefix(rootNode.path("api_prefix").asText(""));
            int tryOnFnIndex = -1;
            JsonNode deps = rootNode.path("dependencies");
            if (deps.isArray()) {
                for (int i = 0; i < deps.size(); i++) {
                    JsonNode dep = deps.get(i);
                    String apiName = dep.path("api_name").asText("");
                    if ("tryon".equals(apiName) || "/tryon".equals(apiName)) {
                        tryOnFnIndex = dep.hasNonNull("id") ? dep.get("id").asInt(i) : i;
                        break;
                    }
                }
            }
            if (tryOnFnIndex < 0) {
                throw new TryOnProviderException("Hugging Face Space does not expose a /tryon dependency.");
            }
            return new SpaceConfig(apiPrefix, tryOnFnIndex);
        } catch (TryOnProviderException ex) {
            throw ex;
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            throw new TryOnProviderException("Hugging Face config lookup interrupted", ie);
        } catch (Exception ex) {
            throw new TryOnProviderException("Failed to load Hugging Face Space config: " + ex.getMessage(), ex);
        }
    }

    private DecodedImage prepareGarmentImage(String garmentImageInput) {
        String candidate = (garmentImageInput == null || garmentImageInput.isBlank())
                ? DEFAULT_GARMENT_URL
                : garmentImageInput.trim();
        if (candidate.startsWith("data:image")) {
            return decodeDataUriImage(candidate, "garment");
        }
        UrlSafety.Policy policy = new UrlSafety.Policy().allowPrivateHosts(allowPrivateGarmentUrls);
        try {
            SafeHttpFetcher.DownloadedBytes downloaded = safeHttpFetcher.fetchBytes(candidate, policy, MAX_GARMENT_BYTES);
            if (downloaded.bytes() == null || downloaded.bytes().length == 0) {
                throw new TryOnProviderException("Downloaded garment image was empty.");
            }
            String mime = cleanMimeType(downloaded.contentType(), "image/jpeg");
            return new DecodedImage(downloaded.bytes(), "garment" + extensionForMime(mime), mime);
        } catch (IllegalArgumentException ex) {
            throw new TryOnProviderException("Invalid or unreachable garment image URL: " + ex.getMessage(), ex);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            throw new TryOnProviderException("Garment image download interrupted", ie);
        } catch (IOException ex) {
            throw new TryOnProviderException("Failed to download garment image: " + ex.getMessage(), ex);
        }
    }

    private DecodedImage decodeDataUriImage(String input, String prefix) {
        if (input == null || input.isBlank()) {
            throw new TryOnProviderException("Missing " + prefix + " image data.");
        }
        String trimmed = input.trim();
        String mimeType = "image/jpeg";
        String base64Part = trimmed;
        if (trimmed.startsWith("data:")) {
            int comma = trimmed.indexOf(',');
            if (comma < 0) {
                throw new TryOnProviderException("Malformed data URI for " + prefix + " image.");
            }
            String meta = trimmed.substring(5, comma);
            int semi = meta.indexOf(';');
            String parsedMime = (semi >= 0 ? meta.substring(0, semi) : meta).trim();
            if (!parsedMime.isEmpty()) {
                mimeType = cleanMimeType(parsedMime, "image/jpeg");
            }
            base64Part = trimmed.substring(comma + 1);
        }
        byte[] decoded;
        try {
            decoded = Base64.getMimeDecoder().decode(base64Part);
        } catch (IllegalArgumentException ex) {
            throw new TryOnProviderException("Invalid base64 encoding for " + prefix + " image.", ex);
        }
        if (decoded.length == 0) {
            throw new TryOnProviderException("Empty " + prefix + " image uploaded.");
        }
        return new DecodedImage(decoded, prefix + extensionForMime(mimeType), mimeType);
    }

    private Map<String, Object> uploadToGradio(String apiBase, String hfToken, DecodedImage image) {
        String boundary = "----SFitGradio" + UUID.randomUUID().toString().replace("-", "");
        byte[] multipartBody = buildMultipartUploadBody(boundary, image);

        HttpRequest req = HttpRequest.newBuilder(URI.create(apiBase + "/upload"))
                .timeout(Duration.ofSeconds(30))
                .header("Authorization", "Bearer " + hfToken)
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .POST(HttpRequest.BodyPublishers.ofByteArray(multipartBody))
                .build();

        try {
            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (resp.statusCode() == 401 || resp.statusCode() == 403) {
                throw new TryOnProviderException("Invalid HF_TOKEN or unauthorized upload to Hugging Face Space.");
            }
            if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
                throw providerExceptionForStatus(
                        resp.statusCode(),
                        "Hugging Face /upload returned HTTP " + resp.statusCode());
            }
            JsonNode arr = objectMapper.readTree(resp.body());
            if (!arr.isArray() || arr.isEmpty()) {
                throw new TryOnProviderException("Hugging Face /upload returned unexpected payload.");
            }
            String serverPath = arr.get(0).asText("");
            if (serverPath.isBlank()) {
                throw new TryOnProviderException("Hugging Face /upload returned blank file path.");
            }
            Map<String, Object> fileData = new LinkedHashMap<>();
            fileData.put("path", serverPath);
            fileData.put("url", apiBase + "/file=" + serverPath);
            fileData.put("orig_name", image.filename());
            fileData.put("mime_type", image.mimeType());
            fileData.put("meta", Map.of("_type", "gradio.FileData"));
            return fileData;
        } catch (TryOnProviderException ex) {
            throw ex;
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            throw new TryOnProviderException("Hugging Face file upload interrupted", ie);
        } catch (Exception ex) {
            throw new TryOnProviderException("Failed to upload image to Hugging Face Space: " + ex.getMessage(), ex);
        }
    }

    private String joinQueue(
            String apiBase,
            String hfToken,
            int fnIndex,
            String sessionHash,
            Map<String, Object> personFileData,
            Map<String, Object> garmentFileData,
            String garmentDescription) {
        Map<String, Object> editorData = new LinkedHashMap<>();
        editorData.put("background", personFileData);
        editorData.put("layers", List.of());
        editorData.put("composite", null);

        String description = (garmentDescription != null && !garmentDescription.isBlank())
                ? garmentDescription.trim()
                : "casual top";

        List<Object> inputs = List.of(
                editorData,
                garmentFileData,
                description,
                true,
                false,
                30,
                42
        );

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("data", inputs);
        payload.put("event_data", null);
        payload.put("fn_index", fnIndex);
        payload.put("trigger_id", null);
        payload.put("session_hash", sessionHash);

        try {
            String jsonBody = objectMapper.writeValueAsString(payload);
            HttpRequest req = HttpRequest.newBuilder(URI.create(apiBase + "/queue/join"))
                    .timeout(Duration.ofSeconds(30))
                    .header("Authorization", "Bearer " + hfToken)
                    .header("Content-Type", "application/json")
                    .header("x-gradio-user", "api")
                    .POST(HttpRequest.BodyPublishers.ofString(jsonBody, StandardCharsets.UTF_8))
                    .build();

            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (resp.statusCode() == 503) {
                throw new TryOnProviderException("Hugging Face IDM-VTON queue is full. Please try again shortly.");
            }
            if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
                throw providerExceptionForStatus(
                        resp.statusCode(),
                        "Hugging Face /queue/join returned HTTP " + resp.statusCode());
            }
            String eventId = objectMapper.readTree(resp.body()).path("event_id").asText("").trim();
            if (eventId.isEmpty()) {
                throw new TryOnProviderException("Hugging Face /queue/join did not return an event_id.");
            }
            return eventId;
        } catch (TryOnProviderException ex) {
            throw ex;
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            throw new TryOnProviderException("Hugging Face queue join interrupted", ie);
        } catch (Exception ex) {
            throw new TryOnProviderException("Failed to join Hugging Face IDM-VTON queue: " + ex.getMessage(), ex);
        }
    }

    private String awaitResultUrlFromSse(
            String spaceRoot,
            String apiBase,
            String hfToken,
            String spaceJwt,
            String sessionHash,
            String eventId) {
        StringBuilder sseUrl = new StringBuilder(apiBase)
                .append("/queue/data?session_hash=")
                .append(URLEncoder.encode(sessionHash, StandardCharsets.UTF_8));
        if (spaceJwt != null && !spaceJwt.isBlank()) {
            sseUrl.append("&__sign=").append(URLEncoder.encode(spaceJwt, StandardCharsets.UTF_8));
        }

        Duration totalTimeout = Duration.ofSeconds(Math.max(10, timeoutSeconds));
        Instant deadline = Instant.now().plus(totalTimeout);

        HttpRequest req = HttpRequest.newBuilder(URI.create(sseUrl.toString()))
                .timeout(totalTimeout)
                .header("Authorization", "Bearer " + hfToken)
                .header("Accept", "text/event-stream")
                .GET()
                .build();

        try {
            HttpResponse<InputStream> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofInputStream());
            if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
                resp.body().close();
                throw providerExceptionForStatus(
                        resp.statusCode(),
                        "Hugging Face /queue/data returned HTTP " + resp.statusCode());
            }

            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(resp.body(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (Instant.now().isAfter(deadline)) {
                        throw new TryOnProviderException(
                                "Hugging Face model prediction timed out after " + timeoutSeconds + " seconds.");
                    }
                    if (!line.startsWith("data:")) {
                        continue;
                    }
                    String jsonPayload = line.substring(5).trim();
                    if (jsonPayload.isEmpty()) {
                        continue;
                    }
                    JsonNode msg = objectMapper.readTree(jsonPayload);
                    String msgEventId = msg.path("event_id").asText("");
                    if (!msgEventId.isEmpty() && !eventId.equals(msgEventId)) {
                        continue;
                    }

                    String msgType = msg.path("msg").asText("");
                    if ("queue_full".equals(msgType)) {
                        throw new TryOnProviderException("Hugging Face IDM-VTON queue is full. Please try again.");
                    }
                    if ("unexpected_error".equals(msgType) || "broken_connection".equals(msgType)) {
                        String detail = msg.path("message").asText("Hugging Face Space connection error.");
                        throw providerExceptionForMessage(detail);
                    }
                    if ("process_completed".equals(msgType)) {
                        return extractOutputImageUrl(msg, apiBase);
                    }
                    if ("close_stream".equals(msgType)) {
                        break;
                    }
                }
            }
            throw new TryOnProviderException(
                    "Hugging Face IDM-VTON stream ended before returning an image.");
        } catch (TryOnProviderException ex) {
            throw ex;
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            throw new TryOnProviderException("Hugging Face SSE stream interrupted", ie);
        } catch (Exception ex) {
            throw new TryOnProviderException("Hugging Face try-on failed: " + ex.getMessage(), ex);
        }
    }

    private String extractOutputImageUrl(JsonNode msg, String apiBase) {
        JsonNode output = msg.path("output");
        if (!msg.path("success").asBoolean(false) || output.has("error")) {
            String err = output.path("error").asText(msg.path("message").asText("IDM-VTON inference failed."));
            throw providerExceptionForMessage("Hugging Face IDM-VTON error: " + err);
        }
        JsonNode dataArr = output.path("data");
        if (!dataArr.isArray() || dataArr.isEmpty()) {
            throw new TryOnProviderException("Hugging Face IDM-VTON returned empty output.");
        }
        JsonNode first = dataArr.get(0);
        if (first.isTextual() && !first.asText().isBlank()) {
            return first.asText().trim();
        }
        String path = first.path("path").asText("").trim();
        if (!path.isEmpty() && !path.startsWith("http://") && !path.startsWith("https://")) {
            return apiBase + "/file=" + path;
        }
        String url = first.path("url").asText("").trim();
        if (!url.isEmpty()) {
            return url;
        }
        throw new TryOnProviderException("Hugging Face IDM-VTON output did not contain an image URL.");
    }

    private String downloadGeneratedImageAsDataUrl(String imageUrl, String spaceRoot, String hfToken) {
        URI targetUri;
        try {
            targetUri = URI.create(imageUrl);
        } catch (IllegalArgumentException ex) {
            throw new TryOnProviderException("Invalid generated image URL from Hugging Face.");
        }

        URI rootUri = URI.create(spaceRoot);
        boolean isSameOrigin = sameOrigin(rootUri, targetUri);
        if (!isSameOrigin) {
            UrlSafety.Result check = UrlSafety.check(imageUrl, new UrlSafety.Policy().allowPrivateHosts(allowPrivateGarmentUrls));
            if (!check.isAllowed()) {
                throw new TryOnProviderException("Blocked unsafe output image URL from Space: " + check.reason());
            }
            targetUri = check.uri();
        }

        HttpRequest.Builder reqBuilder = HttpRequest.newBuilder(targetUri)
                .timeout(Duration.ofSeconds(25))
                .header("Accept", "image/*,*/*;q=0.8")
                .GET();
        if (isSameOrigin) {
            reqBuilder.header("Authorization", "Bearer " + hfToken);
        }

        try {
            HttpResponse<InputStream> resp = httpClient.send(reqBuilder.build(), HttpResponse.BodyHandlers.ofInputStream());
            if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
                resp.body().close();
                throw providerExceptionForStatus(
                        resp.statusCode(),
                        "Unable to download generated IDM-VTON image (HTTP " + resp.statusCode() + ")");
            }
            String contentType = cleanMimeType(
                    resp.headers().firstValue("content-type").orElse("image/png"),
                    "image/png"
            );
            byte[] bytes;
            try (InputStream in = resp.body()) {
                bytes = in.readNBytes(MAX_OUTPUT_BYTES);
            }
            if (bytes.length == 0) {
                throw new TryOnProviderException("Generated IDM-VTON image was empty.");
            }
            return "data:" + contentType + ";base64," + Base64.getEncoder().encodeToString(bytes);
        } catch (TryOnProviderException ex) {
            throw ex;
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            throw new TryOnProviderException("Downloading generated image interrupted", ie);
        } catch (Exception ex) {
            throw new TryOnProviderException("Unable to download generated IDM-VTON image: " + ex.getMessage(), ex);
        }
    }

    private static byte[] buildMultipartUploadBody(String boundary, DecodedImage image) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            String header = "--" + boundary + "\r\n"
                    + "Content-Disposition: form-data; name=\"files\"; filename=\"" + image.filename() + "\"\r\n"
                    + "Content-Type: " + image.mimeType() + "\r\n\r\n";
            out.write(header.getBytes(StandardCharsets.UTF_8));
            out.write(image.bytes());
            out.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        } catch (IOException ignored) {
            // ByteArrayOutputStream does not throw IOException
        }
        return out.toByteArray();
    }

    private static boolean sameOrigin(URI a, URI b) {
        if (a == null || b == null || a.getScheme() == null || b.getScheme() == null) {
            return false;
        }
        if (!a.getScheme().equalsIgnoreCase(b.getScheme())) {
            return false;
        }
        if (a.getHost() == null || b.getHost() == null || !a.getHost().equalsIgnoreCase(b.getHost())) {
            return false;
        }
        return effectivePort(a) == effectivePort(b);
    }

    private static int effectivePort(URI uri) {
        if (uri.getPort() != -1) {
            return uri.getPort();
        }
        return "https".equalsIgnoreCase(uri.getScheme()) ? 443 : 80;
    }

    private static String normalizeApiPrefix(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        String cleaned = raw.trim().replaceAll("^/+|/+$", "");
        return cleaned.isEmpty() ? "" : "/" + cleaned;
    }

    private static String stripTrailingSlash(String url) {
        return url.replaceAll("/+$", "");
    }

    private static String cleanMimeType(String rawContentType, String fallback) {
        if (rawContentType == null || rawContentType.isBlank()) {
            return fallback;
        }
        String base = rawContentType.split(";")[0].trim().toLowerCase(Locale.ROOT);
        return base.startsWith("image/") ? base : fallback;
    }

    private static String extensionForMime(String mime) {
        if ("image/png".equalsIgnoreCase(mime)) {
            return ".png";
        }
        if ("image/webp".equalsIgnoreCase(mime)) {
            return ".webp";
        }
        return ".jpg";
    }

    private static TryOnProviderException providerExceptionForStatus(int statusCode, String message) {
        if (statusCode == 402 || statusCode == 429) {
            return new TryOnRateLimitException(message);
        }
        return new TryOnProviderException(message);
    }

    private static TryOnProviderException providerExceptionForMessage(String message) {
        String normalized = message == null ? "" : message.toLowerCase(Locale.ROOT);
        if (normalized.contains("rate limit")
                || normalized.contains("rate-limit")
                || normalized.contains("rate_limit")
                || normalized.contains("too many requests")
                || normalized.contains("quota exceeded")
                || normalized.contains("exceeded your monthly")
                || normalized.contains("credits exhausted")
                || normalized.contains("payment required")) {
            return new TryOnRateLimitException(message);
        }
        return new TryOnProviderException(message);
    }

    private record SpaceConfig(String apiPrefix, int tryOnFnIndex) {}

    private record DecodedImage(byte[] bytes, String filename, String mimeType) {}
}
