package com.pijava.mcp;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

import com.pijava.mcp.protocol.McpSubscriptionFilter;
import com.pijava.mcp.protocol.jsonrpc.McpConnectionClosedError;

/**
 * Stateless {@code subscriptions/listen} lifecycle (pi {@code client.ts:616-666}).
 */
final class McpClientSubscriptions {

    private McpClientSubscriptions() {
    }

    static CompletableFuture<McpSubscription> listen(
            McpClient client, McpSubscriptionFilter filter, McpRequestOptions options) {
        if (!client.stateless) {
            throw new IllegalStateException(
                    "subscriptions/listen needs a server on the stateless revision");
        }
        var controller = com.pijava.ai.AbortSignal.create();
        Runnable[] unhook = {null};
        if (options.signal() != null) {
            unhook[0] = options.signal().onAbort(controller::abort);
        }
        var acknowledged = new CompletableFuture<McpSubscriptionFilter>();
        var ended = new AtomicBoolean();
        var subscriptionId = new AtomicLong(-1);
        Runnable end = () -> {
            if (!ended.compareAndSet(false, true)) {
                return;
            }
            var id = subscriptionId.get();
            if (id >= 0) {
                var entry = client.pendingEntry(id);
                if (entry != null) {
                    client.removePendingEntry(id, entry);
                    entry.future().completeExceptionally(
                            new McpConnectionClosedError("MCP subscription ended"));
                }
            }
        };
        CompletableFuture<Object> request;
        try {
            request = client.requestInternal("subscriptions/listen",
                    Map.of("notifications", filter),
                    new McpRequestOptions(controller, Long.MAX_VALUE, null, null, id -> {
                        subscriptionId.set(id);
                        client.registrations().addSubscription(id, acknowledged, end);
                    }), false);
        } catch (Throwable error) {
            if (unhook[0] != null) {
                unhook[0].run();
            }
            throw error;
        }
        CompletableFuture<Void> closed = request.handle((result, error) -> {
            if (ended.get() || controller.isAborted()) {
                return (Void) null;
            }
            throw new CompletionException(unwrap(error));
        }).whenComplete((ignored, error) -> {
            if (subscriptionId.get() >= 0) {
                client.registrations().removeSubscription(subscriptionId.get());
            }
            if (unhook[0] != null) {
                unhook[0].run();
            }
        });
        var endedEarly = new CompletableFuture<McpSubscriptionFilter>();
        closed.whenComplete((ignored, error) -> {
            if (acknowledged.isDone()) {
                return;
            }
            if (error == null) {
                endedEarly.completeExceptionally(
                        new IllegalStateException("MCP subscription ended before the server acknowledged it"));
            } else {
                endedEarly.completeExceptionally(unwrap(error));
            }
        });
        var first = new CompletableFuture<McpSubscriptionFilter>();
        acknowledged.whenComplete((value, error) -> {
            if (error == null) {
                first.complete(value);
            } else {
                first.completeExceptionally(error);
            }
        });
        endedEarly.whenComplete((value, error) -> {
            if (error != null) {
                first.completeExceptionally(error);
            }
        });
        return first.thenApply(value ->
                new McpSubscription(value, closed, controller::abort));
    }

    private static Throwable unwrap(Throwable error) {
        Throwable cause = error;
        while (cause instanceof CompletionException && cause.getCause() != null) {
            cause = cause.getCause();
        }
        return cause;
    }
}
