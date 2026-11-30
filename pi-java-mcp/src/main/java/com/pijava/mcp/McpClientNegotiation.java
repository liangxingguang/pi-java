package com.pijava.mcp;

import com.pijava.mcp.protocol.InitializeParams;
import com.pijava.mcp.protocol.InitializeResult;
import com.pijava.mcp.protocol.McpProtocolMode;
import com.pijava.mcp.protocol.McpVersion;
import com.pijava.mcp.protocol.jsonrpc.McpError;
import com.pijava.mcp.protocol.jsonrpc.McpTimeoutError;
import com.pijava.mcp.protocol.stateless.StatelessProtocol;
import com.pijava.mcp.transport.McpTransport;

/**
 * Session negotiation for {@link McpClient}: initialize first, or discover on
 * the stateless revision (pi {@code client.ts:202-248,371-439}).
 */
final class McpClientNegotiation {

    private McpClientNegotiation() {
    }

    static InitializeResult negotiate(McpClient client, McpTransport transport) {
        var connectTimeoutMs = client.options.connectTimeoutMs() > 0
                ? client.options.connectTimeoutMs() : client.options.requestTimeoutMs();
        InitializeResult result;
        if (client.options.protocol() == McpProtocolMode.STATELESS) {
            client.stateless = true;
            result = discover(client, connectTimeoutMs);
        } else {
            try {
                result = initialize(client, connectTimeoutMs);
            } catch (Throwable error) {
                if (!shouldDiscoverAfterRejection(error)) {
                    throw error;
                }
                client.stateless = true;
                result = discover(client, connectTimeoutMs);
            }
        }
        client.initialize = result;
        transport.setProtocolVersion(result.protocolVersion());
        if (!client.stateless) {
            client.await(client.notifyInternal("notifications/initialized", null, true));
        }
        client.markConnected();
        return result;
    }

    private static InitializeResult initialize(McpClient client, long connectTimeoutMs) {
        var requested = client.options.protocolVersion() == null
                ? McpVersion.LATEST : client.options.protocolVersion();
        var params = new InitializeParams(requested,
                client.clientCapabilities, client.clientInfo);
        var raw = client.await(client.requestInternal("initialize", params,
                new McpRequestOptions(null, connectTimeoutMs, null), true));
        var result = McpClientValidators.validateInitializeResult(raw);
        if (!McpVersion.SUPPORTED.contains(result.protocolVersion())) {
            throw new IllegalStateException(
                    "MCP server selected unsupported protocol version " + result.protocolVersion());
        }
        return result;
    }

    private static InitializeResult discover(McpClient client, long connectTimeoutMs) {
        var raw = client.await(client.requestInternal("server/discover", null,
                new McpRequestOptions(null, connectTimeoutMs, null), true));
        return StatelessProtocol.validateDiscoverResult(raw);
    }

    private static boolean shouldDiscoverAfterRejection(Throwable error) {
        return error instanceof McpError && !(error instanceof McpTimeoutError);
    }
}
