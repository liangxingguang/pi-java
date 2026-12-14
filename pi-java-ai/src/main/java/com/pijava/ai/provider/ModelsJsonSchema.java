package com.pijava.ai.provider;

import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import tools.jackson.databind.annotation.JsonDeserialize;
import tools.jackson.databind.annotation.JsonPOJOBuilder;

/**
 * Raw models.json provider/model definitions at the JSON boundary (Jackson).
 *
 * <p>Field names follow pi's models.json schema (model-config.ts). Unknown
 * fields are ignored so pi configs round-trip. Provider identity comes from
 * the map key in the {@code providers} object, not from a field.</p>
 */
public final class ModelsJsonSchema {

    private ModelsJsonSchema() {}

    /** Root: {@code {"providers": {"<id>": {...}}}}. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Root(@JsonProperty("providers") Map<String, ProviderDef> providers) {}

    /** One provider entry. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ProviderDef(
        @JsonProperty("name") String name,
        @JsonProperty("baseUrl") String baseUrl,
        @JsonProperty("apiKey") String apiKey,
        @JsonProperty("api") String api,
        @JsonProperty("models") List<ModelDef> models,
        @JsonProperty("headers") Map<String, String> headers,
        @JsonProperty("modelOverrides") Map<String, ModelOverrideDef> modelOverrides,
        @JsonProperty("compat") CompatDef compat
    ) {}

    /**
     * One entry of a provider's {@code modelOverrides}: topmost per-model
     * layer (pi {@code model-config.ts:189-209}, applied after models[] upsert).
     * Every component is nullable — absent means keep the merged value.
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ModelOverrideDef(
        @JsonProperty("name") String name,
        @JsonProperty("reasoning") Boolean reasoning,
        @JsonProperty("thinkingLevelMap") Map<String, String> thinkingLevelMap,
        @JsonProperty("input") List<String> input,
        @JsonProperty("cost") Cost cost,
        @JsonProperty("promptCache") Map<String, Double> promptCache,
        @JsonProperty("contextWindow") Integer contextWindow,
        @JsonProperty("maxTokens") Integer maxTokens,
        @JsonProperty("samplingParams") Map<String, Object> samplingParams,
        @JsonProperty("headers") Map<String, String> headers,
        @JsonProperty("compat") CompatDef compat,
        // 批 3a（provider-composer.ts applyModelOverride:190-204）：
        @JsonProperty("inputLimits") InputLimitsDef inputLimits,
        @JsonProperty("samplingParamsByThinkingLevel")
            Map<String, Map<String, Object>> samplingParamsByThinkingLevel,
        @JsonProperty("rank") Integer rank,
        @JsonProperty("label") String label
    ) {
        /** Pre-A04 shape: rank/label absent. */
        public ModelOverrideDef(String name, Boolean reasoning,
                                Map<String, String> thinkingLevelMap, List<String> input,
                                Cost cost, Map<String, Double> promptCache,
                                Integer contextWindow, Integer maxTokens,
                                Map<String, Object> samplingParams,
                                Map<String, String> headers, CompatDef compat,
                                InputLimitsDef inputLimits,
                                Map<String, Map<String, Object>> samplingParamsByThinkingLevel) {
            this(name, reasoning, thinkingLevelMap, input, cost, promptCache,
                contextWindow, maxTokens, samplingParams, headers, compat,
                inputLimits, samplingParamsByThinkingLevel, null, null);
        }
    }

    /** One model definition. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ModelDef(
        @JsonProperty("id") String id,
        @JsonProperty("name") String name,
        @JsonProperty("api") String api,
        @JsonProperty("baseUrl") String baseUrl,
        @JsonProperty("reasoning") Boolean reasoning,
        @JsonProperty("input") List<String> input,
        @JsonProperty("cost") Cost cost,
        @JsonProperty("contextWindow") Integer contextWindow,
        @JsonProperty("maxTokens") Integer maxTokens,
        @JsonProperty("headers") Map<String, String> headers,
        @JsonProperty("samplingParams") Map<String, Object> samplingParams,
        @JsonProperty("compat") CompatDef compat,
        @JsonProperty("thinkingLevelMap") Map<String, String> thinkingLevelMap,
        // 批 3a（#86/#90/#91，model-config.ts:40-64 同一 schema 件）：
        @JsonProperty("promptCache") Map<String, Double> promptCache,
        @JsonProperty("inputLimits") InputLimitsDef inputLimits,
        @JsonProperty("samplingParamsByThinkingLevel")
            Map<String, Map<String, Object>> samplingParamsByThinkingLevel,
        @JsonProperty("rank") Integer rank,
        @JsonProperty("label") String label
    ) {
        /** Pre-A04 shape: rank/label absent. */
        public ModelDef(String id, String name, String api, String baseUrl,
                        Boolean reasoning, List<String> input, Cost cost,
                        Integer contextWindow, Integer maxTokens,
                        Map<String, String> headers, Map<String, Object> samplingParams,
                        CompatDef compat, Map<String, String> thinkingLevelMap,
                        Map<String, Double> promptCache, InputLimitsDef inputLimits,
                        Map<String, Map<String, Object>> samplingParamsByThinkingLevel) {
            this(id, name, api, baseUrl, reasoning, input, cost, contextWindow, maxTokens,
                headers, samplingParams, compat, thinkingLevelMap, promptCache,
                inputLimits, samplingParamsByThinkingLevel, null, null);
        }
    }

    /**
     * Per-model provider compatibility flags (pi {@code Model.compat}).
     *
     * <p>Listed explicitly so the key is a **known** one: while these records ignore unknown
     * properties, an unlisted {@code compat} would be swallowed silently and the flag would
     * appear to do nothing (原 docs/31 §8.34.2-6, 决策 2). Unknown properties *inside* {@code compat}
     * are still ignored — that is deliberate: it lets a pi models.json round-trip, and it is
     * safer than turning {@code ignoreUnknown} off globally (which would make any typo in a
     * user's models.json a hard error).</p>
     *
     * @param allowEmptySignature whether a thinking block may be replayed with an empty signature
     *                            (Anthropic lane). Absent ⇒ {@code false}
     * @param requiresReasoningContentOnAssistantMessages whether assistant history must always
     *                            carry {@code reasoning_content}, filled with {@code ""} when
     *                            there is no reasoning to send (pi
     *                            {@code openai-completions.ts:1356-1362}). ⚠️ **Three-state**:
     *                            absent ⇒ auto-detect from provider/baseUrl, and only an explicit
     *                            value overrides the detection (pi's {@code getCompat} is
     *                            {@code explicit ?? detected})
     * @param supportsFinishReason whether a stream ending without any {@code finish_reason} is an
     *                            error (pi {@code openai-completions.ts:685-692}). ⚠️ **Two-state
     *                            with default {@code true}** — the opposite direction to
     *                            {@code allowEmptySignature}: pi's detected value is the constant
     *                            {@code true} ({@code detectCompat:1640}), so an absent key means
     *                            "strict", and only an explicit {@code false} relaxes it
     * @param forceAdaptiveThinking whether the Anthropic lane uses adaptive thinking
     *                            ({@code {type:"adaptive"}} ＋ {@code output_config.effort}) instead
     *                            of budget-based ({@code {type:"enabled", budget_tokens}})
     *                            (pi {@code anthropic-messages.ts:878, 1165}). ⚠️ **Two-state with
     *                            default {@code false}** — pi's test is {@code === true}, so an
     *                            absent key and {@code false} are indistinguishable
     * @param supportsMidConvoSystemMessages whether mid-conversation system messages are kept
     *                            instead of folded into the leading one (pi {@code types.ts:731}).
     *                            ⚠️ **Three-state**: the generated catalogue turns it on for
     *                            capable models, so an absent key is not the same as an explicit
     *                            {@code false} (writing {@code false} wins over the catalogue)
     * @param supportsMidConvoToolAdditions whether a mid-conversation system message may carry its
     *                            own {@code tools} (completions lane, Kimi shape). Absent ⇒
     *                            {@code false} — pi's read points test {@code === true}
     * @param supportsMidConvoToolChanges whether the Anthropic lane may emit mid-conversation
     *                            {@code tool_addition}/{@code tool_removal} blocks (pi
     *                            {@code types.ts:832}). ⚠️ 形状在 {@code b271b0a52} 换过：
     *                            {@code tool_addition} 现为**定义内联**
     *                            （{@code {type:"tool_definition", definition}}，beta
     *                            {@code inline-tools-2026-09-15}）。Absent ⇒ {@code false}
     * @param supportsAdditionalTools Responses lanes: message-anchored {@code additional_tools}
     *                            items. Absent ⇒ {@code false}
     * @param supportsToolSearch Responses lanes: the client-executed {@code tool_search} pair used
     *                            when {@code additional_tools} is unavailable. Absent ⇒ {@code false}
     * @param supportsTemperature whether the Anthropic lane may send {@code temperature} (pi
     *                            {@code anthropic-messages.ts:1105-1110}). ⚠️ **Two-state with
     *                            default {@code true}** — same shape as {@code supportsFinishReason}:
     *                            the value pi detects is the constant {@code true}, and the
     *                            generated catalogue writes {@code false} for the Opus 4.7+
     *                            generation, so only an explicit {@code false} suppresses it
     * @param maxTokensField which request field carries the output cap —
     *                            {@code "max_tokens"} or {@code "max_completion_tokens"} (pi
     *                            {@code openai-completions.ts:836-841}). ⚠️ **Three-state**: absent
     *                            ⇒ detected from the provider/baseUrl. An unknown string is a hard
     *                            error (see {@code ModelsJsonConfig.compatOf}) — a typo here would
     *                            silently change the wire
     * @param supportsStore whether the completions lane explicitly opts out of server-side
     *                            retention by sending {@code store:false} (pi
     *                            {@code openai-completions.ts:832-834}). Absent ⇒ detected
     * @param supportsDeveloperRole whether the leading instruction message uses
     *                            {@code role:"developer"} for reasoning models (pi
     *                            {@code openai-completions.ts:1225}). Absent ⇒ detected
     * @param supportsStrictMode Responses lanes: whether function tools carry {@code strict}
     *                            (pi {@code openai-responses.ts:74} {@code ?? false},
     *                            {@code azure-openai-responses.ts:296} {@code ?? true}). ⚠️ Absent
     *                            ⇒ **the lane's** default — the two responses lanes disagree, so
     *                            this key stays three-state
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record CompatDef(
        @JsonProperty("allowEmptySignature") Boolean allowEmptySignature,
        @JsonProperty("requiresReasoningContentOnAssistantMessages")
        Boolean requiresReasoningContentOnAssistantMessages,
        @JsonProperty("supportsFinishReason") Boolean supportsFinishReason,
        @JsonProperty("forceAdaptiveThinking") Boolean forceAdaptiveThinking,
        @JsonProperty("supportsMidConvoSystemMessages") Boolean supportsMidConvoSystemMessages,
        @JsonProperty("supportsMidConvoToolAdditions") Boolean supportsMidConvoToolAdditions,
        @JsonProperty("supportsMidConvoToolChanges") Boolean supportsMidConvoToolChanges,
        @JsonProperty("supportsAdditionalTools") Boolean supportsAdditionalTools,
        @JsonProperty("supportsToolSearch") Boolean supportsToolSearch,
        @JsonProperty("supportsTemperature") Boolean supportsTemperature,
        @JsonProperty("maxTokensField") String maxTokensField,
        @JsonProperty("supportsStore") Boolean supportsStore,
        @JsonProperty("supportsDeveloperRole") Boolean supportsDeveloperRole,
        @JsonProperty("supportsStrictMode") Boolean supportsStrictMode,
        /** 包 A-01：{@code cacheRetention:"long"} 是否落成 Anthropic 的 {@code ttl:"1h"}；缺省 {@code true}。 */
        @JsonProperty("supportsLongCacheRetention") Boolean supportsLongCacheRetention,
        /** 包 A-01：是否把缓存断点挂到工具表末项；缺省 {@code true}。置 {@code false} 只撤工具那一处。 */
        @JsonProperty("supportsCacheControlOnTools") Boolean supportsCacheControlOnTools,
        /**
         * 包 A-10（pi {@code types.ts:725}）：顶层思考预算字段名，三值闭集
         * {@code "thinking_token_budget" | "thinking_budget" | "thinking_budget_tokens"}
         * （vLLM／Qwen／llama.cpp）。未知取值**响亮抛错**（同 {@code maxTokensField}）。
         */
        @JsonProperty("thinkingTokenBudgetField") String thinkingTokenBudgetField,
        /** 包 A-10（pi {@code types.ts:727}）：上一键的布尔别名，≙ {@code "thinking_token_budget"}。 */
        @JsonProperty("supportsThinkingTokenBudget") Boolean supportsThinkingTokenBudget,
        /**
         * 包 A-10 第 6 步（pi {@code types.ts:773-774}，{@code OpenAIResponsesCompat}）：
         * 端点是否接受 {@code max_output_tokens}；缺省 {@code true}。只有
         * {@code openai-responses} 车道读它 —— {@code azure-openai-responses} 的副本
         * **没有这道门**，故在本仓写 {@code false} 对 azure 无效（{@code 原 docs/57 §6 R8} 的
         * 第 6 步说明与 {@code ResponsesMessageConverter} 的车道名分支）。
         */
        @JsonProperty("supportsMaxOutputTokens") Boolean supportsMaxOutputTokens,
        /**
         * 包 A-09（pi {@code types.ts:696-707}）：思考开关的十一种线格形状；未知取值
         * **响亮抛错**（与 {@code maxTokensField} 同口径 —— 静默降级会静默改变线格，
         * pi 的 zod 联合同样拒绝未知取值）。缺省 ⇒ 按端点探测。
         */
        @JsonProperty("thinkingFormat") String thinkingFormat,
        /** 包 A-09（pi {@code types.ts:708}）：{@code chat-template} 形状的 kwargs 声明（值可为标量或 {@code {$var, omitWhenOff?}}）。 */
        @JsonProperty("chatTemplateKwargs") Map<String, Object> chatTemplateKwargs,
        /** 包 A-09（pi {@code types.ts:710}）：{@code baseten} 形状的 args 声明，形状同上一键。 */
        @JsonProperty("chatTemplateArgs") Map<String, Object> chatTemplateArgs,
        /** 包 A-09（pi {@code types.ts:680}）：端点是否吃 {@code reasoning_effort}；缺省按探测。 */
        @JsonProperty("supportsReasoningEffort") Boolean supportsReasoningEffort,
        /**
         * 包 A-02（pi {@code model-config.ts:101}、{@code types.ts:737}）：completions 线上
         * {@code cache_control} 的形状，单值闭集 {@code "anthropic"}；未知取值**响亮抛错**
         * （与 {@code maxTokensField} 同口径）。缺省 ⇒ 按端点探测（openrouter ＋ anthropic/*）。
         */
        @JsonProperty("cacheControlFormat") String cacheControlFormat,
        /**
         * 包 A-02（pi {@code model-config.ts:102}、{@code types.ts:860} 的
         * {@code OpenRouterRouting}）：原样发成请求体 {@code provider} 键的路由偏好表。
         * ⚠️ **纯透传**（不校验内部键）—— pi 的 TypeBox 对象同样不拒未知键，且值可空
         * （{@code sort.partition: null}）⇒ 用宽松的 {@code Map<String,Object>}，缺席保持
         * {@code null}（不归一成空表，原 docs/59 R6）。
         */
        @JsonProperty("openRouterRouting") Map<String, Object> openRouterRouting,
        /**
         * 包 B103（pi {@code types.ts:736-743/:789-798}）：anthropic/completions 车道是否
         * 从 {@code sessionId} 发会话亲和头。缺省 ⇒ 车道探测（openrouter 端点 true，否则 false）。
         */
        @JsonProperty("sendSessionAffinityHeaders") Boolean sendSessionAffinityHeaders,
        /**
         * 包 B103（pi {@code types.ts:123}）：亲和头形状，三值闭集
         * {@code "openai" | "openai-nosession" | "openrouter"}；未知串经
         * {@link com.pijava.ai.catalog.SessionAffinityFormat#parse} 落成缺席（车道探测）。
         */
        @JsonProperty("sessionAffinityFormat") String sessionAffinityFormat,
        /** 原 docs/66（pi {@code types.ts:826}）：Anthropic 车道是否接受 strict tool；缺省 {@code false}。 */
        @JsonProperty("supportsStrictTools") Boolean supportsStrictTools,
        /** 原 docs/69（pi {@code types.ts}: grammar 能力位）：是否支持 OpenAI custom tool 文法；缺省 ⇒ 门关。 */
        @JsonProperty("supportsOpenAIGrammarTools") Boolean supportsOpenAIGrammarTools,
        /**
         * 包 09（pi {@code types.ts:780-783}）：Anthropic 车道是否为每个工具声明
         * {@code eager_input_streaming}；缺省 {@code true}。置 {@code false} ⇒ 不发该字段，
         * 改挂 {@code fine-grained-tool-streaming-2025-05-14} beta 头。
         */
        @JsonProperty("supportsEagerToolInputStreaming") Boolean supportsEagerToolInputStreaming,
        /**
         * 包 09（pi {@code types.ts}、{@code openai-responses.ts:78}）：Responses 车道是否走
         * **显式** prompt cache（发 {@code prompt_cache_options}、不发 {@code prompt_cache_retention}）；
         * 缺省 {@code false}。
         */
        @JsonProperty("supportsExplicitPromptCacheMode") Boolean supportsExplicitPromptCacheMode,
        // ── B98（docs/51）：八字段 ──────────────────────────────────
        /** pi {@code requiresToolResultName}：tool 结果消息补 {@code name}。 */
        @JsonProperty("requiresToolResultName") Boolean requiresToolResultName,
        /** pi {@code requiresAssistantAfterToolResult}：tool 结果与 user 之间插桥消息。 */
        @JsonProperty("requiresAssistantAfterToolResult") Boolean requiresAssistantAfterToolResult,
        /** pi {@code requiresThinkingAsText}：thinking 块降级为普通文本块回放。 */
        @JsonProperty("requiresThinkingAsText") Boolean requiresThinkingAsText,
        /** pi {@code supportsUsageInStreaming}：发 stream_options.include_usage；缺省 true。 */
        @JsonProperty("supportsUsageInStreaming") Boolean supportsUsageInStreaming,
        /** pi {@code zaiToolStream}：有请求工具时发顶层 {@code tool_stream:true}。 */
        @JsonProperty("zaiToolStream") Boolean zaiToolStream,
        /** pi {@code vllmPriority}：顶层 {@code priority}（整数），显式-only。 */
        @JsonProperty("vllmPriority") Integer vllmPriority,
        /** pi {@code vercelGatewayRouting}：{@code providerOptions.gateway} 路由偏好。 */
        @JsonProperty("vercelGatewayRouting") VercelGatewayRoutingDef vercelGatewayRouting,
        /** pi {@code allowedFallbackModels}：Anthropic 服务端回退许可（≤3 条）。 */
        @JsonProperty("allowedFallbackModels") List<FallbackModelDef> allowedFallbackModels,
        /**
         * B99（pi {@code compat-schema.ts:466-472}）：精确模型传输是否支持
         * effort-only 系统消息（中途 effort marker）与 thinking binding 控制
         * （{@code block_binding}）。缺省 {@code false}，读点全写 {@code === true}。
         */
        @JsonProperty("supportsMidConvoEffort") Boolean supportsMidConvoEffort,
        // ── v1.6.0（P2b）：三个新键 ────────────────────────────────────
        /**
         * v1.6.0（pi {@code compat-schema.ts:239-244}）：只有 tool_calls 的 assistant
         * 回放消息是否必须发 {@code content:""} 而不是 {@code null}；缺省 {@code false}。
         */
        @JsonProperty("requiresNonNullAssistantContent") Boolean requiresNonNullAssistantContent,
        /**
         * v1.6.0（pi {@code compat-schema.ts:245-250}）：无工具的请求在历史含工具调用/结果时
         * 是否仍发 {@code "tools":[]}；缺省 {@code false}（整个键省略）。
         */
        @JsonProperty("requiresToolsWithToolHistory") Boolean requiresToolsWithToolHistory,
        /**
         * v1.6.0（pi {@code compat-schema.ts:192-194}）：{@code prompt_cache_key} 发送策略，
         * 三值闭集 {@code "auto" | "enabled" | "disabled"}；未知取值**响亮抛错**
         * （与 {@code maxTokensField} 同口径）。缺省 ≙ {@code "auto"}。
         */
        @JsonProperty("promptCacheKeyMode") String promptCacheKeyMode
    ) {

        /** pi {@code VercelGatewayRoutingSchema}（compat-schema.ts:151-169）。 */
        @JsonIgnoreProperties(ignoreUnknown = true)
        public record VercelGatewayRoutingDef(
            @JsonProperty("only") List<String> only,
            @JsonProperty("order") List<String> order
        ) {}

        /** pi {@code AnthropicAllowedFallbackModelSchema}（compat-schema.ts:171-179）。 */
        @JsonIgnoreProperties(ignoreUnknown = true)
        public record FallbackModelDef(
            @JsonProperty("provider") String provider,
            @JsonProperty("model") String model,
            @JsonProperty("cost") Cost cost
        ) {}
    }

    /**
     * pi {@code ModelInputLimitsSchema}（model-schema.ts:47-79）的边界 DTO。
     * 与领域类型 {@link com.pijava.ai.catalog.InputLimits} 分开：边界宽松（全 Integer 可空、
     * ignoreUnknown），转换在 {@link ModelsJsonConfig}。
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record InputLimitsDef(
        @JsonProperty("maxRequestBytes") Integer maxRequestBytes,
        @JsonProperty("images") ImageLimitsDef images
    ) {}

    /** pi {@code ModelImageInputLimits}。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ImageLimitsDef(
        @JsonProperty("resize") ResizeDef resize,
        @JsonProperty("maxPerMessage") Integer maxPerMessage,
        @JsonProperty("maxPerRequest") Integer maxPerRequest
    ) {}

    /** pi {@code modelImageResizeOptions}；{@code maxBytes} 计 base64 字节、{@code jpegQuality} 1..100。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ResizeDef(
        @JsonProperty("maxWidth") Integer maxWidth,
        @JsonProperty("maxHeight") Integer maxHeight,
        @JsonProperty("maxBytes") Integer maxBytes,
        @JsonProperty("jpegQuality") Integer jpegQuality
    ) {}

    /**
     * Per-million-token pricing (pi {@code ModelCostSchema},
     * {@code model-config.ts:125-139}: four rates + optional {@code tiers}).
     *
     * <p>包 H1 步 6（J10，{@code 原 docs/42}）：此前只声明两键，而本记录是
     * {@code ignoreUnknown=true} ⇒ 用户在 models.json 里写的
     * {@code cacheRead}/{@code cacheWrite}/{@code tiers} 被<b>静默吞掉</b>。
     * 字段类型保持宽松的 {@code Double}（pi 的 zod 对存在的 cost 强制四费率齐全）——
     * 残缺要能活着走到 {@link ModelsJsonConfig} 的裁决 F 兜底（半价 ⇒ 未知，
     * 不是免费），而不是在 Jackson 层炸掉整个文件。</p>
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Cost(
        @JsonProperty("input") Double input,
        @JsonProperty("output") Double output,
        @JsonProperty("cacheRead") Double cacheRead,
        @JsonProperty("cacheWrite") Double cacheWrite,
        @JsonProperty("imageOutput") Double imageOutput,
        @JsonProperty("tiers") List<CostTierDef> tiers
    ) {
        /** Pre-B307 shape：无 {@code imageOutput}。 */
        public Cost(Double input, Double output, Double cacheRead, Double cacheWrite,
                    List<CostTierDef> tiers) {
            this(input, output, cacheRead, cacheWrite, null, tiers);
        }
        /**
         * One request-wide pricing tier (pi {@code ModelCostTierSchema}：
         * 五个字段全部必填，缺任一 ⇒ 拒载，见 {@code ModelsJsonConfig#pricingFrom})。
         */
        @JsonIgnoreProperties(ignoreUnknown = true)
        public record CostTierDef(
            @JsonProperty("inputTokensAbove") Double inputTokensAbove,
            @JsonProperty("input") Double input,
            @JsonProperty("output") Double output,
            @JsonProperty("cacheRead") Double cacheRead,
            @JsonProperty("cacheWrite") Double cacheWrite
        ) {}
    }
}
