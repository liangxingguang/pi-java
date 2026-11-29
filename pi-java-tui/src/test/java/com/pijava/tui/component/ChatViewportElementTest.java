package com.pijava.tui.component;

import java.util.ArrayList;
import java.util.List;

import com.pijava.ai.message.ContentBlock;

import dev.tamboui.buffer.Buffer;
import dev.tamboui.layout.Rect;
import dev.tamboui.terminal.Frame;
import dev.tamboui.toolkit.element.DefaultRenderContext;
import dev.tamboui.toolkit.element.ElementRegistry;
import dev.tamboui.toolkit.event.EventRouter;
import dev.tamboui.toolkit.focus.FocusManager;
import dev.tamboui.tui.event.KeyModifiers;
import dev.tamboui.tui.event.MouseButton;
import dev.tamboui.tui.event.MouseEvent;
import dev.tamboui.tui.event.MouseEventKind;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Phase 3 alignment design §7.1: row-level viewport rendering assertions —
 * mid-message slicing (root cause A), reflow-on-resize (root cause B),
 * sticky follow semantics, clamping, and the scrollbar.
 */
class ChatViewportElementTest {

    private static final ChatMessage USER_HELLO = new ChatMessage.User("hello");

    private static Buffer render(ChatViewportElement element, int width, int height)
            throws Exception {
        return mouseHarness(element, width, height).buffer();
    }

    /** Renders once and keeps the router so tests can drive mouse events. */
    private static MouseHarness mouseHarness(ChatViewportElement element,
                                             int width, int height) throws Exception {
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
        return new MouseHarness(buffer, element, router, focus, width, height);
    }

    private static MouseEvent mouse(MouseEventKind kind, MouseButton button, int x, int y) {
        return new MouseEvent(kind, button, x, y, KeyModifiers.of(false, false, false));
    }

    private record MouseHarness(
        Buffer buffer,
        ChatViewportElement element,
        EventRouter router,
        FocusManager focus,
        int width,
        int height
    ) {
        void route(MouseEvent event) {
            router.route(event);
        }
    }

    private static String row(Buffer buffer, int y, int width) {
        var out = new StringBuilder();
        for (int x = 0; x < width; x++) {
            var cell = buffer.get(x, y);
            if (cell.isContinuation()) {
                continue;
            }
            out.append(cell.symbol());
        }
        return out.toString().stripTrailing();
    }

    private static List<String> rows(Buffer buffer, int height, int width) {
        var out = new ArrayList<String>();
        for (int y = 0; y < height; y++) {
            out.add(row(buffer, y, width));
        }
        return out;
    }

    private static ChatViewportElement viewport(List<ChatMessage> messages,
                                                ChatMessage draft) {
        return new ChatViewportElement().scrollbar(false).messages(messages, draft);
    }

    @Test
    void rendersMessageRowsInOrder() throws Exception {
        var element = viewport(List.of(
            USER_HELLO,
            new ChatMessage.Assistant(List.of(
                new ContentBlock.TextContent("world")))), null);
        var buffer = render(element, 20, 3);
        assertThat(row(buffer, 0, 20)).isEqualTo("› hello");
        assertThat(row(buffer, 1, 20)).isEmpty(); // blank row between blocks
        assertThat(row(buffer, 2, 20)).isEqualTo("• world");
    }

    @Test
    void sliceShowsContinuationRowsWhenOffsetLandsMidMessage() throws Exception {
        var element = viewport(List.of(
            new ChatMessage.User("aaaa\nbbbb\ncccc\ndddd\neeee\nffff")), null);
        var buffer = render(element, 20, 1);
        assertThat(row(buffer, 0, 20)).isEqualTo("  ffff"); // sticky bottom

        var state = element.scrollState();
        state.scrollByRows(-3, 6, 1); // up 3 → offset 2 (away)
        buffer = render(element, 20, 1);
        assertThat(row(buffer, 0, 20)).isEqualTo("  cccc");

        state.scrollByRows(1, 6, 1);
        buffer = render(element, 20, 1);
        assertThat(row(buffer, 0, 20)).isEqualTo("  dddd");

        state.scrollByRows(1, 6, 1);
        buffer = render(element, 20, 1);
        assertThat(row(buffer, 0, 20)).isEqualTo("  eeee");
    }

    @Test
    void reflowOnResizeKeepsContentByteIdentical() throws Exception {
        var text = "aaaa bbbb cccc dddd";
        var element = viewport(List.of(new ChatMessage.User(text)), null);
        element.scrollState().scrollToTop();

        var wide = render(element, 9, 2);
        assertThat(rows(wide, 2, 9)).containsExactly("› aaaa", "  bbbb");

        element.scrollState().scrollToTop();
        var narrow = render(element, 4, 2);
        assertThat(rows(narrow, 2, 4)).containsExactly("›", "  aa");

        element.scrollState().scrollToBottom();
        narrow = render(element, 4, 2);
        assertThat(rows(narrow, 2, 4)).containsExactly("  dd", "dd");
    }

    @Test
    void stickyFollowPinsBottomOnNewContent() throws Exception {
        var element = viewport(List.of(
            new ChatMessage.User("one"),
            new ChatMessage.User("two")), null);
        render(element, 20, 2);
        assertThat(element.scrollState().offset()).isEqualTo(1);

        element.messages(List.of(
            new ChatMessage.User("one"),
            new ChatMessage.User("two"),
            new ChatMessage.User("three\nfour")), null);
        var buffer = render(element, 20, 2);
        assertThat(element.scrollState().offset()).isEqualTo(4);
        assertThat(rows(buffer, 2, 20)).containsExactly("› three", "  four");
    }

    @Test
    void userScrollAwayPausesFollow() throws Exception {
        var element = viewport(List.of(
            new ChatMessage.User("one"),
            new ChatMessage.User("two"),
            new ChatMessage.User("three\nfour")), null);
        render(element, 20, 2);
        element.scrollState().scrollByRows(-1, 6, 2);
        assertThat(element.scrollState().userScrolledAway()).isTrue();

        element.messages(List.of(
            new ChatMessage.User("one"),
            new ChatMessage.User("two"),
            new ChatMessage.User("three\nfour"),
            new ChatMessage.User("five")), null);
        var buffer = render(element, 20, 2);
        // Offset stays put; new content does not yank the view down.
        assertThat(element.scrollState().offset()).isEqualTo(3);
        assertThat(rows(buffer, 2, 20)).containsExactly("", "› three");
    }

    @Test
    void scrollToBottomResumesFollow() throws Exception {
        var element = viewport(List.of(
            new ChatMessage.User("one"),
            new ChatMessage.User("two"),
            new ChatMessage.User("three\nfour"),
            new ChatMessage.User("five")), null);
        render(element, 20, 2);
        element.scrollState().scrollToBottom();
        var buffer = render(element, 20, 2);
        assertThat(element.scrollState().offset()).isEqualTo(6);
        assertThat(rows(buffer, 2, 20)).containsExactly("", "› five");
        assertThat(element.scrollState().userScrolledAway()).isFalse();

        element.messages(List.of(
            new ChatMessage.User("one"),
            new ChatMessage.User("two"),
            new ChatMessage.User("three\nfour"),
            new ChatMessage.User("five"),
            new ChatMessage.User("six")), null);
        buffer = render(element, 20, 2);
        assertThat(element.scrollState().offset()).isEqualTo(8);
        assertThat(rows(buffer, 2, 20)).containsExactly("", "› six");
    }

    @Test
    void clampBoundsOffsetAfterContentShrinks() throws Exception {
        var element = viewport(List.of(
            new ChatMessage.User("0\n1\n2\n3\n4\n5")), null);
        render(element, 20, 2);
        element.scrollState().scrollByRows(-2, 6, 2);
        assertThat(element.scrollState().offset()).isEqualTo(2);

        // Content shrinks to 2 rows: the offset must clamp to 0, never wrap.
        element.messages(List.of(new ChatMessage.User("a\nb")), null);
        var buffer = render(element, 20, 2);
        assertThat(element.scrollState().offset()).isZero();
        assertThat(rows(buffer, 2, 20)).containsExactly("› a", "  b");
    }

    @Test
    void scrollbarRendersThumbColumn() throws Exception {
        var element = new ChatViewportElement().scrollbar(true).messages(
            List.of(new ChatMessage.User("0\n1\n2\n3\n4\n5")), null);
        render(element, 20, 3);
        element.scrollState().scrollByRows(-1, 6, 3);
        var buffer = render(element, 20, 3);
        var thumb = false;
        for (int y = 0; y < 3; y++) {
            if ("█".equals(buffer.get(19, y).symbol())) {
                thumb = true;
            }
        }
        assertThat(thumb).isTrue();
        assertThat(row(buffer, 0, 19)).isEqualTo("  2");
    }

    @Test
    void draftRendersAsLastMessageInsideViewport() throws Exception {
        var draft = new ChatMessage.Assistant(List.of(
            new ContentBlock.TextContent("draft")));
        var element = viewport(List.of(USER_HELLO), draft);
        var buffer = render(element, 20, 2);
        assertThat(rows(buffer, 2, 20)).containsExactly("› hello", "• draft");

        element.messages(List.of(USER_HELLO), null);
        buffer = render(element, 20, 2);
        assertThat(row(buffer, 1, 20)).isEmpty();
    }

    @Test
    void hoverThickensScrollbarAndMoveAwayShrinksIt() throws Exception {
        var element = new ChatViewportElement().scrollbar(true).messages(
            List.of(new ChatMessage.User("0\n1\n2\n3\n4\n5\n6\n7\n8\n9")), null);
        var harness = mouseHarness(element, 20, 3);
        assertThat(element.scrollbarHovered()).isFalse();

        harness.route(mouse(MouseEventKind.MOVE, MouseButton.NONE, 19, 1));
        assertThat(element.scrollbarHovered()).isTrue();

        harness.route(mouse(MouseEventKind.MOVE, MouseButton.NONE, 5, 1));
        assertThat(element.scrollbarHovered()).isFalse();
    }

    @Test
    void dragOnScrollbarMapsMouseYToOffsetAndEndsOnButtonlessMove() throws Exception {
        var element = new ChatViewportElement().scrollbar(true).messages(
            List.of(new ChatMessage.User("0\n1\n2\n3\n4\n5\n6\n7\n8\n9")), null);
        var harness = mouseHarness(element, 20, 3);
        assertThat(element.scrollState().offset()).isEqualTo(7); // sticky bottom

        // Hover first (2-column scrollbar), then press at the top of it.
        harness.route(mouse(MouseEventKind.MOVE, MouseButton.NONE, 19, 1));
        harness.route(mouse(MouseEventKind.PRESS, MouseButton.LEFT, 19, 0));
        assertThat(element.scrollbarDragging()).isTrue();
        assertThat(element.scrollState().offset()).isZero();

        // X10 repeats PRESS at every dragged position → jump to row 2/3.
        harness.route(mouse(MouseEventKind.PRESS, MouseButton.LEFT, 19, 2));
        assertThat(element.scrollState().offset()).isEqualTo(5);

        // Buttonless move (X10 release encoding) ends the drag.
        harness.route(mouse(MouseEventKind.MOVE, MouseButton.NONE, 19, 2));
        assertThat(element.scrollbarDragging()).isFalse();
    }

    @Test
    void pressOutsideScrollbarDoesNotStartDrag() throws Exception {
        var element = new ChatViewportElement().scrollbar(true).messages(
            List.of(new ChatMessage.User("0\n1\n2\n3\n4\n5\n6\n7\n8\n9")), null);
        var harness = mouseHarness(element, 20, 3);
        harness.route(mouse(MouseEventKind.PRESS, MouseButton.LEFT, 5, 1));
        assertThat(element.scrollbarDragging()).isFalse();
    }

    // ── 批 12 T11（docs/23 §3/§7）：fullscreenScrollbar 三态 ──────

    @Test
    void hiddenModeRemovesScrollbarColumnAndHitArea() throws Exception {
        var element = new ChatViewportElement().scrollbar(true)
            .scrollbarMode(() -> ChatViewportElement.ScrollbarMode.HIDDEN)
            .messages(List.of(new ChatMessage.User("0\n1\n2\n3\n4\n5")), null);
        var harness = mouseHarness(element, 20, 3);

        // HIDDEN ⇒ 无滚动条列（内容铺满整宽）、命中恒 false。
        for (int y = 0; y < 3; y++) {
            assertThat(bufferSymbol(harness.buffer(), 19, y)).isNotEqualTo("█");
        }
        harness.route(mouse(MouseEventKind.MOVE, MouseButton.NONE, 19, 1));
        assertThat(element.scrollbarHovered()).isFalse();
        harness.route(mouse(MouseEventKind.PRESS, MouseButton.LEFT, 19, 0));
        assertThat(element.scrollbarDragging()).isFalse();
    }

    @Test
    void autoAndAlwaysKeepTheResidentScrollbar() throws Exception {
        for (var mode : new ChatViewportElement.ScrollbarMode[] {
                ChatViewportElement.ScrollbarMode.AUTO,
                ChatViewportElement.ScrollbarMode.ALWAYS }) {
            var element = new ChatViewportElement().scrollbar(true)
                .scrollbarMode(() -> mode)
                .messages(List.of(new ChatMessage.User("0\n1\n2\n3\n4\n5")), null);
            var harness = mouseHarness(element, 20, 3);

            // D61（裁决⑧）：auto/always 同形常驻（宽 1、hover 加宽 2）。
            harness.route(mouse(MouseEventKind.MOVE, MouseButton.NONE, 19, 1));
            assertThat(element.scrollbarHovered()).isTrue();
        }
    }

    // ── 批 12 T6（docs/23 §3/§7）：outputPad 烘焙宽度 ────────────

    @Test
    void paddedMessageShiftsRightAndNarrowsContent() throws Exception {
        var element = viewport(List.of(
            new ChatMessage.Padded(new ChatMessage.User("hi"), 1)), null);
        var buffer = render(element, 20, 1);

        // pad=1 ⇒ 左 indent +1（"› hi" → " › hi"）。
        assertThat(row(buffer, 0, 20)).isEqualTo(" › hi");
    }

    @Test
    void paddedWrapWidthShrinksByTwoPad() throws Exception {
        // preformatted 行走 hardTruncate（确定性截断）：indent 4、usable = 宽−indent。
        var text = new ChatMessage.ToolResult(List.of(
            new ContentBlock.TextContent("t".repeat(30))), false);

        // 宽 20：indent 4、usable 16 ⇒ 15 t＋省略号。
        var plain = viewport(List.of(text), null);
        assertThat(row(render(plain, 20, 1), 0, 20))
            .isEqualTo("    " + "t".repeat(15) + "…");

        // pad=1 ⇒ 有效宽 18、indent 5、usable 13 ⇒ 12 t＋省略号（左 pad＋右 pad 各 1）。
        var padded = viewport(List.of(new ChatMessage.Padded(text, 1)), null);
        assertThat(row(render(padded, 20, 1), 0, 20))
            .isEqualTo("     " + "t".repeat(12) + "…");
    }

    private static String bufferSymbol(Buffer buffer, int x, int y) {
        return buffer.get(x, y).symbol();
    }

    // ── E2-54：fullscreenCopyOnSelect 门控拖拽释放 ─────────────────────

    /** 开关关闭 ⇒ 拖拽释放只结束选区，不复制；显式复制仍可用。 */
    @Test
    void copyOnSelectDisabledDoesNotCopyOnDragRelease() throws Exception {
        var element = viewport(List.of(USER_HELLO), null);
        var copied = new ArrayList<String>();
        element.setSelectionSink(copied::add);
        element.setCopyOnSelectSource(() -> false);
        var harness = mouseHarness(element, 40, 2);
        harness.route(mouse(MouseEventKind.PRESS, MouseButton.LEFT, 2, 0));
        harness.route(mouse(MouseEventKind.PRESS, MouseButton.LEFT, 7, 0));
        harness.route(mouse(MouseEventKind.RELEASE, MouseButton.LEFT, 7, 0));
        assertThat(copied).isEmpty();
        assertThat(element.hasActiveSelection()).isTrue();
        assertThat(element.copyActiveSelection()).isTrue();
        assertThat(copied).containsExactly("hello");
    }

    /** 缺省开关（true）⇒ 拖拽释放自动复制。 */
    @Test
    void copyOnSelectDefaultCopiesOnDragRelease() throws Exception {
        var element = viewport(List.of(USER_HELLO), null);
        var copied = new ArrayList<String>();
        element.setSelectionSink(copied::add);
        var harness = mouseHarness(element, 40, 2);
        harness.route(mouse(MouseEventKind.PRESS, MouseButton.LEFT, 2, 0));
        harness.route(mouse(MouseEventKind.PRESS, MouseButton.LEFT, 7, 0));
        harness.route(mouse(MouseEventKind.RELEASE, MouseButton.LEFT, 7, 0));
        assertThat(copied).containsExactly("hello");
    }

    // ── L7 W2（K37/C14）：卡类消息左键点击切换展开 ─────────────────────

    /** 点击 compaction 卡行块 ⇒ 展开正文出现；再点 ⇒ 折回（pi setExpanded(!expanded)）。 */
    @Test
    void clickOnCompactionCardTogglesExpanded() throws Exception {
        var element = viewport(List.of(new ChatMessage.CompactionCard(
            12, "kept summary body", "c", null), USER_HELLO), null);
        var harness = mouseHarness(element, 50, 8);
        assertThat(rows(harness.buffer(), 8, 50)).anyMatch(r -> r.contains("Compacted from 12 tokens"));

        harness.route(mouse(MouseEventKind.PRESS, MouseButton.LEFT, 2, 0));
        harness.route(mouse(MouseEventKind.RELEASE, MouseButton.LEFT, 2, 0));
        harness = mouseHarness(element, 50, 8);
        assertThat(rows(harness.buffer(), 8, 50)).anyMatch(r -> r.contains("kept summary body"));

        harness.route(mouse(MouseEventKind.PRESS, MouseButton.LEFT, 2, 0));
        harness.route(mouse(MouseEventKind.RELEASE, MouseButton.LEFT, 2, 0));
        harness = mouseHarness(element, 50, 8);
        assertThat(rows(harness.buffer(), 8, 50)).anyMatch(r -> r.contains("Compacted from 12 tokens"));
        assertThat(rows(harness.buffer(), 8, 50)).noneMatch(r -> r.contains("kept summary body"));
    }

    /** 非 card 行（User 气泡）点击不切换。 */
    @Test
    void clickOnNonCardRowDoesNotToggle() throws Exception {
        var element = viewport(List.of(USER_HELLO), null);
        var harness = mouseHarness(element, 40, 2);
        harness.route(mouse(MouseEventKind.PRESS, MouseButton.LEFT, 2, 0));
        harness.route(mouse(MouseEventKind.RELEASE, MouseButton.LEFT, 2, 0));
        harness = mouseHarness(element, 40, 2);
        assertThat(row(harness.buffer(), 0, 40)).contains("hello");
    }

    /** 点击回调（重绘钩子）收到卡的消息索引。 */
    @Test
    void cardTogglerReceivesMessageIndex() throws Exception {
        var element = viewport(List.of(
            new ChatMessage.CompactionCard(1, "s", "c", null), USER_HELLO), null);
        var clicked = new ArrayList<Integer>();
        element.cardToggler(clicked::add);
        var harness = mouseHarness(element, 40, 3);
        harness.route(mouse(MouseEventKind.PRESS, MouseButton.LEFT, 2, 0));
        harness.route(mouse(MouseEventKind.RELEASE, MouseButton.LEFT, 2, 0));
        assertThat(clicked).containsExactly(0);
    }

    // ── L7 W3（R31）：Markdown 顶层块缓存 ─────────────────────────────

    @Test
    void markdownBlocksAreCachedAcrossFrames() throws Exception {
        var element = viewport(List.of(new ChatMessage.Assistant(List.of(
            new ContentBlock.TextContent("first\n\nsecond")))), null);
        render(element, 20, 6);
        int rendered = element.markdownCache().renderedBlockCount();
        assertThat(rendered).isGreaterThanOrEqualTo(2);

        render(element, 20, 6);

        // R30：同内容帧命中整帧行缓存，不再进入 Markdown 块缓存。
        assertThat(element.flattenCount).isEqualTo(1);
        assertThat(element.markdownCache().renderedBlockCount()).isEqualTo(rendered);
    }

    @Test
    void streamingDraftRendersOnlyTheChangedBlock() throws Exception {
        var element = viewport(List.of(), new ChatMessage.Markdown("a\n\nb"));
        render(element, 20, 6);
        int rendered = element.markdownCache().renderedBlockCount();
        assertThat(rendered).isEqualTo(2);

        element.messages(List.of(), new ChatMessage.Markdown("a\n\nb c"));
        render(element, 20, 6);

        // 首块命中，末块重渲染（≙ pi 流式期只重渲最后一块）。
        assertThat(element.markdownCache().renderedBlockCount()).isEqualTo(rendered + 1);
        assertThat(element.markdownCache().cacheHitCount()).isEqualTo(1);
    }
}
