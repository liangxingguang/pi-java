package com.pijava.ai.catalog;

import java.util.Map;
import java.util.Set;

import com.pijava.ai.model.ModelCapability;
import com.pijava.ai.model.ModelId;
import com.pijava.ai.model.PricingInfo;
import com.pijava.ai.thinking.ThinkingLevelMap;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests for {@link CompatResolver} — pi 的五份 per-api compat 解析函数在 java 上的合一实现
 * （包 A7a，{@code 原 docs/53}）。
 *
 * <p>逐条期望值来自 pi 的源码（{@code detectCompat:1583-1679}、
 * {@code getCompat:1685-1721}、{@code getAnthropicCompat:206-219}、
 * {@code openai-responses.ts:68-81}）与 **pi 自己的测试**
 * （{@code packages/ai/test/providers.test.ts}，锚点上 26/26 绿）。</p>
 */
class CompatResolverTest {

    private static ModelInfo model(String provider, String id) {
        return model(provider, id, ModelCompat.NONE);
    }

    private static ModelInfo model(String provider, String id, ModelCompat compat) {
        return new ModelInfo(ModelId.of(provider, id), id, Set.of(ModelCapability.TEXT),
            128_000, 8_192, false, PricingInfo.UNKNOWN, ThinkingLevelMap.empty(),
            Map.of(), Map.of(), compat);
    }

    // ── completions 的探测（pi detectCompat）─────────────────────

    @Test
    void completionsDetectsTheDeepSeekProvider() {
        var compat = CompatResolver.forCompletions(
            model("deepseek", "deepseek-v4-pro"), "https://api.deepseek.com");

        assertThat(compat.requiresReasoningContentOnAssistantMessages()).isTrue();
        assertThat(compat.maxTokensField()).isEqualTo(MaxTokensField.MAX_TOKENS);
        assertThat(compat.supportsStore()).isFalse();
        assertThat(compat.supportsDeveloperRole()).isFalse();
    }

    @Test
    void completionsDetectsDeepSeekFromTheBaseUrlAlone() {
        // pi detectCompat:1601 —— provider 名**或** baseUrl 子串，二者命中其一即可。
        var compat = CompatResolver.forCompletions(
            model("my-relay", "some-model"), "https://relay.deepseek.com/v1");

        assertThat(compat.requiresReasoningContentOnAssistantMessages()).isTrue();
        assertThat(compat.maxTokensField()).isEqualTo(MaxTokensField.MAX_TOKENS);
    }

    @Test
    void completionsDetectsTheZaiEndpoints() {
        var compat = CompatResolver.forCompletions(
            model("", "glm-5.2"), "https://api.z.ai/api/paas/v4");

        assertThat(compat.requiresReasoningContentOnAssistantMessages()).isFalse();
        assertThat(compat.maxTokensField()).isEqualTo(MaxTokensField.MAX_TOKENS);
        assertThat(compat.supportsStore()).isFalse();
        assertThat(compat.supportsDeveloperRole()).isFalse();
    }

    @Test
    void completionsDefaultsToTheOpenAiShapes() {
        var compat = CompatResolver.forCompletions(
            model("openai", "gpt-5"), "https://api.openai.com/v1");

        assertThat(compat.requiresReasoningContentOnAssistantMessages()).isFalse();
        assertThat(compat.maxTokensField()).isEqualTo(MaxTokensField.MAX_COMPLETION_TOKENS);
        assertThat(compat.supportsStore()).isTrue();
        assertThat(compat.supportsDeveloperRole()).isTrue();
    }

    @Test
    void openRouterDoesNotUseTheDeveloperRoleByDefault() {
        // pi detectCompat:1630（v1.6.0 #10741）—— developer 只给 OpenAI 自家 API；
        // OpenRouter（含其 anthropic/* 与 openai/* 前缀模型）默认 system。
        var vendor = CompatResolver.forCompletions(
            model("openrouter", "anthropic/claude-opus-4-8"), "https://openrouter.ai/api/v1");
        var own = CompatResolver.forCompletions(
            model("openrouter", "z-ai/glm-5.2"), "https://openrouter.ai/api/v1");

        assertThat(vendor.supportsDeveloperRole()).isFalse();
        assertThat(own.supportsDeveloperRole()).isFalse();
        // ⚠️ 但 **store 是开的**：pi 的 `isNonStandard`（`detectCompat:1603-1617`）里
        // **没有** `isOpenRouter` —— 直觉上「OpenRouter 是聚合端点所以非标准」是**错的**。
        // 我不是靠读源码定这一条的：pi 的生成目录只写**与缺省不同的差量**，而
        // `OPENAI_COMPLETIONS_DEFAULT_COMPAT.supportsStore = true` ⇒ 若探测给 `false`，
        // 378 个 openrouter 模型里总会有一个写出这个键。实测 **0/378** 带它。
        assertThat(vendor.supportsStore()).isTrue();
        assertThat(own.supportsStore()).isTrue();
    }

    @Test
    void explicitCompatWinsOverTheDetection() {
        // pi getCompat 的 `explicit ?? detected`（原 docs/53 §2 P3）。
        var explicit = ModelCompatFactories.of(false, false, true, false, null, null, null, null, null,
            true, MaxTokensField.MAX_COMPLETION_TOKENS, true, true, null);
        var compat = CompatResolver.forCompletions(
            model("deepseek", "deepseek-v4-pro", explicit), "https://api.deepseek.com");

        assertThat(compat.requiresReasoningContentOnAssistantMessages()).isFalse();
        assertThat(compat.maxTokensField()).isEqualTo(MaxTokensField.MAX_COMPLETION_TOKENS);
        assertThat(compat.supportsStore()).isTrue();
        assertThat(compat.supportsDeveloperRole()).isTrue();
    }

    @Test
    void completionsFillsItsTwoMidConvoFlagsAndLeavesTheRest() {
        var compat = CompatResolver.forCompletions(
            model("openai", "gpt-5"), "https://api.openai.com/v1");

        // 本车道的两个（pi 的 completions 接口里有它、探测给常量 false）⇒ 已确定。
        assertThat(compat.supportsMidConvoSystemMessages()).isFalse();
        assertThat(compat.supportsMidConvoToolAdditions()).isFalse();
        // 不在 completions 接口里的三个 ⇒ 原样透传（今天没有 completions 读点读它们）。
        assertThat(compat.supportsMidConvoToolChanges()).isNull();
        assertThat(compat.supportsAdditionalTools()).isNull();
        assertThat(compat.supportsToolSearch()).isNull();
    }

    @Test
    void completionsKeepsTheExplicitMidConvoTrue() {
        var explicit = ModelCompatFactories.of(false, null, true, false, true, true, null, null, null);
        var compat = CompatResolver.forCompletions(
            model("openai", "gpt-5", explicit), "https://api.openai.com/v1");

        assertThat(compat.supportsMidConvoSystemMessages()).isTrue();
        assertThat(compat.supportsMidConvoToolAdditions()).isTrue();
    }

    // ── anthropic（pi getAnthropicCompat：无 URL 探测）───────────

    @Test
    void anthropicFillsItsTwoFlagsWithFalse() {
        var compat = CompatResolver.forAnthropic(model("anthropic", "claude-sonnet-4-6"));

        assertThat(compat.supportsMidConvoSystemMessages()).isFalse();
        assertThat(compat.supportsMidConvoToolChanges()).isFalse();
        assertThat(compat.supportsMidConvoToolAdditions()).isNull();
    }

    @Test
    void anthropicKeepsTheCatalogueFlags() {
        // 内置目录标的那两个（claude-fable-5 / claude-opus-4-8，原 docs/53 §4.2）。
        var catalogue = ModelCompatFactories.of(false, null, true, true, true, null, true, null, null);
        var compat = CompatResolver.forAnthropic(
            model("anthropic", "claude-fable-5", catalogue));

        assertThat(compat.supportsMidConvoSystemMessages()).isTrue();
        assertThat(compat.supportsMidConvoToolChanges()).isTrue();
        assertThat(compat.forceAdaptiveThinking()).isTrue();
    }

    @Test
    void anthropicHasNoUrlDetectionAtAll() {
        // ⚠️ pi 的 anthropic 车道只按 isOpenRouter 判 session affinity（java 不携带）⇒
        // 一个 openrouter 上的 anthropic 模型不会因此得到任何 mid-convo 能力。
        var compat = CompatResolver.forAnthropic(
            model("openrouter", "anthropic/claude-sonnet-4-6"));

        assertThat(compat.supportsMidConvoSystemMessages()).isFalse();
    }

    // ── B103（docs/52）：会话亲和的探测缺省与显式透传 ────────────

    @Test
    void completionsDetectsAffinityOnOpenRouter() {
        // pi detectCompat :1680-1681。
        var openRouter = CompatResolver.forCompletions(
            model("openrouter", "z-ai/glm-5.2"), "https://openrouter.ai/api/v1");
        assertThat(openRouter.sendSessionAffinityHeaders()).isTrue();
        assertThat(openRouter.sessionAffinityFormat()).isEqualTo(SessionAffinityFormat.OPENROUTER);
    }

    @Test
    void completionsAffinityDefaultsOffAndOpenaiShapeElsewhere() {
        var generic = CompatResolver.forCompletions(
            model("fireworks-completions", "llama-3"), "http://localhost:9/v1");
        assertThat(generic.sendSessionAffinityHeaders()).isFalse();
        assertThat(generic.sessionAffinityFormat()).isEqualTo(SessionAffinityFormat.OPENAI);
    }

    @Test
    void completionsKeepsExplicitAffinityOverDetection() {
        var explicit = ModelCompatFactories.of(false, null, true, false, null, null, null, null, null,
            true, null, null, null, null, null, null, null, null, null,
            null, Map.of(), Map.of(), null, null, null,
            Boolean.TRUE, SessionAffinityFormat.OPENROUTER);
        var compat = CompatResolver.forCompletions(
            model("deepseek", "deepseek-v4-pro", explicit), "https://api.deepseek.com");
        assertThat(compat.sendSessionAffinityHeaders()).isTrue();
        assertThat(compat.sessionAffinityFormat()).isEqualTo(SessionAffinityFormat.OPENROUTER);
    }

    @Test
    void anthropicDetectsOpenRouterFromProviderOrBaseUrl() {
        // pi getAnthropicCompat :215、:220-221。
        assertThat(CompatResolver.forAnthropic(
            model("openrouter", "anthropic/claude-sonnet-4-6"), null)
            .sendSessionAffinityHeaders()).isTrue();
        var byUrl = CompatResolver.forAnthropic(
            model("relay", "claude"), "https://gateway.openrouter.ai/anthropic");
        assertThat(byUrl.sendSessionAffinityHeaders()).isTrue();
        assertThat(byUrl.sessionAffinityFormat()).isEqualTo(SessionAffinityFormat.OPENROUTER);
    }

    @Test
    void anthropicAffinityOffAndFormatUndefinedByDefault() {
        var compat = CompatResolver.forAnthropic(
            model("anthropic", "claude-sonnet-4-6"), "https://api.anthropic.com");
        assertThat(compat.sendSessionAffinityHeaders()).isFalse();
        // pi 的 undefined（非 openrouter ⇒ 发 x-session-affinity）。
        assertThat(compat.sessionAffinityFormat()).isNull();
    }

    @Test
    void responsesExplicitAffinityFormatSurvivesResolution() {
        // 回归 B156 型事故：resolved() 曾把两亲和位硬编码 null（docs/52 前连 responses
        // 车道的显式 models.json format 都被静默丢掉）。
        var explicit = ModelCompatFactories.of(false, null, true, false, null, null, null, null, null,
            true, null, null, null, null, null, null, null, null, null,
            null, Map.of(), Map.of(), null, null, null,
            null, SessionAffinityFormat.OPENAI_NOSESSION);
        var compat = CompatResolver.forResponses(
            model("openai", "gpt-5", explicit), false);
        assertThat(compat.sessionAffinityFormat())
            .isEqualTo(SessionAffinityFormat.OPENAI_NOSESSION);
    }

    // ── responses（车道的 strict 缺省两侧相反）───────────────────

    @Test
    void responsesTakesTheLaneDefaultForStrictMode() {
        var compat = CompatResolver.forResponses(model("openai", "gpt-5"), false);
        var azure = CompatResolver.forResponses(model("azure-openai-responses", "gpt-5"), true);

        assertThat(compat.supportsStrictMode()).isFalse();
        assertThat(azure.supportsStrictMode()).isTrue();
    }

    @Test
    void responsesLetsTheExplicitStrictModeBeatTheLaneDefault() {
        var explicit = ModelCompatFactories.of(false, null, true, false, null, null, null, null, null,
            true, null, null, null, false);
        var compat = CompatResolver.forResponses(model("openai", "gpt-5", explicit), true);

        assertThat(compat.supportsStrictMode()).isFalse();
    }

    @Test
    void responsesFillsTheToolAnchoringFlags() {
        var compat = CompatResolver.forResponses(model("openai", "gpt-5"), false);

        assertThat(compat.supportsMidConvoSystemMessages()).isFalse();
        assertThat(compat.supportsAdditionalTools()).isFalse();
        assertThat(compat.supportsToolSearch()).isFalse();
        assertThat(compat.supportsMidConvoToolChanges()).isNull();
    }

    /**
     * 包 A-10 第 6 步：{@code supportsMaxOutputTokens} 的车道缺省是 {@code true}
     * （pi {@code openai-responses.ts:79} 的 {@code ?? true}），显式取值赢。
     *
     * <p>⚠️ 这条只钉<b>解析层</b>的取值；「门只在 openai-responses 上生效」那半边在
     * {@code ResponsesMaxOutputTokensWireTest}（azure 侧根本**不读**本组件 ⇒ 它的取值
     * 在 azure 上不可观察）。</p>
     */
    @Test
    void responsesDefaultsMaxOutputTokensToTrue() {
        var compat = CompatResolver.forResponses(model("openai", "gpt-5"), false);

        assertThat(compat.supportsMaxOutputTokens()).isTrue();

        var off = ModelCompatFactories.of(false, null, true, false, null, null, null, null, null,
            true, null, null, null, null, null, null, null, null, Boolean.FALSE);
        assertThat(CompatResolver.forResponses(model("openai", "gpt-5", off), false)
            .supportsMaxOutputTokens()).isFalse();
    }

    // ── mistral（pi 直读 partial ⇒ ?? false）───────────────────

    @Test
    void mistralFillsOnlyItsOneFlag() {
        var compat = CompatResolver.forMistral(model("mistral", "mistral-large-latest"));

        assertThat(compat.supportsMidConvoSystemMessages()).isFalse();
        assertThat(compat.supportsAdditionalTools()).isNull();
        assertThat(compat.supportsStrictMode()).isNull();
    }

    // ── 无模型上下文 ──────────────────────────────────────────

    @Test
    void aNullModelStillDetectsFromTheBaseUrl() {
        var compat = CompatResolver.forCompletions(null, "https://api.deepseek.com");

        assertThat(compat.requiresReasoningContentOnAssistantMessages()).isTrue();
        assertThat(compat.maxTokensField()).isEqualTo(MaxTokensField.MAX_TOKENS);
        assertThat(compat.supportsStore()).isFalse();
    }

    @Test
    void aNullBaseUrlIsTreatedAsTheStandardEndpoint() {
        var compat = CompatResolver.forCompletions(model("openai", "gpt-5"), null);

        assertThat(compat.supportsStore()).isTrue();
        assertThat(compat.maxTokensField()).isEqualTo(MaxTokensField.MAX_COMPLETION_TOKENS);
    }

    // ── 记录形状 ─────────────────────────────────────────────

    @Test
    void thePreA7NineArgumentConstructorLeavesTheNewFlagsAtTheirDefaults() {
        var legacy = ModelCompatFactories.of(false, null, true, false, null, null, null, null, null);

        assertThat(legacy.supportsTemperature()).isTrue();
        assertThat(legacy.maxTokensField()).isNull();
        assertThat(legacy.supportsStore()).isNull();
        assertThat(legacy.supportsDeveloperRole()).isNull();
        assertThat(legacy.supportsStrictMode()).isNull();
    }

    @Test
    void maxTokensFieldWireNamesArePisStrings() {
        assertThat(MaxTokensField.MAX_TOKENS.wireName()).isEqualTo("max_tokens");
        assertThat(MaxTokensField.MAX_COMPLETION_TOKENS.wireName())
            .isEqualTo("max_completion_tokens");
    }

    // ── 包 A-09：思考开关的探测（pi detectCompat:1629-1660）─────────

    @Test
    void completionsDetectsTheThinkingFormatPerEndpoint() {
        // pi :1646-1656 的探测链，**顺序即优先级**（deepseek > zai > together >
        // ant-ling〔A2 起归一为 deepseek〕> openrouter > openai 回落）。
        assertThat(CompatResolver.forCompletions(
            model("deepseek", "deepseek-v4-pro"), "https://api.deepseek.com")
            .thinkingFormat()).isEqualTo(ThinkingFormat.DEEPSEEK);
        assertThat(CompatResolver.forCompletions(
            model("", "glm-5.2"), "https://api.z.ai/api/paas/v4")
            .thinkingFormat()).isEqualTo(ThinkingFormat.ZAI);
        assertThat(CompatResolver.forCompletions(
            model("together", "gpt-oss"), "https://api.together.ai/v1")
            .thinkingFormat()).isEqualTo(ThinkingFormat.TOGETHER);
        // A2（1e7bc7213）：ant-ling 是 deepseek 的废弃别名，探测也归一。
        assertThat(CompatResolver.forCompletions(
            model("ant-ling", "ling-1t"), "https://api.ant-ling.com/v1")
            .thinkingFormat()).isEqualTo(ThinkingFormat.DEEPSEEK);
        assertThat(CompatResolver.forCompletions(
            model("openrouter", "anthropic/claude-opus-4-8"), "https://openrouter.ai/api/v1")
            .thinkingFormat()).isEqualTo(ThinkingFormat.OPENROUTER);
        assertThat(CompatResolver.forCompletions(
            model("openai", "gpt-5"), "https://api.openai.com/v1")
            .thinkingFormat()).isEqualTo(ThinkingFormat.OPENAI);
    }

    @Test
    void completionsDetectsTheReasoningEffortSupport() {
        // pi :1637-1638 —— 七谓词的否定合取。isGrok（:1629）是包 A-09 新增的谓词：
        // xai 在 isNonStandard 里就有，但 effort 名单此前没有它。
        assertThat(CompatResolver.forCompletions(
            model("xai", "grok-4"), "https://api.x.ai/v1")
            .supportsReasoningEffort()).isFalse();
        assertThat(CompatResolver.forCompletions(
            model("", "glm-5.2"), "https://api.z.ai/api/paas/v4")
            .supportsReasoningEffort()).isFalse();
        assertThat(CompatResolver.forCompletions(
            model("moonshotai", "kimi-k2.5"), "https://api.moonshot.cn/v1")
            .supportsReasoningEffort()).isFalse();
        assertThat(CompatResolver.forCompletions(
            model("openai", "gpt-5"), "https://api.openai.com/v1")
            .supportsReasoningEffort()).isTrue();
    }

    @Test
    void anExplicitThinkingFormatWinsOverTheDetection() {
        // pi getCompat:1712 —— explicit ?? detected。⚠️ 这正是 R7「目录值不许进探测」
        // 要保住的格子：deepseek 端点上用户显式写 openai 必须真的是 openai。
        var explicit = ModelCompatFactories.of(false, null, true, false, null, null, null, null, null,
            true, null, null, null, null, null, null, null, null, null,
            ThinkingFormat.OPENAI, Map.of(), Map.of(), Boolean.FALSE);
        var compat = CompatResolver.forCompletions(
            model("deepseek", "deepseek-v4-pro", explicit), "https://api.deepseek.com");

        assertThat(compat.thinkingFormat()).isEqualTo(ThinkingFormat.OPENAI);
        assertThat(compat.supportsReasoningEffort()).isFalse();
    }

    @Test
    void explicitAntLingThinkingFormatIsNormalizedToDeepSeek() {
        // A2（1e7bc7213）：models.json 的旧字面量仍可解析，但解析产物必须已归一。
        var explicit = ModelCompatFactories.of(false, null, true, false, null, null, null, null, null,
            true, null, null, null, null, null, null, null, null, null,
            ThinkingFormat.ANT_LING, Map.of(), Map.of(), Boolean.FALSE);
        var compat = CompatResolver.forCompletions(
            model("my-relay", "some-model", explicit), "https://relay.example.com/v1");

        assertThat(compat.thinkingFormat()).isEqualTo(ThinkingFormat.DEEPSEEK);
    }

    @Test
    void explicitTemplateMapsSurviveTheResolver() {
        // 两个 map 不走 pick：探测面恒空 ⇒ 显式值直接活下来（pi 的 `?? {}`）。
        var kwargs = Map.<String, ChatTemplateKwargValue>of("enable_thinking",
            new ChatTemplateKwargValue.Var(ChatTemplateKwargValue.ThinkingVar.ENABLED, true));
        var explicit = ModelCompatFactories.of(false, null, true, false, null, null, null, null, null,
            true, null, null, null, null, null, null, null, null, null,
            ThinkingFormat.CHAT_TEMPLATE, kwargs, Map.of(), null);
        var compat = CompatResolver.forCompletions(
            model("my-relay", "some-model", explicit), "https://relay.example.com/v1");

        assertThat(compat.chatTemplateKwargs()).isEqualTo(kwargs);
        // supportsReasoningEffort 缺席 ⇒ 探测（relay 不在七谓词名单 ⇒ 真）。
        assertThat(compat.supportsReasoningEffort()).isTrue();
    }

    @Test
    void theTemplateMapsAreEmptyNotNullByDefault() {
        var compat = CompatResolver.forCompletions(
            model("openai", "gpt-5"), "https://api.openai.com/v1");

        assertThat(compat.chatTemplateKwargs()).isEmpty();
        assertThat(compat.chatTemplateArgs()).isEmpty();
    }

    @Test
    void theOtherLanesLeaveTheThinkingFieldsAlone() {
        // R8：四个字段只被 completions 读 ⇒ 其余三条车道原样透传（默认缺席）。
        assertThat(CompatResolver.forAnthropic(model("anthropic", "claude-fable-5"))
            .thinkingFormat()).isNull();
        assertThat(CompatResolver.forResponses(model("openai", "gpt-5"), false)
            .supportsReasoningEffort()).isNull();
        assertThat(CompatResolver.forMistral(model("mistral", "mistral-large-latest"))
            .thinkingFormat()).isNull();
    }

    @Test
    void thinkingFormatWireNamesArePisStrings() {
        // ⚠️ 四个带连字符的名字**不等于**枚举名小写 ⇒ 必须逐个携带（parse 是精确匹配）。
        assertThat(ThinkingFormat.CHAT_TEMPLATE.wireName()).isEqualTo("chat-template");
        assertThat(ThinkingFormat.QWEN_CHAT_TEMPLATE.wireName())
            .isEqualTo("qwen-chat-template");
        assertThat(ThinkingFormat.STRING_THINKING.wireName()).isEqualTo("string-thinking");
        assertThat(ThinkingFormat.ANT_LING.wireName()).isEqualTo("ant-ling");
        assertThat(ThinkingFormat.OPENAI.wireName()).isEqualTo("openai");
        // parse 与 wireName 互逆；未知与大小写偏差都落空（zod 是精确联合）。
        for (var format : ThinkingFormat.values()) {
            assertThat(ThinkingFormat.parse(format.wireName())).contains(format);
        }
        assertThat(ThinkingFormat.parse("OpenAI")).isEmpty();
        assertThat(ThinkingFormat.parse("nonsense")).isEmpty();
    }

    // ── 包 A-02（原 docs/59 §4.8）：completions 缓存面的两个探测值 ─────────

    @Test
    void completionsDetectsLongCacheRetentionForMostEndpoints() {
        // pi detectCompat:1671-1677 —— 五谓词否定合取（together/cloudflare 两站/
        // nvidia/ant-ling 不支持 1h/24h 档）。改前本车道对这一位**恒透传 null**
        // （原 docs/59 G4）⇒ 长缓存的 completions 面（ttl 与 prompt_cache_retention）
        // 全部够不着。
        assertThat(CompatResolver.forCompletions(
            model("openrouter", "openai/gpt-5.1"), "https://openrouter.ai/api/v1")
            .supportsLongCacheRetention()).isTrue();
        assertThat(CompatResolver.forCompletions(
            model("deepseek", "deepseek-v4-pro"), "https://api.deepseek.com")
            .supportsLongCacheRetention()).isTrue();
        assertThat(CompatResolver.forCompletions(
            model("together", "some-model"), "https://api.together.ai")
            .supportsLongCacheRetention()).isFalse();
        assertThat(CompatResolver.forCompletions(
            model("ant-ling", "ling-1t"), "https://api.ant-ling.com")
            .supportsLongCacheRetention()).isFalse();
        // 显式值赢（getCompat:1720）。
        var explicit = ModelCompatFactories.of(false, null, true, false, null, null, null, null, null,
            true, null, null, null, null, Boolean.FALSE, null);
        assertThat(CompatResolver.forCompletions(
            model("openrouter", "openai/gpt-5.1", explicit), "https://openrouter.ai/api/v1")
            .supportsLongCacheRetention()).isFalse();
    }

    @Test
    void cacheControlFormatNeedsTheStrictOpenRouterProvider() {
        // pi detectCompat:1632 —— `provider === "openrouter"` **严格等值** ＋ id 前缀
        // "anthropic/"。⚠️ 与 isOpenRouter(:1595) 刻意不同：baseUrl 命中 openrouter.ai
        // 的中转站**不**发 anthropic 形状的 cache_control。
        assertThat(CompatResolver.forCompletions(
            model("openrouter", "anthropic/claude-fable-5:batch"),
            "https://openrouter.ai/api/v1").cacheControlFormat())
            .isEqualTo(CacheControlFormat.ANTHROPIC);
        // openai/ 前缀不够（只有 anthropic/ 走 :1632）。
        assertThat(CompatResolver.forCompletions(
            model("openrouter", "openai/gpt-5.1"),
            "https://openrouter.ai/api/v1").cacheControlFormat()).isNull();
        // ⚠️ RE-1 的钉子：baseUrl 是 openrouter.ai、provider 不是 ⇒ 不探测。
        assertThat(CompatResolver.forCompletions(
            model("my-relay", "anthropic/claude-x"),
            "https://openrouter.ai/api/v1").cacheControlFormat()).isNull();
    }

    @Test
    void explicitCacheControlFormatWinsOverTheDetection() {
        // getCompat:1716 的 `explicit ?? detected`：显式键可以给非 openrouter 端点开这扇门。
        var explicit = ModelCompatFactories.of(false, null, true, false, null, null, null, null, null,
            true, null, null, null, null, null, null, null, null, null, null,
            Map.of(), Map.of(), null, CacheControlFormat.ANTHROPIC, null);
        assertThat(CompatResolver.forCompletions(
            model("my-relay", "some-model", explicit), "https://relay.example.com")
            .cacheControlFormat()).isEqualTo(CacheControlFormat.ANTHROPIC);
    }

    @Test
    void openRouterRoutingIsNeverDetectedAndSurvivesThreeState() {
        // pi :1657 的探测面 `openRouterRouting: {}` **无读者**（:981 读 raw compat）⇒
        // java 探测恒 null；显式表原样透传（null 与空表线格可区分，原 docs/59 R6）。
        assertThat(CompatResolver.forCompletions(
            model("openrouter", "openai/gpt-5.1"), "https://openrouter.ai/api/v1")
            .openRouterRouting()).isNull();
        var explicit = ModelCompatFactories.of(false, null, true, false, null, null, null, null, null,
            true, null, null, null, null, null, null, null, null, null, null,
            Map.of(), Map.of(), null, null, Map.of("zdr", true));
        assertThat(CompatResolver.forCompletions(
            model("openrouter", "openai/gpt-5.1", explicit), "https://openrouter.ai/api/v1")
            .openRouterRouting()).containsEntry("zdr", true);
    }

    @Test
    void theOtherLanesLeaveTheTwoNewFieldsAlone() {
        // 只有 completions 读这两个键（anthropic 车道自己算断点，A-01）⇒ 其余车道透传。
        assertThat(CompatResolver.forAnthropic(model("anthropic", "claude-fable-5"))
            .cacheControlFormat()).isNull();
        assertThat(CompatResolver.forResponses(model("openai", "gpt-5"), false)
            .openRouterRouting()).isNull();
    }
}
