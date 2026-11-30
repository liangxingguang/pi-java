package com.pijava.mcp.transport.http;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import org.jspecify.annotations.Nullable;

import com.pijava.ai.AbortSignal;
import com.pijava.mcp.AuthProvider;
import com.pijava.mcp.McpFetch;
import com.pijava.mcp.protocol.McpVersion;
import com.pijava.mcp.protocol.http.McpHttpHeaders;
import com.pijava.mcp.protocol.jsonrpc.McpAbortError;
import com.pijava.mcp.protocol.jsonrpc.McpConnectionClosedError;
import com.pijava.mcp.transport.AbstractMcpTransport;

/**
 * MCP transport over Streamable HTTP (streamable-http.ts:183-274).
 *
 * <p>Each request is a POST carrying one JSON-RPC message; the server answers
 * with JSON (possibly a batch array), an SSE stream, or an acknowledgement.
 * Sessions are tracked via the {@code Mcp-Session-Id} header.</p>
 */
public final class StreamableHttpTransport extends AbstractMcpTransport {

    private static final String ACCEPT = "application/json, text/event-stream";
    private static final int ERROR_BODY_BYTES = 8 * 1024;

    static final ScheduledExecutorService TIMEOUTS =
            Executors.newScheduledThreadPool(0, Thread.ofVirtual().factory());

    private final StreamableHttpTransportOptions options;
    private final McpHttpFetch fetch;
    private final AbortSignal abort = AbortSignal.create();
    private final StreamableHttpStreams streams;
    private volatile boolean started;
    private volatile boolean closed;
    private @Nullable String sessionId;
    private @Nullable String protocolVersion;
    private volatile boolean stateless;
    private boolean getStreamStarted;

    /** Create a transport. */
    /**
     * Create a transport over {@code options}.
     *
     * @param options endpoint, headers, fetch, and reconnect policy
     */
    public StreamableHttpTransport(StreamableHttpTransportOptions options) {
        this.options = options;
        this.fetch = options.fetch() == null ? new JdkMcpHttpFetch() : options.fetch();
        this.streams = new StreamableHttpStreams(this);
    }

    /** Assigned session id, if any. */
    @Nullable String sessionId() {
        return sessionId;
    }

    /** Negotiated protocol version, if downgraded. */
    @Nullable String protocolVersion() {
        return protocolVersion;
    }

    AbortSignal abortSignal() {
        return abort;
    }

    @Override
    public void start() {
        if (started) {
            throw new IllegalStateException("MCP Streamable HTTP transport already started");
        }
        if (closed) {
            throw new McpConnectionClosedError();
        }
        started = true;
    }

    @Override
    public void setProtocolVersion(String version) {
        this.protocolVersion = version;
        this.stateless = McpVersion.STATELESS.equals(version);
        if (stateless) {
            sessionId = null;
        }
    }

    @Override
    public boolean sendsHeaders() {
        return true;
    }

    @Override
    public void send(Map<String, Object> message) throws Exception {
        send(message, new com.pijava.mcp.transport.McpTransportSendOptions(null));
    }

    @Override
    public void send(Map<String, Object> message,
                     com.pijava.mcp.transport.McpTransportSendOptions options) throws Exception {
        if (!started || closed) {
            throw new McpConnectionClosedError();
        }
        var body = com.pijava.mcp.McpJson.mapper().writeValueAsBytes(message);
        var extraHeaders = new LinkedHashMap<String, String>();
        if (options != null && options.headers() != null) {
            extraHeaders.putAll(options.headers());
        }
        boolean statelessRequest = stateless && isRequest(message);
        if (statelessRequest) {
            extraHeaders.putAll(McpHttpHeaders.standardRequestHeaders(
                    (String) message.get("method"), message.get("params")));
        }
        var baseHeaders = new LinkedHashMap<String, String>();
        baseHeaders.put("Accept", ACCEPT);
        baseHeaders.put("Content-Type", "application/json");
        baseHeaders.putAll(extraHeaders);
        var response = authorizedFetch("POST", baseHeaders, body,
                options == null ? null : options.signal());
        if (statelessRequest && response.status() >= 400 && response.status() < 500
                && response.status() != 401) {
            var errorBody = readErrorBody(response);
            if (emitJsonRpcError(message, errorBody)) {
                return;
            }
            throw new McpHttpError(response.status(),
                    describeHttpFailure(response.status(), errorBody), errorBody);
        }
        checkResponse(response);
        captureSession(response);

        if (!isRequest(message)) {
            discard(response);
            if ("notifications/initialized".equals(message.get("method"))) {
                startGetStream();
            }
            return;
        }

        if (response.status() == 202 || response.status() == 204) {
            discard(response);
            throw new McpHttpError(response.status(),
                    "MCP server accepted request " + message.get("method") + " without a response");
        }
        var type = response.contentType();
        if ("application/json".equals(type)) {
            // pi streamable-http.ts:307-313 —— JSON 也受 maxMessageBytes 约束，超限直接失败，
            // 而不是把超大 body 整个读进内存再解析。
            var maxBytes = maxMessageBytes();
            var text = readBodyText(response, maxBytes);
            if (text.truncated()) {
                throw new IOException("MCP JSON response exceeds " + maxBytes + " bytes");
            }
            var parsed = com.pijava.mcp.McpJson.mapper().readValue(text.text(), Object.class);
            var items = parsed instanceof List<?> list ? list : List.of(parsed);
            for (var item : items) {
                emitMessage(item);
            }
            return;
        }
        if ("text/event-stream".equals(type)) {
            var requestId = message.get("id");
            Thread.startVirtualThread(() -> streams.consumeResponseStream(response.body(), requestId));
            return;
        }
        discard(response);
        throw new McpHttpError(response.status(),
                "Unsupported MCP response content type: " + type);
    }

    /** GET/POST with auth headers and one challenge-driven retry. */
    McpHttpResponse authorizedFetch(String method, Map<String, String> baseHeaders,
                                    byte @Nullable [] body) throws Exception {
        return authorizedFetch(method, baseHeaders, body, null);
    }

    /**
     * GET/POST with auth headers and one challenge-driven retry, refusing to
     * dispatch once the sender stopped waiting ({@code streamable-http.ts:295-305}).
     * The signal only stops the dispatch: a message already sent is not undone.
     */
    McpHttpResponse authorizedFetch(String method, Map<String, String> baseHeaders,
                                    byte @Nullable [] body, @Nullable AbortSignal sendSignal)
            throws Exception {
        var auth = options.authProvider();
        for (var attempt = 0; ; attempt++) {
            var built = buildHeaders(baseHeaders);
            if (sendSignal != null && sendSignal.isAborted()) {
                throw new McpAbortError();
            }
            var request = new McpHttpRequest(method, options.url(), built.headers(), body);
            var response = fetch.execute(request, abort);
            if (attempt > 0 || auth == null || !needsAuthorization(response)) {
                return response;
            }
            var challenge = response.headers().get("WWW-Authenticate");
            auth.onUnauthorized(new AuthProvider.Context(
                    response.status(), challenge == null ? "" : challenge,
                    options.url(), built.token(), bufferedFetch()));
            discard(response);
        }
    }

    /** Headers actually sent, plus the token the provider supplied for them. */
    private record Built(Map<String, String> headers, @Nullable String token) {
    }

    private Built buildHeaders(Map<String, String> extra) throws Exception {
        var headers = new LinkedHashMap<String, String>();
        if (options.headers() != null) {
            headers.putAll(options.headers());
        }
        headers.putAll(extra);
        if (sessionId != null) {
            headers.put("Mcp-Session-Id", sessionId);
        }
        if (protocolVersion != null) {
            headers.put("MCP-Protocol-Version", protocolVersion);
        }
        var auth = options.authProvider();
        if (auth == null) {
            return new Built(headers, null);
        }
        var token = auth.token();
        if (token != null) {
            headers.put("Authorization", "Bearer " + token);
        }
        return new Built(headers, token);
    }

    /**
     * The transport's streaming fetch adapted to the buffered {@link McpFetch}
     * an {@link AuthProvider} receives (pi hands over its own fetch directly).
     */
    McpFetch bufferedFetch() {
        return this::bufferedExecute;
    }

    private McpFetch.Fetched bufferedExecute(McpFetch.Request request) throws IOException {
        McpHttpResponse response;
        try {
            response = fetch.execute(
                    new McpHttpRequest(request.method(), request.url().toString(),
                            request.headers(), request.body()),
                    abort);
        } catch (IOException error) {
            throw error;
        } catch (Exception error) {
            throw new IOException(String.valueOf(error.getMessage()), error);
        }
        try {
            return new McpFetch.Fetched(response.status(), response.body().readAllBytes());
        } finally {
            discard(response);
        }
    }

    void checkResponsePublic(McpHttpResponse response) throws IOException {
        checkResponse(response);
    }

    void captureSessionPublic(McpHttpResponse response) {
        captureSession(response);
    }

    /** Deliver a JSON-RPC error carried in a stateless HTTP 4xx body. */
    private boolean emitJsonRpcError(Map<String, Object> request, String body) {
        try {
            var parsed = com.pijava.mcp.McpJson.mapper().readValue(body, Object.class);
            if (!(parsed instanceof Map<?, ?> envelope)
                    || !"2.0".equals(envelope.get("jsonrpc"))
                    || !(envelope.get("error") instanceof Map<?, ?> source)
                    || !(source.get("code") instanceof Number code)
                    || !(source.get("message") instanceof String text)) {
                return false;
            }
            var error = new LinkedHashMap<String, Object>();
            error.put("code", code.intValue());
            error.put("message", text);
            if (source.get("data") != null) {
                error.put("data", source.get("data"));
            }
            var response = new LinkedHashMap<String, Object>();
            response.put("jsonrpc", "2.0");
            response.put("id", request.get("id"));
            response.put("error", error);
            emitMessage(response);
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    private void checkResponse(McpHttpResponse response) throws IOException {
        if (response.status() >= 200 && response.status() < 300) {
            return;
        }
        var body = readErrorBody(response);
        if (response.status() == 401) {
            var challenge = response.headers().get("WWW-Authenticate");
            throw new McpAuthRequiredError(body, challenge);
        }
        if (response.status() == 404 && sessionId != null) {
            throw new McpSessionExpiredError(body);
        }
        throw new McpHttpError(response.status(),
                describeHttpFailure(response.status(), body), body);
    }

    /** 读到的最多 {@code maxBytes}，以及是否因为超限停下（pi 的 {@code {text, truncated}}）。 */
    private record BodyText(String text, boolean truncated) {
    }

    /**
     * pi {@code readBodyText}：最多读 {@code maxBytes}，**读满即停**并关掉 body（关流即取消剩余传输），
     * 所以超大响应不会被整个读进内存。错误体只留摘录、不因截断而失败。
     */
    private static BodyText readBodyText(McpHttpResponse response, int maxBytes) {
        try (var body = response.body()) {
            var bytes = body.readNBytes(maxBytes + 1);
            boolean truncated = bytes.length > maxBytes;
            int length = truncated ? maxBytes : bytes.length;
            return new BodyText(new String(bytes, 0, length,
                    java.nio.charset.StandardCharsets.UTF_8), truncated);
        } catch (IOException error) {
            return new BodyText("", false);
        }
    }

    private static String readErrorBody(McpHttpResponse response) {
        return readBodyText(response, ERROR_BODY_BYTES).text();
    }

    private static String describeHttpFailure(int status, String body) {
        var text = body.trim();
        var snippet = text.length() > 500 ? text.substring(0, 497) + "..." : text;
        return "MCP HTTP request failed with status " + status
                + (snippet.isEmpty() ? "" : ": " + snippet);
    }

    private void captureSession(McpHttpResponse response) {
        var assigned = response.headers().get("Mcp-Session-Id");
        if (assigned != null && !stateless) {
            sessionId = assigned;
        }
    }

    private void startGetStream() {
        if (!options.openGetStream() || getStreamStarted || closed) {
            return;
        }
        getStreamStarted = true;
        Thread.startVirtualThread(streams::runGetStream);
    }

    @Override
    public void close() {
        if (closed) {
            return;
        }
        closed = true;
        abort.abort();
        if (started && sessionId != null) {
            deleteSession();
        }
        emitClose();
    }

    /** Best-effort session DELETE with a 1-second timeout (streamable-http.ts:257-270). */
    private void deleteSession() {
        var deleteSignal = AbortSignal.create();
        var future = TIMEOUTS.schedule(deleteSignal::abort, 1, TimeUnit.SECONDS);
        try {
            var headers = buildHeaders(Map.of()).headers();
            var request = new McpHttpRequest("DELETE", options.url(), headers);
            fetch.execute(request, deleteSignal);
        } catch (Exception ignored) {
        } finally {
            future.cancel(false);
        }
    }

    /** 401, or 403 carrying an insufficient_scope challenge. */
    private static boolean needsAuthorization(McpHttpResponse response) {
        if (response.status() == 401) {
            return true;
        }
        if (response.status() != 403) {
            return false;
        }
        var challenge = response.headers().get("WWW-Authenticate");
        return challenge != null
                && java.util.regex.Pattern.compile(
                        "(?:^|[\\s,])error=\"?insufficient_scope\"?",
                        java.util.regex.Pattern.CASE_INSENSITIVE)
                        .matcher(challenge).find();
    }

    private static boolean isRequest(Map<String, Object> message) {
        return message.containsKey("id") && message.containsKey("method");
    }

    private static void discard(McpHttpResponse response) {
        try {
            response.body().close();
        } catch (IOException ignored) {
        }
    }

    // Accessors for StreamableHttpStreams.

    StreamableHttpTransportOptions transportOptions() {
        return options;
    }

    int maxMessageBytes() {
        return options.maxMessageBytes() > 0
                ? options.maxMessageBytes()
                : com.pijava.mcp.transport.AbstractMcpTransport.DEFAULT_MAX_MESSAGE_BYTES;
    }

    /** Emit an inbound JSON-RPC message to transport listeners. */
    void deliver(Object message) {
        emitMessage(message);
    }

    /** Report a stream error. */
    void fail(Throwable error) {
        emitError(error);
    }

    boolean isClosed() {
        return closed;
    }
}
