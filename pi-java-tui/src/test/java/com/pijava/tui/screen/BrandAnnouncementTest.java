package com.pijava.tui.screen;

import static org.assertj.core.api.Assertions.assertThat;

import com.pijava.tui.brand.PiJavaBrand;

import org.junit.jupiter.api.Test;

/** B301：启动公告卡的文本载体。 */
class BrandAnnouncementTest {

    @Test
    void textMatchesBrandLinesWithoutPiBranding() {
        var text = new BrandAnnouncement("1.2.3", 12).text();

        assertThat(text).isEqualTo(
            String.join("\n", PiJavaBrand.announcementLines("1.2.3", 12)));
        assertThat(text).doesNotContain("Earendil", "mariozechner.at", "pi has joined");
    }
}
