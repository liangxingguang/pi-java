package com.pijava.mcp;

import java.util.Map;
import java.util.function.Consumer;
import java.util.function.LongConsumer;

import org.jspecify.annotations.Nullable;

import com.pijava.ai.AbortSignal;
import com.pijava.mcp.protocol.ProgressNotification;

/**
 * Per-request options ({@code client.ts:54-58}).
 *
 * @param signal    cancellation signal
 * @param timeoutMs timeout in ms; {@code <=0} uses the client default
 * @param onProgress progress callback
 * @param headers    per-request headers for stateless HTTP transports
 * @param onRequestId notified once the outgoing request id is allocated
 * @param onExtensionResult answers an extension result type with {@code requestState}
 */
public record McpRequestOptions(
        @Nullable AbortSignal signal,
        long timeoutMs,
        @Nullable Consumer<ProgressNotification> onProgress,
        @Nullable Map<String, String> headers,
        @Nullable LongConsumer onRequestId,
        @Nullable ExtensionResultHandler onExtensionResult) {

    /** Options without per-request headers, id callback, or extension handler. */
    public McpRequestOptions(@Nullable AbortSignal signal, long timeoutMs,
                             @Nullable Consumer<ProgressNotification> onProgress) {
        this(signal, timeoutMs, onProgress, null, null, null);
    }

    /** Options without an id callback or extension handler. */
    public McpRequestOptions(@Nullable AbortSignal signal, long timeoutMs,
                             @Nullable Consumer<ProgressNotification> onProgress,
                             @Nullable Map<String, String> headers) {
        this(signal, timeoutMs, onProgress, headers, null, null);
    }

    /** Options without an extension handler. */
    public McpRequestOptions(@Nullable AbortSignal signal, long timeoutMs,
                             @Nullable Consumer<ProgressNotification> onProgress,
                             @Nullable Map<String, String> headers,
                             @Nullable LongConsumer onRequestId) {
        this(signal, timeoutMs, onProgress, headers, onRequestId, null);
    }

    /** Empty options. */
    public static McpRequestOptions none() {
        return new McpRequestOptions(null, 0, null, null, null, null);
    }
}
