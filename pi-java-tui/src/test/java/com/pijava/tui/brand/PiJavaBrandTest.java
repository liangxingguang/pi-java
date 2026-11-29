package com.pijava.tui.brand;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** B301：pi-java 自有品牌资产（不复制 pi 品牌）。 */
class PiJavaBrandTest {

    @Test
    void logoLinesAreTwoLinesOfOwnBrand() {
        var lines = PiJavaBrand.logoLines("1.2.3");

        assertThat(lines).containsExactly(
            " ▟▀▙  pi-java  v1.2.3",
            " ▜▄▛  Pure Java · JDK 25");
        assertThat(String.join("\n", lines)).doesNotContain("Earendil", "mariozechner.at");
    }

    @Test
    void announcementIsBorderedAndEqualWidth() {
        var lines = PiJavaBrand.announcementLines("1.2.3", 12);

        assertThat(lines).hasSize(4);
        assertThat(lines.get(0)).startsWith("╭").endsWith("╮");
        assertThat(lines.get(3)).startsWith("╰").endsWith("╯");
        assertThat(lines.get(1)).contains("pi-java").contains("Pure Java coding agent");
        assertThat(lines.get(2)).contains("v1.2.3").contains("12 modules").contains("JDK 25");
        assertThat(lines).extracting(String::length).containsOnly(lines.get(0).length());
        assertThat(String.join("\n", lines)).doesNotContain("pi has joined Earendil",
            "mariozechner.at");
    }

    @Test
    void fallbackWordmarkCarriesNameAndVersion() {
        assertThat(PiJavaBrand.fallbackWordmark("1.2.3")).isEqualTo("pi-java v1.2.3");
    }
}
