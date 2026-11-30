package com.pijava.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

import com.pijava.mcp.protocol.ClientCapabilities;
import com.pijava.mcp.protocol.McpProtocolMode;
import com.pijava.mcp.protocol.McpVersion;
import com.pijava.mcp.protocol.ServerCapabilities;

class McpExtensionResultTest {

    private static McpClientOptions options() {
        return new McpClientOptions("test", "1.0.0", null, null, null,
                0, null, McpProtocolMode.STATELESS, 0);
    }

    private static McpClient connected(RecordingTransport server) throws Exception {
        server.setHandler("server/discover", params -> Map.of(
                "supportedVersions", List.of(McpVersion.STATELESS),
                "capabilities", Map.of("tools", Map.of("listChanged", true))));
        var client = new McpClient(options());
        client.connect(server);
        return client;
    }

    private static Object parameter(Map<String, Object> message, String key) {
        return McpClientWires.asObjectMap(message.get("params")).get(key);
    }

    @Test
    void unsupportedResultTypeWithoutHandlerHasThePiMessage() throws Exception {
        var server = new RecordingTransport();
        server.setHandler("echo", params -> Map.of("resultType", "upload_required"));
        var client = connected(server);

        assertThatThrownBy(() -> client.request(
                "echo", Map.of("name", "x"), McpRequestOptions.none()).join())
                .isInstanceOf(CompletionException.class)
                .hasMessageContaining("Unsupported MCP echo result type: upload_required");
        client.close();
    }

    @Test
    void handlerReturnsRequestStateAndTheRequestIsSentAgainWithANewId() throws Exception {
        var server = new RecordingTransport();
        var calls = new AtomicInteger();
        server.setHandler("echo", params -> calls.incrementAndGet() == 1
                ? Map.of("resultType", "upload_required", "uploadUrl", "https://upload")
                : Map.of("ok", true));
        var client = connected(server);
        var headers = Map.of("Mcp-Param-Id", "7");
        var handled = new AtomicInteger();
        var options = new McpRequestOptions(null, 0, null, headers, null, (result, signal) -> {
            assertThat(result).containsEntry("uploadUrl", "https://upload");
            return "state-" + handled.incrementAndGet();
        });

        var result = client.request("echo", Map.of("name", "x"), options).join();

        assertThat(result).isEqualTo(Map.of("ok", true));
        assertThat(calls).hasValue(2);
        var messages = server.messages().stream()
                .filter(message -> "echo".equals(message.get("method"))).toList();
        assertThat(messages).hasSize(2);
        assertThat(messages.get(0).get("id")).isNotEqualTo(messages.get(1).get("id"));
        assertThat(parameter(messages.get(0), "name")).isEqualTo("x");
        assertThat(parameter(messages.get(1), "name")).isEqualTo("x");
        assertThat(parameter(messages.get(1), "requestState")).isEqualTo("state-1");
        var sendOptions = server.sendOptions();
        for (var i = 0; i < server.messages().size(); i++) {
            if ("echo".equals(server.messages().get(i).get("method"))) {
                assertThat(sendOptions.get(i).headers()).isEqualTo(headers);
            }
        }
        client.close();
    }

    @Test
    void extensionRoundsAreBoundedAtSixteen() throws Exception {
        var server = new RecordingTransport();
        var calls = new AtomicInteger();
        server.setHandler("echo", params -> Map.of("resultType", "upload_required"));
        var client = connected(server);
        var options = new McpRequestOptions(null, 0, null, null, null,
                (result, signal) -> "state-" + calls.get());

        assertThatThrownBy(() -> client.request("echo", Map.of(), options).join())
                .isInstanceOf(CompletionException.class)
                .hasMessageContaining("MCP echo still asks for input after 16 rounds");
        var echoCalls = server.messages().stream()
                .filter(message -> "echo".equals(message.get("method"))).count();
        assertThat(echoCalls).isEqualTo(16);
        client.close();
    }

    @Test
    void capabilitiesCarryExtensions() throws Exception {
        Map<String, Map<String, Object>> extensions =
                Map.of("upload", Map.of("kind", "s3"));
        var client = new ClientCapabilities(null, null, null, null, extensions);
        var server = new ServerCapabilities(null, null, null, null, null, null, extensions);

        assertThat(McpJson.mapper().writeValueAsString(client)).contains("\"upload\"");
        assertThat(McpJson.mapper().writeValueAsString(server)).contains("\"upload\"");
    }
}
