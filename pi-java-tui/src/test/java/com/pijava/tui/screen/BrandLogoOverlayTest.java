package com.pijava.tui.screen;

import static org.assertj.core.api.Assertions.assertThat;

import com.pijava.tui.util.ElementRenderSupport;

import dev.tamboui.tui.event.KeyCode;
import dev.tamboui.tui.event.KeyEvent;

import org.junit.jupiter.api.Test;

/** B301：彩蛋 overlay 的渲染与关闭。 */
class BrandLogoOverlayTest {

    private static String row(dev.tamboui.buffer.Buffer buffer, int y) {
        var sb = new StringBuilder();
        for (int x = 0; x < buffer.width(); x++) {
            sb.append(buffer.get(x, y).symbol());
        }
        return sb.toString();
    }

    @Test
    void rendersOwnLogoAndCloseHint() throws Exception {
        var overlay = new BrandLogoOverlay();
        var buffer = ElementRenderSupport.render(overlay.render(), 60, 4);

        assertThat(row(buffer, 0)).contains("pi-java").contains("v");
        assertThat(row(buffer, 1)).contains("Pure Java");
        assertThat(row(buffer, 2)).contains("Esc to close");
    }

    @Test
    void escapeOrEnterClosesOverlay() {
        var overlay = new BrandLogoOverlay();

        assertThat(overlay.onKeyEvent(KeyEvent.ofChar('a'))).isFalse();
        assertThat(overlay.isDone()).isFalse();
        assertThat(overlay.onKeyEvent(KeyEvent.ofKey(KeyCode.ESCAPE))).isTrue();
        assertThat(overlay.isDone()).isTrue();
        assertThat(overlay.onKeyEvent(KeyEvent.ofKey(KeyCode.ENTER))).isTrue();
    }
}
