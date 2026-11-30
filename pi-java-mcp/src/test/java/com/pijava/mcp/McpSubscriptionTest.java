package com.pijava.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

import com.pijava.mcp.protocol.McpProtocolMode;
import com.pijava.mcp.protocol.McpSubscriptionFilter;
import com.pijava.mcp.protocol.McpVersion;

class McpSubscriptionTest {

    private static McpClientOptions options(McpProtocolMode mode) {
        return new McpClientOptions("test", "1.0.0", null, null, null,
                0, null, mode, 0);
    }

    private static Map<String, Object> discoverResult() {
        return Map.of("supportedVersions", List.of(McpVersion.STATELESS),
                "capabilities", Map.of("tools", Map.of("listChanged", true)));
    }

    private static McpClient connected(McpProtocolMode mode, RecordingTransport server)
            throws Exception {
        var client = new McpClient(options(mode));
        client.connect(server);
        return client;
    }

    private static long requestId(RecordingTransport server, String method) {
        return server.messages().stream()
                .filter(message -> method.equals(message.get("method")))
                .findFirst()
                .map(message -> ((Number) message.get("id")).longValue())
                .orElseThrow(() -> new AssertionError("no " + method + " request"));
    }

    private static void acknowledge(RecordingTransport server, long id,
                                    Map<String, Object> notifications) {
        var params = new LinkedHashMap<String, Object>();
        params.put("_meta", Map.of("io.modelcontextprotocol/subscriptionId", id));
        params.put("notifications", notifications);
        server.serverSends(McpClientWires.notification(
                "notifications/subscriptions/acknowledged", params));
    }

    private static Map<String, Object> allNotifications() {
        return Map.of(
                "toolsListChanged", true,
                "promptsListChanged", false,
                "resourcesListChanged", true,
                "resourceSubscriptions", List.of("file:///a", "file:///b"));
    }

    @Test
    void earlierRevisionCannotListen() throws Exception {
        var server = RecordingTransport.create();
        var client = connected(McpProtocolMode.AUTO, server);

        assertThatThrownBy(() -> client.listen(
                new McpSubscriptionFilter(true, null, null, null), McpRequestOptions.none()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("subscriptions/listen needs a server on the stateless revision");
        client.close();
    }

    @Test
    void acknowledgementUsesSubscriptionMetaAndCarriesAllFilterFields() throws Exception {
        var server = new RecordingTransport();
        var never = new CompletableFuture<Object>();
        server.setHandler("server/discover", params -> discoverResult());
        server.setHandler("subscriptions/listen", params -> never);
        var client = connected(McpProtocolMode.STATELESS, server);
        var listening = client.listen(
                new McpSubscriptionFilter(true, null, null, null), McpRequestOptions.none());
        var id = requestId(server, "subscriptions/listen");

        var wrong = new LinkedHashMap<String, Object>();
        wrong.put("requestId", id);
        wrong.put("notifications", allNotifications());
        server.serverSends(McpClientWires.notification(
                "notifications/subscriptions/acknowledged", wrong));
        assertThat(listening).isNotDone();

        acknowledge(server, id, allNotifications());
        var subscription = listening.get(5, TimeUnit.SECONDS);

        assertThat(subscription.notifications().toolsListChanged()).isTrue();
        assertThat(subscription.notifications().promptsListChanged()).isFalse();
        assertThat(subscription.notifications().resourcesListChanged()).isTrue();
        assertThat(subscription.notifications().resourceSubscriptions())
                .containsExactly("file:///a", "file:///b");
        client.close();
    }

    @Test
    void serverCancellationEndsTheSubscription() throws Exception {
        var server = new RecordingTransport();
        var never = new CompletableFuture<Object>();
        server.setHandler("server/discover", params -> discoverResult());
        server.setHandler("subscriptions/listen", params -> never);
        var client = connected(McpProtocolMode.STATELESS, server);
        var listening = client.listen(
                new McpSubscriptionFilter(true, null, null, null), McpRequestOptions.none());
        var id = requestId(server, "subscriptions/listen");
        acknowledge(server, id, Map.of("toolsListChanged", true));
        var subscription = listening.get(5, TimeUnit.SECONDS);

        server.serverSends(McpClientWires.notification("notifications/cancelled",
                Map.of("requestId", id)));

        subscription.closed().get(5, TimeUnit.SECONDS);
        assertThat(subscription.closed()).isCompleted();
        client.close();
    }
}
