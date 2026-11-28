package com.pijava.codemode.backend;

import java.util.Objects;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pijava.codemode.api.JsEngine;
import com.pijava.codemode.api.JsEngineException;

/** {@link JsEngine} backed by one AOT-compiled QuickJS instance. */
public final class QuickJsEngine implements JsEngine {

    private static final ObjectMapper JSON = new ObjectMapper();
    private final QuickJsBinding binding;
    private boolean closed;

    /** Creates an engine with a 64 MiB heap limit. */
    public QuickJsEngine() {
        this.binding = new QuickJsBinding(64L * 1024L * 1024L);
    }

    /**
     * Evaluates source and expression in one script. JavaScript errors are captured
     * inside the VM so the original message survives; source globals should be declared
     * with {@code var} or assigned to {@code globalThis}.
     */
    @Override
    public synchronized String evaluate(String source, String expression) {
        if (closed) {
            throw new IllegalStateException("JsEngine is closed");
        }
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(expression, "expression");
        String script = wrap(source, expression);
        long handle = binding.eval(script, "js-engine.js");
        String nativeError = binding.exception(handle);
        if (nativeError != null) {
            throw new JsEngineException("JavaScript evaluation failed: " + nativeError);
        }
        return unwrap(binding.readString(handle));
    }

    private static String wrap(String source, String expression) {
        return "var __jsEngineError = null;\n"
                + "var __jsEngineValue;\n"
                + "try {\n" + source + "\n} catch (e) {\n"
                + "  __jsEngineError = String((e && e.message) || e);\n}\n"
                + "if (__jsEngineError === null) {\n"
                + "  try { __jsEngineValue = " + expression + "; } catch (e) {\n"
                + "    __jsEngineError = String((e && e.message) || e);\n  }\n}\n"
                + "if (__jsEngineError !== null) JSON.stringify({error: __jsEngineError})\n"
                + "else JSON.stringify({value: __jsEngineValue === undefined ? null : __jsEngineValue})";
    }

    private static String unwrap(String json) {
        try {
            JsonNode node = JSON.readTree(json);
            if (node.hasNonNull("error")) {
                throw new JsEngineException("JavaScript evaluation failed: " + node.get("error").asText());
            }
            JsonNode value = node.get("value");
            return value == null || value.isNull() ? "" : value.asText();
        } catch (JsonProcessingException e) {
            throw new JsEngineException("JavaScript engine returned malformed JSON", e);
        }
    }

    @Override
    public synchronized void close() {
        if (closed) {
            return;
        }
        closed = true;
        binding.close();
    }
}
