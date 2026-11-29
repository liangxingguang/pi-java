package com.pijava.tui.component;

import java.util.Map;

import com.pijava.coding.agent.theme.ThemeToken;
import com.pijava.tui.theme.TuiThemeBridge;
import com.pijava.tui.util.TerminalCapabilities;
import com.pijava.tui.util.TextLayout;

import dev.tamboui.style.Color;

/**
 * B296 R7：pi {@code themedLines} 的角色/author-class → markup 映射。
 *
 * <p>pi 直接烘 ANSI，Java 走 markup（{@code [#hex]}/{@code [bold]}/{@code [link=...]}），
 * 由 {@code TerminalCapabilities} 决定 OSC 8；背景填充无 markup 承载，登记窄差 D324。</p>
 */
public final class MermaidTheme {

    private MermaidTheme() {}

    /** 一行 span → markup（已做 markup 文本转义，供代码块原样排放）。 */
    static String markup(java.util.List<TuiMermaidRenderer.MermaidSpan> spans,
                         Map<String, TuiMermaidRenderer.MermaidClassStyle> classDefs) {
        var out = new StringBuilder();
        for (var span : spans) {
            var style = resolveStyle(span, classDefs);
            boolean link = supportsLink(span);
            boolean bold = style.bold() || "title".equals(span.role());
            if (bold) {
                out.append("[bold]");
            }
            if (style.hex() != null) {
                out.append('[').append(style.hex()).append(']');
            }
            if (link) {
                out.append("[link=").append(span.href()).append(']');
            }
            out.append(TextLayout.escapeMarkup(span.text()));
            if (link) {
                out.append("[/]");
            }
            if (style.hex() != null) {
                out.append("[/]");
            }
            if (bold) {
                out.append("[/]");
            }
        }
        return out.toString();
    }

    private record SpanStyle(String hex, boolean bold) {}

    private static SpanStyle resolveStyle(TuiMermaidRenderer.MermaidSpan span,
                                          Map<String, TuiMermaidRenderer.MermaidClassStyle> classDefs) {
        TuiMermaidRenderer.MermaidClassStyle author = null;
        for (var name : span.classes()) {
            var found = classDefs.get(name);
            if (found != null) {
                author = found;
                break;
            }
        }
        String fg = authorFg(author, span.role());
        boolean bold = author != null && author.bold();
        if (fg == null) {
            fg = hex(tokenFor(span.role()));
        }
        return new SpanStyle(fg, bold);
    }

    /** pi {@code classSgr} 同形：border 取 stroke，edge 不吃作者前景，其余取 color。 */
    private static String authorFg(TuiMermaidRenderer.MermaidClassStyle author, String role) {
        if (author == null) {
            return null;
        }
        if ("border".equals(role)) {
            return normalizeHex(author.stroke() != null ? author.stroke() : author.color());
        }
        if ("edge".equals(role)) {
            return null;
        }
        return normalizeHex(author.color());
    }

    private static ThemeToken tokenFor(String role) {
        return switch (role == null ? "" : role) {
            case "border" -> ThemeToken.BORDER_MUTED;
            case "edge" -> ThemeToken.ACCENT;
            case "title" -> ThemeToken.ACCENT;
            case "text", "edgeLabel" -> ThemeToken.TEXT;
            default -> ThemeToken.TEXT;
        };
    }

    private static String hex(ThemeToken token) {
        Color color = TuiThemeBridge.tokenColor(token);
        return MarkdownTheme.toHex(color);
    }

    /** `#f96`/`#FF9966`/`FF9966` → 6 位大写；非 hex 颜色名原样小写。 */
    private static String normalizeHex(String value) {
        if (value == null || value.isEmpty()) {
            return null;
        }
        var text = value.startsWith("#") ? value.substring(1) : value;
        if (text.length() == 3 && text.chars().allMatch(MermaidTheme::isHexDigit)) {
            return String.valueOf(new char[]{
                text.charAt(0), text.charAt(0), text.charAt(1), text.charAt(1), text.charAt(2), text.charAt(2)})
                .toUpperCase();
        }
        if (text.length() == 6 && text.chars().allMatch(MermaidTheme::isHexDigit)) {
            return text.toUpperCase();
        }
        return text.toLowerCase();
    }

    private static boolean isHexDigit(int ch) {
        return (ch >= '0' && ch <= '9') || (ch >= 'a' && ch <= 'f') || (ch >= 'A' && ch <= 'F');
    }

    private static boolean supportsLink(TuiMermaidRenderer.MermaidSpan span) {
        return span.href() != null && !span.href().isEmpty()
            && "text".equals(span.role())
            && TerminalCapabilities.get().hyperlinks();
    }
}
