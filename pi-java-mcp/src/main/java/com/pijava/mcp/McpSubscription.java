package com.pijava.mcp;

import java.util.concurrent.CompletableFuture;

import com.pijava.mcp.protocol.McpSubscriptionFilter;

/**
 * An open stateless {@code subscriptions/listen} stream (pi {@code McpSubscription}).
 */
public final class McpSubscription {

    private final McpSubscriptionFilter notifications;
    private final CompletableFuture<Void> closed;
    private final Runnable close;

    McpSubscription(McpSubscriptionFilter notifications,
                    CompletableFuture<Void> closed, Runnable close) {
        this.notifications = notifications;
        this.closed = closed;
        this.close = close;
    }

    /** Notification types the server agreed to send. */
    public McpSubscriptionFilter notifications() {
        return notifications;
    }

    /** Completes when the subscription ends; exceptionally if it failed before acknowledgement. */
    public CompletableFuture<Void> closed() {
        return closed;
    }

    /** Ask the server to end the subscription. */
    public void close() {
        close.run();
    }
}
