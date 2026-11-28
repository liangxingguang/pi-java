package com.pijava.codemode.api;

/** Reports a JavaScript evaluation failure through {@link JsEngine}. */
public final class JsEngineException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /**
     * Creates an exception with the engine error text.
     *
     * @param message error text
     */
    public JsEngineException(String message) {
        super(message);
    }

    /**
     * Creates an exception with a cause.
     *
     * @param message error text
     * @param cause underlying failure
     */
    public JsEngineException(String message, Throwable cause) {
        super(message, cause);
    }
}
