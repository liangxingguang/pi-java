package com.pijava.coding.agent.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Flow;

import com.pijava.agent.harness.Context;
import com.pijava.agent.harness.StreamOptions;
import com.pijava.ai.api.ApiOptions;
import com.pijava.ai.api.AuthKind;
import com.pijava.ai.api.ChatApi;
import com.pijava.ai.api.ProviderApi;
import com.pijava.ai.api.StreamIterator;
import com.pijava.ai.api.StreamRequest;
import com.pijava.ai.catalog.BuiltinCatalog;
import com.pijava.ai.catalog.CacheRetention;
import com.pijava.ai.catalog.ModelCatalog;
import com.pijava.ai.catalog.ModelCompat;
import com.pijava.ai.catalog.ModelInfo;
import com.pijava.ai.message.ContentBlock;
import com.pijava.ai.message.Message;
import com.pijava.ai.model.ModelId;
import com.pijava.ai.model.PricingInfo;
import com.pijava.ai.provider.Provider;
import com.pijava.ai.provider.ProviderRegistry;
import com.pijava.ai.stream.StreamEvent;
import com.pijava.ai.thinking.ThinkingLevelMap;
import com.pijava.coding.agent.cli.ArgsParser;
import com.pijava.telemetry.InMemoryTelemetryContext;
import com.pijava.telemetry.SpanOptions;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Phase 3 review fix: settings {@code defaultProvider} now drives the provider
 * when {@code --provider} is absent.
 *
 * <p>Phase 6: {@code defaultProviders()} loads 16 built-ins and runs
 * ServiceLoader discovery.</p>
 *
 * <p>P1（原 docs/31 §8.31）：{@code defaultProvider} 自此只决定**起手模型**与
 * **未注册 provider 的回退**，不再决定每个请求的适配器 —— 适配器跟
 * {@code model.provider()} 走。</p>
 */
class DefaultProvidersTest {

    @Test
    void resolveProviderNamePrefersCliThenSettingsThenDefault() {
        var cli = ArgsParser.parse(new String[] {"--provider", "openai"});
        assertThat(DefaultProviders.resolveProviderName(cli, "deepseek"))
            .isEqualTo("openai");

        var noCli = ArgsParser.parse(new String[] {});
        assertThat(DefaultProviders.resolveProviderName(noCli, "deepseek"))
            .isEqualTo("deepseek");

        assertThat(DefaultProviders.resolveProviderName(noCli, null))
            .isEqualTo("google");
    }

    @Test
    void defaultProvidersIncludesTheBuiltins() {
        var names = DefaultProviders.defaultProviders().listAll().stream()
            .map(Provider::name)
            .toList();
        assertThat(names).contains(
            "anthropic", "openai", "google", "deepseek", "mistral",
            "moonshotai-cn", "moonshotai", "zai-coding-cn", "zai",
            "qwen-token-plan", "qwen-token-plan-cn",
            "qwen-token-plan-individual", "qwen-token-plan-individual-cn",
            "xiaomi", "xiaomi-token-plan-cn",
            "xiaomi-token-plan-ams", "xiaomi-token-plan-sgp",
            "minimax-cn", "minimax", "ant-ling", "ollama",
            "openrouter", "openrouter-images");
        assertThat(names).hasSizeGreaterThanOrEqualTo(26);
    }

    @Test
    void apiOptionsCarriesBaseUrlFromSettings() {
        var settings = new Settings();
        settings.defaultBaseUrl = "https://relay.example.com/v1";
        var args = ArgsParser.parse(new String[] {});
        var opts = DefaultProviders.apiOptions(args, "openai", settings, null);
        assertThat(opts.baseUrl()).isEqualTo("https://relay.example.com/v1");
    }

    @Test
    void cliBaseUrlOverridesSettings() {
        var settings = new Settings();
        settings.defaultBaseUrl = "https://relay.example.com/v1";
        var args = ArgsParser.parse(new String[] {"--base-url", "https://cli.example.com/v1"});
        var opts = DefaultProviders.apiOptions(args, "openai", settings, null);
        assertThat(opts.baseUrl()).isEqualTo("https://cli.example.com/v1");
    }

    @Test
    void apiOptionsDefaultsToBlankBaseUrl() {
        var settings = new Settings();
        var args = ArgsParser.parse(new String[] {});
        var opts = DefaultProviders.apiOptions(args, "openai", settings, null);
        assertThat(opts.baseUrl()).isEqualTo("");
    }

    @Test
    void settingsApiKeyUsedWhenNoCliKey() {
        var settings = new Settings();
        settings.defaultApiKey = "sk-settings";
        var args = ArgsParser.parse(new String[] {});
        var opts = DefaultProviders.apiOptions(args, "openai", settings, null);
        assertThat(opts.apiKey()).isEqualTo("sk-settings");
    }

    @Test
    void cliApiKeyOverridesSettingsKey() {
        var settings = new Settings();
        settings.defaultApiKey = "sk-settings";
        var args = ArgsParser.parse(new String[] {"--api-key", "sk-cli"});
        var opts = DefaultProviders.apiOptions(args, "openai", settings, null);
        assertThat(opts.apiKey()).isEqualTo("sk-cli");
    }

    // ── #98：federation 的 env 过桥 ─────────────────────────────────────

    /**
     * FEDERATION 凭证 ⇒ {@code apiKey} 空（federation 无 key）、kind 保真、五变量原样进
     * {@code extra["federationEnv"]}（pi 的 {@code {auth: {}, env: federation}} 三件套
     * 在 ApiOptions 上的投影）。
     */
    @Test
    void federationCredentialBridgesEnvIntoExtra() {
        var settings = new Settings();
        var args = ArgsParser.parse(new String[] {});
        var federationEnv = Map.of(
            "ANTHROPIC_FEDERATION_RULE_ID", "rule-1",
            "ANTHROPIC_ORGANIZATION_ID", "org-1",
            "ANTHROPIC_IDENTITY_TOKEN_FILE", "/var/run/secrets/token");
        var credential = new com.pijava.ai.auth.RecordedCredential(
            com.pijava.ai.api.AuthKind.FEDERATION, "", "workload identity federation",
            federationEnv);

        var opts = DefaultProviders.apiOptions(args, "anthropic", settings,
            provider -> java.util.Optional.of(credential));

        assertThat(opts.apiKey()).isEmpty();
        assertThat(opts.authKind()).isEqualTo(com.pijava.ai.api.AuthKind.FEDERATION);
        assertThat(opts.extra()).containsEntry("federationEnv", federationEnv);
        // docs/19 #50：所有凭证的 env 同时进入 request-scoped env。
        assertThat(opts.env()).isEqualTo(federationEnv);
    }

    /** docs/19 #50：显式 CLI/settings key 在场时，存储凭证的 env 仍要投影。 */
    @Test
    void explicitKeyStillProjectsCredentialEnv() {
        var settings = new Settings();
        var args = ArgsParser.parse(new String[] {"--api-key", "sk-cli"});
        var credential = new com.pijava.ai.auth.RecordedCredential(
            com.pijava.ai.api.AuthKind.API_KEY, "sk-store", "src",
            Map.of("OPENAI_REGION", "eu"));

        var opts = DefaultProviders.apiOptions(args, "openai", settings,
            provider -> java.util.Optional.of(credential));

        assertThat(opts.apiKey()).isEqualTo("sk-cli");
        assertThat(opts.env()).containsEntry("OPENAI_REGION", "eu");
    }

    /** docs/19 #50：非 federation 凭证的 env 同样进请求级覆盖。 */
    @Test
    void credentialEnvBecomesRequestScopedEnv() {
        var settings = new Settings();
        var args = ArgsParser.parse(new String[] {});
        var credential = new com.pijava.ai.auth.RecordedCredential(
            com.pijava.ai.api.AuthKind.API_KEY, "sk-x", "src",
            Map.of("OPENAI_REGION", "eu"));

        var opts = DefaultProviders.apiOptions(args, "openai", settings,
            provider -> java.util.Optional.of(credential));

        assertThat(opts.env()).containsEntry("OPENAI_REGION", "eu");
    }

    /** 非 federation 凭证 ⇒ 不塞 {@code federationEnv}（键缺席 ≙ pi 的 undefined）。 */
    @Test
    void nonFederationCredentialDoesNotBridgeEnv() {
        var settings = new Settings();
        var args = ArgsParser.parse(new String[] {});
        var credential = new com.pijava.ai.auth.RecordedCredential(
            com.pijava.ai.api.AuthKind.API_KEY, "sk-x", "env:ANTHROPIC_API_KEY");

        var opts = DefaultProviders.apiOptions(args, "anthropic", settings,
            provider -> java.util.Optional.of(credential));

        assertThat(opts.extra()).doesNotContainKey("federationEnv");
    }

    @Test
    void providerRetryDefaultsToZeroAttemptsAnd60sCap() {
        var settings = new Settings();
        var args = ArgsParser.parse(new String[] {});

        var opts = DefaultProviders.apiOptions(args, "openai", settings, null);

        assertThat(opts.maxRetries()).isZero();
        assertThat(opts.extra()).containsEntry("maxRetryDelayMs", 60_000L);
    }

    @Test
    void providerRetrySettingsFlowIntoApiOptions() {
        var settings = new Settings();
        settings.retry = new Settings.Retry(null, null, null, null,
                new Settings.ProviderRetry(5_000L, 3, 10_000L));
        var args = ArgsParser.parse(new String[] {});

        var opts = DefaultProviders.apiOptions(args, "openai", settings, null);

        assertThat(opts.maxRetries()).isEqualTo(3);
        assertThat(opts.timeout()).isEqualTo(java.time.Duration.ofSeconds(5));
        assertThat(opts.extra()).containsEntry("maxRetryDelayMs", 10_000L);
    }

    @Test
    void providerRetryPreservesOtherExtraEntries() {
        var settings = new Settings();
        var args = ArgsParser.parse(new String[] {});

        var opts = DefaultProviders.apiOptions(args, "openai", settings, null,
                Map.of("cacheRetention", "long"));

        assertThat(opts.extra())
                .containsEntry("cacheRetention", "long")
                .containsEntry("maxRetryDelayMs", 60_000L);
    }

    // ── P1（原 docs/31 §8.31）：适配器跟着**模型**走 ─────────────────────────

    /**
     * RE-P1：模型的 provider 决定适配器，而不是会话的
     * {@code defaultProvider}。两个桩 provider 只记录「谁被 createApi」，
     * 不打任何网络。
     *
     * <p>修复前 {@code streamFnFor} 闭包了会话 provider ⇒ 这里会打进
     * {@code alpha}，故本用例**应红**（pi 的参照：
     * {@code compat.ts:262} {@code resolveApiProvider(model.api)}）。</p>
     */
    @Test
    void streamFnRoutesByModelProviderNotSessionProvider() {
        var calls = new ArrayList<String>();
        var registry = ProviderRegistry.create();
        registry.register(new RecordingProvider("alpha", calls));
        registry.register(new RecordingProvider("beta", calls));

        var args = ArgsParser.parse(new String[] {"--provider", "alpha"});
        var streamFn = DefaultProviders.streamFnFor(args, "alpha", registry, new Settings());

        streamFn.stream(ModelId.of("beta", "beta-model"),
            Context.of(List.of()), StreamOptions.defaults());

        assertThat(calls).containsExactly("beta");
    }

    /** Web 设置面板改 baseUrl/apiKey 后，下一条请求必须读到新值（无需重启会话）。 */
    @Test
    void streamFnReadsSettingsOnEveryRequest() {
        var registry = ProviderRegistry.create();
        var alpha = new RecordingProvider("alpha", new ArrayList<>());
        registry.register(alpha);
        var settings = new Settings();
        settings.defaultBaseUrl = "https://first.example/v1";
        settings.defaultApiKey = "key-first";
        var args = ArgsParser.parse(new String[] {"--provider", "alpha"});
        var streamFn = DefaultProviders.streamFnFor(args, "alpha", registry, () -> settings,
            "session-1");

        streamFn.stream(ModelId.of("alpha", "alpha-model"), Context.of(List.of()),
            StreamOptions.defaults());
        settings.defaultBaseUrl = "https://second.example/v1";
        settings.defaultApiKey = "key-second";
        streamFn.stream(ModelId.of("alpha", "alpha-model"), Context.of(List.of()),
            StreamOptions.defaults());

        assertThat(alpha.optionsSeen).extracting(ApiOptions::baseUrl)
            .containsExactly("https://first.example/v1", "https://second.example/v1");
        assertThat(alpha.optionsSeen).extracting(ApiOptions::apiKey)
            .containsExactly("key-first", "key-second");
    }

    /**
     * 裁决 ①（§8.31.7）：模型的 provider 未注册 ⇒ 回退会话 provider
     * （不新增硬失败，只在 stderr 留一行警告）。本用例今天就该绿 —— 它钉的是
     * 「回退规则被保留」，不是新行为。
     */
    @Test
    void unregisteredModelProviderFallsBackToSessionProvider() {
        var calls = new ArrayList<String>();
        var registry = ProviderRegistry.create();
        registry.register(new RecordingProvider("alpha", calls));

        var args = ArgsParser.parse(new String[] {"--provider", "alpha"});
        var streamFn = DefaultProviders.streamFnFor(args, "alpha", registry, new Settings());

        streamFn.stream(ModelId.of("ghost", "ghost-model"),
            Context.of(List.of()), StreamOptions.defaults());

        assertThat(calls).containsExactly("alpha");
    }

    // ── 决策 5（原 docs/31 §8.34.4）：请求带整个 ModelInfo，不是只有 id ───────

    /**
     * <b>RE-决策 5</b>：适配器收到的是**目录里的整个 {@link ModelInfo}**。
     *
     * <p>要证的正是这条**通道**本身。包② 开工前 {@code streamBlocking} 只投
     * {@link ModelId}（走 7 参便捷构造器 ⇒ {@code ModelInfo.minimal}），于是 models.json
     * 里的 per-model 标志到不了适配器 —— {@code compat.allowEmptySignature} 与
     * extended thinking 两条都因此不可达（docs/05 B15）。</p>
     *
     * <p>⚠️ 与 {@code AnthropicThinkingReplayTest} 的 B8-1 **分工必须说清**：B8-1 自己造
     * {@code StreamRequest}，所以它只证明「落线读了 compat」；把本方法所在的投送链改回只投
     * id，B8-1 **照样绿**。缺了本夹具，决策 5 就没有任何一条夹具守着。</p>
     */
    @Test
    void streamFnCarriesCatalogModelMetadata() {
        var info = new ModelInfo(ModelId.of("alpha", "alpha-model"), "Alpha Model",
            Set.of(), 128_000, 16_384, false, PricingInfo.UNKNOWN,
            ThinkingLevelMap.empty(), Map.of(), Map.of(), ModelCompat.of(true));
        var alpha = new RecordingProvider("alpha", new ArrayList<>(),
            BuiltinCatalog.of(List.of(info)));
        var registry = ProviderRegistry.create();
        registry.register(alpha);

        var args = ArgsParser.parse(new String[] {"--provider", "alpha"});
        var streamFn = DefaultProviders.streamFnFor(args, "alpha", registry, new Settings());

        streamFn.stream(ModelId.of("alpha", "alpha-model"),
            Context.of(List.of()), StreamOptions.defaults());

        assertThat(alpha.requests).hasSize(1);
        assertThat(alpha.requests.get(0).model().compat().allowEmptySignature()).isTrue();
    }

    /**
     * #83：生产路径的重复保护从 {@code ContextNormalizer} 下移到本调用点。
     *
     * <p>harness 的转录首条已经是系统消息时，{@code systemPrompt} 只是派生值；
     * 若仍把它交给归一器，模型会收到两条系统消息。pi 的 agent-loop 只传 messages
     * （{@code agent-loop.ts:406}），这里等价地不传 legacy 字段。</p>
     */
    @Test
    void leadingSystemMessageSuppressesTheDerivedLegacyPrompt() {
        var alpha = new RecordingProvider("alpha", new ArrayList<>());
        var registry = ProviderRegistry.create();
        registry.register(alpha);

        var args = ArgsParser.parse(new String[] {"--provider", "alpha"});
        var streamFn = DefaultProviders.streamFnFor(args, "alpha", registry, new Settings());

        var system = new Message.SystemMessage("prompt", java.time.Instant.EPOCH,
            Map.of(), List.of(), List.of());
        var user = new Message.UserMessage(List.of(new ContentBlock.TextContent("hi")));
        streamFn.stream(ModelId.of("alpha", "alpha-model"),
            new Context("derived prompt", new ArrayList<>(List.of(system, user)), List.of()),
            StreamOptions.defaults());

        assertThat(alpha.requests).hasSize(1);
        assertThat(alpha.requests.get(0).transcript().messages())
            .containsExactly(system, user);
    }

    /**
     * <b>回归门</b>：目录里**查不到**该模型 ⇒ 退化为 {@code ModelInfo.minimal}，但 id 仍在。
     *
     * <p>钉的是「容忍未知模型」这条既有行为不被本次改动破坏：id 是所有适配器都要读的
     * （线格上的 model 名、消息身份三元组），不能因为目录未命中就丢；而合成的元数据
     * compat 为 false ≡ pi 的 {@code ?? false}，是安全方向（§8.34.4 决策 5）。</p>
     */
    @Test
    void unknownModelStillCarriesItsId() {
        var alpha = new RecordingProvider("alpha", new ArrayList<>());
        var registry = ProviderRegistry.create();
        registry.register(alpha);

        var args = ArgsParser.parse(new String[] {"--provider", "alpha"});
        var streamFn = DefaultProviders.streamFnFor(args, "alpha", registry, new Settings());

        streamFn.stream(ModelId.of("alpha", "ghost-model"),
            Context.of(List.of()), StreamOptions.defaults());

        assertThat(alpha.requests).hasSize(1);
        assertThat(alpha.requests.get(0).modelId())
            .isEqualTo(ModelId.of("alpha", "ghost-model"));
        assertThat(alpha.requests.get(0).model().compat().allowEmptySignature()).isFalse();
    }

    /** 桩 provider：只把自己被调用的名字记进共享日志，不触网。 */
    private static final class RecordingProvider implements Provider {

        private final String name;
        private final List<String> calls;
        private final ModelCatalog catalog;
        /** 适配器**实际收到**的请求 —— 决策 5 的观测面。 */
        private final List<StreamRequest> requests = new ArrayList<>();

        RecordingProvider(String name, List<String> calls) {
            this(name, calls, ModelCatalog.empty());
        }

        RecordingProvider(String name, List<String> calls, ModelCatalog catalog) {
            this.name = name;
            this.calls = calls;
            this.catalog = catalog;
        }

        @Override public String name() { return name; }

        @Override public String displayName() { return name; }

        @Override public Set<Class<? extends ProviderApi>> supportedApis() {
            return Set.of(ChatApi.class);
        }

        /** 适配器工厂**实际收到**的 ApiOptions —— 包 A-02 的协议派发观测面。 */
        private final List<ApiOptions> optionsSeen = new ArrayList<>();

        @Override public <T extends ProviderApi> T createApi(Class<T> apiType, ApiOptions options) {
            calls.add(name);
            optionsSeen.add(options);
            return apiType.cast(new RecordingChatApi(requests));
        }

        @Override public ModelCatalog builtinModels() { return catalog; }
    }

    /** 桩 ChatApi：满足接口即可，事件流为空（本夹具只观测适配器选择/请求载荷）。 */
    private static final class RecordingChatApi implements ChatApi {

        private final List<StreamRequest> requests;

        RecordingChatApi(List<StreamRequest> requests) {
            this.requests = requests;
        }

        @Override public Flow.Publisher<StreamEvent> stream(StreamRequest request,
                                                            ApiOptions options) {
            throw new UnsupportedOperationException("RE-P1 只观测适配器选择");
        }

        @Override public StreamIterator streamBlocking(StreamRequest request, ApiOptions options) {
            requests.add(request);
            return StreamIterator.from(List.of());
        }

        @Override public Message send(StreamRequest request, ApiOptions options) {
            throw new UnsupportedOperationException("RE-P1 只观测适配器选择");
        }
    }

    // ── 包 A-02（原 docs/59 §4.6）：车道跟着**模型的 api** 走 ─────────────────

    /**
     * <b>RE-派发</b>：目录里的 {@link ModelInfo#api()} 必须变成 {@code extra["protocol"]}
     * 抵达 {@code createApi}（pi {@code compat.ts:262} 的 {@code resolveApiProvider(model.api)}
     * 在本仓的落点）。改前 extra["protocol"] 生产上零写入者 ⇒ openrouter 的
     * anthropic 车道模型会被发去 completions 车道。
     */
    @Test
    void streamFnInjectsTheModelApiAsTheProtocolExtra() {
        var anthropicModel = new ModelInfo(ModelId.of("alpha", "anthropic/claude-x"), "X",
            Set.of(), 128_000, 16_384, false, PricingInfo.UNKNOWN,
            ThinkingLevelMap.empty(), Map.of(), Map.of(), ModelCompat.NONE, "anthropic-messages");
        var plainModel = new ModelInfo(ModelId.of("alpha", "plain"), "P",
            Set.of(), 128_000, 16_384, false, PricingInfo.UNKNOWN);
        var alpha = new RecordingProvider("alpha", new ArrayList<>(),
            BuiltinCatalog.of(List.of(anthropicModel, plainModel)));
        var registry = ProviderRegistry.create();
        registry.register(alpha);

        var args = ArgsParser.parse(new String[] {"--provider", "alpha"});
        var streamFn = DefaultProviders.streamFnFor(args, "alpha", registry, new Settings());

        streamFn.stream(ModelId.of("alpha", "anthropic/claude-x"),
            Context.of(List.of()), StreamOptions.defaults());
        assertThat(alpha.optionsSeen.get(0).extra())
            .containsEntry("protocol", "anthropic-messages");

        // api 缺席 ⇒ 不注入（provider 默认协议照旧）——「缺席≠默认值」的口径与 cacheExtra 同。
        streamFn.stream(ModelId.of("alpha", "plain"),
            Context.of(List.of()), StreamOptions.defaults());
        assertThat(alpha.optionsSeen.get(1).extra()).doesNotContainKey("protocol");
    }

    /** cacheRetention 与 protocol 两条键互不干扰（注入是合表，不是换表）。 */
    @Test
    void protocolInjectionKeepsTheCacheRetentionExtra() {
        var model = new ModelInfo(ModelId.of("alpha", "anthropic/claude-x"), "X",
            Set.of(), 128_000, 16_384, false, PricingInfo.UNKNOWN,
            ThinkingLevelMap.empty(), Map.of(), Map.of(), ModelCompat.NONE, "anthropic-messages");
        var alpha = new RecordingProvider("alpha", new ArrayList<>(),
            BuiltinCatalog.of(List.of(model)));
        var registry = ProviderRegistry.create();
        registry.register(alpha);

        var args = ArgsParser.parse(new String[] {"--provider", "alpha"});
        var streamFn = DefaultProviders.streamFnFor(args, "alpha", registry, new Settings());

        streamFn.stream(ModelId.of("alpha", "anthropic/claude-x"),
            Context.of(List.of()), options(CacheRetention.NONE));
        assertThat(alpha.optionsSeen.get(0).extra())
            .containsEntry("protocol", "anthropic-messages")
            .containsEntry("cacheRetention", "none");
    }

    /** withModelProtocol 的三态：缺席不注入／在场注入／显式 extra 已有 protocol 不覆盖。 */
    @Test
    void withModelProtocolRespectsAnExplicitProtocolExtra() {
        var base = new ApiOptions("", "sk", java.time.Duration.ofSeconds(1), 0,
            Map.of("protocol", "openai-completions"));
        var model = new ModelInfo(ModelId.of("alpha", "anthropic/claude-x"), "X",
            Set.of(), 128_000, 16_384, false, PricingInfo.UNKNOWN,
            ThinkingLevelMap.empty(), Map.of(), Map.of(), ModelCompat.NONE, "anthropic-messages");

        assertThat(DefaultProviders.withModelProtocol(base, model).extra())
            .containsEntry("protocol", "openai-completions");
        assertThat(DefaultProviders.withModelProtocol(base, model)).isSameAs(base);
    }

    // ── 包 A-01：「宿主 → 车道」的选项通道（宿主侧唯一一环）──────────────

    /**
     * 请求期的 {@code cacheRetention} 变成 {@code ApiOptions.extra} 的字符串键。
     *
     * <p>这条通道的**两端**各有夹具：本文件钉宿主侧的这一环（{@code StreamOptions} →
     * {@code extra}），{@code AnthropicCacheControlWireTest} 钉车道侧的读取与落线。
     * 少了任一端，「压缩摘要的 none 到不了车道」都不算被守住（{@code 原 docs/53 §12.7} 的
     * 「通道没夹具」是零红成因之一）。</p>
     */
    @Test
    void cacheExtraCarriesTheRetentionAsAWireName() {
        assertThat(DefaultProviders.cacheExtra(options(CacheRetention.NONE)))
            .containsEntry("cacheRetention", "none");
        assertThat(DefaultProviders.cacheExtra(options(CacheRetention.LONG)))
            .containsEntry("cacheRetention", "long");
        assertThat(DefaultProviders.cacheExtra(options(CacheRetention.SHORT)))
            .containsEntry("cacheRetention", "short");
    }

    @Test
    void cacheExtraIsEmptyWhenNoRetentionWasRequested() {
        // ⚠️ 缺席必须**空着**：车道据此回落到 PI_CACHE_RETENTION 与 "short"。
        // 在这里塞一个默认值会把环境变量静默屏蔽（原 docs/54 §4.4）。
        assertThat(DefaultProviders.cacheExtra(StreamOptions.defaults())).isEmpty();
    }

    /**
     * docs/13 §3.7：宿主侧三个重建点（per-model、protocol、暖请求 maxRetries）
     * 必须把 {@code telemetry} 带到车道；漏传不编译失败，只能逐点断言。
     */
    @Test
    void requestOptionRebuildsPreserveTelemetry() {
        var span = new InMemoryTelemetryContext().openSpan(new SpanOptions("sentinel"));
        var env = Map.of("REGION", "eu");
        var base = new ApiOptions("", "sk", java.time.Duration.ofSeconds(1), 0,
            Map.of(), AuthKind.API_KEY, span, null, env);
        var model = new ModelInfo(ModelId.of("alpha", "anthropic/claude-x"), "X",
            Set.of(), 128_000, 16_384, false, PricingInfo.UNKNOWN,
            ThinkingLevelMap.empty(), Map.of(), Map.of(), ModelCompat.NONE, "anthropic-messages");

        assertThat(DefaultProviders.withPerModelOverrides(base, model).telemetry())
            .isSameAs(span);
        assertThat(DefaultProviders.withModelProtocol(base, model).telemetry())
            .isSameAs(span);
        assertThat(DefaultProviders.withMaxRetries(base, 0).telemetry())
            .isSameAs(span);
        // docs/19 #50：三个重建点都不得丢掉请求级 env。
        assertThat(DefaultProviders.withPerModelOverrides(base, model).env()).isEqualTo(env);
        assertThat(DefaultProviders.withModelProtocol(base, model).env()).isEqualTo(env);
        assertThat(DefaultProviders.withMaxRetries(base, 0).env()).isEqualTo(env);
    }

    private static StreamOptions options(CacheRetention retention) {
        return new StreamOptions(java.util.OptionalInt.of(64), java.util.OptionalDouble.empty(),
            java.util.Optional.empty(), java.util.Optional.of(retention));
    }
}
