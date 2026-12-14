package com.pijava.ai.catalog;

import java.util.Map;
import java.util.Set;

import com.pijava.ai.model.ModelCapability;
import com.pijava.ai.model.ModelId;
import com.pijava.ai.model.PricingInfo;
import com.pijava.ai.provider.BuiltinModelCatalogs;
import com.pijava.ai.thinking.ThinkingLevelMap;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * A09 线格钉子（候选锚点 {@code fa1dfe547}）：
 * DeepSeek Flash 保留中途 system 消息；Groq 自定义端点默认关闭 strict tools。
 */
class A09CompatReanchorTest {

    private static ModelInfo groqModel(ModelCompat compat) {
        return new ModelInfo(
            ModelId.of("groq", "llama-3.3-70b-versatile"), "Groq model",
            Set.of(ModelCapability.TEXT), 128_000, 8_192, false, PricingInfo.UNKNOWN,
            ThinkingLevelMap.empty(), Map.of(), Map.of(), compat);
    }

    @Test
    void deepSeekFlashKeepsMidConversationSystemMessages() {
        var flash = BuiltinModelCatalogs.catalog("deepseek")
            .find(ModelId.of("deepseek", "deepseek-flash")).orElseThrow();
        var pro = BuiltinModelCatalogs.catalog("deepseek")
            .find(ModelId.of("deepseek", "deepseek-v4-pro")).orElseThrow();

        assertThat(flash.compat().supportsMidConvoSystemMessages()).isTrue();
        assertThat(pro.compat().supportsMidConvoSystemMessages()).isNull();
    }

    @Test
    void customGroqEndpointDisablesStrictMode() {
        var compat = CompatResolver.forCompletions(
            groqModel(ModelCompat.NONE), "https://api.groq.com/openai/v1");

        assertThat(compat.supportsStrictMode()).isFalse();
    }

    @Test
    void explicitStrictModeStillWinsForGroq() {
        var explicit = ModelCompat.NONE.toBuilder().supportsStrictMode(true).build();
        var compat = CompatResolver.forCompletions(
            groqModel(explicit), "https://api.groq.com/openai/v1");

        assertThat(compat.supportsStrictMode()).isTrue();
    }
}
