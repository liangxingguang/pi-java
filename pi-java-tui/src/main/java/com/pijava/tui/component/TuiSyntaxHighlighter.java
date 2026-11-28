package com.pijava.tui.component;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pijava.codemode.api.JsEngine;
import com.pijava.codemode.backend.QuickJsEngine;
import com.pijava.coding.agent.theme.ThemeToken;
import com.pijava.tui.theme.TuiThemeBridge;

import dev.tamboui.style.Style;

/**
 * B295 T6：与 pi TUI 同版（highlight.js 10.7.3）的 grammar 高亮。
 *
 * <p>只接受 eager 语言白名单并显式指定 {@code language}，绝不 {@code highlightAuto}；
 * 无合法语言或执行异常时按行回落 {@code mdCodeBlock}。hljs 产出的 span/实体由
 * Java 侧解析成带 {@link Style} 的 {@link SyntaxHighlighter.Segment}。</p>
 */
public final class TuiSyntaxHighlighter {

    private static final String RESOURCE = "tui/highlight-10.7.3.min.js";
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final TuiSyntaxHighlighter DEFAULT = new TuiSyntaxHighlighter(new QuickJsEngine());

    private final JsEngine engine;
    private final String source;
    private volatile boolean initialized;
    private volatile boolean available = true;
    private volatile int languageCount;

    private record Frame(Style style) {}

    private TuiSyntaxHighlighter(JsEngine engine) {
        this.engine = engine;
        this.source = loadSource();
    }

    /**
     * 语言是否在 eager grammar 白名单内。
     *
     * @param lang 围栏语言（可为 {@code null}）
     * @return {@code true} 表示可直接 {@code hljs.highlight}
     */
    public static boolean supportsLanguage(String lang) {
        return DEFAULT.isSupported(lang);
    }

    /** 已注册 grammar 数（缓存失效键的一部分）。 */
    public static int languageCount() {
        DEFAULT.ensureInitialized();
        return DEFAULT.languageCount;
    }

    /**
     * 高亮整段代码；无合法 lang 或失败时逐行回落。
     *
     * @param code 代码全文
     * @param lang 围栏语言（可为 {@code null}）
     * @return 覆盖全文的连续片段
     */
    public static List<SyntaxHighlighter.Segment> highlight(String code, String lang) {
        return DEFAULT.render(code == null ? "" : code, lang);
    }

    private synchronized void ensureInitialized() {
        if (initialized || !available) {
            return;
        }
        try {
            var count = engine.evaluate(source,
                "typeof hljs === 'object' ? hljs.listLanguages().length : 0");
            languageCount = Integer.parseInt(count);
            initialized = true;
        } catch (RuntimeException failure) {
            available = false;
            languageCount = 0;
        }
    }

    private boolean isSupported(String lang) {
        if (lang == null || lang.isEmpty()) {
            return false;
        }
        ensureInitialized();
        if (!available) {
            return false;
        }
        try {
            return Boolean.parseBoolean(engine.evaluate("",
                "!!hljs.getLanguage(" + quote(lang) + ")"));
        } catch (RuntimeException failure) {
            return false;
        }
    }

    private synchronized List<SyntaxHighlighter.Segment> render(String code, String lang) {
        if (!isSupported(lang)) {
            return fallback(code);
        }
        try {
            var result = engine.evaluate("", expression(code, lang));
            JsonNode node = JSON.readTree(result);
            if (node.hasNonNull("html") && !node.hasNonNull("error")) {
                return parseHtml(node.get("html").asText());
            }
        } catch (RuntimeException | IOException failure) {
            return fallback(code);
        }
        return fallback(code);
    }

    private static String expression(String code, String lang) throws JsonProcessingException {
        return "(function () {\n"
            + "  var html = null;\n"
            + "  var error = null;\n"
            + "  try {\n"
            + "    html = hljs.highlight(" + quote(code) + ", {language: " + quote(lang)
            + ", ignoreIllegals: true}).value;\n"
            + "  } catch (e) { error = String((e && e.message) || e); }\n"
            + "  return JSON.stringify({html: html, error: error});\n"
            + "})()";
    }

    private static String quote(String value) {
        try {
            return JSON.writeValueAsString(value);
        } catch (JsonProcessingException failure) {
            return "\"\"";
        }
    }

    private static List<SyntaxHighlighter.Segment> fallback(String code) {
        var out = new ArrayList<SyntaxHighlighter.Segment>();
        var style = TuiThemeBridge.fg(ThemeToken.MD_CODE_BLOCK);
        var lines = code.split("\n", -1);
        for (int i = 0; i < lines.length; i++) {
            if (i > 0) {
                out.add(new SyntaxHighlighter.Segment("\n", Style.EMPTY));
            }
            if (!lines[i].isEmpty()) {
                out.add(new SyntaxHighlighter.Segment(lines[i], style));
            }
        }
        return out;
    }

    private static List<SyntaxHighlighter.Segment> parseHtml(String html) {
        var out = new ArrayList<SyntaxHighlighter.Segment>();
        var pending = new StringBuilder();
        Deque<Frame> scopes = new ArrayDeque<>();
        int i = 0;
        while (i < html.length()) {
            char ch = html.charAt(i);
            if (ch == '<') {
                int end = html.indexOf('>', i + 1);
                if (end > i) {
                    flushText(pending, out, currentStyle(scopes));
                    var tag = html.substring(i, end + 1);
                    if (tag.startsWith("</")) {
                        if (!scopes.isEmpty()) {
                            scopes.pop();
                        }
                    } else if (tag.startsWith("<span")) {
                        var style = CliHighlightTheme.resolve(scopeFromTag(tag));
                        scopes.push(new Frame(style));
                    }
                    i = end + 1;
                    continue;
                }
            }
            int entityEnd = ch == '&' ? appendEntity(html, i, pending) : -1;
            if (entityEnd > i) {
                i = entityEnd;
                continue;
            }
            pending.append(ch);
            i++;
        }
        flushText(pending, out, currentStyle(scopes));
        return out;
    }

    private static Style currentStyle(Deque<Frame> scopes) {
        for (var frame : scopes) {
            if (frame.style() != null) {
                return frame.style();
            }
        }
        return CliHighlightTheme.styleFor("default");
    }

    /** hljs class 取第一个 {@code hljs-} 项；复合 scope 交由主题映射回退。 */
    private static String scopeFromTag(String tag) {
        int nameStart = tag.indexOf("class=");
        if (nameStart < 0) {
            return null;
        }
        nameStart += "class=".length();
        if (nameStart >= tag.length()) {
            return null;
        }
        char quote = tag.charAt(nameStart);
        if (quote != '"' && quote != '\'') {
            return null;
        }
        int valueEnd = tag.indexOf(quote, nameStart + 1);
        if (valueEnd < 0) {
            return null;
        }
        for (var item : tag.substring(nameStart + 1, valueEnd).split("\\s+")) {
            if (item.startsWith("hljs-")) {
                return item.substring(5);
            }
        }
        return null;
    }

    /** 文本片段按行套样式；空行与换行本身不染色，拼接后仍逐字还原源码。 */
    private static void flushText(StringBuilder pending, List<SyntaxHighlighter.Segment> out,
                                  Style style) {
        if (pending.isEmpty()) {
            return;
        }
        var text = pending.toString();
        pending.setLength(0);
        int start = 0;
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) == '\n') {
                if (i > start) {
                    out.add(new SyntaxHighlighter.Segment(text.substring(start, i), style));
                }
                out.add(new SyntaxHighlighter.Segment("\n", Style.EMPTY));
                start = i + 1;
            }
        }
        if (start < text.length()) {
            out.add(new SyntaxHighlighter.Segment(text.substring(start), style));
        }
    }

    private static int appendEntity(String html, int at, StringBuilder out) {
        int semi = html.indexOf(';', at + 1);
        if (semi < 0 || semi - at > 16) {
            return -1;
        }
        var entity = html.substring(at + 1, semi);
        String decoded = switch (entity) {
            case "amp" -> "&";
            case "lt" -> "<";
            case "gt" -> ">";
            case "quot" -> "\"";
            case "apos", "#39", "#x27" -> "'";
            case "nbsp" -> "\u00a0";
            default -> numericEntity(entity);
        };
        if (decoded == null) {
            return -1;
        }
        out.append(decoded);
        return semi + 1;
    }

    private static String numericEntity(String entity) {
        if (!entity.startsWith("#")) {
            return null;
        }
        try {
            int code = entity.length() > 2 && (entity.charAt(1) == 'x' || entity.charAt(1) == 'X')
                ? Integer.parseInt(entity.substring(2), 16)
                : Integer.parseInt(entity.substring(1));
            return String.valueOf((char) code);
        } catch (NumberFormatException failure) {
            return null;
        }
    }

    private static String loadSource() {
        try (InputStream stream = TuiSyntaxHighlighter.class.getClassLoader()
                .getResourceAsStream(RESOURCE)) {
            if (stream == null) {
                throw new IllegalStateException("Missing classpath resource: " + RESOURCE);
            }
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException failure) {
            throw new IllegalStateException("Cannot read classpath resource: " + RESOURCE, failure);
        }
    }
}
