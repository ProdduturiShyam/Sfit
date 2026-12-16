package com.sfit.garment;

import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

@Component
public class SafeHttpFetcher {

    private static final int MAX_REDIRECTS = 5;
    private static final int MAX_BYTES = 2 * 1024 * 1024;
    private static final Duration TIMEOUT = Duration.ofSeconds(12);

    private final HttpClient httpClient = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NEVER)
            .connectTimeout(TIMEOUT)
            .build();

    public record FetchResult(String html, URI finalUrl) {}

    public record DownloadedBytes(byte[] bytes, String contentType, URI finalUrl) {}

    public FetchResult fetch(String rawUrl, UrlSafety.Policy policy) throws IOException, InterruptedException {
        DownloadedBytes downloaded = fetchBytes(
                rawUrl,
                policy,
                MAX_BYTES,
                "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
                "Product site returned HTTP "
        );
        return new FetchResult(new String(downloaded.bytes(), StandardCharsets.UTF_8), downloaded.finalUrl());
    }

    /**
     * Downloads raw response bytes with hop-by-hop SSRF validation on every redirect.
     */
    public DownloadedBytes fetchBytes(String rawUrl, UrlSafety.Policy policy, int maxBytes)
            throws IOException, InterruptedException {
        return fetchBytes(rawUrl, policy, maxBytes, "image/*,*/*;q=0.8", "Remote image server returned HTTP ");
    }

    private DownloadedBytes fetchBytes(
            String rawUrl,
            UrlSafety.Policy policy,
            int maxBytes,
            String acceptHeader,
            String errorPrefix) throws IOException, InterruptedException {
        String current = rawUrl;
        for (int hop = 0; hop <= MAX_REDIRECTS; hop++) {
            UrlSafety.Result check = UrlSafety.check(current, policy);
            if (!check.isAllowed()) {
                throw new IllegalArgumentException(check.reason());
            }

            URI uri = check.uri();
            HttpRequest req = HttpRequest.newBuilder(uri)
                    .timeout(TIMEOUT)
                    .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36")
                    .header("Accept", acceptHeader)
                    .header("Accept-Language", "en-US,en;q=0.9")
                    .GET()
                    .build();

            HttpResponse<InputStream> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofInputStream());
            int status = resp.statusCode();

            if (status >= 300 && status < 400) {
                resp.body().close();
                String location = resp.headers().firstValue("location")
                        .orElseThrow(() -> new IllegalArgumentException("Redirect response missing Location header."));
                current = uri.resolve(location).toString();
                continue;
            }

            if (status < 200 || status >= 300) {
                resp.body().close();
                throw new IllegalArgumentException(errorPrefix + status);
            }

            String contentType = resp.headers().firstValue("content-type").orElse("application/octet-stream");
            try (InputStream in = resp.body()) {
                byte[] bytes = in.readNBytes(maxBytes);
                return new DownloadedBytes(bytes, contentType, uri);
            }
        }
        throw new IllegalArgumentException("Too many redirects encountered while fetching product link.");
    }
}
