package com.pijava.mcp.protocol;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.jspecify.annotations.Nullable;

/**
 * Notification types a stateless {@code subscriptions/listen} stream agrees to
 * (pi {@code protocol/types.ts} / {@code protocol/stateless.ts:110-130}).
 *
 * @param toolsListChanged     tool-list notifications
 * @param promptsListChanged   prompt-list notifications
 * @param resourcesListChanged resource-list notifications
 * @param resourceSubscriptions concrete resource URIs subscribed to
 */
public record McpSubscriptionFilter(
        @Nullable Boolean toolsListChanged,
        @Nullable Boolean promptsListChanged,
        @Nullable Boolean resourcesListChanged,
        @Nullable List<String> resourceSubscriptions) {

    /** Subscription id carried by a notification's {@code _meta}. */
    public static @Nullable Object subscriptionIdOf(@Nullable Object params) {
        if (params instanceof Map<?, ?> map && map.get("_meta") instanceof Map<?, ?> meta) {
            return meta.get("io.modelcontextprotocol/subscriptionId");
        }
        return null;
    }

    /** Read the acknowledged filter, keeping only well-typed fields. */
    public static McpSubscriptionFilter fromWire(@Nullable Object raw) {
        if (!(raw instanceof Map<?, ?> envelope)
                || !(envelope.get("notifications") instanceof Map<?, ?> value)) {
            return new McpSubscriptionFilter(null, null, null, null);
        }
        var uris = new ArrayList<String>();
        boolean validUris = true;
        if (value.get("resourceSubscriptions") instanceof List<?> list) {
            for (var uri : list) {
                if (uri instanceof String text) {
                    uris.add(text);
                } else {
                    validUris = false;
                    break;
                }
            }
        }
        return new McpSubscriptionFilter(
                booleanField(value.get("toolsListChanged")).orElse(null),
                booleanField(value.get("promptsListChanged")).orElse(null),
                booleanField(value.get("resourcesListChanged")).orElse(null),
                validUris && !uris.isEmpty() ? List.copyOf(uris) : null);
    }

    private static Optional<Boolean> booleanField(@Nullable Object value) {
        return value instanceof Boolean flag ? Optional.of(flag) : Optional.empty();
    }
}
