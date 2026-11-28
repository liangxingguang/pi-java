package com.pijava.codemode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

import com.pijava.codemode.api.JsEngine;
import com.pijava.codemode.api.JsEngineException;
import com.pijava.codemode.backend.QuickJsEngine;

/** B294：codemode 暴露的窄 JS 求值接口。 */
class QuickJsEngineTest {

    @Test
    void evaluatesExpressionAfterSource() {
        try (JsEngine engine = new QuickJsEngine()) {
            assertThat(engine.evaluate("var answer = 41;", "String(answer + 1)")).isEqualTo("42");
        }
    }

    @Test
    void returnsJsonTextWithUnicode() {
        try (JsEngine engine = new QuickJsEngine()) {
            String json = engine.evaluate("var value = '你好';", "JSON.stringify({value: value})");
            assertThat(json).isEqualTo("{\"value\":\"你好\"}");
        }
    }

    @Test
    void reportsEvaluationExceptions() {
        try (JsEngine engine = new QuickJsEngine()) {
            assertThatThrownBy(() -> engine.evaluate("throw new Error('boom');", "1"))
                .isInstanceOf(JsEngineException.class)
                .hasMessageContaining("boom");
        }
    }

    @Test
    void closedEngineRejectsEvaluation() {
        JsEngine engine = new QuickJsEngine();
        engine.close();
        assertThatThrownBy(() -> engine.evaluate("1", "1"))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("closed");
    }
}
