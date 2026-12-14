package com.pijava.ai.provider;

import com.pijava.ai.api.ApiOptions;
import com.pijava.ai.api.ChatApi;
import com.pijava.ai.protocol.GoogleInteractionsApi;

/**
 * Google AI Ultra plan provider — 四个固定模型经 Interactions API 走用户配额。
 * 对齐 pi {@code providers/google-ai-ultra.ts}：plan 没有模型列表端点，清单来自
 * vendor 的 catalog 定义（分片 {@code google-ai-ultra.json}）；用量由 plan 覆盖，无成本。
 *
 * <p>pi 的该 provider 不在 {@code builtinProviders()} 里——Google 逐 app 批准 OAuth
 * client，应用须注册自己的 client（java 侧登录流随 A06b 落地）；本类先按内置注册
 * 提供模型可见性，凭证由 OAuth 机制注入（{@code apiKey} 携带 access token）。</p>
 */
public final class GoogleAiUltraProvider extends ConfigurableProvider {

    @Override
    protected ProviderConfig config() {
        return ProviderConfig.single(
            "google-ai-ultra", "Google AI Ultra plan",
            GoogleInteractionsApi.DEFAULT_BASE_URL,
            (String) null, Protocol.GOOGLE_INTERACTIONS,
            BuiltinModelCatalogs.catalog("google-ai-ultra"));
    }

    @Override
    protected ChatApi createChatApi(Protocol protocol, ApiOptions options) {
        return switch (protocol) {
            case GOOGLE_INTERACTIONS -> new GoogleInteractionsApi(options);
            default -> throw new IllegalArgumentException(
                "GoogleAiUltraProvider cannot serve protocol " + protocol);
        };
    }
}
