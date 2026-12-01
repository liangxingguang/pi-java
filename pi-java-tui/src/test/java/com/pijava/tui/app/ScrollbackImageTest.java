package com.pijava.tui.app;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.pijava.ai.message.ContentBlock;
import com.pijava.tui.component.ChatMessage;
import com.pijava.tui.component.ImagePlacement;
import com.pijava.tui.component.MessageBubbleVisibility;
import com.pijava.tui.util.InlineTuiShell;
import com.pijava.tui.util.ScrollbackTranscript;
import com.pijava.tui.util.TerminalCapabilities;
import com.pijava.tui.util.TerminalCapabilityOverrides;

import dev.tamboui.text.Line;

/**
 * L7 W6（R14）：常规模式（raw scrollback）图片——消息提交时输出一次，
 * Kitty 首帧传输（{@code a=t}）＋摆放（{@code a=p}），按 {@code rows} 占位，
 * 已提交区不再触碰。
 */
class ScrollbackImageTest {

    @AfterEach
    void tearDown() {
        TerminalCapabilities.resetForTest();
        MessageBubbleVisibility.installImages(null, null);
    }

    @Test
    void committedImagePrintsOnceAndReservesItsRows() throws Exception {
        TerminalCapabilities.setOverrides(new TerminalCapabilityOverrides(
            true, TerminalCapabilities.ImageProtocol.KITTY, null, null));
        MessageBubbleVisibility.installImages(() -> true, () -> 4);

        var backend = new FakeBackend();
        try (var shell = InlineTuiShell.createForTest(backend)) {
            var transcript = new ScrollbackTranscript(new ScrollbackTranscript.Sink() {
                @Override
                public void println(Line line) {
                    shell.println(line);
                }

                @Override
                public void printlnImage(ImagePlacement placement) {
                    shell.printlnImage(placement);
                }

                @Override
                public boolean replaceLastBlock(int lineCount, List<Line> block) {
                    return false;
                }
            });
            var messages = new ArrayList<ChatMessage>();
            messages.add(new ChatMessage.Assistant(List.of(
                new ContentBlock.ImageContent("image/png", "QUJD"))));

            transcript.sync(messages, null, 80);
            String first = String.join("", backend.rawWrites());
            assertThat(count(first, "\u001b_Ga=t")).isEqualTo(1);
            assertThat(count(first, "a=p")).isEqualTo(1);
            long reserved = shell.printedLines();
            assertThat(reserved).isEqualTo(2);   // 4 列宽 PNG ⇒ 2 行占位
            int writes = backend.rawWrites().size();

            // 后续帧：已提交消息不重绘、不重传。
            transcript.sync(messages, null, 80);
            assertThat(backend.rawWrites()).hasSize(writes);
            assertThat(shell.printedLines()).isEqualTo(reserved);

            // 新图片消息：只传新图，旧图不进输出。
            messages.add(new ChatMessage.Assistant(List.of(
                new ContentBlock.ImageContent("image/png", "REVG"))));
            transcript.sync(messages, null, 80);
            String all = String.join("", backend.rawWrites());
            assertThat(count(all, "\u001b_Ga=t")).isEqualTo(2);
            assertThat(count(all, "a=p")).isEqualTo(2);
        }
    }

    private static int count(String text, String needle) {
        int count = 0;
        for (int index = text.indexOf(needle); index >= 0;
                index = text.indexOf(needle, index + needle.length())) {
            count++;
        }
        return count;
    }
}
