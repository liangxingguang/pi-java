package com.pijava.tui.util;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.LinkedHashSet;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** S2：Kitty 传输复用、最大行数与离屏缓存预算（pi terminal-image 对位）。 */
class KittyImageRegistryTest {

    private KittyImageRegistry registry;

    @BeforeEach
    void setUp() {
        registry = KittyImageRegistry.newInstance();
    }

    private static KittyImageRegistry.Entry entry(int rows) {
        return new KittyImageRegistry.Entry(10, rows, 100, rows * 18, 1000, 100L * 100 * rows * 18);
    }

    @Test
    void transmissionHappensOnlyOncePerImage() {
        assertThat(registry.needsTransmission(7, entry(3))).isTrue();
        assertThat(registry.needsTransmission(7, entry(3))).isFalse();
        assertThat(registry.maxRows()).isEqualTo(3);
    }

    @Test
    void maxRowsTracksTallestRegisteredImage() {
        registry.needsTransmission(1, entry(2));
        registry.needsTransmission(2, entry(9));
        assertThat(registry.maxRows()).isEqualTo(9);
    }

    @Test
    void evictsOffscreenImagesBeyondCountBudget() {
        for (int id = 1; id <= 20; id++) {
            registry.needsTransmission(id, entry(1));
        }
        Set<Integer> visible = new LinkedHashSet<>();
        visible.add(20);
        registry.noteVisible(visible);

        var evicted = registry.evictOffscreen(visible);

        assertThat(evicted).hasSize(3).doesNotContain(20);
        assertThat(registry.needsTransmission(evicted.get(0), entry(1))).isTrue();
    }

    @Test
    void visibleImagesAreNeverEvicted() {
        for (int id = 1; id <= 20; id++) {
            registry.needsTransmission(id, entry(1));
        }
        Set<Integer> visible = new LinkedHashSet<>();
        for (int id = 1; id <= 20; id++) {
            visible.add(id);
        }
        assertThat(registry.evictOffscreen(visible)).isEmpty();
    }

    @Test
    void clearResetsMetadata() {
        registry.needsTransmission(1, entry(4));
        registry.clear();
        assertThat(registry.maxRows()).isZero();
        assertThat(registry.needsTransmission(1, entry(4))).isTrue();
    }
}
