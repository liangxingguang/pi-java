package com.pijava.coding.agent.export;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pijava.codemode.api.JsEngine;
import com.pijava.codemode.backend.QuickJsEngine;

/**
 * HTML export code highlighting with the vendored highlight.js 11.9.0, mirroring
 * pi {@code export-html/template.js:1768-1788} verbatim.
 */
public final class HljsHighlighter {

    private static final String RESOURCE = "export/highlight.min.js";
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final HljsHighlighter DEFAULT = new HljsHighlighter(new QuickJsEngine());

    private final JsEngine engine;
    private final String source;
    private boolean initialized;

    /**
     * Creates a highlighter backed by the supplied engine.
     *
     * @param engine JavaScript engine used to run the vendored script
     */
    public HljsHighlighter(JsEngine engine) {
        this.engine = engine;
        this.source = loadSource();
    }

    /**
     * Highlights one code block; falls back to escaped plain text on any failure.
     *
     * @param code code block text
     * @param lang fence language, may be {@code null}
     * @return HTML fragment with {@code hljs-*} spans
     */
    public static String highlight(String code, String lang) {
        return DEFAULT.render(code, lang);
    }

    /**
     * Instance entry point, usable with an injected engine in tests.
     *
     * @param code code block text
     * @param lang fence language, may be {@code null}
     * @return HTML fragment with {@code hljs-*} spans
     */
    public synchronized String render(String code, String lang) {
        try {
            if (!initialized) {
                engine.evaluate(source, "typeof hljs");
                initialized = true;
            }
            String result = engine.evaluate("", expression(code, lang));
            JsonNode node = JSON.readTree(result);
            if (node.hasNonNull("html") && !node.hasNonNull("error")) {
                return node.get("html").asText();
            }
        } catch (RuntimeException | IOException failure) {
            return MarkdownToHtml.escape(code);
        }
        return MarkdownToHtml.escape(code);
    }

    private static String expression(String code, String lang) throws JsonProcessingException {
        String jsonCode = JSON.writeValueAsString(code);
        String jsonLang = lang == null ? "null" : JSON.writeValueAsString(lang);
        return "(function () {\n"
                + "  var error = null;\n"
                + "  var html = null;\n"
                + "  try {\n"
                + "    if (" + jsonLang + " && hljs.getLanguage(" + jsonLang + ")) {\n"
                + "      html = hljs.highlight(" + jsonCode + ", {language: " + jsonLang + "}).value;\n"
                + "    } else {\n"
                + "      html = hljs.highlightAuto(" + jsonCode + ").value;\n"
                + "    }\n"
                + "  } catch (e) { error = String((e && e.message) || e); }\n"
                + "  return JSON.stringify({html: html, error: error});\n"
                + "})()";
    }

    private static String loadSource() {
        try (InputStream stream = HljsHighlighter.class.getClassLoader().getResourceAsStream(RESOURCE)) {
            if (stream == null) {
                throw new IllegalStateException("Missing classpath resource: " + RESOURCE);
            }
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read classpath resource: " + RESOURCE, e);
        }
    }
}
