package com.pijava.ai.http;

import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

import com.openai.core.http.Headers;
import com.openai.errors.OpenAIException;
import com.openai.errors.OpenAIIoException;
import com.openai.errors.OpenAIServiceException;

import com.anthropic.errors.AnthropicException;
import com.anthropic.errors.AnthropicIoException;
import com.anthropic.errors.AnthropicServiceException;
import com.google.genai.errors.ApiException;
import com.google.genai.errors.GenAiIOException;

import com.pijava.ai.api.ApiOptions;

/**
 * Java 移植 pi {@code packages/ai/src/utils/provider-retry.ts}：SDK 以
 * {@code maxRetries: 0} 调用时，由本类独占 provider/SDK 传输层重试。
 *
 * <p>判据镜像钉版 OpenAI/Anthropic SDK 的内置重试（{@code x-should-retry}
 * 短路、408/409/429/5xx、Retry-After 头）；服务器要求的延迟超过
 * {@code maxRetryDelayMs} 立即硬失败（默认 60 秒，设 0 关闭）。
 *
 * <p>与 pi 的唯一偏差（R5）：退避睡眠不支持 AbortSignal 中断——车道层没有
 * 信号可传，协作式中止由宿主层承担。
 */
public final class ProviderRetry {

    /** pi provider-retry.ts:1 的默认 cap。 */
    public static final long DEFAULT_MAX_RETRY_DELAY_MS = 60_000L;

    private ProviderRetry() {}

    /**
     * pi {@code ProviderRetryOptions}（去掉 signal，R5）。
     *
     * @param maxRetries      null ≙ pi 的 undefined ⇒ 0
     * @param maxRetryDelayMs null ≙ 60000；0 ⇒ 关闭 cap
     */
    public record Options(Integer maxRetries, Long maxRetryDelayMs) {

        public Options(int maxRetries) {
            this(maxRetries, DEFAULT_MAX_RETRY_DELAY_MS);
        }
    }

    /** 携带 status + 可选 headers 的错误形状（pi {@code ProviderError}）。 */
    public record ProviderFailure(
            String message,
            Integer status,
            Map<String, List<String>> headers,
            Throwable cause) {}

    /** pi {@code onErrorResponse} 的形状：每次带 status 的失败尝试各上报一次。 */
    public record FailedResponse(int status, Map<String, String> headers) {}

    /** 服务器要求的重试延迟超过 cap（pi 抛普通 Error，此处给专属类型便于上层识别）。 */
    public static final class RetryDelayTooLongException extends RuntimeException {
        public RetryDelayTooLongException(String message) {
            super(message);
        }
    }

    /**
     * OpenAI 族 SDK 异常投影（completions/responses/azure/openrouter-images/
     * embedding 共用）。非 {@link OpenAIException} 或无 status 的构造形态返回
     * null ≙ pi {@code isProviderError} 为 false。
     */
    public static ProviderFailure ofOpenAi(Throwable throwable) {
        if (!(throwable instanceof OpenAIException exception)) {
            return null;
        }
        if (exception instanceof OpenAIServiceException service) {
            return new ProviderFailure(
                    exception.getMessage(), service.statusCode(), toHeaderMap(service.headers()), exception);
        }
        if (exception instanceof OpenAIIoException) {
            // pi：IO 错误 status undefined ⇒ 可重试。
            return new ProviderFailure(exception.getMessage(), null, null, exception);
        }
        return null;
    }

    /** SDK {@link Headers} 聚成大小写不敏感的多值 Map（pi {@code Headers} 语义）。 */
    public static Map<String, List<String>> toHeaderMap(Headers headers) {
        var map = new java.util.TreeMap<String, List<String>>(String.CASE_INSENSITIVE_ORDER);
        for (String name : headers.names()) {
            map.put(name, List.copyOf(headers.values(name)));
        }
        return map;
    }

    /**
     * Anthropic SDK 异常投影（与 {@link #ofOpenAi} 同形，两个 SDK 无公共接口）。
     */
    public static ProviderFailure ofAnthropic(Throwable throwable) {
        if (!(throwable instanceof AnthropicException exception)) {
            return null;
        }
        if (exception instanceof AnthropicServiceException service) {
            return new ProviderFailure(
                    exception.getMessage(), service.statusCode(),
                    toAnthropicHeaderMap(service.headers()), exception);
        }
        if (exception instanceof AnthropicIoException) {
            return new ProviderFailure(exception.getMessage(), null, null, exception);
        }
        return null;
    }

    /** Anthropic {@link com.anthropic.core.http.Headers} 聚成大小写不敏感多值 Map。 */
    public static Map<String, List<String>> toAnthropicHeaderMap(com.anthropic.core.http.Headers headers) {
        var map = new java.util.TreeMap<String, List<String>>(String.CASE_INSENSITIVE_ORDER);
        for (String name : headers.names()) {
            map.put(name, List.copyOf(headers.values(name)));
        }
        return map;
    }

    /**
     * Google {@code google-genai} SDK 异常投影。ApiException 无 headers
     * （pi google-shared.ts 补 headers = undefined）⇒ 服务器 Retry-After 不可读，
     * 重试只走指数退避。
     */
    public static ProviderFailure ofGoogle(Throwable throwable) {
        if (throwable instanceof ApiException api) {
            return new ProviderFailure(api.message(), api.code(), null, api);
        }
        if (throwable instanceof GenAiIOException io) {
            return new ProviderFailure(io.getMessage(), null, null, io);
        }
        return null;
    }

    /**
     * 从 {@link ApiOptions} 读重试选项：{@code maxRetries} 直取（null ⇒ 0），
     * {@code maxRetryDelayMs} 经 {@code extra} 过桥（缺席 ⇒ 60000）。
     */
    public static Options optionsOf(ApiOptions options) {
        long capMs = options.extra() != null
                && options.extra().get("maxRetryDelayMs") instanceof Number number
                ? number.longValue() : DEFAULT_MAX_RETRY_DELAY_MS;
        return new Options(options.maxRetries(), capMs);
    }

    /** 退避睡眠出口（生产用 {@link Thread#sleep}，测试注入记录式实现）。 */
    @FunctionalInterface
    interface Sleeper {
        void sleep(long ms) throws InterruptedException;
    }

    public static <T> T retry(
            Supplier<T> request,
            Function<? super Throwable, ? extends ProviderFailure> adapt,
            Options options) {
        return retry(request, adapt, options, Thread::sleep, null);
    }

    /**
     * pi {@code retryProviderRequest} 循环（:105-125）。每次重试都是一次全新
     * SDK 请求，{@code X-Stainless-Retry-Count} 恒为 0。
     */
    static <T> T retry(
            Supplier<T> request,
            Function<? super Throwable, ? extends ProviderFailure> adapt,
            Options options,
            Sleeper sleeper) {
        return retry(request, adapt, options, sleeper, null);
    }

    /**
     * 带失败响应上报的入口（pi {@code onErrorResponse} → {@code onResponse}）。
     * 单独命名以避开与 {@link Sleeper} 四参重载的 lambda 歧义。
     * 上报发生在重试判定与 {@code retriesRemaining} 检查之前，故末次失败也可见。
     */
    public static <T> T retryWithFailedResponse(
            Supplier<T> request,
            Function<? super Throwable, ? extends ProviderFailure> adapt,
            Options options,
            Consumer<FailedResponse> onFailedAttempt) {
        return retry(request, adapt, options, Thread::sleep, onFailedAttempt);
    }

    static <T> T retry(
            Supplier<T> request,
            Function<? super Throwable, ? extends ProviderFailure> adapt,
            Options options,
            Sleeper sleeper,
            Consumer<FailedResponse> onFailedAttempt) {
        int maxRetries = options.maxRetries() == null ? 0 : options.maxRetries();
        int retriesRemaining = maxRetries;

        for (;;) {
            try {
                return request.get();
            } catch (RuntimeException error) {
                ProviderFailure failure = adapt.apply(error);
                if (failure != null && failure.status() != null && onFailedAttempt != null) {
                    var headers = failure.headers() == null
                            ? Map.<String, String>of()
                            : com.pijava.ai.api.ProviderHooks.flattenHeaders(failure.headers());
                    onFailedAttempt.accept(new FailedResponse(failure.status(), headers));
                }
                if (retriesRemaining <= 0 || failure == null || !isRetryable(failure)) {
                    throw error;
                }

                int retryIndex = maxRetries - retriesRemaining;
                retriesRemaining--;
                long delayMs = retryDelayMs(
                        failure, retryIndex, options.maxRetryDelayMs());
                try {
                    sleeper.sleep(delayMs);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new RuntimeException("Provider retry wait interrupted", e);
                }
            }
        }
    }

    /** pi {@code isRetryableProviderError}（:23-35）。 */
    static boolean isRetryable(ProviderFailure error) {
        String shouldRetry = firstHeader(error.headers(), "x-should-retry");
        if ("true".equals(shouldRetry)) {
            return true;
        }
        if ("false".equals(shouldRetry)) {
            return false;
        }

        if (error.status() == null) {
            return true;
        }
        int status = error.status();
        return status == 408 || status == 409 || status == 429 || status >= 500;
    }

    /** pi {@code getRetryDelayMs}（:51-67）。 */
    static long retryDelayMs(ProviderFailure error, int retryIndex, Long maxRetryDelayMs) {
        long capMs = maxRetryDelayMs == null ? DEFAULT_MAX_RETRY_DELAY_MS : maxRetryDelayMs;

        String retryAfterMs = firstHeader(error.headers(), "retry-after-ms");
        if (retryAfterMs != null) {
            try {
                return validateServerRetryDelayMs(
                        (long) Double.parseDouble(retryAfterMs), capMs, error.message());
            } catch (NumberFormatException ignored) {
                // pi Number.isNaN ⇒ 落到下一格里。
            }
        }

        String retryAfter = firstHeader(error.headers(), "retry-after");
        if (retryAfter != null) {
            long delayMs;
            try {
                delayMs = (long) (Double.parseDouble(retryAfter) * 1000);
            } catch (NumberFormatException e) {
                delayMs = Instant.now().until(
                        ZonedDateTime.parse(retryAfter, DateTimeFormatter.RFC_1123_DATE_TIME)
                                .toInstant(),
                        java.time.temporal.ChronoUnit.MILLIS);
            }
            return validateServerRetryDelayMs(delayMs, capMs, error.message());
        }

        double exponentialDelay = Math.min(0.5 * Math.pow(2, retryIndex), 8) * 1000;
        return (long) (exponentialDelay * (1 - Math.random() * 0.25));
    }

    /** pi {@code validateServerRetryDelayMs}（:37-49）。 */
    static long validateServerRetryDelayMs(long delayMs, long maxRetryDelayMs, String providerErrorMessage) {
        if (maxRetryDelayMs > 0 && delayMs > maxRetryDelayMs) {
            throw new RetryDelayTooLongException(String.format(
                    "Server requested %ds retry delay (max: %ds). %s",
                    (long) Math.ceil(delayMs / 1000.0),
                    (long) Math.ceil(maxRetryDelayMs / 1000.0),
                    providerErrorMessage));
        }
        return delayMs;
    }

    /**
     * HTTP 头名大小写不敏感取值（pi {@code Headers.get} 语义）；适配层产出的
     * Map 若本身大小写不敏感，此扫描同样安全。
     */
    private static String firstHeader(Map<String, List<String>> headers, String name) {
        if (headers == null) {
            return null;
        }
        for (Map.Entry<String, List<String>> entry : headers.entrySet()) {
            if (entry.getKey().equalsIgnoreCase(name)
                    && entry.getValue() != null && !entry.getValue().isEmpty()) {
                return entry.getValue().get(0);
            }
        }
        return null;
    }
}
