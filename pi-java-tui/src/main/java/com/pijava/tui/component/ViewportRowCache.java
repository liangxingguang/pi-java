package com.pijava.tui.component;

import java.util.List;
import java.util.Map;

/**
 * R30：纯滚动帧复用 flatten 结果（pi {@code LayoutFrame.renderCache} 对位）。
 *
 * <p>输入以引用比较消息/draft（{@link ChatMessage} 均为不可变 record，流式更新
 * 换引用），因此滚动帧的命中判定是 O(消息数) 而非 O(内容长度)。</p>
 */
final class ViewportRowCache {

    /** 影响 flatten 输出的全部输入（全等 ⇒ 可复用）。 */
    record Key(List<ChatMessage> messages, ChatMessage draft, int width,
               Map<Integer, Boolean> expanded, boolean hideThinking,
               boolean toolsExpanded, boolean showImages, int imageWidth) {}

    /** 一次 flatten 的产物：行、消息行区间、图片锚点。 */
    record Rows(List<RenderRow> rows, List<int[]> ranges,
                List<ImageRenderSupport.Anchor> anchors) {}

    private Key key;
    private Rows cached;

    /** Whether {@code candidate} matches the cached inputs. */
    boolean valid(Key candidate) {
        return key != null && sameKey(key, candidate);
    }

    /** The cached rows for the current key (only valid when {@link #valid} is true). */
    Rows get() {
        return cached;
    }

    /** Replaces the cache entry (call after a miss recomputes the rows). */
    void put(Key candidate, Rows computed) {
        key = candidate;
        cached = computed;
    }

    /** Drops the entry (card state resets keep the next frame honest). */
    void clear() {
        key = null;
        cached = null;
    }

    private static boolean sameKey(Key a, Key b) {
        if (a.width() != b.width() || a.draft() != b.draft()
            || a.hideThinking() != b.hideThinking() || a.toolsExpanded() != b.toolsExpanded()
            || a.showImages() != b.showImages() || a.imageWidth() != b.imageWidth()
            || !a.expanded().equals(b.expanded())) {
            return false;
        }
        var left = a.messages();
        var right = b.messages();
        if (left.size() != right.size()) {
            return false;
        }
        for (int i = 0; i < left.size(); i++) {
            if (left.get(i) != right.get(i)) {
                return false;
            }
        }
        return true;
    }
}
