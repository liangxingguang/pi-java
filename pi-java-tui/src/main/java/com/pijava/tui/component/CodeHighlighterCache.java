package com.pijava.tui.component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.pijava.coding.agent.theme.Theme;
import com.pijava.coding.agent.theme.Themes;

/**
 * B295 T6：pi {@code CodeHighlighter} 的 owner 级高亮缓存。
 *
 * <p>键为 {@code (code, lang, theme, languageCount)} 四元组；主题替换或 grammar
 * 数变化（延迟语言加载）时整表失效。实例由渲染 owner 持有，非进程级静态表。</p>
 */
public final class CodeHighlighterCache {

    private record Key(String code, String language, Theme theme, int languageCount) {}

    private final Map<Key, List<SyntaxHighlighter.Segment>> entries = new HashMap<>();
    private Theme theme;
    private int languageCount;

    /**
     * 取代码块高亮结果（未命中时现算并缓存）。
     *
     * @param code 代码块全文
     * @param lang 围栏语言，可为 {@code null}
     * @return 覆盖全文的样式片段（不可变结果）
     */
    public synchronized List<SyntaxHighlighter.Segment> get(String code, String lang) {
        var current = Themes.current();
        int count = TuiSyntaxHighlighter.languageCount();
        if (current != theme || count != languageCount) {
            entries.clear();
            theme = current;
            languageCount = count;
        }
        var key = new Key(code == null ? "" : code, lang == null ? "" : lang, current, count);
        return entries.computeIfAbsent(key,
            k -> TuiSyntaxHighlighter.highlight(k.code(), k.language()));
    }
}
