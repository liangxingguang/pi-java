package com.pijava.mcp;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

import org.jspecify.annotations.Nullable;

import com.pijava.mcp.protocol.McpSubscriptionFilter;
import com.pijava.mcp.protocol.jsonrpc.JsonRpcIds;

/**
 * Handlers and listener subscriptions of an {@link McpClient}
 * (client.ts:165-166,172-288).
 */
final class McpClientRegistrations {

    private final Map<String, RequestHandler> requestHandlers = new java.util.HashMap<>();
    private final Map<String, List<Consumer<Object>>> notificationListeners =
            new java.util.HashMap<>();
    private final List<Consumer<Throwable>> errorListeners = new CopyOnWriteArrayList<>();
    private final List<Runnable> closeListeners = new CopyOnWriteArrayList<>();
    private final Map<Long, Subscription> subscriptions = new ConcurrentHashMap<>();

    /** One open subscription (client.ts:617-634). */
    record Subscription(CompletableFuture<McpSubscriptionFilter> acknowledge, Runnable end) {
    }

    /** Register (replace) a handler for a server request (client.ts:262-267). */
    Runnable setRequestHandler(String method, RequestHandler handler) {
        synchronized (this) {
            requestHandlers.put(method, handler);
        }
        return () -> {
            synchronized (this) {
                if (requestHandlers.get(method) == handler) {
                    requestHandlers.remove(method);
                }
            }
        };
    }

    /** Look up a handler, or {@code null}. */
    @Nullable RequestHandler requestHandler(String method) {
        synchronized (this) {
            return requestHandlers.get(method);
        }
    }

    /** Subscribe to a notification (client.ts:269-277). */
    Runnable onNotification(String method, Consumer<Object> listener) {
        synchronized (this) {
            notificationListeners.computeIfAbsent(method, key -> new CopyOnWriteArrayList<>())
                    .add(listener);
        }
        return () -> {
            synchronized (this) {
                var list = notificationListeners.get(method);
                if (list != null) {
                    list.remove(listener);
                    if (list.isEmpty()) {
                        notificationListeners.remove(method);
                    }
                }
            }
        };
    }

    /** Snapshot of the listeners of one method. */
    List<Consumer<Object>> notificationListenerSnapshot(String method) {
        synchronized (this) {
            var list = notificationListeners.get(method);
            return list == null ? List.of() : List.copyOf(list);
        }
    }

    /** Subscribe to client errors (client.ts:279-282). */
    Runnable onError(Consumer<Throwable> listener) {
        errorListeners.add(listener);
        return () -> errorListeners.remove(listener);
    }

    /** Report one error to every error listener. */
    void reportError(Throwable error) {
        for (var listener : errorListeners) {
            listener.accept(error);
        }
    }

    /** Subscribe once to close (client.ts:284-288). */
    Runnable onClose(Runnable listener) {
        closeListeners.add(listener);
        return () -> closeListeners.remove(listener);
    }

    /** Notify every close listener. */
    void reportClose() {
        for (var listener : closeListeners) {
            listener.run();
        }
    }

    /** Track a subscription by its request id. */
    void addSubscription(long id, CompletableFuture<McpSubscriptionFilter> acknowledge,
                         Runnable end) {
        subscriptions.put(id, new Subscription(acknowledge, end));
    }

    /** Forget a subscription once its stream closes. */
    void removeSubscription(long id) {
        subscriptions.remove(id);
    }

    /** Acknowledge a subscription using the id in {@code params._meta}. */
    void acknowledgeSubscription(Object rawId, McpSubscriptionFilter filter) {
        var subscription = find(rawId);
        if (subscription != null && !subscription.acknowledge().isDone()) {
            subscription.acknowledge().complete(filter);
        }
    }

    /** End a subscription cancelled by the server. */
    void endSubscription(Object rawId) {
        var subscription = find(rawId);
        if (subscription != null) {
            subscription.end().run();
        }
    }

    private @Nullable Subscription find(Object rawId) {
        var normalized = JsonRpcIds.normalizeOwnRequestId(rawId);
        return normalized instanceof Number number
                ? subscriptions.get(number.longValue()) : null;
    }
}
