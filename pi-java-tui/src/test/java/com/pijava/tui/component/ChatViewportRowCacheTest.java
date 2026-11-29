package com.pijava.tui.component;

import java.util.List;

import dev.tamboui.buffer.Buffer;
import dev.tamboui.layout.Rect;
import dev.tamboui.terminal.Frame;
import dev.tamboui.toolkit.element.DefaultRenderContext;
import dev.tamboui.toolkit.element.ElementRegistry;
import dev.tamboui.toolkit.event.EventRouter;
import dev.tamboui.toolkit.focus.FocusManager;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * R30：纯滚动帧复用 flatten 结果（pi {@code LayoutFrame.renderCache} 对位）。
 * 内容/宽度/展开态变化时必须失效，否则会渲染过期行。
 */
class ChatViewportRowCacheTest {

    private static void render(ChatViewportElement element, int width, int height)
            throws Exception {
        var buffer = Buffer.empty(new Rect(0, 0, width, height));
        var frame = Frame.forTesting(buffer);
        var focus = new FocusManager();
        var router = new EventRouter(focus, new ElementRegistry());
        var context = new DefaultRenderContext(focus, router);
        var mark = dev.tamboui.tui.RenderThread.class
            .getDeclaredMethod("markAsRenderThread");
        mark.setAccessible(true);
        mark.invoke(null);
        try {
            element.render(frame, new Rect(0, 0, width, height), context);
        } finally {
            var clear = dev.tamboui.tui.RenderThread.class
                .getDeclaredMethod("clearRenderThread");
            clear.setAccessible(true);
            clear.invoke(null);
        }
    }

    private static ChatViewportElement viewport() {
        var element = new ChatViewportElement();
        element.messages(List.of(new ChatMessage.User("hello"), new ChatMessage.User("world")), null);
        return element;
    }

    @Test
    void reusesFlattenForIdenticalFrames() throws Exception {
        var element = viewport();
        render(element, 20, 5);
        render(element, 20, 5);
        render(element, 20, 5);
        assertThat(element.flattenCount).isEqualTo(1);
    }

    @Test
    void reusesFlattenWhileOnlyScrolling() throws Exception {
        var element = viewport();
        render(element, 20, 3);
        element.scrollState().scrollByRows(1, element.rowCount(), element.visibleRows());
        render(element, 20, 3);
        assertThat(element.flattenCount).isEqualTo(1);
        assertThat(element.lastRowCount).isGreaterThan(0);
    }

    @Test
    void invalidatesOnNewDraft() throws Exception {
        var element = viewport();
        render(element, 20, 5);
        element.messages(List.of(new ChatMessage.User("hello"), new ChatMessage.User("world")),
            new ChatMessage.Markdown("streaming"));
        render(element, 20, 5);
        assertThat(element.flattenCount).isEqualTo(2);
    }

    @Test
    void invalidatesOnWidthChange() throws Exception {
        var element = viewport();
        render(element, 20, 5);
        render(element, 30, 5);
        assertThat(element.flattenCount).isEqualTo(2);
    }

    @Test
    void invalidatesOnMessageReplacement() throws Exception {
        var element = viewport();
        render(element, 20, 5);
        // 同内容新实例（流式/部分更新换引用）也必须重算，避免复用过期行。
        element.messages(List.of(new ChatMessage.User("hello"), new ChatMessage.User("world")), null);
        render(element, 20, 5);
        assertThat(element.flattenCount).isEqualTo(2);
    }
}
