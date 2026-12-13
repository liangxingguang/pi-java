package com.pijava.web;

import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import com.pijava.coding.agent.cli.ArgsParser;
import com.pijava.web.WebProtocol.WebServerMessage;

import org.java_websocket.client.WebSocketClient;
import org.java_websocket.handshake.ServerHandshake;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 端到端冒烟测试（Phase 7 设计 §8）：启动静态 + WS 双服务器，
 * 验证 {@code /api/config}、WS {@code ready}、{@code getState} /
 * {@code getModels} / {@code getSessions} 控制面往返，以及 Stage D
 * 会话重命名往返。
 *
 * <p>⚠️ 每个用例把 {@code user.home} 指到临时目录（同包/邻包的既有隔离手法，
 * 见 {@code ThinkingLevelEntryTest}／{@code SessionRunnerRetryContextTest}）。
 * 不这么做的话 web 服务会拿**真实**的 {@code ~/.pi-java}：会话根
 * （{@code createWeb} 的默认落在 {@code ~/.pi-java/agent/sessions}）与
 * {@code settings.json} 都会被测试写脏 —— 2026-10-03 实测每跑一次就朝用户真实的
 * 会话文件追加一条 {@code fact: name}，而 {@code settingsRoundtrip} 会重写
 * 用户的 {@code settings.json}。</p>
 */
class PiWebServerIntegrationTest {

    private static final String TOKEN = "test-token";

    private Path fakeHome;
    private String savedUserHome;

    @BeforeEach
    void isolateUserHome() throws Exception {
        // ⚠️ 用 Files.createTempDirectory 而**不是** @TempDir：logback 可能在 user.home 被换掉
        // 之后才初始化，把 FILE appender 开在这个临时目录里并一直占着 ⇒ Windows 上 JUnit 的
        // @TempDir 清理会以 "Failed to close extension context" 失败。仓库既有的两个隔离用例
        // （ThinkingLevelEntryTest / SessionRunnerRetryContextTest）走的正是这条手建路径。
        fakeHome = Files.createTempDirectory("pi-web-test-home");
        savedUserHome = System.getProperty("user.home");
        System.setProperty("user.home", fakeHome.toString());
    }

    @AfterEach
    void restoreUserHome() throws Exception {
        if (savedUserHome != null) {
            System.setProperty("user.home", savedUserHome);
        }
        deleteBestEffort(fakeHome);
    }

    /** 尽力删（被占的文件删不掉就算了）—— 不能让清理本身失败。 */
    private static void deleteBestEffort(Path root) throws Exception {
        if (root == null || !Files.exists(root)) {
            return;
        }
        try (var paths = Files.walk(root)) {
            paths.sorted(java.util.Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (Exception ignored) {
                    // 仍被占用（logback 的文件 appender）—— 留给 OS 的临时目录回收
                }
            });
        }
    }

    private static int freePort() throws Exception {
        try (var socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        }
    }

    @Test
    void controlPlaneRoundtrip() throws Exception {
        var args = ArgsParser.parse(new String[]{"--mode", "web", "--offline", "--no-session"});
        int port = freePort();
        int wsPort = freePort();
        var handle = PiWebServer.start(args, port, wsPort, TOKEN);
        try {
            assertConfigEndpoint(port, wsPort);
            assertWsRoundtrip(wsPort);
        } finally {
            handle.close();
        }
    }

    @Test
    void settingsRoundtrip() throws Exception {
        var args = ArgsParser.parse(new String[]{"--mode", "web", "--offline", "--no-session"});
        int port = freePort();
        int wsPort = freePort();
        var handle = PiWebServer.start(args, port, wsPort, TOKEN);
        try {
            var received = new LinkedBlockingQueue<String>();
            var client = new WebSocketClient(
                    new URI("ws://localhost:" + wsPort + "/api/ws?token=" + TOKEN)) {
                @Override
                public void onOpen(ServerHandshake handshake) {
                }

                @Override
                public void onMessage(String message) {
                    received.offer(message);
                }

                @Override
                public void onClose(int code, String reason, boolean remote) {
                }

                @Override
                public void onError(Exception ex) {
                }
            };
            client.connectBlocking(10, TimeUnit.SECONDS);
            assertThat(client.isOpen()).isTrue();
            assertThat(awaitType(received, "ready")).isEqualTo("ready");

            // getSettings → settingsState（含 theme key）
            client.send("{\"type\":\"getSettings\"}");
            String state = awaitMessage(received, "settingsState");
            assertThat(state).contains("\"theme\":");

            // setSetting 往返：改为 light，随后恢复原值避免副作用
            String original = extractSetting(state, "theme");
            String testValue = "dark".equals(original) ? "light" : "dark";
            client.send("{\"type\":\"setSetting\",\"key\":\"theme\",\"value\":\"" + testValue + "\"}");
            assertThat(awaitContaining(received, "\"theme\":\"" + testValue + "\"")).isTrue();
            client.send("{\"type\":\"setSetting\",\"key\":\"theme\",\"value\":\"" + original + "\"}");
            assertThat(awaitContaining(received, "\"theme\":\"" + original + "\"")).isTrue();

            // Web 设置面板新增项：baseUrl / apiKey 往返
            assertThat(state).contains("\"defaultBaseUrl\":");
            assertThat(state).contains("\"defaultApiKey\":");
            String originalBaseUrl = extractSetting(state, "defaultBaseUrl");
            String testBaseUrl = "https://example.invalid/v1";
            client.send("{\"type\":\"setSetting\",\"key\":\"defaultBaseUrl\",\"value\":\"" + testBaseUrl + "\"}");
            assertThat(awaitContaining(received, "\"defaultBaseUrl\":\"" + testBaseUrl + "\"")).isTrue();
            client.send("{\"type\":\"setSetting\",\"key\":\"defaultBaseUrl\",\"value\":\"" + originalBaseUrl + "\"}");
            assertThat(awaitContaining(received, "\"defaultBaseUrl\":\"" + originalBaseUrl + "\"")).isTrue();

            String originalApiKey = extractSetting(state, "defaultApiKey");
            String testApiKey = "web-setting-test-key";
            client.send("{\"type\":\"setSetting\",\"key\":\"defaultApiKey\",\"value\":\"" + testApiKey + "\"}");
            assertThat(awaitContaining(received, "\"defaultApiKey\":\"" + testApiKey + "\"")).isTrue();
            client.send("{\"type\":\"setSetting\",\"key\":\"defaultApiKey\",\"value\":\"" + originalApiKey + "\"}");
            assertThat(awaitContaining(received, "\"defaultApiKey\":\"" + originalApiKey + "\"")).isTrue();

            client.close();
        } finally {
            handle.close();
        }
    }

    @Test
    void generalSettingsApplyAndBroadcast() throws Exception {
        var args = ArgsParser.parse(new String[]{"--mode", "web", "--offline", "--no-session"});
        int port = freePort();
        int wsPort = freePort();
        var handle = PiWebServer.start(args, port, wsPort, TOKEN);
        try {
            var first = new LinkedBlockingQueue<String>();
            var second = new LinkedBlockingQueue<String>();
            var firstClient = connect(wsPort, first);
            var secondClient = connect(wsPort, second);

            firstClient.send("{\"type\":\"setSetting\",\"key\":\"defaultThinkingLevel\","
                + "\"value\":\"medium\"}");
            assertThat(awaitMessage(first, "modelChanged")).contains("\"thinkingLevel\":\"medium\"");
            assertThat(awaitMessage(second, "modelChanged")).contains("\"thinkingLevel\":\"medium\"");
            assertThat(awaitMessage(first, "settingsState"))
                .contains("\"defaultThinkingLevel\":\"medium\"");
            assertThat(awaitMessage(second, "settingsState"))
                .contains("\"defaultThinkingLevel\":\"medium\"");

            firstClient.send("{\"type\":\"setSetting\",\"key\":\"theme\",\"value\":\"light\"}");
            assertThat(awaitContaining(first, "\"theme\":\"light\"")).isTrue();
            assertThat(awaitContaining(second, "\"theme\":\"light\"")).isTrue();

            firstClient.send("{\"type\":\"setSetting\",\"key\":\"hideThinkingBlock\","
                + "\"value\":\"true\"}");
            assertThat(awaitContaining(first, "\"hideThinkingBlock\":\"true\"")).isTrue();
            assertThat(awaitContaining(second, "\"hideThinkingBlock\":\"true\"")).isTrue();

            firstClient.close();
            secondClient.close();
        } finally {
            handle.close();
        }
    }

    @Test
    void sessionRenameRoundtrip() throws Exception {
        var args = ArgsParser.parse(new String[]{"--mode", "web", "--offline", "--no-session"});
        int port = freePort();
        int wsPort = freePort();
        var handle = PiWebServer.start(args, port, wsPort, TOKEN);
        try {
            var received = new LinkedBlockingQueue<String>();
            var client = new WebSocketClient(
                    new URI("ws://localhost:" + wsPort + "/api/ws?token=" + TOKEN)) {
                @Override
                public void onOpen(ServerHandshake handshake) {
                }

                @Override
                public void onMessage(String message) {
                    received.offer(message);
                }

                @Override
                public void onClose(int code, String reason, boolean remote) {
                }

                @Override
                public void onError(Exception ex) {
                }
            };
            client.connectBlocking(10, TimeUnit.SECONDS);
            assertThat(client.isOpen()).isTrue();
            assertThat(awaitType(received, "ready")).isEqualTo("ready");

            client.send("{\"type\":\"setSessionName\",\"name\":\"my-renamed\"}");
            assertThat(awaitContaining(received, "\"type\":\"sessionNameChanged\"")).isTrue();

            // 重命名生效：后续 getState 的 stateSync 反映新名字
            client.send("{\"type\":\"getState\"}");
            assertThat(awaitContaining(received, "\"sessionName\":\"my-renamed\"")).isTrue();

            client.close();
        } finally {
            handle.close();
        }
    }

    private static void assertConfigEndpoint(int port, int wsPort) throws Exception {
        var client = HttpClient.newHttpClient();

        var config = client.send(HttpRequest.newBuilder(
                URI.create("http://localhost:" + port + "/api/config"))
                .timeout(Duration.ofSeconds(5)).build(),
            HttpResponse.BodyHandlers.ofString());
        assertThat(config.statusCode()).isEqualTo(200);
        assertThat(config.body()).contains("\"wsPort\":" + wsPort);
        assertThat(config.body()).contains("\"requiresAuth\":true");

        // 静态前端：根路径返回 SPA index.html
        var page = client.send(HttpRequest.newBuilder(
                URI.create("http://localhost:" + port + "/"))
                .timeout(Duration.ofSeconds(5)).build(),
            HttpResponse.BodyHandlers.ofString());
        assertThat(page.statusCode()).isEqualTo(200);
        assertThat(page.body()).contains("<div id=\"app\"></div>");
    }

    private static void assertWsRoundtrip(int wsPort) throws Exception {
        var received = new LinkedBlockingQueue<String>();
        var client = new WebSocketClient(
                new URI("ws://localhost:" + wsPort + "/api/ws?token=" + TOKEN)) {
            @Override
            public void onOpen(ServerHandshake handshake) {
            }

            @Override
            public void onMessage(String message) {
                received.offer(message);
            }

            @Override
            public void onClose(int code, String reason, boolean remote) {
            }

            @Override
            public void onError(Exception ex) {
            }
        };
        client.connectBlocking(10, TimeUnit.SECONDS);
        assertThat(client.isOpen()).isTrue();

        // 连接即收 ready（AgentSession 创建可能稍慢）
        var ready = awaitType(received, "ready");
        assertThat(ready).isEqualTo("ready");

        client.send("{\"type\":\"getState\"}");
        assertThat(awaitType(received, "stateSync")).isEqualTo("stateSync");

        client.send("{\"type\":\"getModels\"}");
        assertThat(awaitType(received, "models")).isEqualTo("models");

        client.send("{\"type\":\"getSessions\"}");
        assertThat(awaitType(received, "sessions")).isEqualTo("sessions");

        // Context 面板数据源：getContextInsights → contextInsights
        client.send("{\"type\":\"getContextInsights\"}");
        String context = awaitMessage(received, "contextInsights");
        assertThat(context).contains("\"categories\"").contains("\"steps\"");

        // Insights 页：跨会话洞察
        client.send("{\"type\":\"getSessionInsights\",\"range\":\"7d\"}");
        String insights = awaitMessage(received, "sessionInsights");
        assertThat(insights).contains("\"supported\"").contains("\"sessions\"");

        // 扩展面板：已加载扩展清单（测试 classpath 上挂着内置 mcp / tool-search）
        client.send("{\"type\":\"getExtensions\"}");
        String extensions = awaitMessage(received, "extensions");
        assertThat(extensions).contains("\"loaded\":true").contains("\"source\":\"builtin\"");

        // Stage B：文件浏览器 / git 控制面
        client.send("{\"type\":\"listDir\",\"path\":\"\"}");
        assertThat(awaitType(received, "dirListing")).isEqualTo("dirListing");

        client.send("{\"type\":\"gitStatus\"}");
        // 非 git cwd 也返回 gitStatusResult（repo=false），不再走 error 横幅。
        assertThat(awaitType(received, "gitStatusResult")).isEqualTo("gitStatusResult");

        client.close();
    }

    private static WebSocketClient connect(int wsPort, BlockingQueue<String> received)
            throws Exception {
        var client = new WebSocketClient(
                new URI("ws://localhost:" + wsPort + "/api/ws?token=" + TOKEN)) {
            @Override
            public void onOpen(ServerHandshake handshake) {
            }

            @Override
            public void onMessage(String message) {
                received.offer(message);
            }

            @Override
            public void onClose(int code, String reason, boolean remote) {
            }

            @Override
            public void onError(Exception ex) {
            }
        };
        client.connectBlocking(10, TimeUnit.SECONDS);
        assertThat(client.isOpen()).isTrue();
        assertThat(awaitType(received, "ready")).isEqualTo("ready");
        return client;
    }

    private static String awaitType(BlockingQueue<String> received, String type)
            throws Exception {
        return awaitAny(received, type);
    }

    /** 等待指定 type 的消息并返回完整消息体（消费掉其他消息）。 */
    private static String awaitMessage(BlockingQueue<String> received, String type)
            throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
        while (System.nanoTime() < deadline) {
            String line = received.poll(2, TimeUnit.SECONDS);
            if (line == null) {
                continue;
            }
            if (line.contains("\"type\":\"" + type + "\"")) {
                return line;
            }
        }
        throw new AssertionError("Timed out waiting for " + type);
    }

    /** 从 settingsState 消息提取 {@code "key":"value"} 的值。 */
    private static String extractSetting(String message, String key) {
        var needle = "\"" + key + "\":\"";
        int start = message.indexOf(needle);
        assertThat(start).as("key %s present in %s", key, message).isGreaterThanOrEqualTo(0);
        int valueStart = start + needle.length();
        int end = message.indexOf('"', valueStart);
        assertThat(end).as("value terminator for %s", key).isGreaterThanOrEqualTo(0);
        return message.substring(valueStart, end);
    }

    private static String awaitAny(BlockingQueue<String> received, String... types)
            throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
        while (System.nanoTime() < deadline) {
            String line = received.poll(2, TimeUnit.SECONDS);
            if (line == null) {
                continue;
            }
            for (var type : types) {
                if (line.contains("\"type\":\"" + type + "\"")) {
                    return type;
                }
            }
            // 忽略不相关消息（如 agentEvent），继续等目标类型
        }
        throw new AssertionError("Timed out waiting for " + String.join("|", types)
            + "; received so far: " + received);
    }

    /** 等待任意包含 {@code substring} 的消息，消费掉其他消息。 */
    private static boolean awaitContaining(BlockingQueue<String> received, String substring)
            throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
        while (System.nanoTime() < deadline) {
            String line = received.poll(2, TimeUnit.SECONDS);
            if (line == null) {
                continue;
            }
            if (line.contains(substring)) {
                return true;
            }
        }
        throw new AssertionError("Timed out waiting for " + substring
            + "; received so far: " + received);
    }
}
