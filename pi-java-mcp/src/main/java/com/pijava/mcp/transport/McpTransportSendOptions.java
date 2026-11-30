package com.pijava.mcp.transport;

import java.util.Map;

import org.jspecify.annotations.Nullable;

import com.pijava.ai.AbortSignal;

/**
 * Options of one send ({@code transport.ts:9-18}).
 *
 * @param signal aborted once the sender no longer waits for a reply (the
 *               request was cancelled, timed out, answered, or the client
 *               closed). A transport must not dispatch the message after that,
 *               for example when retrying after an authorization refresh. It
 *               does not undo a message already dispatched.
 * @param headers headers a stateless HTTP transport mirrors into the request
 */
public record McpTransportSendOptions(
        @Nullable AbortSignal signal, @Nullable Map<String, String> headers) {

    /** Options without extra headers. */
    public McpTransportSendOptions(@Nullable AbortSignal signal) {
        this(signal, null);
    }
}
