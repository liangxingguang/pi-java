package com.pijava.tui.component;

import java.util.Map;

import com.pijava.coding.agent.theme.ThemeToken;
import com.pijava.tui.theme.TuiThemeBridge;

import dev.tamboui.style.Style;

/**
 * B295 T6：pi {@code buildCliHighlightTheme} 的 27 个 hljs scope → TamboUI
 * {@link Style} 映射（锚点 {@code theme.ts:887-930}）。
 *
 * <p>映射按当前 {@code Themes.current()} 解析，主题替换后下次调用自动取新色；
 * 复合 scope 依次按全名、{@code .} 前缀、{@code -} 前缀回退，未登记 scope 由
 * {@link #styleFor(String)} 回落到 {@code text}。</p>
 */
public final class CliHighlightTheme {

    private enum Kind {
        TOKEN, BOLD, ITALIC, UNDERLINED
    }

    private record Binding(Kind kind, ThemeToken token) {
        static Binding of(ThemeToken token) {
            return new Binding(Kind.TOKEN, token);
        }

        static Binding of(Kind kind) {
            return new Binding(kind, null);
        }

        Style style() {
            return switch (kind) {
                case TOKEN -> TuiThemeBridge.fg(token);
                case BOLD -> Style.EMPTY.bold();
                case ITALIC -> Style.EMPTY.italic();
                case UNDERLINED -> Style.EMPTY.underlined();
            };
        }
    }

    private static final Binding TEXT = Binding.of(ThemeToken.TEXT);

    private static final Map<String, Binding> BINDINGS = Map.ofEntries(
        Map.entry("default", TEXT),
        Map.entry("keyword", Binding.of(ThemeToken.SYNTAX_KEYWORD)),
        Map.entry("built_in", Binding.of(ThemeToken.SYNTAX_TYPE)),
        Map.entry("literal", Binding.of(ThemeToken.SYNTAX_NUMBER)),
        Map.entry("number", Binding.of(ThemeToken.SYNTAX_NUMBER)),
        Map.entry("regexp", Binding.of(ThemeToken.SYNTAX_STRING)),
        Map.entry("string", Binding.of(ThemeToken.SYNTAX_STRING)),
        Map.entry("subst", TEXT),
        Map.entry("comment", Binding.of(ThemeToken.SYNTAX_COMMENT)),
        Map.entry("doctag", Binding.of(ThemeToken.SYNTAX_COMMENT)),
        Map.entry("meta", Binding.of(ThemeToken.MUTED)),
        Map.entry("function", Binding.of(ThemeToken.SYNTAX_FUNCTION)),
        Map.entry("title", Binding.of(ThemeToken.SYNTAX_FUNCTION)),
        Map.entry("class", Binding.of(ThemeToken.SYNTAX_TYPE)),
        Map.entry("type", Binding.of(ThemeToken.SYNTAX_TYPE)),
        Map.entry("tag", Binding.of(ThemeToken.SYNTAX_PUNCTUATION)),
        Map.entry("name", Binding.of(ThemeToken.SYNTAX_KEYWORD)),
        Map.entry("attr", Binding.of(ThemeToken.SYNTAX_VARIABLE)),
        Map.entry("variable", Binding.of(ThemeToken.SYNTAX_VARIABLE)),
        Map.entry("params", Binding.of(ThemeToken.SYNTAX_VARIABLE)),
        Map.entry("operator", Binding.of(ThemeToken.SYNTAX_OPERATOR)),
        Map.entry("punctuation", Binding.of(ThemeToken.SYNTAX_PUNCTUATION)),
        Map.entry("emphasis", Binding.of(Kind.ITALIC)),
        Map.entry("strong", Binding.of(Kind.BOLD)),
        Map.entry("link", Binding.of(Kind.UNDERLINED)),
        Map.entry("addition", Binding.of(ThemeToken.TOOL_DIFF_ADDED)),
        Map.entry("deletion", Binding.of(ThemeToken.TOOL_DIFF_REMOVED)));

    private CliHighlightTheme() {}

    /**
     * scope 当前样式；未登记 scope 回落 {@code text}。
     *
     * @param scope hljs scope（可带 {@code hljs-} 前缀与 {@code .}/{@code -} 复合后缀）
     * @return 当前主题下解析的样式
     */
    public static Style styleFor(String scope) {
        Binding binding = bindingFor(scope);
        return (binding == null ? TEXT : binding).style();
    }

    /** 内部解析：未登记 scope 返回 {@code null}，让 scope 栈继承父样式。 */
    static Style resolve(String scope) {
        Binding binding = bindingFor(scope);
        return binding == null ? null : binding.style();
    }

    private static Binding bindingFor(String scope) {
        if (scope == null || scope.isEmpty()) {
            return null;
        }
        var name = scope.startsWith("hljs-") ? scope.substring(5) : scope;
        Binding exact = BINDINGS.get(name);
        if (exact != null) {
            return exact;
        }
        int dot = name.indexOf('.');
        if (dot > 0) {
            Binding parent = BINDINGS.get(name.substring(0, dot));
            if (parent != null) {
                return parent;
            }
        }
        int dash = name.indexOf('-');
        if (dash > 0) {
            Binding parent = BINDINGS.get(name.substring(0, dash));
            if (parent != null) {
                return parent;
            }
        }
        return null;
    }
}
