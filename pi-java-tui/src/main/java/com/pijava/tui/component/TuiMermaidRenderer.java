package com.pijava.tui.component;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pijava.codemode.api.JsEngine;
import com.pijava.codemode.backend.QuickJsEngine;

/**
 * B296 R7：pi 同版 {@code lovely-mermaid@0.3.3} 的 QuickJS 渲染器。
 *
 * <p>vendored IIFE 自带 {@code Intl.Segmenter} 兼容 shim；渲染结果是可缓存的纯
 * JSON（plain/styled/width/warnings/classDefs），样式与 OSC 8 由
 * {@link MermaidTheme} / {@link MermaidMarkdownTransformer} 决定。</p>
 */
public final class TuiMermaidRenderer {

    /** 一个 span 的角色、作者 class 与可选链接。 */
    public record MermaidSpan(String text, String role, List<String> classes, String href) {}

    /** {@code classDef} 最保真覆盖（背景填充不进 markup，登记窄差 D324）。 */
    public record MermaidClassStyle(String fill, String stroke, String color, boolean bold) {}

    /** 一次 best-effort 渲染产物；{@code plain} 与 {@code styled} 行数相同。 */
    public record MermaidArt(List<String> plain, List<List<MermaidSpan>> styled, int width,
                             List<String> warnings, Map<String, MermaidClassStyle> classDefs) {}

    private static final String RESOURCE = "tui/lovely-mermaid-0.3.3.js";
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final TuiMermaidRenderer DEFAULT = new TuiMermaidRenderer(new QuickJsEngine());

    private final JsEngine engine;
    private final String source;
    private volatile boolean initialized;
    private volatile boolean available = true;

    private TuiMermaidRenderer(JsEngine engine) {
        this.engine = engine;
        this.source = loadSource();
    }

    /**
     * 渲染 Mermaid 源码。
     *
     * @param source 围栏正文（可为 {@code null}）
     * @return 图产物；无图/不支持/异常时 {@code null}
     */
    public static MermaidArt render(String source) {
        return DEFAULT.renderSource(source == null ? "" : source);
    }

    private synchronized MermaidArt renderSource(String source) {
        ensureInitialized();
        if (!available) {
            return null;
        }
        try {
            var result = engine.evaluate("", expression(source));
            JsonNode node = JSON.readTree(result);
            JsonNode art = node.get("art");
            if (art == null || art.isNull()) {
                return null;
            }
            return parseArt(art);
        } catch (RuntimeException | IOException failure) {
            return null;
        }
    }

    private synchronized void ensureInitialized() {
        if (initialized || !available) {
            return;
        }
        try {
            engine.evaluate(source, "typeof lovelyMermaid.render");
            initialized = true;
        } catch (RuntimeException failure) {
            available = false;
        }
    }

    private static String expression(String source) {
        return "(function () {\n"
            + "  var art = null;\n"
            + "  try { art = lovelyMermaid.render(" + quote(source) + "); } catch (e) { art = null; }\n"
            + "  if (!art) return JSON.stringify({art: null});\n"
            + "  return JSON.stringify({art: {\n"
            + "    plain: art.plain,\n"
            + "    styled: art.styled.map(function (row) { return row.map(function (s) {\n"
            + "      return {text: s.text, role: s.role, classes: s.classes || [], href: s.href || null};\n"
            + "    }); }),\n"
            + "    width: art.width,\n"
            + "    warnings: art.warnings || [],\n"
            + "    classDefs: art.classDefs || {}\n"
            + "  }});\n"
            + "})()";
    }

    private static String quote(String value) {
        try {
            return JSON.writeValueAsString(value);
        } catch (JsonProcessingException failure) {
            return "\"\"";
        }
    }

    private static MermaidArt parseArt(JsonNode art) {
        var plain = new ArrayList<String>();
        for (JsonNode line : art.path("plain")) {
            plain.add(line.asText());
        }
        var styled = new ArrayList<List<MermaidSpan>>();
        for (JsonNode row : art.path("styled")) {
            var spans = new ArrayList<MermaidSpan>();
            for (JsonNode span : row) {
                var classes = new ArrayList<String>();
                for (JsonNode name : span.path("classes")) {
                    classes.add(name.asText());
                }
                JsonNode href = span.get("href");
                spans.add(new MermaidSpan(span.path("text").asText(), span.path("role").asText(),
                    List.copyOf(classes), href == null || href.isNull() ? null : href.asText()));
            }
            styled.add(List.copyOf(spans));
        }
        var warnings = new ArrayList<String>();
        for (JsonNode warning : art.path("warnings")) {
            warnings.add(warning.asText());
        }
        var classDefs = new LinkedHashMap<String, MermaidClassStyle>();
        Iterator<Map.Entry<String, JsonNode>> fields = art.path("classDefs").fields();
        while (fields.hasNext()) {
            var entry = fields.next();
            JsonNode style = entry.getValue();
            var weight = textOrNull(style, "font-weight");
            classDefs.put(entry.getKey(), new MermaidClassStyle(
                textOrNull(style, "fill"), textOrNull(style, "stroke"),
                textOrNull(style, "color"), style.path("bold").asBoolean(false)
                    || "bold".equalsIgnoreCase(weight) || "bolder".equalsIgnoreCase(weight)));
        }
        return new MermaidArt(List.copyOf(plain), List.copyOf(styled),
            art.path("width").asInt(0), List.copyOf(warnings), Map.copyOf(classDefs));
    }

    private static String textOrNull(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? null : value.asText();
    }

    private static String loadSource() {
        try (InputStream stream = TuiMermaidRenderer.class.getClassLoader()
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
