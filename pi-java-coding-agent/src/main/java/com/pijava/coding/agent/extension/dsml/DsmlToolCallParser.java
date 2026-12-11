package com.pijava.coding.agent.extension.dsml;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.pijava.ai.message.ContentBlock;
import com.pijava.coding.agent.core.Json;

/**
 * DSML（DeepSeek 工具调用模板）扫描与解析 —— B312 L3（docs/34 §4.3）。
 *
 * <p>端点把工具调用回显成纯文本时，assistant 的 {@code text}/{@code thinking} 里会出现
 * DSML 标记。本类把标记里的调用还原成 {@link ContentBlock.ToolUseContent}，并返回
 * 移除标记后的文本。文法对齐 {@code pi-dsml}（bestony，v0.0.1，非 pi 官方包）：</p>
 *
 * <ul>
 *   <li>canonical：{@code <｜DSML｜tool_calls>} / {@code <｜DSML｜invoke name="x">} /
 *       {@code <｜DSML｜parameter name="k" string="true">}；</li>
 *   <li>mangled：{@code <｜｜DSML｜｜ calls>} / {@code <｜｜DSML｜｜ invoke name="x">} /
 *       {@code <｜｜DSML｜｜ parameter …>}（端点重解码后的形状）。</li>
 * </ul>
 *
 * <p>{@code string="true"} 是原始字符串，{@code string="false"} 是 JSON 值；属性缺席按
 * 原始字符串处理。fenced code 里的标记一律不动，避免文档示例误触发；未闭合的块只清理
 * 残余标记，已完整闭合的调用照常恢复。</p>
 */
final class DsmlToolCallParser {

    /** canonical 标记前缀（{@code ｜}＝U+FF5C）。 */
    static final String CANONICAL = "<｜DSML｜";
    /** mangled 标记前缀（重解码后竖线成对）。 */
    static final String MANGLED = "<｜｜DSML｜｜";
    /** canonical 闭合前缀（注意 {@code </} 在竖线之前）。 */
    static final String CLOSE_CANONICAL = "</｜DSML｜";
    /** mangled 闭合前缀。 */
    static final String CLOSE_MANGLED = "</｜｜DSML｜｜";
    /** 句末特殊 token，随泄漏一起清理。 */
    static final String SENTENCE_END = "<｜end▁of▁sentence｜>";
    /** 流式显示替换文本（{@code pi-dsml} 的 hideWhileStreaming 对位）。 */
    static final String PLACEHOLDER = "⟨tool call⟩";

    private DsmlToolCallParser() {}

    /**
     * 解析结果。
     *
     * @param calls   还原出的调用（按出现顺序）
     * @param text    移除 DSML 标记后的文本
     * @param changed 文本是否被改动（有调用也算）
     */
    record Parsed(List<ContentBlock.ToolUseContent> calls, String text, boolean changed) {}

    /** 是否含可处理的标记（含闭合标签与句末 token）。 */
    static boolean containsMarker(String text) {
        return text != null
            && (text.contains(CANONICAL) || text.contains(MANGLED)
                || text.contains(CLOSE_CANONICAL) || text.contains(CLOSE_MANGLED)
                || text.contains(SENTENCE_END));
    }

    /** 解析一段文本；无标记时原样返回（{@code changed=false}）。 */
    static Parsed parse(String text) {
        if (!containsMarker(text)) {
            return new Parsed(List.of(), text, false);
        }
        var fences = fencedRanges(text);
        var calls = new ArrayList<ContentBlock.ToolUseContent>();
        var out = new StringBuilder(text.length());
        int n = text.length();
        int i = 0;
        boolean changed = false;
        while (i < n) {
            int c = nextMarker(text, i);
            if (c < 0) {
                out.append(text, i, n);
                break;
            }
            if (insideFence(fences, c)) {
                int tagEnd = text.indexOf('>', c);
                int end = tagEnd < 0 ? n : tagEnd + 1;
                out.append(text, i, end);
                i = end;
                continue;
            }
            out.append(text, i, c);
            if (text.startsWith(SENTENCE_END, c)) {
                changed = true;
                i = c + SENTENCE_END.length();
                continue;
            }
            String prefix = prefixAt(text, c);
            int tagEnd = text.indexOf('>', c);
            if (tagEnd < 0) {
                // 未闭合的标记开头（截断）：残余标记清理掉。
                changed = true;
                break;
            }
            if (isClosePrefix(prefix)) {
                // 游离闭合标签（无配对）：只清理标记本身。
                changed = true;
                i = tagEnd + 1;
                continue;
            }
            String body = text.substring(c + prefix.length(), tagEnd).trim();
            if (isBlockOpen(body)) {
                int close = findBlockClose(text, tagEnd + 1);
                int end = close < 0 ? n : close;
                parseInvokes(text, tagEnd + 1, end, calls);
                changed = true;
                i = end;
            } else if (isInvokeOpen(body)) {
                int close = findInvokeClose(text, tagEnd + 1, n);
                int end = close < 0 ? n : close;
                parseOneInvoke(text, c, tagEnd, end, calls);
                changed = true;
                i = end;
            } else {
                // 游离标记（无配对）或未知标签：只清理标记本身。
                changed = true;
                i = tagEnd + 1;
            }
        }
        String result = out.toString();
        if (!result.equals(text)) {
            changed = true;
        }
        return new Parsed(List.copyOf(calls), result, changed);
    }

    /** 只做显示替换：把 DSML 段换成 {@link #PLACEHOLDER}，fenced code 不动。 */
    static String mask(String text) {
        if (!containsMarker(text)) {
            return text;
        }
        var fences = fencedRanges(text);
        var out = new StringBuilder(text.length());
        int n = text.length();
        int i = 0;
        while (i < n) {
            int c = nextMarker(text, i);
            if (c < 0) {
                out.append(text, i, n);
                break;
            }
            if (insideFence(fences, c)) {
                int tagEnd = text.indexOf('>', c);
                int end = tagEnd < 0 ? n : tagEnd + 1;
                out.append(text, i, end);
                i = end;
                continue;
            }
            out.append(text, i, c);
            if (text.startsWith(SENTENCE_END, c)) {
                i = c + SENTENCE_END.length();
                continue;
            }
            String prefix = prefixAt(text, c);
            int tagEnd = text.indexOf('>', c);
            if (tagEnd < 0) {
                break;
            }
            if (isClosePrefix(prefix)) {
                i = tagEnd + 1;
                continue;
            }
            String body = text.substring(c + prefix.length(), tagEnd).trim();
            if (isBlockOpen(body)) {
                int close = findBlockClose(text, tagEnd + 1);
                out.append(PLACEHOLDER);
                i = close < 0 ? n : close;
            } else if (isInvokeOpen(body)) {
                int close = findInvokeClose(text, tagEnd + 1, n);
                out.append(PLACEHOLDER);
                i = close < 0 ? n : close;
            } else {
                out.append(PLACEHOLDER);
                i = tagEnd + 1;
            }
        }
        String result = out.toString();
        return result.contains(SENTENCE_END) ? result.replace(SENTENCE_END, "") : result;
    }

    // ═══════════════════════════════════════════════════════════
    // 扫描
    // ═══════════════════════════════════════════════════════════

    private static void parseInvokes(String text, int from, int to,
                                     List<ContentBlock.ToolUseContent> calls) {
        int i = from;
        while (i < to) {
            int c = nextMarker(text, i);
            if (c < 0 || c >= to) {
                return;
            }
            String prefix = prefixAt(text, c);
            int tagEnd = text.indexOf('>', c);
            if (tagEnd < 0 || tagEnd >= to) {
                return;
            }
            if (isClosePrefix(prefix)) {
                i = tagEnd + 1;
                continue;
            }
            String body = text.substring(c + prefix.length(), tagEnd).trim();
            if (isInvokeOpen(body)) {
                int close = findInvokeClose(text, tagEnd + 1, to);
                int end = close < 0 ? to : close;
                parseOneInvoke(text, c, tagEnd, end, calls);
                i = end;
            } else {
                i = tagEnd + 1;
            }
        }
    }

    private static void parseOneInvoke(String text, int invokeStart, int tagEnd, int bodyEnd,
                                       List<ContentBlock.ToolUseContent> calls) {
        String prefix = prefixAt(text, invokeStart);
        String openTag = text.substring(invokeStart + prefix.length(), tagEnd);
        String name = attribute(openTag, "name");
        if (name == null || name.isBlank()) {
            return;
        }
        Map<String, Object> arguments = new LinkedHashMap<>();
        int i = tagEnd + 1;
        while (i < bodyEnd) {
            int c = nextMarker(text, i);
            if (c < 0 || c >= bodyEnd) {
                break;
            }
            String pPrefix = prefixAt(text, c);
            int pTagEnd = text.indexOf('>', c);
            if (pTagEnd < 0 || pTagEnd >= bodyEnd) {
                break;
            }
            if (isClosePrefix(pPrefix)) {
                i = pTagEnd + 1;
                continue;
            }
            String pTag = text.substring(c + pPrefix.length(), pTagEnd);
            if (!pTag.trim().startsWith("parameter")) {
                i = pTagEnd + 1;
                continue;
            }
            String pName = attribute(pTag, "name");
            boolean rawString = !"false".equals(attribute(pTag, "string"));
            int close = findParameterClose(text, pTagEnd + 1, bodyEnd);
            int valueEnd = close < 0 ? bodyEnd : close;
            if (pName != null && !pName.isBlank()) {
                String value = text.substring(pTagEnd + 1, valueEnd);
                arguments.put(pName, rawString ? value : jsonValue(value));
            }
            i = close < 0 ? bodyEnd : close;
        }
        calls.add(new ContentBlock.ToolUseContent(newCallId(), name, arguments));
    }

    /** 读取标签属性（{@code name="…"} / {@code string="…"}）。 */
    private static String attribute(String tag, String name) {
        String needle = name + "=\"";
        int start = tag.indexOf(needle);
        if (start < 0) {
            return null;
        }
        int valueStart = start + needle.length();
        int end = tag.indexOf('"', valueStart);
        return end < 0 ? null : tag.substring(valueStart, end);
    }

    private static Object jsonValue(String raw) {
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return "";
        }
        try {
            return Json.mapper().readValue(trimmed, Object.class);
        } catch (RuntimeException e) {
            // 非法 JSON ⇒ 按原始字符串，交给工具参数校验去报错。
            return raw;
        }
    }

    private static String newCallId() {
        return "call_" + UUID.randomUUID().toString().replace("-", "");
    }

    // ═══════════════════════════════════════════════════════════
    // 标签判定与定位
    // ═══════════════════════════════════════════════════════════

    private static boolean isBlockOpen(String body) {
        return body.equals("tool_calls") || body.equals("calls");
    }

    private static boolean isInvokeOpen(String body) {
        return body.startsWith("invoke");
    }

    private static boolean isClosePrefix(String prefix) {
        return CLOSE_CANONICAL.equals(prefix) || CLOSE_MANGLED.equals(prefix);
    }

    private static String prefixAt(String text, int index) {
        if (text.startsWith(CLOSE_MANGLED, index)) {
            return CLOSE_MANGLED;
        }
        if (text.startsWith(CLOSE_CANONICAL, index)) {
            return CLOSE_CANONICAL;
        }
        if (text.startsWith(MANGLED, index)) {
            return MANGLED;
        }
        return CANONICAL;
    }

    private static int nextMarker(String text, int from) {
        int marker = min(text.indexOf(CANONICAL, from), text.indexOf(MANGLED, from));
        marker = min(marker, text.indexOf(CLOSE_CANONICAL, from));
        return min(marker, text.indexOf(CLOSE_MANGLED, from));
    }

    /** 两个位置取最小；负数视为「没找到」。 */
    private static int min(int left, int right) {
        if (left < 0) {
            return right;
        }
        if (right < 0) {
            return left;
        }
        return Math.min(left, right);
    }

    private static int findBlockClose(String text, int from) {
        int i = from;
        int n = text.length();
        while (i < n) {
            int c = nextMarker(text, i);
            if (c < 0) {
                return -1;
            }
            int tagEnd = text.indexOf('>', c);
            if (tagEnd < 0) {
                return -1;
            }
            String prefix = prefixAt(text, c);
            String body = text.substring(c + prefix.length(), tagEnd).trim();
            if (isClosePrefix(prefix)) {
                if (body.equals("tool_calls") || body.equals("calls")) {
                    return c;
                }
            }
            i = tagEnd + 1;
        }
        return -1;
    }

    private static int findInvokeClose(String text, int from, int limit) {
        return findClose(text, from, limit, "invoke");
    }

    private static int findParameterClose(String text, int from, int limit) {
        return findClose(text, from, limit, "parameter");
    }

    private static int findClose(String text, int from, int limit, String kind) {
        int i = from;
        while (i < limit) {
            int c = nextMarker(text, i);
            if (c < 0 || c >= limit) {
                return -1;
            }
            int tagEnd = text.indexOf('>', c);
            if (tagEnd < 0 || tagEnd >= limit) {
                return -1;
            }
            String prefix = prefixAt(text, c);
            String body = text.substring(c + prefix.length(), tagEnd).trim();
            if (isClosePrefix(prefix) && body.equals(kind)) {
                return c;
            }
            i = tagEnd + 1;
        }
        return -1;
    }

    // ═══════════════════════════════════════════════════════════
    // fenced code 保护
    // ═══════════════════════════════════════════════════════════

    /** 返回 fenced code 的 {@code [start,end)} 区间（``` 与 ~~~ 围栏）。 */
    private static List<int[]> fencedRanges(String text) {
        var ranges = new ArrayList<int[]>();
        int n = text.length();
        int i = 0;
        while (i < n) {
            int lineEnd = text.indexOf('\n', i);
            if (lineEnd < 0) {
                lineEnd = n;
            }
            String line = text.substring(i, lineEnd).stripLeading();
            String fence = line.startsWith("```") ? "```" : line.startsWith("~~~") ? "~~~" : null;
            if (fence == null) {
                i = lineEnd < n ? lineEnd + 1 : n;
                continue;
            }
            int start = i;
            int p = lineEnd < n ? lineEnd + 1 : n;
            int end = n;
            while (p < n) {
                int e = text.indexOf('\n', p);
                if (e < 0) {
                    e = n;
                }
                if (text.substring(p, e).stripLeading().startsWith(fence)) {
                    end = e < n ? e + 1 : n;
                    break;
                }
                p = e < n ? e + 1 : n;
            }
            ranges.add(new int[] {start, end});
            i = end;
        }
        return ranges;
    }

    private static boolean insideFence(List<int[]> fences, int index) {
        for (var range : fences) {
            if (index >= range[0] && index < range[1]) {
                return true;
            }
        }
        return false;
    }
}
