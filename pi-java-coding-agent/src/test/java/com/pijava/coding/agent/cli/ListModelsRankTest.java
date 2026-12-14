package com.pijava.coding.agent.cli;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.pijava.ai.catalog.ModelCompat;
import com.pijava.ai.catalog.ModelInfo;
import com.pijava.ai.model.ModelCapability;
import com.pijava.ai.model.ModelId;
import com.pijava.ai.model.PricingInfo;
import com.pijava.ai.thinking.ThinkingLevelMap;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** A04/L7：{@code --list-models} 用 rank 作为 model id 之后的次级排序键。 */
class ListModelsRankTest {

    private static ModelInfo model(String id, Integer rank) {
        return new ModelInfo(ModelId.of("p", id), id,
            Set.of(ModelCapability.TEXT), 1000, 100, false, PricingInfo.UNKNOWN,
            ThinkingLevelMap.empty(), Map.of(), Map.of(), ModelCompat.NONE,
            null, null, null, null, Map.of(), rank, null);
    }

    @Test
    void rankSortsBeforeModelNameAndAbsentRanksGoLast() {
        var models = new ArrayList<>(List.of(
            model("z", null), model("b", 5), model("a", 2), model("c", 5)));

        models.sort(ListModelsCommand.comparator());

        assertThat(models).extracting(m -> m.id().modelName())
            .containsExactly("a", "b", "c", "z");
    }
}
