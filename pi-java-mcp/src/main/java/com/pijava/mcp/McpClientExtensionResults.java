package com.pijava.mcp;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import org.jspecify.annotations.Nullable;

import com.pijava.ai.AbortSignal;
import com.pijava.mcp.protocol.jsonrpc.JsonRpcErrorCode;
import com.pijava.mcp.protocol.jsonrpc.McpError;

/**
 * Stateless multi-round result dispatch (pi {@code client.ts:682-740}).
 */
final class McpClientExtensionResults {

    private static final int MAX_INPUT_ROUNDS = 16;

    private McpClientExtensionResults() {
    }

    static CompletableFuture<Object> request(
            McpClient client, String method, @Nullable Object params, McpRequestOptions options) {
        if (!client.stateless) {
            return client.requestInternal(method, params, options, false);
        }
        return round(client, method, params, Map.of(), options, 0);
    }

    private static CompletableFuture<Object> round(
            McpClient client, String method, @Nullable Object params,
            Map<String, Object> input, McpRequestOptions options, int attempt) {
        return client.requestInternal(method, withInput(params, input), options, false)
                .thenCompose(raw -> {
                    if (!(raw instanceof Map<?, ?> result)) {
                        return CompletableFuture.completedFuture(raw);
                    }
                    var type = result.get("resultType");
                    if (type == null || "complete".equals(type) || "input_required".equals(type)) {
                        return CompletableFuture.completedFuture(raw);
                    }
                    var resultType = type instanceof String text ? text : String.valueOf(type);
                    var handler = options.onExtensionResult();
                    if (handler == null) {
                        return CompletableFuture.failedFuture(new McpError(
                                JsonRpcErrorCode.INVALID_REQUEST,
                                "Unsupported MCP " + method + " result type: " + resultType));
                    }
                    if (attempt + 1 >= MAX_INPUT_ROUNDS) {
                        return CompletableFuture.failedFuture(new IllegalStateException(
                                "MCP " + method + " still asks for input after "
                                        + MAX_INPUT_ROUNDS + " rounds"));
                    }
                    try {
                        var signal = options.signal() == null
                                ? AbortSignal.create() : options.signal();
                        var requestState = handler.onExtensionResult(cast(result), signal);
                        return round(client, method, params,
                                Map.of("requestState", requestState), options, attempt + 1);
                    } catch (Throwable error) {
                        return CompletableFuture.failedFuture(error);
                    }
                });
    }

    private static Object withInput(@Nullable Object params, Map<String, Object> input) {
        if (input.isEmpty()) {
            return params;
        }
        var merged = new LinkedHashMap<String, Object>();
        if (params instanceof Map<?, ?> original) {
            for (var entry : original.entrySet()) {
                if (entry.getKey() instanceof String key) {
                    merged.put(key, entry.getValue());
                }
            }
        }
        merged.putAll(input);
        return merged;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> cast(Map<?, ?> value) {
        return (Map<String, Object>) value;
    }
}
