package com.pijava.ai.provider;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import com.pijava.ai.model.ModelId;
import com.pijava.ai.provider.ModelsJsonSchema.ModelDef;
import com.pijava.ai.provider.ModelsJsonSchema.ModelOverrideDef;
import com.pijava.ai.provider.ModelsJsonSchema.ProviderDef;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

/** A04：models.json 的 pi-agent 主流 rank/label 字段必须抵达 ModelInfo。 */
class ModelsJsonRankLabelTest {

    @TempDir
    Path tmp;

    @Test
    void readsRankAndLabelFromModelDefinition() throws IOException {
        var path = tmp.resolve("models.json");
        Files.writeString(path, """
            {"providers": {"relay": {
              "baseUrl": "https://relay.example.com",
              "api": "openai-completions",
              "models": [
                {"id": "m1", "rank": 3, "label": "Fast Model"},
                {"id": "m2"}
              ]
            }}}
            """);

        var catalog = ModelsJsonConfig.load(path).catalog();
        var m1 = catalog.find(ModelId.of("relay", "m1")).orElseThrow();
        var m2 = catalog.find(ModelId.of("relay", "m2")).orElseThrow();

        assertThat(m1.rank()).isEqualTo(3);
        assertThat(m1.label()).isEqualTo("Fast Model");
        assertThat(m2.rank()).isNull();
        assertThat(m2.label()).isNull();
    }

    @Test
    void mergeAndOverridePreserveAndOverrideRankLabel() {
        var base = new ProviderDef(null, null, null, null,
            java.util.List.of(new ModelDef("m", "Ranked", null, null, null, null, null,
                null, null, null, null, null, null, null, null, null, 5, "Base Label")),
            null,
            java.util.Map.of("m", new ModelOverrideDef(null, null, null, null, null, null,
                null, null, null, null, null, null, null, 1, "Override Label")),
            null);

        var merged = ModelJsonMerge.merge("p", java.util.List.of(), base).getFirst();

        assertThat(merged.rank()).isEqualTo(1);
        assertThat(merged.label()).isEqualTo("Override Label");
    }

    @Test
    void withFieldsPreservesRankLabelThroughMergePhases() {
        var baseModel = new com.pijava.ai.catalog.ModelInfo(
            ModelId.of("p", "m"), "M", java.util.Set.of(), 1000, 100, false,
            com.pijava.ai.model.PricingInfo.UNKNOWN,
            com.pijava.ai.thinking.ThinkingLevelMap.empty(),
            java.util.Map.of(), java.util.Map.of(),
            com.pijava.ai.catalog.ModelCompat.NONE, null, null, null, null,
            java.util.Map.of(), 2, "Model Label");
        var cfg = new ProviderDef(null, "https://relay.example.com", null, null,
            null, null, null, null);

        var merged = ModelJsonMerge.merge("p", java.util.List.of(baseModel), cfg).getFirst();

        assertThat(merged.rank()).isEqualTo(2);
        assertThat(merged.label()).isEqualTo("Model Label");
    }
}
