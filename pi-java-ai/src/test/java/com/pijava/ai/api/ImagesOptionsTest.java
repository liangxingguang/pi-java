package com.pijava.ai.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/** B307：ImagesOptions 是 ApiOptions.extra 的类型化视图（pi {@code ImagesOptions}）。 */
class ImagesOptionsTest {

    @Test
    void readsTypedValuesFromExtra() {
        var extra = new LinkedHashMap<String, Object>();
        extra.put("aspectRatio", "16:9");
        extra.put("size", "2K");
        extra.put("metadata", Map.of("seed", 7));
        var options = new ApiOptions("", null, null, 0, extra, null, null, null,
            Map.of());

        var images = ImagesOptions.from(options);
        assertThat(images.aspectRatio()).isEqualTo("16:9");
        assertThat(images.size()).isEqualTo("2K");
        assertThat(images.metadata()).containsEntry("seed", 7);
    }

    @Test
    void treatsAbsentOrBlankValuesAsMissing() {
        assertThat(ImagesOptions.from(null)).isEqualTo(ImagesOptions.empty());
        assertThat(ImagesOptions.of("  ", "")).isEqualTo(ImagesOptions.empty());

        var extra = new LinkedHashMap<String, Object>();
        extra.put("aspectRatio", " ");
        extra.put("size", "1K");
        var options = new ApiOptions("", null, null, 0, extra, null, null, null,
            Map.of());
        var images = ImagesOptions.from(options);
        assertThat(images.aspectRatio()).isNull();
        assertThat(images.size()).isEqualTo("1K");
    }

    @Test
    void toExtraOnlyWritesPresentFields() {
        assertThat(ImagesOptions.empty().toExtra()).isEmpty();
        assertThat(ImagesOptions.of("1:1", "1K").toExtra())
            .containsExactlyInAnyOrderEntriesOf(Map.of("aspectRatio", "1:1", "size", "1K"));
        assertThat(new ImagesOptions(null, null, Map.of("seed", 1)).toExtra())
            .containsEntry("metadata", Map.of("seed", 1));
    }

    @Test
    void roundTripsThroughExtra() {
        var images = new ImagesOptions("4:3", "4K", Map.of("quality", "high"));
        var options = new ApiOptions("", null, null, 0, images.toExtra(), null, null, null,
            Map.of());
        assertThat(ImagesOptions.from(options)).isEqualTo(images);
    }

    @Test
    void ignoresNonStringExtras() {
        var extra = new LinkedHashMap<String, Object>();
        extra.put("aspectRatio", 16);
        extra.put("size", List.of("1K"));
        var options = new ApiOptions("", null, null, 0, extra, null, null, null,
            Map.of());
        assertThat(ImagesOptions.from(options)).isEqualTo(ImagesOptions.empty());
    }
}
