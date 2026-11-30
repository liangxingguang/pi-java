package com.pijava.mcp.protocol;

import org.jspecify.annotations.Nullable;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * Configuration choice for protocol negotiation (pi {@code config.ts:29-34}).
 *
 * <p>{@code AUTO} keeps the legacy initialize-first behavior; {@code STATELESS}
 * starts directly on the {@code 2026-07-28} revision via {@code server/discover}.</p>
 */
public enum McpProtocolMode {

    AUTO("auto"),
    STATELESS(McpVersion.STATELESS);

    private final String wire;

    McpProtocolMode(String wire) {
        this.wire = wire;
    }

    /** The configuration word. */
    @JsonValue
    public String wire() {
        return wire;
    }

    /** Parse a configured word; unknown or absent values yield {@code null}. */
    @JsonCreator
    public static @Nullable McpProtocolMode fromWire(@Nullable String word) {
        if (word == null) {
            return null;
        }
        for (var mode : values()) {
            if (mode.wire.equals(word)) {
                return mode;
            }
        }
        return null;
    }
}
