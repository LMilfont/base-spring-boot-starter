package com.example.evm.core;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.web3j.protocol.Service;
import org.web3j.protocol.exceptions.ClientConnectionException;
import org.web3j.protocol.http.HttpService;

/**
 * JSON-RPC service that fails over between an ordered list of endpoints.
 *
 * <p>The service starts at the current endpoint and tries it first. Timeouts,
 * HTTP 408, HTTP 429, HTTP 5xx responses, and {@code eth_getLogs} JSON-RPC
 * errors caused by provider limits (for example block-range or result-size
 * limits) move the request to the next endpoint; the first endpoint that
 * answers successfully becomes the new current endpoint. Other HTTP or JSON-RPC
 * errors, such as 401 or 404, are not retried because they usually indicate a
 * configuration problem that affects every endpoint.
 *
 * <p>A request is only retried after the failed attempt has completed, so
 * non-idempotent JSON-RPC calls are never submitted twice through the same
 * endpoint.
 */
public class FailoverHttpService extends Service implements AutoCloseable {

    private static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(5);

    private final List<String> rpcUrls;

    private final OkHttpClient httpClient;

    private final AtomicInteger currentIndex = new AtomicInteger();

    public FailoverHttpService(List<String> rpcUrls, Duration rpcTimeout) {
        super(false);
        this.rpcUrls = normalize(rpcUrls);
        if (this.rpcUrls.isEmpty()) {
            throw new IllegalArgumentException("'web3.evm.rpc-urls' must contain at least one JSON-RPC URL");
        }
        long timeoutMillis = Math.max(1L, Objects.requireNonNullElse(rpcTimeout, DEFAULT_TIMEOUT).toMillis());
        this.httpClient = HttpService.getOkHttpClientBuilder()
                .connectTimeout(timeoutMillis, TimeUnit.MILLISECONDS)
                .readTimeout(timeoutMillis, TimeUnit.MILLISECONDS)
                .writeTimeout(timeoutMillis, TimeUnit.MILLISECONDS)
                .callTimeout(timeoutMillis, TimeUnit.MILLISECONDS)
                .build();
    }

    @Override
    protected InputStream performIO(String payload) throws IOException {
        int start = Math.floorMod(this.currentIndex.get(), this.rpcUrls.size());
        IOException lastFailure = null;
        for (int attempt = 0; attempt < this.rpcUrls.size(); attempt++) {
            int index = (start + attempt) % this.rpcUrls.size();
            String url = this.rpcUrls.get(index);
            try {
                byte[] response = post(url, payload);
                this.currentIndex.set(index);
                return new ByteArrayInputStream(response);
            }
            catch (ClientConnectionException ex) {
                throw ex;
            }
            catch (IOException ex) {
                lastFailure = ex;
            }
        }
        String reason = (lastFailure != null) ? lastFailure.getMessage() : "no endpoint available";
        throw new IOException("All configured RPC endpoints failed. Last error: " + reason, lastFailure);
    }

    private byte[] post(String url, String payload) throws IOException {
        Request request = new Request.Builder()
                .url(url)
                .post(RequestBody.create(payload, HttpService.JSON_MEDIA_TYPE))
                .build();
        try (Response response = this.httpClient.newCall(request).execute()) {
            int status = response.code();
            ResponseBody responseBody = response.body();
            String content = (responseBody != null) ? responseBody.string() : "";
            if (status == 408 || status == 429 || status >= 500) {
                throw new RetryableRpcException("HTTP " + status + " from " + url);
            }
            if (isRetryableJsonRpcError(payload, content)) {
                throw new RetryableRpcException("Retryable RPC error from " + url + ": " + summarize(content));
            }
            if (!response.isSuccessful()) {
                throw new ClientConnectionException("Invalid response received: " + status + "; " + content);
            }
            return content.getBytes(StandardCharsets.UTF_8);
        }
    }

    static boolean isRetryableJsonRpcError(String payload, String content) {
        if (payload == null || content == null || content.isBlank()) {
            return false;
        }
        if (!payload.contains("\"eth_getLogs\"")) {
            return false;
        }
        String lower = content.toLowerCase();
        if (!lower.contains("\"error\"")) {
            return false;
        }
        return lower.contains("limit")
                || lower.contains("block range")
                || lower.contains("too many")
                || lower.contains("exceed")
                || lower.contains("response size")
                || lower.contains("more than")
                || lower.contains("query returned")
                || lower.contains("-32005");
    }

    private static String summarize(String content) {
        String normalized = content.replaceAll("\\s+", " ").trim();
        if (normalized.length() > 200) {
            return normalized.substring(0, 200) + "...";
        }
        return normalized;
    }

    /**
     * The endpoint that served the most recent successful request.
     */
    public String currentUrl() {
        return this.rpcUrls.get(Math.floorMod(this.currentIndex.get(), this.rpcUrls.size()));
    }

    /**
     * Number of configured endpoints.
     */
    public int endpointCount() {
        return this.rpcUrls.size();
    }

    @Override
    public void close() {
        this.httpClient.dispatcher().executorService().shutdown();
        this.httpClient.connectionPool().evictAll();
    }

    private static List<String> normalize(List<String> urls) {
        List<String> normalized = new ArrayList<>();
        if (urls != null) {
            for (String url : urls) {
                if (url != null && !url.isBlank()) {
                    String trimmed = url.trim();
                    if (!normalized.contains(trimmed)) {
                        normalized.add(trimmed);
                    }
                }
            }
        }
        return normalized;
    }

    private static final class RetryableRpcException extends IOException {

        private RetryableRpcException(String message) {
            super(message);
        }
    }
}
