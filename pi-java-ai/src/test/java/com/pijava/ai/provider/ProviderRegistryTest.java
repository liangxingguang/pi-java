package com.pijava.ai.provider;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests for built-in loading and ServiceLoader discovery.
 */
class ProviderRegistryTest {

    @Test
    void loadBuiltinProvidersRegistersTwentySeven() {
        var registry = ProviderRegistry.create();
        assertThat(registry.loadBuiltinProviders()).isEqualTo(27);
        assertThat(registry.listAll()).hasSize(27);
        assertThat(registry.get("google-ai-ultra")).isPresent();
        assertThat(registry.get("minimax-cn")).isPresent();
        assertThat(registry.get("ollama")).isPresent();
        assertThat(registry.get("openrouter")).isPresent();
        assertThat(registry.get("openrouter-images")).isPresent();
        assertThat(registry.get("openai-images")).isPresent();
        assertThat(registry.get("xai")).isPresent();
        assertThat(registry.get("radius")).isPresent();
        assertThat(registry.get("qwen-token-plan")).isPresent();
        assertThat(registry.get("qwen-token-plan-individual")).isPresent();
        assertThat(registry.get("qwen-token-plan-individual-cn")).isPresent();
        assertThat(registry.get("xiaomi-token-plan-ams")).isPresent();
        assertThat(registry.get("xiaomi-token-plan-sgp")).isPresent();
    }

    @Test
    void listByProtocolFindsAnthropicCompatibleProviders() {
        var registry = ProviderRegistry.create();
        registry.loadBuiltinProviders();
        var names = registry.listByProtocol(Protocol.ANTHROPIC_MESSAGES).stream()
            .map(Provider::name)
            .toList();
        assertThat(names).contains("anthropic", "minimax", "minimax-cn");
        assertThat(names).doesNotContain("openai", "ollama");
    }

    @Test
    void discoverFromServiceLoaderRegistersTestFactory() {
        var registry = ProviderRegistry.create();
        registry.discoverFromServiceLoader();
        assertThat(registry.get("test-discovered")).isPresent();
    }

    @Test
    void builtinRegistrationWinsOverServiceLoaderDuplicate() {
        var registry = ProviderRegistry.create();
        registry.loadBuiltinProviders();
        registry.discoverFromServiceLoader();
        assertThat(registry.get("anthropic")).isPresent();
        assertThat(registry.get("anthropic").orElseThrow())
            .isInstanceOf(AnthropicProvider.class);
        assertThat(registry.get("test-discovered")).isPresent();
    }
}
