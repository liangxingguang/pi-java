package com.pijava.dist;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Native smoke 的 WebSocket 探针：连接真实 Web 网关并发一轮代表性协议消息，
 * 让 native 镜像里的 Jackson record/array 反射路径真正被走到。
 */
public final class NativeWebProbe {

    private static final List<String> MESSAGES = List.of(
        "{\"type\":\"getModels\"}",
        "{\"type\":\"getState\"}",
        "{\"type\":\"getSessions\"}",
        "{\"type\":\"listDir\",\"path\":\".\"}",
        "{\"type\":\"readFile\",\"path\":\"README.md\"}",
        "{\"type\":\"gitStatus\"}",
        "{\"type\":\"gitDiff\",\"file\":\"README.md\",\"staged\":false}",
        "{\"type\":\"gitHistory\",\"file\":\"README.md\",\"limit\":1}",
        "{\"type\":\"getTree\"}",
        "{\"type\":\"listSkills\"}",
        "{\"type\":\"getSessionStats\"}",
        "{\"type\":\"getContextInsights\"}",
        "{\"type\":\"getSessionInsights\",\"range\":\"today\"}",
        "{\"type\":\"getSettings\"}",
        "{\"type\":\"getExtensions\"}");

    private static final int CONNECT_RETRIES = 80;
    private static final long RETRY_DELAY_MS = 250;

    private NativeWebProbe() {}

    public static void main(String[] args) throws Exception {
        if (args.length < 2) {
            System.err.println("usage: NativeWebProbe <ws-url> <settle-seconds>");
            System.exit(2);
            return;
        }
        URI uri = URI.create(args[0]);
        int settleSeconds = Integer.parseInt(args[1]);
        var listener = new ProbeListener();
        WebSocket socket = connect(uri, listener);
        try {
            for (String message : MESSAGES) {
                socket.sendText(message, true).get(5, TimeUnit.SECONDS);
            }
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(settleSeconds);
            while (System.nanoTime() < deadline && listener.failure() == null) {
                Thread.sleep(100);
            }
            if (listener.failure() != null) {
                throw new IllegalStateException("websocket error", listener.failure());
            }
            if (listener.messages() == 0) {
                throw new IllegalStateException("no websocket messages received");
            }
            System.out.println("[native-web-probe] messages=" + listener.messages());
        } finally {
            try {
                CompletableFuture<WebSocket> close = socket.sendClose(
                    WebSocket.NORMAL_CLOSURE, "probe done");
                close.get(5, TimeUnit.SECONDS);
            } catch (Exception ignored) {
                // 服务端在致命反射错误后可能已经关闭连接，此处不应掩盖原始失败。
            }
        }
    }

    private static WebSocket connect(URI uri, ProbeListener listener) throws Exception {
        HttpClient client = HttpClient.newHttpClient();
        for (int attempt = 0; attempt < CONNECT_RETRIES; attempt++) {
            try {
                return client.newWebSocketBuilder()
                    .buildAsync(uri, listener)
                    .get(2, TimeUnit.SECONDS);
            } catch (Exception ignored) {
                Thread.sleep(RETRY_DELAY_MS);
            }
        }
        throw new IllegalStateException("web socket not ready: " + uri);
    }

    private static final class ProbeListener implements WebSocket.Listener {
        private final AtomicInteger messages = new AtomicInteger();
        private final StringBuilder buffer = new StringBuilder();
        private volatile Throwable failure;

        @Override
        public void onOpen(WebSocket webSocket) {
            webSocket.request(1);
        }

        @Override
        public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
            buffer.append(data);
            if (last) {
                messages.incrementAndGet();
                buffer.setLength(0);
            }
            webSocket.request(1);
            return null;
        }

        @Override
        public void onError(WebSocket webSocket, Throwable error) {
            failure = error;
        }

        @Override
        public CompletionStage<?> onClose(
                WebSocket webSocket, int statusCode, String reason) {
            return null;
        }

        int messages() {
            return messages.get();
        }

        Throwable failure() {
            return failure;
        }
    }
}
