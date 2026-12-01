package com.pijava.ai.api;

import java.util.List;

import com.pijava.ai.Usage;
import com.pijava.ai.message.ContentBlock;

/**
 * Image generation result — aligned with pi {@code AssistantImages}.
 *
 * @param provider     provider id (e.g. "openrouter-images")
 * @param model        the model that generated the output
 * @param output       generated text and/or image content blocks
 * @param stopReason   how generation ended
 * @param errorMessage failure message, or {@code null} on success
 * @param timestamp    Unix epoch milliseconds
 * @param responseId   provider response id, or {@code null}
 * @param usage        token usage incl. {@code imageOutput}, or {@code null} when absent
 */
public record ImageResult(
    String provider,
    String model,
    List<ContentBlock> output,
    ImageStopReason stopReason,
    String errorMessage,
    long timestamp,
    @org.jspecify.annotations.Nullable String responseId,
    @org.jspecify.annotations.Nullable Usage usage
) {
    /** Defensively copies {@code output}. */
    public ImageResult {
        output = List.copyOf(output);
    }

    /** Backwards-compatible constructor without response metadata or usage. */
    public ImageResult(String provider, String model, List<ContentBlock> output,
                       ImageStopReason stopReason, String errorMessage, long timestamp) {
        this(provider, model, output, stopReason, errorMessage, timestamp, null, null);
    }

    /** Constructor with response metadata but without usage. */
    public ImageResult(String provider, String model, List<ContentBlock> output,
                       ImageStopReason stopReason, String errorMessage, long timestamp,
                       @org.jspecify.annotations.Nullable String responseId) {
        this(provider, model, output, stopReason, errorMessage, timestamp, responseId, null);
    }
}
