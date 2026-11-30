package com.pijava.ai.protocol;

import java.util.List;
import java.util.Locale;
import java.util.Set;

import com.openai.core.JsonValue;
import com.openai.models.chat.completions.ChatCompletionChunk;

import com.pijava.ai.message.ContentBlock;
import com.pijava.ai.message.StopReason;
import com.pijava.ai.stream.StreamPartialBuilder;

/**
 * OpenRouter 的 {@code native_finish_reason} 处理（pi {@code utils/openrouter-finish-reason.ts}）。
 *
 * <p>pi 所谓「recorded for diagnostics」落在 {@code rawStopReason} 与 {@code errorMessage}，
 * 不是 {@code AssistantMessage.diagnostics} 数组。本类只放纯函数，供 500 行的
 * {@link OpenAICompletionsApi} 调用，避免继续加长。</p>
 */
final class OpenRouterFinishReason {

    /** pi {@code CLEAN_STOP_NATIVE_REASONS}：大小写不敏感，故意排除 OTHER 等失败原因。 */
    private static final Set<String> CLEAN_STOPS = Set.of(
        "stop", "end_turn", "stop_sequence", "eos", "complete", "completed",
        "pause_turn", "compaction", "end_of_stream");

    /** 映射结果（pi 的 {@code {stopReason, errorMessage?}}）。 */
    record MappedStopReason(StopReason reason, String errorMessage) {}

    private OpenRouterFinishReason() {
    }

    /** 读 choice 上的 OpenRouter 扩展字段；缺席、非字符串或空串 ⇒ null。 */
    static String readNative(ChatCompletionChunk.Choice choice) {
        // OpenAI SDK 4.96 的 additionalProperties 值已是 JsonValue（字符串为 JsonString）
        // ⇒ 用 SDK 自己的 asString() 取字符串，Object/ instanceof String 分支不可达。
        JsonValue raw = choice._additionalProperties().get("native_finish_reason");
        // JsonValue 继承的是原始泛型 JsonField ⇒ asString() 的 Optional 被擦成 Optional<Object>。
        String value = raw == null ? null : String.class.cast(raw.asString().orElse(null));
        return value == null || value.isEmpty() ? null : value;
    }

    /** 线格上的 {@code finish_reason} 原值；缺席/JSON null/空串 ⇒ null。 */
    static String rawFinishReason(ChatCompletionChunk.Choice choice) {
        return choice.finishReason()
            .map(reason -> reason.asString())
            .filter(raw -> !raw.isEmpty())
            .orElse(null);
    }

    /** pi {@code mapStopReason}：未知取值不抛，落 error + 逐字文案。 */
    static MappedStopReason mapStopReason(String reason) {
        return switch (reason) {
            case "stop", "end" -> new MappedStopReason(StopReason.STOP, null);
            case "length" -> new MappedStopReason(StopReason.LENGTH, null);
            case "function_call", "tool_calls" -> new MappedStopReason(StopReason.TOOL_USE, null);
            case "content_filter" ->
                new MappedStopReason(StopReason.ERROR, "Provider finish_reason: content_filter");
            case "network_error" ->
                new MappedStopReason(StopReason.ERROR, "Provider finish_reason: network_error");
            default -> new MappedStopReason(StopReason.ERROR, "Provider finish_reason: " + reason);
        };
    }

    /** 两个原因不同才写成 {@code finish.native}（pi {@code applyOpenRouterNativeFinishReason}）。 */
    static String composeRaw(String finishReason, String nativeReason) {
        return nativeReason == null || nativeReason.equals(finishReason)
            ? finishReason : finishReason + "." + nativeReason;
    }

    /** 错误文案后缀（pi 是追加，不替换，retry 判据依赖 finish_reason 前缀）。 */
    static String appendToError(String errorMessage, String nativeReason) {
        return errorMessage + " (native_finish_reason: " + nativeReason + ")";
    }

    /** native reason 是否属于 OpenRouter 的 clean stop（小写比较）。 */
    static boolean isCleanStop(String nativeReason) {
        return nativeReason != null
            && CLEAN_STOPS.contains(nativeReason.toLowerCase(Locale.ROOT));
    }

    /** 空 stop 判定：reasoning 不算可见输出，text 去空白非空和 toolCall 才算。 */
    static boolean hasVisibleOutput(List<ContentBlock> blocks) {
        return blocks.stream().anyMatch(block ->
            block instanceof ContentBlock.ToolUseContent
                || (block instanceof ContentBlock.TextContent text && !text.text().isBlank()));
    }

    /** 空 stop 改判后的逐字错误文案（命中 {@code RetryableError} 已有正则）。 */
    static String emptyStopError(String nativeReason) {
        return "OpenRouter returned an empty response (native_finish_reason: " + nativeReason + ")";
    }

    /** 供车道在收尾时取当前内容快照（不改 builder）。 */
    static List<ContentBlock> contentOf(StreamPartialBuilder builder) {
        return builder.snapshot().content();
    }
}
