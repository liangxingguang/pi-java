package com.pijava.coding.agent.export;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.pijava.codemode.api.JsEngine;
import com.pijava.codemode.api.JsEngineException;

/** B294：HTML 导出代码块高亮与 pi vendor highlight.js 11.9.0 的逐字对拍。 */
class HljsHighlighterTest {

    private static final String JAVA = "<span class=\"hljs-type\">int</span> "
            + "<span class=\"hljs-variable\">x</span> <span class=\"hljs-operator\">=</span> "
            + "<span class=\"hljs-number\">1</span> &lt; <span class=\"hljs-number\">2</span>;";

    private static final String PYTHON = String.join("\n",
            "<span class=\"hljs-keyword\">def</span> <span class=\"hljs-title function_\">f</span>"
                    + "(<span class=\"hljs-params\">x</span>):",
            "    <span class=\"hljs-keyword\">return</span> x + <span class=\"hljs-number\">1</span>");

    private static final String JSON = "<span class=\"hljs-punctuation\">{</span>"
            + "<span class=\"hljs-attr\">&quot;a&quot;</span><span class=\"hljs-punctuation\">:</span> "
            + "<span class=\"hljs-number\">1</span><span class=\"hljs-punctuation\">}</span>";

    private static final String AUTO = "<span class=\"hljs-type\">int</span> x = "
            + "<span class=\"hljs-number\">1</span> &lt; <span class=\"hljs-number\">2</span>;";

    @Test
    void highlightsJavaVerbatim() {
        assertThat(HljsHighlighter.highlight("int x = 1 < 2;", "java")).isEqualTo(JAVA);
    }

    @Test
    void keepsHljsV11CompoundClasses() {
        assertThat(HljsHighlighter.highlight("def f(x):\n    return x + 1", "python")).isEqualTo(PYTHON);
    }

    @Test
    void highlightsJsonWithEntities() {
        assertThat(HljsHighlighter.highlight("{\"a\": 1}", "json")).isEqualTo(JSON);
    }

    @Test
    void autoDetectsWhenLanguageIsMissing() {
        assertThat(HljsHighlighter.highlight("int x = 1 < 2;", null)).isEqualTo(AUTO);
    }

    @Test
    void fallsBackToEscapedCodeWhenEngineFails() {
        JsEngine broken = new JsEngine() {
            @Override
            public String evaluate(String source, String expression) {
                throw new JsEngineException("boom");
            }

            @Override
            public void close() {
            }
        };
        assertThat(new HljsHighlighter(broken).render("<b>&", "java")).isEqualTo("&lt;b&gt;&amp;");
    }
}
