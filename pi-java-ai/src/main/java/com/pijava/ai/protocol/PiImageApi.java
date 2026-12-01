package com.pijava.ai.protocol;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import com.pijava.ai.AbortSignal;
import com.pijava.ai.Usage;
import com.pijava.ai.api.ApiOptions;
import com.pijava.ai.api.ImageApi;
import com.pijava.ai.api.ImageRequest;
import com.pijava.ai.api.ImageResult;
import com.pijava.ai.api.ImageStopReason;
import com.pijava.ai.api.ImagesOptions;
import com.pijava.ai.message.ContentBlock;
import com.pijava.ai.utils.ProviderEnv;
import com.pijava.ai.utils.ProviderErrors;
import com.pijava.ai.utils.SanitizeUnicode;

/**
 * pi-image 协议适配器（pi {@code api/pi-image.ts} 对位）：单次
 * {@code POST <baseUrl>/image}，body {@code {model, context:{input}, options?}}，
 * 200 返回 {@code {output, usage?, responseId?}}。
 *
 * <p>{@code options} 只写非空项（{@code aspectRatio}/{@code size}/{@code metadata}）；
 * 非 2xx 走 {@code {error:{message,code?,details?}}} 信封。</p>
 */
public final class PiImageApi implements ImageApi {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String DEFAULT_TIMEOUT_SECONDS = "60";

    private final String apiKey;
    private final String baseUrl;
    private final Duration timeout;
    private final HttpClient client;

    /** @param options     API options (apiKey or env var; baseUrl required)
     *  @param apiKeyEnvVar the environment variable holding the API key, or null */
    public PiImageApi(ApiOptions options, String apiKeyEnvVar) {
        this.apiKey = resolveApiKey(options, apiKeyEnvVar);
        this.baseUrl = resolveBaseUrl(options);
        var configured = options.timeout();
        this.timeout = configured == null ? Duration.ofSeconds(Long.parseLong(DEFAULT_TIMEOUT_SECONDS))
            : configured;
        this.client = HttpClient.newBuilder().connectTimeout(this.timeout).build();
    }

    @Override
    public ImageResult generate(ImageRequest request, ApiOptions options) {
        long timestamp = System.currentTimeMillis();
        try {
            var body = buildBody(request, options);
            var headers = new LinkedHashMap<String, String>();
            AbstractChatApi.putRequestHeaders(
                options == null ? ApiOptions.defaults() : options,
                (name, value) -> {
                    if (name != null && value != null) {
                        headers.put(name, value);
                    }
                });
            headers.put("Authorization", "Bearer " + apiKey);
            headers.put("Content-Type", "application/json");

            var httpRequest = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + "/image"))
                .timeout(timeout)
                .headers(headers.entrySet().stream()
                    .flatMap(e -> java.util.stream.Stream.of(e.getKey(), e.getValue()))
                    .toArray(String[]::new))
                .POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body),
                    StandardCharsets.UTF_8))
                .build();
            var response = client.send(httpRequest, HttpResponse.BodyHandlers.ofString(
                StandardCharsets.UTF_8));
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                return failure(request, timestamp, options, errorMessage(response));
            }
            var root = JSON.readTree(response.body());
            return new ImageResult(request.model().provider(), request.model().modelName(),
                parseOutput(root.path("output")), ImageStopReason.STOP, null, timestamp,
                text(root, "responseId"), usageOf(root));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return failure(request, timestamp, options, "aborted");
        } catch (Exception e) {
            return failure(request, timestamp, options, e.getMessage() == null
                ? e.toString() : e.getMessage());
        }
    }

    /** Wire body {@code {model, context, options?}} (package-private for tests). */
    Map<String, Object> buildBody(ImageRequest request, ApiOptions options) {
        var body = new LinkedHashMap<String, Object>();
        body.put("model", request.model().modelName());
        var context = new LinkedHashMap<String, Object>();
        var input = new ArrayList<Map<String, Object>>();
        for (var block : request.input()) {
            input.add(toWireBlock(block));
        }
        context.put("input", input);
        body.put("context", context);

        var imagesOptions = ImagesOptions.from(options);
        var wireOptions = new LinkedHashMap<String, Object>();
        if (imagesOptions.aspectRatio() != null) {
            wireOptions.put("aspectRatio", imagesOptions.aspectRatio());
        }
        if (imagesOptions.size() != null) {
            wireOptions.put("size", imagesOptions.size());
        }
        if (imagesOptions.metadata() != null) {
            wireOptions.put("metadata", imagesOptions.metadata());
        }
        if (!wireOptions.isEmpty()) {
            body.put("options", wireOptions);
        }
        return body;
    }

    private static Map<String, Object> toWireBlock(ContentBlock block) {
        if (block instanceof ContentBlock.TextContent text) {
            var wire = new LinkedHashMap<String, Object>();
            wire.put("type", "text");
            wire.put("text", SanitizeUnicode.surrogates(text.text()));
            return wire;
        }
        if (block instanceof ContentBlock.ImageContent image) {
            var wire = new LinkedHashMap<String, Object>();
            wire.put("type", "image");
            wire.put("data", image.data());
            wire.put("mimeType", image.mediaType());
            return wire;
        }
        throw new IllegalArgumentException("Unsupported image input block: " + block);
    }

    /** Parse {@code output[]} text/image blocks (package-private for tests). */
    static List<ContentBlock> parseOutput(JsonNode output) {
        var blocks = new ArrayList<ContentBlock>();
        if (output == null || !output.isArray()) {
            return blocks;
        }
        for (var item : output) {
            if (!item.isObject()) {
                continue;
            }
            var type = item.path("type").asText("");
            if ("text".equals(type)) {
                blocks.add(new ContentBlock.TextContent(item.path("text").asText("")));
            } else if ("image".equals(type)) {
                var data = item.path("data").asText("");
                var mimeType = item.path("mimeType").asText("");
                if (!data.isEmpty() && !mimeType.isEmpty()) {
                    blocks.add(new ContentBlock.ImageContent(mimeType, data));
                }
            }
        }
        return blocks;
    }

    /** Parse {@code usage} incl. optional {@code imageOutput} (package-private for tests). */
    static Usage usageOf(JsonNode root) {
        JsonNode usage = root == null ? null : root.path("usage");
        if (usage == null || !usage.isObject()) {
            return null;
        }
        double input = finiteNonNegative(usage.path("input"));
        double output = finiteNonNegative(usage.path("output"));
        double cacheRead = finiteNonNegative(usage.path("cacheRead"));
        double cacheWrite = finiteNonNegative(usage.path("cacheWrite"));
        double total = usage.has("totalTokens")
            ? finiteNonNegative(usage.path("totalTokens"))
            : input + output + cacheRead + cacheWrite;
        Double reasoning = optionalNonNegative(usage.path("reasoning"));
        Double imageOutput = optionalNonNegative(usage.path("imageOutput"));
        return new Usage(input, output, cacheRead, cacheWrite, null, reasoning,
            imageOutput, total, Usage.Cost.zero());
    }

    private static double finiteNonNegative(JsonNode node) {
        Double value = optionalNonNegative(node);
        return value == null ? 0 : value;
    }

    private static Double optionalNonNegative(JsonNode node) {
        return node != null && node.isNumber() && node.asDouble() >= 0
            ? node.asDouble() : null;
    }

    private static ImageResult failure(ImageRequest request, long timestamp,
                                       ApiOptions options, String message) {
        boolean aborted = options != null && options.extra() != null
            && options.extra().get("signal") instanceof AbortSignal signal
            && signal.isAborted();
        return new ImageResult(request.model().provider(), request.model().modelName(),
            List.of(), aborted ? ImageStopReason.ABORTED : ImageStopReason.ERROR,
            message, timestamp);
    }

    private static String errorMessage(HttpResponse<String> response) {
        int status = response.statusCode();
        var raw = response.body() == null ? "" : response.body().trim();
        if (raw.isEmpty()) {
            return status + " status code (no body)";
        }
        try {
            var node = JSON.readTree(raw);
            var errorNode = node.has("error") ? node.path("error") : node;
            var body = JSON.writeValueAsString(errorNode);
            var messageNode = errorNode.path("message");
            String text = messageNode.isTextual() && !messageNode.asText().isEmpty()
                ? messageNode.asText() : body;
            return ProviderErrors.format(ProviderErrors.normalize(status, body,
                status + " " + text));
        } catch (Exception ignored) {
            return ProviderErrors.format(ProviderErrors.normalize(status, raw,
                status + " " + raw));
        }
    }

    private static String text(JsonNode root, String field) {
        if (root == null) {
            return null;
        }
        var value = root.path(field).asText("");
        return value.isEmpty() ? null : value;
    }

    private static String resolveApiKey(ApiOptions options, String envVar) {
        if (options.apiKey() != null && !options.apiKey().isBlank()) {
            return options.apiKey();
        }
        if (envVar != null) {
            var env = ProviderEnv.value(envVar, options.env());
            if (env != null && !env.isBlank()) {
                return env;
            }
        }
        throw new IllegalStateException("No API key. Set " + envVar + " or pass apiKey.");
    }

    private static String resolveBaseUrl(ApiOptions options) {
        var configured = options.baseUrl();
        if (configured == null || configured.isBlank()) {
            throw new IllegalStateException("pi-image requires a baseUrl");
        }
        return configured.replaceAll("/+$", "");
    }
}
