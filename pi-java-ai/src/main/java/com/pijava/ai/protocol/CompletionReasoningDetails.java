package com.pijava.ai.protocol;

import java.util.List;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * Pure functions for OpenAI Completions {@code reasoning_details}, ported from
 * pi {@code openai-completions-reasoning.ts:113-188} at {@code fa1dfe547}.
 *
 * <p>Detail objects come in three shapes — {@code reasoning.summary},
 * {@code reasoning.encrypted}, {@code reasoning.text} — with common optional
 * fields {@code id}/{@code format}/{@code index}. Streamed consecutive
 * same-index text/summary deltas merge into one logical entry; different-index
 * and encrypted entries stay discrete.</p>
 */
final class CompletionReasoningDetails {

    private CompletionReasoningDetails() {}

    /** pi strict stored-value validation: common fields plus one known shape. */
    static boolean isDetail(JsonNode candidate) {
        if (candidate == null || !candidate.isObject() || !hasValidCommonFields(candidate)) {
            return false;
        }
        return switch (candidate.path("type").asText("")) {
            case "reasoning.summary" -> hasTextual(candidate, "summary");
            case "reasoning.encrypted" -> hasTextual(candidate, "data");
            case "reasoning.text" -> {
                JsonNode signature = candidate.get("signature");
                yield hasTextual(candidate, "text")
                    && (signature == null || signature.isNull() || signature.isTextual());
            }
            default -> false;
        };
    }

    private static boolean hasValidCommonFields(JsonNode candidate) {
        JsonNode id = candidate.get("id");
        if (id != null && !id.isNull() && !id.isTextual()) {
            return false;
        }
        // pi: format absent or string (null rejected).
        JsonNode format = candidate.get("format");
        if (format != null && !format.isTextual()) {
            return false;
        }
        // pi: index absent or number (null rejected).
        JsonNode index = candidate.get("index");
        return index == null || index.isNumber();
    }

    private static boolean hasTextual(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value != null && value.isTextual();
    }

    /**
     * pi {@code parseOpenAIReasoningDetail}: a streamed delta may carry only a
     * signature on a {@code reasoning.text} entry; normalize that to text "".
     * Stored-value parsing must keep using {@link #isDetail(JsonNode)}.
     */
    static JsonNode parseStreamed(JsonNode candidate) {
        if (isDetail(candidate)) {
            return candidate;
        }
        if (candidate == null || !candidate.isObject() || !hasValidCommonFields(candidate)) {
            return null;
        }
        if (!"reasoning.text".equals(candidate.path("type").asText(""))) {
            return null;
        }
        JsonNode text = candidate.get("text");
        if (text != null && !text.isNull()) {
            return null;
        }
        JsonNode signature = candidate.get("signature");
        if (signature == null || !signature.isTextual() || signature.asText().isEmpty()) {
            return null;
        }
        var normalized = ((ObjectNode) candidate).deepCopy();
        normalized.put("text", "");
        return normalized;
    }

    /**
     * pi {@code appendOpenAIReasoningDetail}: merge adjacent same-index
     * text/summary entries; otherwise append a discrete copy.
     */
    static void append(List<JsonNode> details, JsonNode detail) {
        if (details.isEmpty()) {
            details.add(detail.deepCopy());
            return;
        }
        JsonNode last = details.get(details.size() - 1);
        String lastType = last.path("type").asText("");
        String type = detail.path("type").asText("");
        boolean sameIndex = sameIndex(last, detail);
        if (sameIndex && "reasoning.text".equals(type) && "reasoning.text".equals(lastType)) {
            mergeText(details, last, detail);
        } else if (sameIndex && "reasoning.summary".equals(type) && "reasoning.summary".equals(lastType)) {
            mergeSummary(details, last, detail);
        } else {
            details.add(detail.deepCopy());
        }
    }

    private static boolean sameIndex(JsonNode last, JsonNode detail) {
        JsonNode lastIndex = last.get("index");
        JsonNode detailIndex = detail.get("index");
        if (lastIndex == null || detailIndex == null) {
            return true;
        }
        return lastIndex.isNumber() && detailIndex.isNumber()
            && lastIndex.decimalValue().compareTo(detailIndex.decimalValue()) == 0;
    }

    private static void mergeText(List<JsonNode> details, JsonNode last, JsonNode detail) {
        var merged = ((ObjectNode) last).deepCopy();
        merged.put("text", last.path("text").asText() + detail.path("text").asText());
        // pi: if (detail.signature) lastDetail.signature ||= detail.signature.
        JsonNode lastSignature = last.get("signature");
        boolean lastSignatureEmpty = lastSignature == null || lastSignature.isNull()
            || (lastSignature.isTextual() && lastSignature.asText().isEmpty());
        JsonNode signature = detail.get("signature");
        boolean signatureSupplied = signature != null && signature.isTextual() && !signature.asText().isEmpty();
        if (lastSignatureEmpty && signatureSupplied) {
            merged.set("signature", signature);
        }
        fillMissingCommon(merged, detail);
        details.set(details.size() - 1, merged);
    }

    private static void mergeSummary(List<JsonNode> details, JsonNode last, JsonNode detail) {
        var merged = ((ObjectNode) last).deepCopy();
        merged.put("summary", last.path("summary").asText() + detail.path("summary").asText());
        fillMissingCommon(merged, detail);
        details.set(details.size() - 1, merged);
    }

    /** pi {@code fillMissingCommonReasoningDetailFields}: id ??=, format ||=, index ??=. */
    private static void fillMissingCommon(ObjectNode target, JsonNode source) {
        JsonNode id = target.get("id");
        if (id == null || id.isNull()) {
            copyField(target, source, "id");
        }
        JsonNode format = target.get("format");
        if (format == null || !format.isTextual() || format.asText().isEmpty()) {
            copyTextualField(target, source, "format");
        }
        JsonNode index = target.get("index");
        if (index == null || index.isNull()) {
            copyField(target, source, "index");
        }
    }

    private static void copyField(ObjectNode target, JsonNode source, String field) {
        JsonNode value = source.get(field);
        if (value == null) {
            target.remove(field);
        } else {
            target.set(field, value);
        }
    }

    private static void copyTextualField(ObjectNode target, JsonNode source, String field) {
        JsonNode value = source.get(field);
        if (value != null && value.isTextual()) {
            target.set(field, value);
        } else {
            target.remove(field);
        }
    }
}
