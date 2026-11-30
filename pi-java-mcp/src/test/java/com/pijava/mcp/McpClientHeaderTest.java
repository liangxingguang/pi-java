package com.pijava.mcp;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

import com.pijava.mcp.protocol.McpProtocolMode;
import com.pijava.mcp.protocol.McpTool;
import com.pijava.mcp.protocol.McpVersion;
import com.pijava.mcp.protocol.jsonrpc.McpError;

class McpClientHeaderTest {

    private static McpClientOptions options() {
        return new McpClientOptions("test", "1.0.0", null, null, null,
                0, null, McpProtocolMode.STATELESS, 0);
    }

    private static Map<String, Object> discoverResult() {
        return Map.of("supportedVersions", List.of(McpVersion.STATELESS),
                "capabilities", Map.of("tools", Map.of("listChanged", true)));
    }

    private static Map<String, Object> tool(String name, Map<String, Object> schema) {
        return Map.of("name", name, "inputSchema", schema);
    }

    private static Map<String, Object> headerSchema(String header) {
        return Map.of("properties", Map.of(
                "id", Map.of("type", "string", "x-mcp-header", header)));
    }

    @Test
    void invalidHeaderAnnotationsExcludeToolsOnHeaderSendingTransports() throws Exception {
        var server = new RecordingTransport(true);
        server.setHandler("server/discover", params -> discoverResult());
        server.setHandler("tools/list", params -> Map.of("tools", List.of(
                tool("good", headerSchema("Id")),
                tool("bad", Map.of("x-mcp-header", "X")))));
        var errors = new CopyOnWriteArrayList<Throwable>();
        var client = new McpClient(options());
        client.onError(errors::add);

        client.connect(server);
        var tools = client.listTools(McpRequestOptions.none()).join();

        assertThat(tools).extracting(McpTool::name).containsExactly("good");
        assertThat(errors).anySatisfy(error -> assertThat(error)
                .hasMessageContaining("Excluded MCP tool \"bad\": x-mcp-header on the schema root"));
        client.close();
    }

    @Test
    void headerMismatchRelistsToolsAndSendsTheCallOnceAgain() throws Exception {
        var server = new RecordingTransport(true);
        server.setHandler("server/discover", params -> discoverResult());
        server.setHandler("tools/list", params -> Map.of("tools", List.of(
                tool("echo", headerSchema("Id")))));
        var calls = new AtomicInteger();
        server.setHandler("tools/call", params -> {
            if (calls.incrementAndGet() == 1) {
                throw new McpError(-32020, "header mismatch", null);
            }
            return Map.of("content", List.of(Map.of("type", "text", "text", "ok")));
        });
        var client = new McpClient(options());
        client.connect(server);
        client.listTools(McpRequestOptions.none()).join();

        var result = client.callTool("echo", Map.of("id", "7"), McpRequestOptions.none()).join();

        assertThat(result).isNotNull();
        assertThat(calls).hasValue(2);
        assertThat(server.messages().stream()
                .filter(message -> "tools/list".equals(message.get("method")))).hasSize(2);
        var callHeaders = new ArrayList<Map<String, String>>();
        var messages = server.messages();
        var sendOptions = server.sendOptions();
        for (var i = 0; i < messages.size(); i++) {
            if ("tools/call".equals(messages.get(i).get("method"))) {
                callHeaders.add(sendOptions.get(i).headers());
            }
        }
        assertThat(callHeaders).hasSize(2)
                .allSatisfy(headers -> assertThat(headers).containsEntry("Mcp-Param-Id", "7"));
        client.close();
    }
}
