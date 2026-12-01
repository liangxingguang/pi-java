package com.pijava.ai.auth;

import java.awt.Desktop;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * OAuth2 RFC 8628 device-code 流程（pi {@code auth/oauth/device-code.ts}）。
 *
 * <p>请求设备授权 → 向用户展示 verification URI + user code → 轮询 token 端点
 * （pending/slow_down/expired/denied 处理）→ 返回凭证。支持标准 RFC 8628 与
 * OpenAI Codex 两段式（device 轮询返回 {@code authorization_code} 后再走 PKCE 交换）。</p>
 */
public final class DeviceCodeFlow {

    private static final long LOGIN_TIMEOUT_SECONDS = 15 * 60;
    private static final long DEFAULT_POLL_INTERVAL_SECONDS = 5;

    /**
     * B231（pi {@code auth/resolve.ts:105-106}）：刷新请求硬超时 15s。只绑
     * {@link #refresh}（设备码轮询走自己的 {@link #LOGIN_TIMEOUT_SECONDS}）。
     */
    private static final Duration REFRESH_TIMEOUT = Duration.ofSeconds(15);

    private static final ObjectMapper JSON = new ObjectMapper();

    /** docs/19 #45：浏览器打开注入点（测试不碰真实桌面）。 */
    @FunctionalInterface
    interface BrowserOpener {
        void open(String url);
    }

    private static volatile BrowserOpener browserOpener = DeviceCodeFlow::openDesktop;

    /** 测试替换点：{@code null} 恢复 AWT 默认。 */
    static void overrideBrowserForTest(BrowserOpener opener) {
        browserOpener = opener == null ? DeviceCodeFlow::openDesktop : opener;
    }

    private final DeviceCodeConfig config;
    private final boolean autoOpenBrowser;
    private final Duration refreshTimeout;
    private final HttpClient http = HttpClient.newBuilder()
        .followRedirects(HttpClient.Redirect.NORMAL).build();

    /** @param config 目标 provider 的 device-code 配置 */
    public DeviceCodeFlow(DeviceCodeConfig config) {
        this(config, true, REFRESH_TIMEOUT);
    }

    /** @param autoOpenBrowser false 时仅提示手动打开（测试/无桌面环境用） */
    DeviceCodeFlow(DeviceCodeConfig config, boolean autoOpenBrowser) {
        this(config, autoOpenBrowser, REFRESH_TIMEOUT);
    }

    /** 测试注入：自定义刷新超时（夹具用短值，不真等 15s）。 */
    DeviceCodeFlow(DeviceCodeConfig config, boolean autoOpenBrowser, Duration refreshTimeout) {
        this.config = config;
        this.autoOpenBrowser = autoOpenBrowser;
        this.refreshTimeout = refreshTimeout;
    }

    /**
     * 执行完整 device-code 登录流程，返回凭证。
     *
     * @throws IOException 用户取消、超时、授权被拒或 token 换取失败
     */
    public OAuthCredential login(OAuthInteraction interaction) throws IOException {
        var device = requestDeviceAuthorization(interaction);
        // docs/19 #45：结构化事件；只有 notify(String) 的实现经 default 降级成旧文案。
        interaction.notify(new OAuthEvent.DeviceCode(device.userCode(), device.verificationUri(),
            device.intervalSeconds(), device.expiresInSeconds()));
        // 结构化消费者（TUI）自己在确认后打开，避免事件到达时先开一次、Enter 再开一次。
        if (autoOpenBrowser && !interaction.handlesStructuredEvents()) {
            openBrowser(device.verificationUri());
        }
        return pollForTokens(device);
    }

    /** 用 refresh token 换取新凭证（无 refresh token 时抛出）。 */
    public OAuthCredential refresh(OAuthCredential credential) throws IOException {
        if (credential.refreshToken().isBlank()) {
            throw new IOException("No refresh token available for " + config.name());
        }
        String refreshUrl = config.exchangeUrl().isBlank() ? config.tokenUrl() : config.exchangeUrl();
        var params = new LinkedHashMap<String, String>();
        params.put("grant_type", "refresh_token");
        params.put("refresh_token", credential.refreshToken());
        params.put("client_id", config.clientId());
        var request = HttpRequest.newBuilder(URI.create(refreshUrl))
            .header("accept", "application/json")
            .header("content-type", "application/x-www-form-urlencoded")
            .timeout(refreshTimeout) // B231：刷新硬超时 15s（pi AbortSignal.timeout(15_000)）
            .POST(HttpRequest.BodyPublishers.ofString(formEncode(params)))
            .build();
        return parseCredential(parseJson(send(request)));
    }

    // ── Device authorization ────────────────────────────────────────────

    private record Device(String code, String userCode, String verificationUri,
                          long intervalSeconds, long expiresInSeconds) {
    }

    private Device requestDeviceAuthorization(OAuthInteraction interaction) throws IOException {
        if (config.deviceStyle() == DeviceCodeConfig.DeviceAuthStyle.OPENAI_CODEX) {
            var body = "{\"client_id\":\"" + config.clientId() + "\"}";
            var request = HttpRequest.newBuilder(URI.create(config.deviceCodeUrl()))
                .header("accept", "application/json")
                .header("content-type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
            var response = send(request);
            if (response.statusCode() / 100 != 2) {
                throw new IOException("Device authorization failed (HTTP " + response.statusCode()
                    + "): " + response.body());
            }
            var node = parseJson(response);
            var deviceAuthId = text(node, "device_auth_id");
            var userCode = text(node, "user_code");
            if (deviceAuthId == null || userCode == null) {
                throw new IOException("Invalid device authorization response: " + response.body());
            }
            long interval = node.has("interval") ? node.get("interval").asLong() : DEFAULT_POLL_INTERVAL_SECONDS;
            return new Device(deviceAuthId, userCode, config.verificationUri(),
                interval, LOGIN_TIMEOUT_SECONDS);
        }

        var params = new LinkedHashMap<String, String>();
        params.put("client_id", config.clientId());
        if (!config.scope().isBlank()) {
            params.put("scope", config.scope());
        }
        var request = HttpRequest.newBuilder(URI.create(config.deviceCodeUrl()))
            .header("accept", "application/json")
            .header("content-type", "application/x-www-form-urlencoded")
            .POST(HttpRequest.BodyPublishers.ofString(formEncode(params)))
            .build();
        var response = send(request);
        if (response.statusCode() / 100 != 2) {
            throw new IOException("Device authorization failed (HTTP " + response.statusCode()
                + "): " + response.body());
        }
        var node = parseJson(response);
        var code = text(node, "device_code");
        var userCode = text(node, "user_code");
        var verification = config.verificationUri().isBlank()
            ? selectVerificationUri(node) : config.verificationUri();
        if (code == null || userCode == null || verification == null) {
            throw new IOException("Device authorization response is missing required fields: "
                + response.body());
        }
        long interval = node.has("interval")
            ? Math.max(1, node.get("interval").asLong()) : DEFAULT_POLL_INTERVAL_SECONDS;
        long expiresIn = node.has("expires_in") ? node.get("expires_in").asLong() : LOGIN_TIMEOUT_SECONDS;
        return new Device(code, userCode, verification, interval, expiresIn);
    }

    /**
     * docs/19 #43：按 provider 策略从设备授权响应里取 verification URI。
     *
     * <p>IGNORE 只用 {@code verification_uri}；PREFER 在 complete 可信时优先；
     * REQUIRE 要求两条都可信并展示 complete。被选中的值都过
     * {@link TrustedHttpUrl#normalize} 与 {@link DeviceCodeConfig.UriPolicy}。</p>
     */
    private String selectVerificationUri(JsonNode node) throws IOException {
        var standardRaw = text(node, "verification_uri");
        var completeRaw = text(node, "verification_uri_complete");
        return switch (config.completeUriMode()) {
            case IGNORE -> normalizeServerUri(standardRaw);
            case PREFER -> {
                var complete = normalizeIfTrusted(completeRaw);
                yield complete != null ? complete : normalizeServerUri(standardRaw);
            }
            case REQUIRE -> {
                var standard = normalizeServerUri(standardRaw);
                var complete = normalizeServerUri(completeRaw);
                if (standard == null || complete == null) {
                    throw untrusted(completeRaw != null ? completeRaw : standardRaw);
                }
                yield complete;
            }
        };
    }

    /** {@code null} 原样返回（留给「缺少必填字段」判据）；不可信 ⇒ 抛出。 */
    private String normalizeServerUri(String raw) throws IOException {
        if (raw == null) {
            return null;
        }
        var normalized = TrustedHttpUrl.normalize(raw);
        if (normalized == null || !policyAllows(normalized)) {
            throw untrusted(raw);
        }
        return normalized;
    }

    /** PREFER 的回落判据：不可信不抛，直接让调用方用标准 URI。 */
    private String normalizeIfTrusted(String raw) {
        if (raw == null) {
            return null;
        }
        var normalized = TrustedHttpUrl.normalize(raw);
        return normalized != null && policyAllows(normalized) ? normalized : null;
    }

    private boolean policyAllows(String normalized) {
        return config.uriPolicy() != DeviceCodeConfig.UriPolicy.HTTPS_ONLY
            || normalized.startsWith("https://");
    }

    private IOException untrusted(String raw) {
        return new IOException("Untrusted verification_uri in " + config.name()
            + " device authorization response: " + (raw == null ? "<missing>" : raw));
    }

    // ── Token polling ───────────────────────────────────────────────────

    private OAuthCredential pollForTokens(Device device) throws IOException {
        return DeviceCodePoller.poll(device.intervalSeconds(), device.expiresInSeconds(), () -> {
            var response = pollToken(device);
            if (response.statusCode() / 100 == 2) {
                var node = parseJson(response);
                var authCode = text(node, "authorization_code");
                return authCode != null
                    ? new DeviceCodePoller.PollResult.Complete<>(
                        exchangeAuthorizationCode(authCode, text(node, "code_verifier")))
                    : new DeviceCodePoller.PollResult.Complete<>(parseCredential(node));
            }
            var node = tryParseJson(response);
            String error = text(node, "error");
            if (error != null && error.indexOf(':') > 0) {
                var codeNode = node.get("error");
                if (codeNode != null && codeNode.isObject()) {
                    error = text(codeNode, "code");
                }
            }
            if ("authorization_pending".equals(error) || "deviceauth_authorization_pending".equals(error)
                    || config.deviceStyle() == DeviceCodeConfig.DeviceAuthStyle.OPENAI_CODEX
                    && (response.statusCode() == 403 || response.statusCode() == 404)) {
                return new DeviceCodePoller.PollResult.Pending<>();
            }
            if ("slow_down".equals(error)) {
                return new DeviceCodePoller.PollResult.SlowDown<>(
                    node.has("interval") ? node.get("interval").asLong() : 0);
            }
            if ("expired_token".equals(error)) {
                return new DeviceCodePoller.PollResult.Failed<>("Device code expired. Please restart login.");
            }
            if ("access_denied".equals(error) || "denied".equals(error)) {
                return new DeviceCodePoller.PollResult.Failed<>("Device authorization was denied.");
            }
            if (error != null) {
                return new DeviceCodePoller.PollResult.Failed<>("Device token request failed: " + error);
            }
            return new DeviceCodePoller.PollResult.Failed<>("Device token request failed (HTTP "
                + response.statusCode() + "): " + response.body());
        });
    }

    private HttpResponse<String> pollToken(Device device) throws IOException {
        if (config.deviceStyle() == DeviceCodeConfig.DeviceAuthStyle.OPENAI_CODEX) {
            var body = "{\"device_auth_id\":\"" + device.code()
                + "\",\"user_code\":\"" + device.userCode() + "\"}";
            return send(HttpRequest.newBuilder(URI.create(config.tokenUrl()))
                .header("accept", "application/json")
                .header("content-type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build());
        }
        var params = new LinkedHashMap<String, String>();
        params.put("grant_type", "urn:ietf:params:oauth:grant-type:device_code");
        params.put("client_id", config.clientId());
        params.put("device_code", device.code());
        return send(HttpRequest.newBuilder(URI.create(config.tokenUrl()))
            .header("accept", "application/json")
            .header("content-type", "application/x-www-form-urlencoded")
            .POST(HttpRequest.BodyPublishers.ofString(formEncode(params)))
            .build());
    }

    /** OpenAI Codex 第二段：把 device 轮询拿到的授权码换成 token。 */
    private OAuthCredential exchangeAuthorizationCode(String code, String verifier) throws IOException {
        if (verifier == null || config.exchangeUrl().isBlank()) {
            throw new IOException("OpenAI Codex device poll returned no code_verifier for the exchange.");
        }
        var params = new LinkedHashMap<String, String>();
        params.put("grant_type", "authorization_code");
        params.put("client_id", config.clientId());
        params.put("code", code);
        params.put("code_verifier", verifier);
        params.put("redirect_uri", config.exchangeRedirectUri());
        return parseCredential(parseJson(send(HttpRequest.newBuilder(URI.create(config.exchangeUrl()))
            .header("accept", "application/json")
            .header("content-type", "application/x-www-form-urlencoded")
            .POST(HttpRequest.BodyPublishers.ofString(formEncode(params)))
            .build())));
    }

    // ── Response parsing / HTTP helpers ─────────────────────────────────

    private OAuthCredential parseCredential(JsonNode node) throws IOException {
        var access = text(node, "access_token");
        if (access == null) {
            access = text(node, "key");
        }
        if (access == null) {
            throw new IOException("OAuth token response carries no access token");
        }
        var refresh = text(node, "refresh_token");
        long expiresIn = node.has("expires_in") ? node.get("expires_in").asLong() : -1;
        long expiresAt = expiresIn > 0
            ? Instant.now().getEpochSecond() + expiresIn : Long.MAX_VALUE;
        return new OAuthCredential(access, refresh == null ? "" : refresh, expiresAt,
            text(node, "base_url"));
    }

    private static JsonNode parseJson(HttpResponse<String> response) throws IOException {
        try {
            return JSON.readTree(response.body());
        } catch (tools.jackson.core.JacksonException e) {
            throw new IOException("OAuth response is not valid JSON", e);
        }
    }

    private static JsonNode tryParseJson(HttpResponse<String> response) {
        try {
            return JSON.readTree(response.body());
        } catch (tools.jackson.core.JacksonException e) {
            return JSON.getNodeFactory().objectNode();
        }
    }

    private static String text(JsonNode node, String field) {
        return node.hasNonNull(field) ? node.get(field).asText() : null;
    }

    private HttpResponse<String> send(HttpRequest request) throws IOException {
        try {
            return http.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Token request interrupted", e);
        }
    }

    private static String formEncode(Map<String, String> params) {
        var sb = new StringBuilder();
        for (var entry : params.entrySet()) {
            if (entry.getValue() == null || entry.getValue().isBlank()) {
                continue;
            }
            if (!sb.isEmpty()) {
                sb.append('&');
            }
            sb.append(encode(entry.getKey())).append('=').append(encode(entry.getValue()));
        }
        return sb.toString();
    }

    private static String encode(String value) {
        return URLEncoder.encode(value == null ? "" : value, StandardCharsets.UTF_8);
    }

    private static void openBrowser(String url) {
        browserOpener.open(url);
    }

    private static void openDesktop(String url) {
        try {
            if (Desktop.isDesktopSupported()
                    && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(URI.create(url));
            }
        } catch (Exception ignored) {
            // 无桌面环境时用户手动打开
        }
    }
}
