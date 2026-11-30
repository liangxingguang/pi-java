package com.pijava.mcp.protocol.jsonrpc;

/**
 * Own-request-id normalization (pi {@code packages/mcp/src/protocol/jsonrpc.ts:7-9}).
 *
 * <p>Only canonical decimal strings map to numbers; every other value is
 * returned unchanged. This is used for matching responses and progress tokens
 * to requests this client created, never for rewriting the wire value.</p>
 */
public final class JsonRpcIds {

    private static final String CANONICAL_DECIMAL = "^(0|[1-9]\\d*)$";

    private JsonRpcIds() {
    }

    /** Normalize a canonical decimal string to {@link Long}; leave all else as-is. */
    public static Object normalizeOwnRequestId(Object raw) {
        return raw instanceof String text && text.matches(CANONICAL_DECIMAL)
                ? Long.valueOf(text)
                : raw;
    }
}
