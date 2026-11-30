package com.pijava.mcp;

import java.util.Map;

import com.pijava.ai.AbortSignal;

/**
 * Answers an MCP extension result with the {@code requestState} to resend
 * (pi {@code McpExtensionResultHandler}, {@code client.ts:95-100}).
 */
@FunctionalInterface
public interface ExtensionResultHandler {

    /** Return the next {@code requestState}; throwing fails the request without resending. */
    String onExtensionResult(Map<String, Object> result, AbortSignal signal);
}
