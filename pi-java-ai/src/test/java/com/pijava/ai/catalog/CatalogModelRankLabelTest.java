package com.pijava.ai.catalog;

import java.util.List;
import java.util.Map;
import java.util.Set;

import com.pijava.ai.model.ModelCapability;
import com.pijava.ai.model.ModelId;
import com.pijava.ai.model.PricingInfo;
import com.pijava.ai.thinking.ThinkingLevelMap;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** A04：目录 wire DTO 的 rank/label 双向保真。 */
class CatalogModelRankLabelTest {

    private static ModelInfo model(Integer rank, String label) {
        return new ModelInfo(ModelId.of("p", "m"), "Display Name",
            Set.of(ModelCapability.TEXT), 1000, 100, false, PricingInfo.UNKNOWN,
            ThinkingLevelMap.empty(), Map.of(), Map.of(), ModelCompat.NONE,
            null, null, null, null, Map.of(), rank, label);
    }

    @Test
    void rankAndLabelRoundTrip() {
        var dto = CatalogModel.fromModelInfo(model(4, "Wire Label"));
        var back = dto.toModelInfo();

        assertThat(dto.rank()).isEqualTo(4);
        assertThat(dto.label()).isEqualTo("Wire Label");
        assertThat(back.rank()).isEqualTo(4);
        assertThat(back.label()).isEqualTo("Wire Label");
    }

    @Test
    void oldNineArgConstructorKeepsRankAndLabelAbsent() {
        var dto = new CatalogModel("p", "m", "Display Name", List.of("text"),
            1000, 100, false, 0, 0);

        assertThat(dto.rank()).isNull();
        assertThat(dto.label()).isNull();
        assertThat(dto.toModelInfo().rank()).isNull();
        assertThat(dto.toModelInfo().label()).isNull();
    }
}
