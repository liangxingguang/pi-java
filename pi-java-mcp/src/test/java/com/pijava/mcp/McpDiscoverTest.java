package com.pijava.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;

import org.junit.jupiter.api.Test;

import com.pijava.mcp.protocol.McpProtocolMode;
import com.pijava.mcp.protocol.McpVersion;
import com.pijava.mcp.protocol.jsonrpc.McpError;

/** B303 #97：stateless {@code server/discover} 协商与 {@code _meta} 注入。 */
class McpDiscoverTest {

    private static McpClientOptions options(McpProtocolMode mode, long requestTimeoutMs) {
        return new McpClientOptions("test-client", "1.0.0", null, null, null,
                requestTimeoutMs, null, mode, 0);
    }

    private static Map<String, Object> discoverResult(String version) {
        return Map.of(
                "supportedVersions", List.of(version),
                "capabilities", Map.of("tools", Map.of("listChanged", true)));
    }

    private static Map<String, Object> request(RecordingTransport server, String method) {
        return server.messages().stream()
                .filter(message -> method.equals(message.get("method")))
                .findFirst()
                .orElseThrow(() -> new AssertionError("no " + method + " request"));
    }

    @Test
    void statelessModeSkipsInitializeAndSendsDiscoverMeta() throws Exception {
        var server = RecordingTransport.create();
        server.setHandler("initialize", params -> {
            throw new AssertionError("stateless mode must not initialize");
        });
        server.setHandler("server/discover", params -> discoverResult(McpVersion.STATELESS));
        var client = new McpClient(options(McpProtocolMode.STATELESS, 0));

        var result = client.connect(server);

        assertThat(result.protocolVersion()).isEqualTo(McpVersion.STATELESS);
        var discover = request(server, "server/discover");
        var meta = McpClientWires.asObjectMap(
                McpClientWires.asObjectMap(discover.get("params")).get("_meta"));
        assertThat(meta).containsKeys(
                "io.modelcontextprotocol/protocolVersion",
                "io.modelcontextprotocol/clientInfo",
                "io.modelcontextprotocol/clientCapabilities",
                "io.modelcontextprotocol/logLevel");
        assertThat(server.messages()).noneMatch(message -> "initialize".equals(message.get("method")));
        client.close();
    }

    @Test
    void initializeRejectionFallsBackToDiscover() throws Exception {
        var server = RecordingTransport.create();
        server.setHandler("initialize", params -> {
            throw new McpError(-32601, "Method not found", null);
        });
        server.setHandler("server/discover", params -> discoverResult(McpVersion.STATELESS));
        var client = new McpClient(options(McpProtocolMode.AUTO, 0));

        var result = client.connect(server);

        assertThat(result.protocolVersion()).isEqualTo(McpVersion.STATELESS);
        assertThat(request(server, "server/discover")).isNotNull();
        client.close();
    }

    @Test
    void initializeTimeoutDoesNotFallBackToDiscover() throws Exception {
        var server = RecordingTransport.create();
        var release = new CountDownLatch(1);
        server.setHandler("initialize", params -> {
            TestAwait.await(release);
            return RecordingTransport.defaultInitialize();
        });
        var discovered = new CountDownLatch(1);
        server.setHandler("server/discover", params -> {
            discovered.countDown();
            return discoverResult(McpVersion.STATELESS);
        });
        var client = new McpClient(options(McpProtocolMode.AUTO, 100));

        assertThatThrownBy(() -> client.connect(server))
            .isInstanceOf(com.pijava.mcp.protocol.jsonrpc.McpTimeoutError.class);
        release.countDown();
        assertThat(discovered.getCount()).isEqualTo(1);
        client.close();
    }

    @Test
    void unsupportedVersionsUsePiMessage() throws Exception {
        var server = RecordingTransport.create();
        server.setHandler("initialize", params -> {
            throw new McpError(-32601, "Method not found", null);
        });
        server.setHandler("server/discover", params -> discoverResult("2025-11-25"));
        var client = new McpClient(options(McpProtocolMode.AUTO, 0));

        assertThatThrownBy(() -> client.connect(server))
            .hasMessageContaining("MCP server supports none of this client's protocol versions:"
                + " 2025-11-25");
        client.close();
    }
}
