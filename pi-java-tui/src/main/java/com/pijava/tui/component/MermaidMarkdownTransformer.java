package com.pijava.tui.component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.pijava.coding.agent.extension.MarkdownTransformContext;
import com.pijava.coding.agent.extension.MarkdownTransformContext.MarkdownMessageType;
import com.pijava.coding.agent.extension.MarkdownTransformer;

/**
 * B296 R7：pi {@code createMermaidMarkdownTransformer} 的 Java 对位。
 *
 * <p>顶层 {@code ```mermaid} 围栏经同版 JS 渲染后，以内部 {@code mermaid-art}
 * 代码围栏承载已序列化 markup（避开 inline code 的 markup 转义），由
 * {@link MarkdownRenderer} 原样排放；无图、过宽或警告则保留原围栏。</p>
 */
public final class MermaidMarkdownTransformer implements MarkdownTransformer {

    private static final Pattern FENCE_OPEN = Pattern.compile(
        "^ {0,3}(`{3,}|~{3,})[ \\t]*([^\\s`~]*).*$");
    private static final Set<MarkdownMessageType> TYPES = Set.of(
        MarkdownMessageType.USER, MarkdownMessageType.ASSISTANT, MarkdownMessageType.SUMMARY);

    private record Token(String raw, String language, String body, boolean mermaid) {}

    private final Supplier<String> mode;
    private final Supplier<Integer> availableWidth;
    private final Supplier<Boolean> streaming;
    private final Map<String, TuiMermaidRenderer.MermaidArt> cache = new HashMap<>();

    /**
     * @param mode             {@code off/final/streaming} 现读缝
     * @param availableWidth   终端可用列数（≤0 视为不限）
     * @param streaming        当前是否流式渲染
     */
    public MermaidMarkdownTransformer(Supplier<String> mode, Supplier<Integer> availableWidth,
                                      Supplier<Boolean> streaming) {
        this.mode = mode == null ? () -> "streaming" : mode;
        this.availableWidth = availableWidth == null ? () -> 0 : availableWidth;
        this.streaming = streaming == null ? () -> false : streaming;
    }

    @Override
    public Set<MarkdownMessageType> messageTypes() {
        return TYPES;
    }

    @Override
    public String transform(String markdown, MarkdownTransformContext context) {
        if (markdown == null || markdown.isEmpty()) {
            return markdown;
        }
        boolean isStreaming = Boolean.TRUE.equals(streaming.get())
            || (context != null && context.isStreaming());
        var currentMode = mode.get();
        if ("off".equals(currentMode)
            || (context != null && !TYPES.contains(context.messageType()))
            || (isStreaming && !"streaming".equals(currentMode))) {
            return markdown;
        }
        Integer supplied = availableWidth.get();
        int width = supplied == null ? 0 : supplied;
        if (width <= 0) {
            width = Integer.MAX_VALUE;
        }
        var out = new StringBuilder();
        for (var token : split(markdown)) {
            if (!token.mermaid()) {
                out.append(token.raw());
                continue;
            }
            var art = render(token.body());
            if (art == null || art.width() > width) {
                out.append(token.raw());
                continue;
            }
            if (!isStreaming && !art.warnings().isEmpty()) {
                out.append(token.raw()).append('\n').append(codeSpan(warning(art))).append("  \n");
                continue;
            }
            appendArt(out, art);
        }
        return out.toString();
    }

    private synchronized TuiMermaidRenderer.MermaidArt render(String source) {
        return cache.computeIfAbsent(source, TuiMermaidRenderer::render);
    }

    private static void appendArt(StringBuilder out, TuiMermaidRenderer.MermaidArt art) {
        int longest = 0;
        for (var line : art.plain()) {
            longest = Math.max(longest, longestBacktickRun(line));
        }
        var fence = "`".repeat(Math.max(3, longest + 1));
        out.append(fence).append("mermaid-art\n");
        for (var row : art.styled()) {
            out.append(MermaidTheme.markup(row, art.classDefs())).append('\n');
        }
        out.append(fence).append('\n');
    }

    private static String warning(TuiMermaidRenderer.MermaidArt art) {
        var warnings = art.warnings();
        var suffix = warnings.size() > 1 ? " (+" + (warnings.size() - 1) + " more)" : "";
        return "Mermaid diagram not rendered: " + warnings.getFirst() + suffix;
    }

    /** pi {@code codeSpan}：空行用 NBSP，围栏取最长反引号 +1，首尾反引号加 padding。 */
    private static String codeSpan(String line) {
        var content = line.isEmpty() ? "\u00a0" : line;
        var fence = "`".repeat(Math.max(1, longestBacktickRun(content) + 1));
        var pad = content.startsWith("`") || content.endsWith("`") ? " " : "";
        return fence + pad + content + pad + fence;
    }

    private static int longestBacktickRun(String text) {
        int longest = 0;
        int run = 0;
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) == '`') {
                run++;
                longest = Math.max(longest, run);
            } else {
                run = 0;
            }
        }
        return longest;
    }

    private static List<Token> split(String markdown) {
        var tokens = new ArrayList<Token>();
        var lines = markdown.split("\n", -1);
        int i = 0;
        while (i < lines.length) {
            Matcher open = FENCE_OPEN.matcher(lines[i]);
            if (!open.matches()) {
                tokens.add(new Token(lines[i] + newline(lines, i), null, null, false));
                i++;
                continue;
            }
            var raw = new StringBuilder(lines[i]).append(newline(lines, i));
            var body = new StringBuilder();
            char fenceChar = open.group(1).charAt(0);
            int fenceLen = open.group(1).length();
            String language = open.group(2);
            i++;
            while (i < lines.length && !isClose(lines[i], fenceChar, fenceLen)) {
                body.append(lines[i]).append(newline(lines, i));
                raw.append(lines[i]).append(newline(lines, i));
                i++;
            }
            if (i < lines.length) {
                raw.append(lines[i]).append(newline(lines, i));
                i++;
            }
            boolean mermaid = language.toLowerCase(Locale.ROOT).equals("mermaid");
            tokens.add(new Token(raw.toString(), language, body.toString(), mermaid));
        }
        return tokens;
    }

    private static boolean isClose(String line, char fenceChar, int fenceLen) {
        int start = 0;
        while (start < line.length() && start < 3 && line.charAt(start) == ' ') {
            start++;
        }
        int run = 0;
        while (start + run < line.length() && line.charAt(start + run) == fenceChar) {
            run++;
        }
        return run >= fenceLen && line.substring(start + run).trim().isEmpty();
    }

    private static String newline(String[] lines, int index) {
        return index + 1 < lines.length ? "\n" : "";
    }
}
