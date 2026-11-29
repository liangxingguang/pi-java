package com.pijava.tui.screen;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import com.pijava.coding.agent.extension.ExtensionComponent;
import com.pijava.coding.agent.extension.ExtensionUiHostEnv;
import com.pijava.tui.util.ElementRenderSupport;

import dev.tamboui.toolkit.element.Element;

import org.junit.jupiter.api.Test;

/** B301：内置品牌 header 的宽度回落与扩展优先级。 */
class BrandHeaderTest {

    private static String render(Element element, int width) throws Exception {
        var buffer = ElementRenderSupport.render(element, width, 1);
        var sb = new StringBuilder();
        for (int x = 0; x < width; x++) {
            sb.append(buffer.get(x, 0).symbol());
        }
        return sb.toString();
    }

    @Test
    void builtInHeaderHasTwoLinesOnWideTerminal() throws Exception {
        var layer = new ExtensionInjectionLayer();
        layer.setTerminalWidthSource(() -> 80);

        var rows = layer.headerRows();

        assertThat(rows).hasSize(2);
        assertThat(render(rows.get(0), 80)).contains("pi-java").contains("v");
        assertThat(render(rows.get(1), 80)).contains("Pure Java");
        // 2 行品牌 header + 既有 widget 空区 spacer 1 行。
        assertThat(layer.extensionAreaLineCount()).isEqualTo(3);
    }

    @Test
    void narrowTerminalFallsBackToSingleWordmark() throws Exception {
        var layer = new ExtensionInjectionLayer();
        layer.setTerminalWidthSource(() -> 12);

        var rows = layer.headerRows();

        assertThat(rows).hasSize(1);
        assertThat(render(rows.get(0), 12)).contains("pi-java");
    }

    @Test
    void customHeaderStillTakesPriority() throws Exception {
        var layer = new ExtensionInjectionLayer();
        layer.setTerminalWidthSource(() -> 80);
        layer.setExtensionHeader(env -> new ExtensionComponent() {
            @Override
            public List<String> render(int width) {
                return List.of("custom-header");
            }

            @Override
            public void handleInput(com.pijava.coding.agent.core.KeybindingsManager.KeyStroke key) {
            }
        }, (ExtensionUiHostEnv) null);

        var rows = layer.headerRows();

        assertThat(rows).hasSize(1);
        assertThat(render(rows.get(0), 80)).contains("custom-header");
    }
}
