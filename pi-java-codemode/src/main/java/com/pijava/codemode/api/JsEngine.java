package com.pijava.codemode.api;

/** Minimal JavaScript evaluation surface for non-sandbox consumers such as HTML export. */
public interface JsEngine extends AutoCloseable {

    /**
     * Evaluates {@code source}, then evaluates {@code expression} in the same global scope.
     *
     * @param source JavaScript source to install (may declare globals)
     * @param expression JavaScript expression whose string value is returned
     * @return the expression result as a string
     * @throws JsEngineException when either evaluation fails
     */
    String evaluate(String source, String expression);

    /** Releases the underlying engine. */
    @Override
    void close();
}
