package com.pijava.mcp;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

import com.pijava.mcp.protocol.ProgressNotification;

/** B303 #14：响应 id 与 progressToken 的数字/规范十进制字符串等值匹配。 */
class McpClientIdMatchTest {

    private static McpClient connect(RecordingTransport server) throws Exception {
        var client = new McpClient(new McpClientOptions("test-client", "2.0.0"));
        client.connect(server);
        return client;
    }

    private static Object requestId(RecordingTransport server) {
        TestAwait.waitFor(() -> server.messages().size() >= 3, "request was sent");
        return server.messages().get(2).get("id");
    }

    @Test
    void stringIdResponseCompletesTheNumericPendingRequest() throws Exception {
        var server = RecordingTransport.create();
        var release = new CountDownLatch(1);
        server.setHandler("ping", params -> {
            TestAwait.await(release);
            return Map.of();
        });
        var client = connect(server);

        var future = client.request("ping", null, McpRequestOptions.none());
        server.serverSends(McpClientWires.response(String.valueOf(requestId(server)),
            Map.of("matched", true)));
        release.countDown();

        assertThat(future.get(5, TimeUnit.SECONDS))
            .isEqualTo(Map.of("matched", true));
        client.close();
    }

    @Test
    void stringProgressTokenMatchesTheNumericRequest() throws Exception {
        var server = RecordingTransport.create();
        var release = new CountDownLatch(1);
        server.setHandler("tools/call", params -> {
            TestAwait.await(release);
            return Map.of();
        });
        var seen = new ArrayList<ProgressNotification>();
        var client = connect(server);

        var future = client.callTool("slow", Map.of(), new McpRequestOptions(
            null, 0, seen::add));
        var params = McpClientWires.asObjectMap(McpClientWires.toWire(
            server.messages().get(2).get("params")));
        var token = McpClientWires.asObjectMap(params.get("_meta")).get("progressToken");
        server.serverSends(McpClientWires.notification("notifications/progress",
            Map.of("progressToken", String.valueOf(token), "progress", 1, "total", 2)));
        release.countDown();

        assertThat(future.get(5, TimeUnit.SECONDS)).isNotNull();
        assertThat(seen).containsExactly(
            new ProgressNotification(String.valueOf(token), 1.0, 2.0, null));
        client.close();
    }

    @Test
    void unknownIdErrorUsesTheOriginalWireValue() throws Exception {
        var server = RecordingTransport.create();
        var errors = new ArrayList<Throwable>();
        var client = connect(server);
        client.onError(errors::add);

        server.serverSends(McpClientWires.response("007", Map.of()));

        TestAwait.waitFor(() -> !errors.isEmpty(), "unknown-id error was reported");
        assertThat(errors.get(0)).hasMessage(
            "Received response for unknown MCP request 007");
        client.close();
    }
}
