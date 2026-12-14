package com.pijava.ai.protocol;

import java.time.Duration;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.SubmissionPublisher;
import java.util.concurrent.atomic.AtomicReference;

import com.pijava.ai.api.ApiOptions;
import com.pijava.ai.api.ProviderHooks;
import com.pijava.ai.api.StreamRequest;
import com.pijava.ai.catalog.ModelInfo;
import com.pijava.ai.catalog.ModelThinkingLevels;
import com.pijava.ai.http.PiHttpClient;
import com.pijava.ai.http.PiHttpException;
import com.pijava.ai.http.ProviderRetry;
import com.pijava.ai.http.SseResponseObserver;
import com.pijava.ai.message.StopReason;
import com.pijava.ai.stream.StreamEvent;
import com.pijava.ai.stream.StreamPartialBuilder;
import com.pijava.ai.thinking.ModelThinkingLevel;
import com.pijava.ai.thinking.ThinkingLevel;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * Google AI Ultra plan 的 Interactions API：
 * `POST <baseUrl>/interactions:createPerUserQuota`，OAuth access token 走
 * `Authorization` 头（由 provider 的凭证解析注入 {@code apiKey}）。
 * 对齐 pi {@code api/google-interactions.ts} 的 {@code stream}/{@code streamSimple}。
 *
 * <p>无状态使用：每个请求发 {@code store:false} 与完整对话的 typed steps；
 * 响应是 SSE step 事件流（{@code step.start}/{@code step.delta}/{@code step.stop}），
 * 由 {@code interaction.completed} 收尾。终态映射：
 * completed→stop、requires_action→toolUse、incomplete→length、其余→error。</p>
 */
public final class GoogleInteractionsApi extends AbstractChatApi {

    static final String API_NAME = "google-interactions";

    /** pi 车道默认 baseUrl（google-ai-ultra provider 的固定端点）。 */
    public static final String DEFAULT_BASE_URL = "https://generativelanguage.googleapis.com/v1beta";

    private static final ObjectMapper JSON = new ObjectMapper();

    private final PiHttpClient client;
    private final String apiKey;
    private final Map<String, String> optionHeaders;
    private final Map<String, String> identityHeaders;
    private final Duration headerTimeout;
    private final ProviderHooks.PayloadHook payloadHook;
    private final ProviderHooks.StreamEventHook streamEventHook;
    private final ProviderRetry.Options providerRetry;

    public GoogleInteractionsApi(ApiOptions options) {
        this.client = PiHttpClient.builder().userAgent("pi-java/dev").build();
        this.apiKey = options.apiKey();
        this.optionHeaders = readOptionHeaders(options);
        this.identityHeaders = AbstractChatApi.identityHeaders(options);
        this.headerTimeout = options.timeout();
        this.payloadHook = ProviderHooks.payloadHookOf(options);
        this.streamEventHook = ProviderHooks.streamEventHookOf(options);
        this.providerRetry = ProviderRetry.optionsOf(options);
    }

    private static Map<String, String> readOptionHeaders(ApiOptions options) {
        var raw = options.extra() == null ? null : options.extra().get("headers");
        if (raw instanceof Map<?, ?> map) {
            var headers = new LinkedHashMap<String, String>();
            for (var entry : map.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null) {
                    headers.put(entry.getKey().toString(), entry.getValue().toString());
                }
            }
            return headers;
        }
        return Map.of();
    }

    @Override
    public String apiName() {
        return API_NAME;
    }

    @Override
    protected void streamInternal(StreamRequest request,
                                   SubmissionPublisher<StreamEvent> publisher) {
        var model = request.model();
        var builder = new StreamPartialBuilder();
        try {
            // pi :107-110 —— 凭证门：无 Authorization 直接报错（车道的 apiKey 即 OAuth access token）。
            if (apiKey == null || apiKey.isBlank()) {
                throw new IllegalStateException("No credentials for provider: " + request.modelId().provider());
            }
            // pi streamSimple（:197-207）—— Gemini 4 无法关思考：缺席/未给 reasoning 先按
            // "off" 夹取，夹不掉 ⇒ 发 thinking_level（最近的可用级别），夹成 off 才省略。
            String thinkingLevelWire = resolveThinkingLevelWire(model, request);

            var body = GoogleInteractionsBody.buildBody(request, thinkingLevelWire);
            // docs/17：pi onPayload（:113-114）——非 null 返回 ⇒ 替换。
            if (payloadHook != null) {
                var next = payloadHook.onPayload(body, model);
                if (next != null) {
                    body = ProviderHooks.requirePayloadType(next, ObjectNode.class);
                }
            }
            publisher.submit(builder.emitStart());

            var converter = new GoogleInteractionsEvents(model, builder);
            var capture = new StatusCapture();
            final var payload = body;
            Iterator<PiHttpClient.ServerSentEvent> events = ProviderRetry.retry(
                () -> openStream(model, payload.toString(), capture),
                GoogleInteractionsApi::adaptFailure,
                providerRetry);

            while (events.hasNext()) {
                var sse = events.next();
                String data = sse.data();
                // Google 在 interaction.completed 之后发 `[DONE]`。
                if (data == null || data.isBlank() || "[DONE]".equals(data)) {
                    continue;
                }
                JsonNode event = JSON.readTree(data);
                if (streamEventHook != null) {
                    streamEventHook.onEvent(event, model);
                }
                converter.handle(event);
                if (converter.status() != null) {
                    break;
                }
            }

            // 在 interaction.completed 之前关闭的流是一次被打断的回合，不是短回答。
            if (converter.status() == null) {
                throw new IllegalStateException("Google stream ended before interaction.completed");
            }
            StopReason reason = GoogleInteractionsEvents.mapStatus(converter.status());
            if (reason == StopReason.ERROR) {
                throw new IllegalStateException("Interaction ended with status " + converter.status());
            }
            publisher.submit(builder.emitDone(reason));
        } catch (RuntimeException error) {
            publisher.submit(builder.emitError(StopReason.ERROR, error));
        }
    }

    /** pi streamSimple：缺席/未给 reasoning 按 "off" 夹取；off ⇒ 无 thinking_level，否则解析为 wire 级别。 */
    private static String resolveThinkingLevelWire(ModelInfo model, StreamRequest request) {
        ModelThinkingLevel requested = request.reasoning()
            .map(ModelThinkingLevel::of)
            .orElse(ModelThinkingLevel.off());
        ModelThinkingLevel clamped = ModelThinkingLevels.clamp(model, requested);
        if (clamped instanceof ModelThinkingLevel.Enabled(ThinkingLevel level)) {
            return GoogleThinking.resolve(model, level).apiName();
        }
        return null;
    }

    /** 发起一次 SSE POST；非 2xx 由 {@link StatusCapture}＋分类器转成可判重试的异常。 */
    private Iterator<PiHttpClient.ServerSentEvent> openStream(
            ModelInfo model, String body, StatusCapture capture) {
        String url = stripTrailingSlashes(resolveBaseUrl(model)) + "/interactions:createPerUserQuota";
        // pi providerHeadersToRecord（:138-142）：身份头 → 固定 accept/content-type →
        // options.headers 覆盖层；Authorization 单独注入（凭证门已保证非空）。
        var headers = new LinkedHashMap<String, String>();
        headers.putAll(identityHeaders);
        headers.put("authorization", "Bearer " + apiKey);
        headers.put("accept", "text/event-stream");
        headers.put("content-type", "application/json");
        headers.putAll(optionHeaders);
        try {
            return client.postSse(url, body, headers, null, headerTimeout, capture);
        } catch (PiHttpException error) {
            throw failure(error, capture, model == null ? "" : model.id().modelName());
        }
    }

    private static String resolveBaseUrl(ModelInfo model) {
        if (model != null && model.baseUrl() != null && !model.baseUrl().isBlank()) {
            return model.baseUrl();
        }
        return DEFAULT_BASE_URL;
    }

    private static String stripTrailingSlashes(String url) {
        return url.replaceAll("/+$", "");
    }

    /** 把一次失败的响应合成分类结果：终态 ⇒ 普通异常（不重试），否则带 status/headers 供共享重试规则。 */
    private static RuntimeException failure(
            PiHttpException error, StatusCapture capture, String modelId) {
        int status = capture.status.get() != null ? capture.status.get() : error.statusCode();
        var classified = GoogleInteractionsErrors.classify(
            status, capture.headers.get(), error.body(), modelId);
        if (classified.failureFinal()) {
            return new IllegalStateException(classified.message());
        }
        return new GoogleInteractionsResponseError(status, capture.headers.get(), classified.message());
    }

    /** 共享重试规则的投影：带 status 的分类错误可按共享规则重试，其余原样抛。 */
    private static ProviderRetry.ProviderFailure adaptFailure(Throwable error) {
        if (error instanceof GoogleInteractionsResponseError responseError) {
            return new ProviderRetry.ProviderFailure(
                responseError.getMessage(),
                responseError.status,
                responseError.headers,
                responseError);
        }
        return null;
    }

    /** 捕获每次尝试的终态 status/headers（PiHttpClient 在抛错前回调观察者）。 */
    private static final class StatusCapture implements SseResponseObserver {
        final AtomicReference<Integer> status = new AtomicReference<>();
        final AtomicReference<Map<String, List<String>>> headers = new AtomicReference<>();

        @Override
        public void onResponse(int status, java.net.http.HttpHeaders headers) {
            this.status.set(status);
            this.headers.set(headers.map());
        }
    }

    /** 可重试的 Interactions 失败（分类器判定非终态）。 */
    private static final class GoogleInteractionsResponseError extends RuntimeException {
        final int status;
        final Map<String, List<String>> headers;

        GoogleInteractionsResponseError(int status, Map<String, List<String>> headers, String message) {
            super(message);
            this.status = status;
            this.headers = headers;
        }
    }
}
