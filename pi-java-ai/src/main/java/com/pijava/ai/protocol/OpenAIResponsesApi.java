package com.pijava.ai.protocol;

import java.util.concurrent.SubmissionPublisher;

import com.openai.client.OpenAIClient;
import com.openai.client.okhttp.OpenAIOkHttpClient;
import com.openai.models.responses.ResponseCreateParams;

import com.pijava.ai.api.ApiOptions;
import com.pijava.ai.api.GrammarInputProperties;
import com.pijava.ai.api.ProviderHooks;
import com.pijava.ai.api.StreamRequest;
import com.pijava.ai.catalog.CompatResolver;
import com.pijava.ai.http.ProviderRetry;
import com.pijava.ai.stream.StreamEvent;

/**
 * OpenAI Responses 协议适配器（对齐 pi {@code openai} provider 的
 * {@code openai-responses} 协议）。
 *
 * <p>Responses API 是 OpenAI 面向 Agent 场景的新标准：单独的 reasoning 内容通道、
 * 服务端 {@code previous_response_id} 会话亲和、原生 prompt cache 控制。相比
 * Chat Completions 的关键差异集中在请求构建与事件映射，均由
 * {@link ResponsesMessageConverter} / {@link ResponsesStreamProcessor} 承担。</p>
 */
public final class OpenAIResponsesApi extends AbstractChatApi {

    /**
     * pi {@code openai-responses.ts:42}：{@code isChatGPTSignIn} 的官方 baseUrl
     * 严格相等值（也是本车道的默认 baseUrl，pi {@code providers/openai.ts:11}）。
     */
    private static final String OPENAI_OFFICIAL_BASE_URL = "https://api.openai.com/v1";

    @Override
    public String apiName() {
        return "openai-responses";
    }

    private final OpenAIClient client;
    private final ResponsesOptions responsesOptions;

    /** A-14：初始请求获取的重试选项。 */
    private final ProviderRetry.Options providerRetry;

    /** B240：构造期解析的凭证值（{@link #isChatGptSignIn} 分类器用）。 */
    private final String apiKey;

    /** Create an adapter for the given options (key from {@code OPENAI_API_KEY}). */
    public OpenAIResponsesApi(ApiOptions options) {
        this(options, "OPENAI_API_KEY");
    }

    /**
     * Create an adapter, resolving the API key from an env var.
     *
     * @param options     API options (apiKey or env var required)
     * @param apiKeyEnvVar the environment variable holding the API key
     */
    public OpenAIResponsesApi(ApiOptions options, String apiKeyEnvVar) {
        String apiKey = resolveApiKey(options, apiKeyEnvVar);
        String baseUrl = options.baseUrl() != null && !options.baseUrl().isBlank()
            ? options.baseUrl() : OPENAI_OFFICIAL_BASE_URL;
        // A-14（G1）：SDK 内置重试关到 0，初始请求由 ProviderRetry 独占。
        var clientBuilder = OpenAIOkHttpClient.builder()
            .apiKey(apiKey).baseUrl(baseUrl).maxRetries(0);
        // docs/14 B266＋D-P1：identity 最低层，models.json/model/request 头覆盖；
        // 两表在本模块合并后一次性交给 builder。
        putRequestHeaders(options, clientBuilder::putHeader);
        this.client = clientBuilder.build();
        this.providerRetry = ProviderRetry.optionsOf(options);
        this.responsesOptions = ResponsesOptions.from(options);
        this.baseUrl = baseUrl;
        this.apiKey = apiKey;
        // docs/17（B248）：pi 请求面三钩（openai-responses.ts:174/shared:600 族）。
        this.payloadHook = ProviderHooks.payloadHookOf(options);
        this.responseHook = ProviderHooks.responseHookOf(options);
        this.streamEventHook = ProviderHooks.streamEventHookOf(options);
    }

    /** docs/17（B248）：pi {@code onPayload}（openai-responses.ts:174）——null ≙ undefined。 */
    private final ProviderHooks.PayloadHook payloadHook;

    /** docs/17（B248）：pi {@code onResponse}——null ≙ undefined。 */
    private final ProviderHooks.ResponseHook responseHook;

    /** docs/17（B248）：pi {@code onProviderStreamEvent}（shared:600）——null ≙ undefined。 */
    private final ProviderHooks.StreamEventHook streamEventHook;

    /** 包 B103：解析后的 base URL（openrouter 探测用）。 */
    private final String baseUrl;

    /**
     * pi {@code openai-responses.ts:40-46} 的 {@code isChatGPTSignIn}：provider 为
     * {@code "openai"}、走官方 baseUrl、凭证又不是 {@code sk-} 前缀 ⇒ Sign in with
     * ChatGPT 订阅 access token（{@code providers/openai.ts:25-26} 的 oauth 车道）。
     *
     * <p>为真时 Responses API 拒绝四个请求字段，由
     * {@link ResponsesMessageConverter} 按 {@code omitUnsupportedFields} 门裁掉
     * （pi {@code :329/:335-336/:340-345}）：{@code prompt_cache_retention}、
     * {@code prompt_cache_options}、{@code max_output_tokens}、{@code temperature}。
     * 严格相等，不做 trim/大小写/尾斜杠归一（pi 逐字）；{@code prompt_cache_key}
     * 不在裁剪列（pi {@code :334} 无门）。</p>
     *
     * <p>⚠️ key 取构造期<b>解析值</b>（options 优先、env 回落）而非 options 原文：
     * 生产链路上 env {@code OPENAI_API_KEY} 由凭证解析层（{@code auth.Credentials}，
     * 对应 pi {@code envApiKeyAuth}）在进车道前解析进 options，两者等价；直造 SDK 的
     * 旁路形状下解析值与 pi 上游行为一致（见 docs/17 §3.1）。解析值不可能为 null/blank
     * （{@code resolveAuth} 取不到即抛），null/blank 判 false 只是防御。</p>
     */
    static boolean isChatGptSignIn(String provider, String baseUrl, String apiKey) {
        return "openai".equals(provider)
            && OPENAI_OFFICIAL_BASE_URL.equals(baseUrl)
            && apiKey != null && !apiKey.isBlank()
            && !apiKey.startsWith("sk-");
    }

    @Override
    protected void streamInternal(StreamRequest request,
                                  SubmissionPublisher<StreamEvent> publisher) {
        // pi openai-responses.ts:74：`supportsStrictMode: model.compat?.supportsStrictMode ?? false`
        // —— 本车道的缺省是**不发** strict 键（azure 侧相反，见该车道）。
        // 包 A7：缺省由**这里**喂进解析器，转换器只消费（原 docs/53 §4.1）。
        var compat = CompatResolver.forResponses(request.model(), false);
        // 原 docs/69（pi openai-responses.ts:147-150）：grammar 能力表请求起点一次算出。
        var grammarProperties = GrammarInputProperties.create(
            com.pijava.ai.api.Transcripts.getDeclaredTools(
                com.pijava.ai.api.Transcripts.resolveTranscript(
                    request.transcript(), compat).messages()),
            Boolean.TRUE.equals(compat.supportsOpenAIGrammarTools()));
        // B240（pi openai-responses.ts:329）：Sign in with ChatGPT 订阅 token 裁掉
        // Responses 拒收的四个字段（分类器在构造期凭证＋本请求模型/provider 上判）。
        boolean omitUnsupportedFields =
            isChatGptSignIn(request.modelId().provider(), baseUrl, apiKey);
        var params = ResponsesMessageConverter.buildParams(
            request, responsesOptions, request.modelId().modelName(), apiName(), compat,
            grammarProperties, omitUnsupportedFields,
            // B103（docs/52，pi openai-responses.ts:159）：cacheSessionId 门 —— retention=none
            // 时连亲和头也不发（头无 send 开关，门只此一道）。
            SessionAffinityHeaders.responses(
                responsesOptions.cacheRetention() == ResponsesOptions.CacheRetention.NONE
                    ? null : responsesOptions.sessionId(),
                compat.sessionAffinityFormat(), request.modelId().provider(), baseUrl));
        // docs/17（pi :174-177 逐字）：载荷构建后、HTTP 前；非 null 返回 ⇒ 替换。
        if (payloadHook != null) {
            var next = payloadHook.onPayload(params, request.model());
            if (next != null) {
                params = ProviderHooks.requirePayloadType(next, ResponseCreateParams.class);
            }
        }
        // A-14（R7）：只包初始请求获取。获取动作放进 processor 的车道 try 内
        // （supplier 里），获取期 HTTP 错误才会落 pi 的带前缀 catch（原 docs/48 §5.3）。
        // docs/17：withRawResponse 拿 status/headers，成功获取后、流消费前 fire onResponse。
        final var finalParams = params; // 替换臂后 lambda 捕获需要 effectively final
        ResponsesStreamProcessor.process(
            () -> {
                var rawResponse = ProviderRetry.retryWithFailedResponse(
                    () -> client.withRawResponse().responses().createStreaming(finalParams),
                    ProviderRetry::ofOpenAi, providerRetry,
                    ProviderHooks.failedResponseReporter(responseHook, request.model()));
                if (responseHook != null) {
                    responseHook.onResponse(rawResponse.statusCode(),
                        ProviderHooks.flattenHeaders(rawResponse.headers().names(),
                            rawResponse.headers()::values),
                        request.model());
                }
                return rawResponse.parse();
            },
            publisher, request.model(), grammarProperties,
            e -> formatResponseError(e, request.modelId().provider()),
            streamEventHook);
    }

    /**
     * #108（pi {@code openai-responses.ts:165-172}）：启用 mid-conversation effort 时，
     * 产出消息盖 {@code configuration_update} 的 effort，供下一轮历史回放。门与请求构建
     * 完全共用 {@link ResponsesMessageConverter#configurationUpdateEffort}。
     */
    @Override
    protected String providerThinkingLevel(StreamRequest request) {
        if (request.model() == null || request.modelId() == null) {
            return null;
        }
        var compat = CompatResolver.forResponses(request.model(), false);
        boolean chatGptSignIn =
            isChatGptSignIn(request.modelId().provider(), baseUrl, apiKey);
        var level = ResponsesMessageConverter.effectiveLevel(request, responsesOptions);
        return ResponsesMessageConverter.configurationUpdateEffort(
            request.model(), compat, level, chatGptSignIn).orElse(null);
    }

    /**
     * pi {@code openai-responses.ts:222-230}：{@code `<Provider> API error`} 前缀
     * （provider 为 {@code "openai"} 时首字母大写，其余原样）＋错误体归一；
     * 含订阅共享用量码时另起一行追加 ChatGPT 用量链接（{@code :34}）。
     */
    private static String formatResponseError(Throwable error, String provider) {
        // pi 模板对 null provider 会拼出 "null API error"；models.json 的 responses
        // 模型 provider 恒有值，null 是测试/兜底形状 ⇒ 不给前缀（等价 pi 的 undefined 分支）。
        String prefix = provider == null ? null
            : "openai".equals(provider) ? "OpenAI API error" : provider + " API error";
        String message =
            com.pijava.ai.utils.ProviderErrors.format(
                com.pijava.ai.utils.ProviderErrors.fromOpenAi(error), prefix);
        if (message.contains("subscription_sharing_usage_limit_exceeded")) {
            message += "\nCheck your ChatGPT usage: https://chatgpt.com/settings/usage";
        }
        return message;
    }
}
