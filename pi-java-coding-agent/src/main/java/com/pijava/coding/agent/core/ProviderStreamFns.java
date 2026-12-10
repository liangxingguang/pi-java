package com.pijava.coding.agent.core;

import java.util.function.Supplier;

import com.pijava.agent.harness.StreamFn;
import com.pijava.ai.api.CacheWarmingPolicy;
import com.pijava.ai.auth.Credentials;
import com.pijava.ai.provider.Provider;
import com.pijava.ai.provider.ProviderRegistry;
import com.pijava.coding.agent.cli.Args;
import com.pijava.coding.agent.extension.bridge.ProviderEventBridge;

/**
 * 请求面装配：每次请求从 {@link Supplier} 现读 {@link Settings}，让 Web
 * 设置面板写入的 baseUrl/apiKey 在下一条请求生效，无需重启会话。
 */
final class ProviderStreamFns {

    private ProviderStreamFns() {}

    static StreamFn streamFnFor(Args args, String defaultProvider,
                                ProviderRegistry providers, Supplier<Settings> settings,
                                String sessionId, ProviderEventBridge bridge) {
        var fallbackName = DefaultProviders.resolveProviderName(args, defaultProvider);
        return (model, context, options) -> {
            var current = settings.get();
            var provider = providerFor(providers, model.provider(), fallbackName);
            return DefaultProviders.streamBlocking(provider, model, context, options,
                DefaultProviders.apiOptions(args, model.provider(), current,
                    Credentials::resolveCredential,
                    DefaultProviders.requestExtra(options, sessionId)),
                bridge, current, sessionId);
        };
    }

    static StreamFn warmStreamFnFor(Args args, String defaultProvider,
                                    ProviderRegistry providers, Supplier<Settings> settings,
                                    String sessionId, ProviderEventBridge bridge) {
        var fallbackName = DefaultProviders.resolveProviderName(args, defaultProvider);
        return (model, context, options) -> {
            var current = settings.get();
            var provider = providerFor(providers, model.provider(), fallbackName);
            // pi cache-warming.ts:76-79：暖重放重复上一请求，不改写会话的 Anthropic
            // thread 状态（extra 通道见 AnthropicStreamSupport.disableContinuationOf）。
            var warm = CacheWarmingPolicy.WARM_REQUEST_OPTIONS;
            var extra = DefaultProviders.requestExtra(options, sessionId);
            extra.put("disableContinuation", warm.disableContinuation());
            var resolved = DefaultProviders.apiOptions(args, model.provider(), current,
                Credentials::resolveCredential, extra);
            resolved = DefaultProviders.withMaxRetries(resolved, warm.maxRetries());
            return DefaultProviders.streamBlocking(provider, model, context, options, resolved,
                bridge, current, true, sessionId);
        };
    }

    private static Provider providerFor(ProviderRegistry providers, String name,
                                        String fallbackName) {
        return providers.get(name).orElseGet(() -> {
            System.err.println("[provider] unknown model provider \"" + name
                + "\"; falling back to \"" + fallbackName + "\"");
            return providers.get(fallbackName).orElseThrow(
                () -> new IllegalStateException("Unknown provider: " + fallbackName));
        });
    }
}
