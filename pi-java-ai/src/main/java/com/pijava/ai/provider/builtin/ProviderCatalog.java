package com.pijava.ai.provider.builtin;

import java.util.ArrayList;
import java.util.List;

import com.pijava.ai.catalog.BuiltinCatalog;
import com.pijava.ai.catalog.ModelCatalog;
import com.pijava.ai.catalog.ModelInfo;
import com.pijava.ai.provider.AnthropicProvider;
import com.pijava.ai.provider.DeepSeekProvider;
import com.pijava.ai.provider.GoogleAiUltraProvider;
import com.pijava.ai.provider.GoogleProvider;
import com.pijava.ai.provider.MistralProvider;
import com.pijava.ai.provider.OpenAIProvider;
import com.pijava.ai.provider.Protocol;
import com.pijava.ai.provider.Provider;

/**
 * Built-in Provider catalog — the 5 Phase 1 providers, the 11
 * Phase 6 China-focused additions, the OpenRouter images provider,
 * the OpenRouter chat provider (包 A-02), plus the xai provider
 * (包 44；批 31 加 Radius；docs/11 加 5 个 Token Plan provider；A06 加 google-ai-ultra；27 total).
 */
public final class ProviderCatalog {

    private ProviderCatalog() {}

    /** All built-in providers in stable registration order. */
    public static List<Provider> all() {
        var providers = new ArrayList<Provider>();
        providers.add(new AnthropicProvider());
        providers.add(new OpenAIProvider());
        providers.add(new GoogleProvider());
        providers.add(new GoogleAiUltraProvider());
        providers.add(new DeepSeekProvider());
        providers.add(new MistralProvider());
        providers.add(new MoonshotAiCnProvider());
        providers.add(new MoonshotAiProvider());
        providers.add(new ZaiCodingCnProvider());
        providers.add(new ZaiProvider());
        providers.add(new QwenTokenPlanProvider());
        providers.add(new QwenTokenPlanCnProvider());
        providers.add(new QwenTokenPlanIndividualProvider());
        providers.add(new QwenTokenPlanIndividualCnProvider());
        providers.add(new XiaomiProvider());
        providers.add(new XiaomiTokenPlanCnProvider());
        providers.add(new XiaomiTokenPlanAmsProvider());
        providers.add(new XiaomiTokenPlanSgpProvider());
        providers.add(new MiniMaxCnProvider());
        providers.add(new MiniMaxProvider());
        providers.add(new AntLingProvider());
        providers.add(new OllamaProvider());
        providers.add(new OpenRouterProvider());
        providers.add(new OpenRouterImagesProvider());
        providers.add(new OpenAIImagesProvider());
        providers.add(new XaiProvider());
        providers.add(new RadiusProvider());
        return List.copyOf(providers);
    }

    /** Providers that declare support for {@code protocol}. */
    public static List<Provider> byProtocol(Protocol protocol) {
        return all().stream()
            .filter(p -> p.supportedProtocols().contains(protocol))
            .toList();
    }

    /** Aggregate built-in model catalog across every provider. */
    public static ModelCatalog allModels() {
        var models = new ArrayList<ModelInfo>();
        for (var provider : all()) {
            models.addAll(provider.builtinModels().listModels());
        }
        return BuiltinCatalog.of(models);
    }
}
