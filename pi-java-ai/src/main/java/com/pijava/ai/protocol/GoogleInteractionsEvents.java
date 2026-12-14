package com.pijava.ai.protocol;

import java.util.HashMap;
import java.util.Map;

import com.pijava.ai.Usage;
import com.pijava.ai.catalog.ModelInfo;
import com.pijava.ai.message.StopReason;
import com.pijava.ai.model.CostCalculator;
import com.pijava.ai.stream.StreamEvent;
import com.pijava.ai.stream.StreamPartialBuilder;

import tools.jackson.databind.JsonNode;

/**
 * 把 Interactions 的 step 事件流垒成 assistant 消息并发出 pi 流事件。
 * 对齐 pi {@code api/google-interactions.ts} 的 {@code StepConverter}。
 *
 * <p>事件形状（SSE {@code data} JSON）：{@code step.start}/{@code step.delta}/
 * {@code step.stop}（带 wire step index）、{@code interaction.completed}（终态＋usage）、
 * {@code error}。服务端工具 step（code execution/URL context/search）暂不发送也不展示。</p>
 */
final class GoogleInteractionsEvents {

    /** 由 {@code interaction.completed} 落定的终态；流提前关闭时保持 {@code null}。 */
    private String status;

    private final ModelInfo model;
    private final StreamPartialBuilder builder;
    /** wire step index → 已开内容块的 contentIndex。 */
    private final Map<Integer, Integer> blocks = new HashMap<>();
    /** wire step index → 开着的 function_call（供 step.stop 收尾）。 */
    private final Map<Integer, OpenToolCall> toolCalls = new HashMap<>();
    /** wire step index → 开着的块类型（文本 or 思考），供 step.stop 收尾。 */
    private final Map<Integer, Boolean> textBlocks = new HashMap<>();

    GoogleInteractionsEvents(ModelInfo model, StreamPartialBuilder builder) {
        this.model = model;
        this.builder = builder;
    }

    String status() {
        return status;
    }

    /** 处理一个 SSE 事件（已反序列化的 {@code data} JSON）。 */
    void handle(JsonNode event) {
        String type = event.path("event_type").asString("");
        switch (type) {
            case "step.start" -> start(event.path("index").asInt(-1), event.path("step"));
            case "step.delta" -> delta(event.path("index").asInt(-1), event.path("delta"));
            case "step.stop" -> stop(event.path("index").asInt(-1));
            case "interaction.completed" -> completed(event.path("interaction"));
            case "error" -> throw new IllegalStateException(
                event.path("error").path("message").isString()
                    ? event.path("error").path("message").asString()
                    : "Google stream error");
            default -> {
                // 未知事件类型按 pi 的 switch 语义静默跳过。
            }
        }
    }

    private void start(int index, JsonNode step) {
        String stepType = step.path("type").asString("");
        if ("thought".equals(stepType)) {
            String signature = step.path("signature").isString() ? step.path("signature").asString() : null;
            builder.emitThinkingStart("", signature, false);
            blocks.put(index, builder.contentIndex());
            textBlocks.put(index, false);
        } else if ("model_output".equals(stepType)) {
            builder.emitTextStart();
            blocks.put(index, builder.contentIndex());
            textBlocks.put(index, true);
        } else if ("function_call".equals(stepType)) {
            String id = step.path("id").asString("");
            String name = step.path("name").asString("");
            builder.emitToolCallStart(id, name);
            // pi 把 function_call 也登记进 blocks：delta/stop 都由 wire step index 门控。
            blocks.put(index, builder.contentIndex());
            toolCalls.put(index, new OpenToolCall(id, name));
        }
    }

    private void delta(int index, JsonNode delta) {
        Integer contentIndex = blocks.get(index);
        if (contentIndex == null) {
            return;
        }
        String deltaType = delta.path("type").asString("");
        switch (deltaType) {
            case "text" -> {
                String text = delta.path("text").asString("");
                if (!text.isEmpty()) {
                    builder.emitTextDelta(text);
                }
            }
            case "thought_summary" -> {
                JsonNode content = delta.path("content");
                String text = content.path("type").asString("").equals("text") ? content.path("text").asString("") : "";
                if (!text.isEmpty()) {
                    builder.emitThinkingDelta(text);
                }
            }
            case "thought_signature" -> builder.appendThinkingSignature(delta.path("signature").asString(""));
            case "arguments_delta" -> {
                OpenToolCall call = toolCalls.get(index);
                if (call == null) {
                    return;
                }
                String arguments = delta.path("arguments").isString() ? delta.path("arguments").asString() : null;
                if (arguments != null) {
                    builder.emitToolCallDelta(call.id(), arguments);
                }
            }
            default -> {
                // 未知 delta 类型跳过（pi 同）。
            }
        }
    }

    private void stop(int index) {
        Integer contentIndex = blocks.remove(index);
        if (contentIndex == null) {
            return;
        }
        Boolean isText = textBlocks.remove(index);
        OpenToolCall call = toolCalls.remove(index);
        if (call != null) {
            builder.emitToolCallEnd(call.id(), call.name());
        } else if (Boolean.TRUE.equals(isText)) {
            builder.emitTextEnd();
        } else {
            builder.emitThinkingEnd();
        }
    }

    private void completed(JsonNode interaction) {
        String id = interaction.path("id").isString() ? interaction.path("id").asString() : null;
        if (id != null && !id.isEmpty()) {
            builder.noteResponseIdFirstNonBlank(id);
        }
        JsonNode usage = interaction.path("usage");
        if (usage.isObject()) {
            setUsage(usage);
        }
        this.status = interaction.path("status").isString() ? interaction.path("status").asString() : null;
    }

    private void setUsage(JsonNode usage) {
        long cached = usage.path("total_cached_tokens").asLong(0);
        long thought = usage.path("total_thought_tokens").asLong(0);
        long input = usage.path("total_input_tokens").asLong(0) - cached;
        long output = usage.path("total_output_tokens").asLong(0) + thought;
        var u = new Usage(input, output, cached, 0, null, (double) thought,
            usage.path("total_tokens").asLong(0), Usage.Cost.zero());
        builder.emitUsage(model == null
            ? u
            : u.withCost(CostCalculator.calculateCost(model.pricing(), u)));
    }

    /** 终态 → pi stop reason；未知状态返回 {@code error}（调用方转为异常）。 */
    static StopReason mapStatus(String status) {
        return switch (status) {
            case "completed" -> StopReason.STOP;
            case "requires_action" -> StopReason.TOOL_USE;
            case "incomplete" -> StopReason.LENGTH;
            default -> StopReason.ERROR;
        };
    }

    /** 开着的 function_call 的收尾信息。 */
    private record OpenToolCall(String id, String name) {}
}
