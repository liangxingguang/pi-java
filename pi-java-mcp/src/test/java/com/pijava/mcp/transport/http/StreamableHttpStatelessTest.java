package com.pijava.mcp.transport.http;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.Test;

import com.pijava.mcp.protocol.McpVersion;

class StreamableHttpStatelessTest {

    private static Map<String, Object> request(long id, String method, Map<String, Object> params) {
        return Map.of("jsonrpc", "2.0", "id", id, "method", method, "params", params);
    }

    private static String header(Map<String, String> headers, String name) {
        for (var entry : headers.entrySet()) {
            if (entry.getKey().equalsIgnoreCase(name)) {
                return entry.getValue();
            }
        }
        return null;
    }

    @Test
    void statelessRequestSendsStandardHeadersAndNoSession() throws Exception {
        var server = ScriptedHttpServer.start(exchange -> ScriptedHttpServer.json(
                exchange, 200, "{\"jsonrpc\":\"2.0\",\"id\":1,\"result\":{}}", Map.of()));
        var transport = new StreamableHttpTransport(
                new StreamableHttpTransportOptions(server.url()));
        transport.setProtocolVersion(McpVersion.STATELESS);
        transport.start();

        transport.send(request(1, "tools/call",
                Map.of("name", "my tool", "arguments", Map.of("id", 7))));

        var sent = server.received().get(0).headers();
        assertThat(header(sent, "Mcp-Method")).isEqualTo("tools/call");
        assertThat(header(sent, "Mcp-Name")).isEqualTo("my tool");
        assertThat(header(sent, "Mcp-Session-Id")).isNull();
        transport.close();
        server.stop();
    }

    @Test
    void earlierRevisionSendsNoMcpMirroringHeaders() throws Exception {
        var server = ScriptedHttpServer.start(exchange -> ScriptedHttpServer.json(
                exchange, 200, "{\"jsonrpc\":\"2.0\",\"id\":1,\"result\":{}}", Map.of()));
        var transport = new StreamableHttpTransport(
                new StreamableHttpTransportOptions(server.url()));
        transport.setProtocolVersion(McpVersion.LATEST);
        transport.start();

        transport.send(request(1, "tools/call", Map.of("name", "my tool")));

        var sent = server.received().get(0).headers();
        assertThat(header(sent, "Mcp-Method")).isNull();
        assertThat(header(sent, "Mcp-Name")).isNull();
        transport.close();
        server.stop();
    }

    @Test
    void statelessFourHundredCarriesJsonRpcErrorToTheClient() throws Exception {
        var server = ScriptedHttpServer.start(exchange -> ScriptedHttpServer.json(
                exchange, 400,
                "{\"jsonrpc\":\"2.0\",\"error\":{\"code\":-32020,\"message\":\"header mismatch\"}}",
                Map.of()));
        var transport = new StreamableHttpTransport(
                new StreamableHttpTransportOptions(server.url()));
        var messages = new CopyOnWriteArrayList<Object>();
        transport.onMessage(messages::add);
        transport.setProtocolVersion(McpVersion.STATELESS);
        transport.start();

        transport.send(request(1, "tools/call", Map.of("name", "echo")));

        assertThat(messages).hasSize(1);
        @SuppressWarnings("unchecked")
        var response = (Map<String, Object>) messages.get(0);
        assertThat(response).containsEntry("jsonrpc", "2.0").containsEntry("id", 1L);
        assertThat(response.get("error")).isEqualTo(Map.of(
                "code", -32020, "message", "header mismatch"));
        transport.close();
        server.stop();
    }
}
