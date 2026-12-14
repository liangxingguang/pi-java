package com.pijava.ai.protocol;

import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * Google AI Ultra plan 端点（{@code :createPerUserQuota}）的错误响应 → 用户可读文案。
 * 对齐 pi {@code api/google-interactions-errors.ts}（全文逐条移植）。
 *
 * <p>文案永远是 Google 自己的文本，缺行动指引时补一条提示（重新登录 / 升级 / 换模型）。
 * 只有 429 需要重试裁决：每分钟限流可重试；月度配额（全部 plan 模型共享一个池）与
 * plan 不含的模型必须立刻失败。其它状态码走共享重试规则本来也不会重试。</p>
 *
 * <p>响应体有三种形状：JSON 对象、{@code google.rpc.Status} 数组（401 与网关 403）、
 * 以及流式请求的 SSE {@code event: error} 帧。</p>
 */
final class GoogleInteractionsErrors {

    /** 用户看到的文案，以及该请求是否立刻失败（不进共享重试规则）。 */
    record GoogleInteractionsError(String message, boolean failureFinal) {}

    private static final ObjectMapper JSON = JsonMapper.builder().build();

    private static final String UPGRADE_URL = "https://ai.dev/ultra";
    private static final String GUIDE_URL = "https://ai.dev/connect";
    private static final String SIGN_IN_AGAIN = "Run /login to sign in again.";
    // Google 在没有重置时间时会发一个很短的默认 Retry-After（如 30s）；只有更长的才是重置。
    private static final int MIN_RESET_SECONDS = 300;

    /** Google 的配额文案，如 "You've reached your monthly Google AI Ultra allowance in third-party apps. ..."。 */
    private static final Pattern ALLOWANCE_MESSAGE =
        Pattern.compile("reached (?:your monthly|today's) .*?(?:allowance|limit)", Pattern.CASE_INSENSITIVE);
    private static final Pattern SANITIZED_LIMIT = Pattern.compile(
        "rate limit exceeded(?: for model \\S+)? \\((?:limit: (\\d+) )?(?:tokens|requests|usage|allowance) per (?:month|day)\\)",
        Pattern.CASE_INSENSITIVE);
    private static final Pattern NOT_SUPPORTED_FOR_QUOTA = Pattern.compile(
        "not supported for per-user quota|(?:isn't|aren't) supported for this request",
        Pattern.CASE_INSENSITIVE);
    private static final Pattern INSUFFICIENT_SCOPES = Pattern.compile(
        "insufficient authentication scopes", Pattern.CASE_INSENSITIVE);

    private GoogleInteractionsErrors() {}

    /** 分类一个非 2xx 响应：Google 的文案 + 提示，以及 429 是否必须不重试。 */
    static GoogleInteractionsError classify(
            int status, Map<String, List<String>> headers, String body, String modelId) {
        ErrorBody error = parseErrorBody(body);

        if (status == 429) {
            RateLimit limit = classifyRateLimit(error, headers);
            return switch (limit.kind()) {
                case PER_MINUTE -> new GoogleInteractionsError(joinMessage(status, error.message(), null), false);
                case NOT_ON_PLAN -> new GoogleInteractionsError(
                    joinMessage(status, error.message(), notOnPlan(modelId)), true);
                case ALLOWANCE -> {
                    String resetsIn = limit.resetSeconds() == null
                        ? null : formatDuration(limit.resetSeconds());
                    String learnMore = "Learn more: " + GUIDE_URL;
                    // Google 的文本保留为解释；只补它缺的重置时间与指南链接。
                    // 不给换模型/升级链接：全部 plan 模型共享配额（Google 品牌规范）。
                    // Google 的措辞与 "Monthly Google AI Ultra allowance reached" 都标记消息
                    // 为 pi agent 级重试（utils/retry.ts）的不可重试。
                    String hint = limit.explained()
                        ? joinNonEmpty(resetsIn == null ? null : "Resets in " + resetsIn + ".", learnMore)
                        : "Monthly Google AI Ultra allowance reached"
                            + (resetsIn == null ? "" : " (resets in " + resetsIn + ")")
                            + ". Use a Gemini API key until then. " + learnMore;
                    yield new GoogleInteractionsError(joinMessage(status, error.message(), hint), true);
                }
            };
        }
        return new GoogleInteractionsError(
            joinMessage(status, error.message(), hintFor(status, error, modelId)), false);
    }

    private static String joinMessage(int status, String googleMessage, String hint) {
        return joinNonEmpty(String.valueOf(status), googleMessage, hint);
    }

    private static String joinNonEmpty(String... parts) {
        return String.join(" ", java.util.Arrays.stream(parts)
            .filter(p -> p != null && !p.isEmpty()).toList());
    }

    /** 429 属于哪一类，按 Google 合作伙伴文档（errors-and-limit）的分类器。 */
    private enum RateLimitKind { PER_MINUTE, NOT_ON_PLAN, ALLOWANCE }

    private record RateLimit(RateLimitKind kind, boolean explained, Integer resetSeconds) {
        static RateLimit of(RateLimitKind kind) {
            return new RateLimit(kind, false, null);
        }
    }

    private static RateLimit classifyRateLimit(ErrorBody error, Map<String, List<String>> headers) {
        Integer wait = firstHeaderSeconds(headers, "retry-after");
        boolean allowanceMessage = error.message() != null
            && ALLOWANCE_MESSAGE.matcher(error.message()).find();
        java.util.regex.Matcher sanitized = null;
        if (error.message() != null) {
            java.util.regex.Matcher matcher = SANITIZED_LIMIT.matcher(error.message());
            if (matcher.find()) {
                sanitized = matcher;
            }
        }
        // 没有重试时间的升级档位文案 ⇒ plan 之外模型/功能的零限额答复。
        boolean upgradeOnly = error.message() != null
            && error.message().contains("Please upgrade your tier")
            && !error.message().contains("Please retry in")
            && wait == null;
        if ((sanitized != null && "0".equals(sanitized.group(1)))
            || (!allowanceMessage && (error.quotaLimit() != null && error.quotaLimit() == 0 || upgradeOnly))) {
            return RateLimit.of(RateLimitKind.NOT_ON_PLAN);
        }
        boolean longWait = wait != null && wait >= MIN_RESET_SECONDS;
        if (allowanceMessage || sanitized != null || Boolean.TRUE.equals(error.quotaAllowance()) || longWait) {
            return new RateLimit(RateLimitKind.ALLOWANCE, allowanceMessage, longWait ? wait : null);
        }
        return RateLimit.of(RateLimitKind.PER_MINUTE);
    }

    private static String hintFor(int status, ErrorBody error, String modelId) {
        String m = error.message() == null ? "" : error.message();
        if (status == 400 && NOT_SUPPORTED_FOR_QUOTA.matcher(m).find()) {
            return notOnPlan(modelId);
        }
        if (status == 401) {
            return SIGN_IN_AGAIN;
        }
        // 平铺错误体不带 ErrorInfo，Google 的分类器也按文案匹配。
        if (status == 403
            && ("ACCESS_TOKEN_SCOPE_INSUFFICIENT".equals(error.reason()) || INSUFFICIENT_SCOPES.matcher(m).find())) {
            return SIGN_IN_AGAIN;
        }
        // 我们项目的 API 被停用或客户端被封（kill switch）；用户无法修复。
        if (status == 403
            && ("SERVICE_DISABLED".equals(error.reason()) || m.contains("oauth client is not authorized"))) {
            return "The Google AI Ultra plan is currently unavailable in Pi.";
        }
        if (status == 402 || status == 403) {
            return "Your Google account does not have an eligible Google AI Ultra plan. Upgrade at "
                + UPGRADE_URL + ", or use a Gemini API key.";
        }
        return null;
    }

    /** "is not available on the Google AI Ultra plan" 标记消息为 pi agent 级重试不可重试。 */
    private static String notOnPlan(String modelId) {
        return modelId + " is not available on the Google AI Ultra plan. Choose another model.";
    }

    /** 秒数 → "12d 4h"、"5h 18m" 或 "7m"，向上取整到整分。 */
    private static String formatDuration(int seconds) {
        int totalMinutes = Math.ceilDiv(seconds, 60);
        int days = totalMinutes / 1440;
        int hours = (totalMinutes % 1440) / 60;
        int minutes = totalMinutes % 60;
        if (days > 0) {
            return days + "d " + hours + "h";
        }
        return hours > 0 ? hours + "h " + minutes + "m" : minutes + "m";
    }

    /** 从三种体形状中读取 message、ErrorInfo.reason 与配额违规；读不出回落原文。 */
    private static ErrorBody parseErrorBody(String body) {
        if (body == null) {
            return new ErrorBody("", null, null, null);
        }
        String trimmed = body.trim();
        String json = trimmed.startsWith("[") || trimmed.startsWith("{")
            ? trimmed
            : trimmed.lines()
                .filter(line -> line.startsWith("data:"))
                .findFirst()
                .map(line -> line.substring(5).trim())
                .orElse(null);
        JsonNode parsed;
        try {
            parsed = JSON.readTree(json == null ? "" : json);
        } catch (RuntimeException e) {
            return new ErrorBody(trimmed, null, null, null);
        }
        JsonNode first = parsed.isArray() && !parsed.isEmpty() ? parsed.get(0) : parsed;
        JsonNode error = first == null || !first.isObject() ? null : first.path("error");
        if (error == null || !error.has("message") || !error.path("message").isString()) {
            return new ErrorBody(trimmed, null, null, null);
        }
        String message = error.path("message").asString();
        String reason = null;
        Long quotaLimit = null;
        Boolean quotaAllowance = null;
        JsonNode details = error.path("details");
        if (details.isArray()) {
            for (JsonNode detail : details) {
                String type = detail.path("@type").asString("");
                if (type.endsWith("google.rpc.ErrorInfo")) {
                    reason = detail.path("reason").isString() ? detail.path("reason").asString() : null;
                } else if (type.endsWith("google.rpc.QuotaFailure") && detail.path("violations").isArray()) {
                    JsonNode violation = pickViolation(detail.path("violations"));
                    if (!violation.isMissingNode() && !violation.isNull()) {
                        quotaAllowance = isAllowanceViolation(violation);
                        JsonNode value = violation.path("quotaValue");
                        if (value.isNumber()) {
                            quotaLimit = value.asLong();
                        } else if (value.isString() && !value.asString().isBlank()) {
                            try {
                                quotaLimit = Long.parseLong(value.asString().trim());
                            } catch (NumberFormatException ignored) {
                                // int64 以字符串承载；非数字回落无 limit。
                            }
                        }
                    }
                }
            }
        }
        return new ErrorBody(message, reason, quotaAllowance, quotaLimit);
    }

    /** 配额违规取月度那条（Month/Per30Days/Week/PerDay），没有则取第一条。 */
    private static JsonNode pickViolation(JsonNode violations) {
        JsonNode first = null;
        for (JsonNode violation : violations) {
            if (isAllowanceViolation(violation)) {
                return violation;
            }
            if (first == null) {
                first = violation;
            }
        }
        return first == null ? JSON.missingNode() : first;
    }

    private static boolean isAllowanceViolation(JsonNode violation) {
        String quotaId = violation.path("quotaId").isString() ? violation.path("quotaId").asString() : null;
        return quotaId != null
            && (quotaId.contains("Month") || quotaId.contains("Per30Days")
                || quotaId.contains("Week") || quotaId.contains("PerDay"));
    }

    private static Integer firstHeaderSeconds(Map<String, List<String>> headers, String name) {
        if (headers == null) {
            return null;
        }
        for (var entry : headers.entrySet()) {
            if (!entry.getKey().equalsIgnoreCase(name) || entry.getValue() == null || entry.getValue().isEmpty()) {
                continue;
            }
            try {
                int value = Integer.parseInt(entry.getValue().getFirst().trim());
                return value >= 0 ? value : null;
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    /** 解析出的错误体：message、ErrorInfo.reason、QuotaFailure 违规（allowance 标记与 limit）。 */
    private record ErrorBody(String message, String reason, Boolean quotaAllowance, Long quotaLimit) {
        ErrorBody {
            if (message == null) {
                message = "";
            }
        }
    }
}
