package com.pijava.tui.component;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

import dev.tamboui.buffer.Buffer;
import dev.tamboui.layout.Rect;
import dev.tamboui.widget.RawOutputCapable;
import dev.tamboui.widget.Widget;

/**
 * 无光标的原始序列元素（L7 W7，R14/S2d）：用于每帧先发的
 * {@code deleteAllKittyPlacements}＋离屏淘汰删除序列。
 */
final class RawSequenceElement implements Widget, RawOutputCapable {

    private final String sequence;

    RawSequenceElement(String sequence) {
        this.sequence = sequence;
    }

    @Override
    public void render(Rect area, Buffer buffer) {
        // 不占缓冲：序列只走原始输出通道（避免擦掉首格文本）。
    }

    @Override
    public void render(Rect area, Buffer buffer, OutputStream output) {
        if (sequence == null || sequence.isEmpty()) {
            return;
        }
        try {
            output.write(sequence.getBytes(StandardCharsets.UTF_8));
            output.flush();
        } catch (IOException ignored) {
            // 原始输出失败不影响文本帧。
        }
    }
}
