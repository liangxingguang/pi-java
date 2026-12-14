package com.pijava.ai.protocol;

import java.util.List;

import com.pijava.ai.api.StreamRequest;
import com.pijava.ai.api.TranscriptContext;
import com.pijava.ai.api.Transcripts;
import com.pijava.ai.api.TransformMessages;
import com.pijava.ai.message.ContentBlock;
import com.pijava.ai.message.Message;
import com.pijava.ai.message.MessageTexts;
import com.pijava.ai.utils.SanitizeUnicode;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Interactions 请求体：`{model, store:false, stream:true, system_instruction?, tools?,
 * generation_config?, input[]}` 与 transcript → typed steps 的转换。
 * 对齐 pi {@code api/google-interactions.ts} 的 {@code buildRequest}/{@code convertMessages}。
 *
 * <p>无状态使用：每个请求都发 {@code store:false} 并把完整对话作为 typed steps
 * （{@code user_input}/{@code thought}/{@code function_call}/{@code function_result}/
 * {@code model_output}）发送。</p>
 */
final class GoogleInteractionsBody {

    /** Google 文档给出的、回放模型未签名的 function call 时使用的签名值。 */
    static final String SKIP_THOUGHT_SIGNATURE = "skip_thought_signature_validator";

    private static final ObjectMapper JSON = new ObjectMapper();

    private GoogleInteractionsBody() {}

    /**
     * 构建请求体。{@code thinkingLevelWire} 非空 ⇒ 发
     * {@code generation_config.thinking_level} ＋ {@code thinking_summaries:"auto"}。
     */
    static ObjectNode buildBody(StreamRequest request, String thinkingLevelWire) {
        var normalized = Transcripts.collapseSystemMessages(request.transcript());
        var systemMessage = Transcripts.getInitialSystemMessage(normalized.messages());
        var systemInstruction = systemMessage == null
            ? "" : MessageTexts.getSystemMessageText(systemMessage);
        var tools = Transcripts.getCurrentTools(normalized.messages());

        var generationConfig = JSON.createObjectNode();
        if (thinkingLevelWire != null) {
            generationConfig.put("thinking_level", thinkingLevelWire);
            generationConfig.put("thinking_summaries", "auto");
        }
        if (request.maxTokens() > 0) {
            generationConfig.put("max_output_tokens", request.maxTokens());
        }

        var body = JSON.createObjectNode();
        body.put("model", request.modelId().modelName());
        body.put("store", false);
        body.put("stream", true);
        if (!systemInstruction.isEmpty()) {
            body.put("system_instruction", SanitizeUnicode.surrogates(systemInstruction));
        }
        if (!tools.isEmpty()) {
            var toolsNode = body.putArray("tools");
            for (var tool : tools) {
                var toolNode = toolsNode.addObject();
                toolNode.put("type", "function");
                toolNode.put("name", tool.name());
                toolNode.put("description", tool.description());
                toolNode.putPOJO("parameters", tool.inputSchema());
            }
        }
        if (!generationConfig.isEmpty()) {
            body.set("generation_config", generationConfig);
        }
        body.set("input", convertMessages(request, normalized));
        return body;
    }

    /**
     * transcript → Interactions steps。带签名的 thought step 只对同一模型保留
     * （transformMessages 已剥掉其它模型的 thinking 与工具调用签名）。
     */
    private static ArrayNode convertMessages(StreamRequest request, TranscriptContext context) {
        var messages = TransformMessages.apply(
            Transcripts.withoutInitialSystemMessage(context.messages()),
            request.modelId(), GoogleInteractionsApi.API_NAME, request.model(),
            GoogleToolCallIds.create());
        var steps = JSON.createArrayNode();
        for (var message : messages) {
            if (message instanceof Message.UserMessage user) {
                var content = convertContents(user.content());
                if (content != null && !content.isEmpty()) {
                    var step = steps.addObject();
                    step.put("type", "user_input");
                    step.set("content", content);
                }
            } else if (message instanceof Message.AssistantMessage assistant) {
                convertAssistant(steps, assistant);
            } else if (message instanceof Message.ToolResultMessage toolResult) {
                convertToolResult(steps, toolResult);
            }
        }
        return steps;
    }

    /** assistant 消息 → thought / model_output / function_call steps（文本并入相邻 model_output）。 */
    private static void convertAssistant(ArrayNode steps, Message.AssistantMessage message) {
        boolean signed = false;
        for (var block : message.content()) {
            if (block instanceof ContentBlock.ThinkingContent thinking) {
                signed |= thinking.signature() != null;
                var step = steps.addObject();
                step.put("type", "thought");
                if (thinking.signature() != null) {
                    step.put("signature", thinking.signature());
                }
                if (!thinking.text().isBlank()) {
                    var summary = step.putArray("summary");
                    summary.addObject().put("type", "text").put("text", SanitizeUnicode.surrogates(thinking.text()));
                }
            } else if (block instanceof ContentBlock.TextContent text) {
                if (text.text().isEmpty()) {
                    continue;
                }
                var textNode = JSON.createObjectNode()
                    .put("type", "text")
                    .put("text", SanitizeUnicode.surrogates(text.text()));
                var last = steps.isEmpty() ? null : steps.get(steps.size() - 1);
                if (last != null && "model_output".equals(last.path("type").asString(""))) {
                    ((ArrayNode) last.withArray("content")).add(textNode);
                } else {
                    var step = steps.addObject();
                    step.put("type", "model_output");
                    step.putArray("content").add(textNode);
                }
            } else if (block instanceof ContentBlock.ToolUseContent toolCall) {
                // Gemini 拒收当前回合内没有前置签名 thought step 的 function call，
                // 例如中途换模型后的工具循环。Google 的哨兵值跳过该校验。
                if (!signed) {
                    steps.addObject().put("type", "thought").put("signature", SKIP_THOUGHT_SIGNATURE);
                    signed = true;
                }
                var step = steps.addObject();
                step.put("type", "function_call");
                step.put("id", toolCall.id());
                step.put("name", toolCall.name());
                step.putPOJO("arguments", toolCall.arguments());
            }
        }
    }

    /** toolResult 消息 → function_result step；有图时 result 是数组，否则是纯文本。 */
    private static void convertToolResult(ArrayNode steps, Message.ToolResultMessage message) {
        var images = message.content().stream()
            .filter(ContentBlock.ImageContent.class::isInstance)
            .map(ContentBlock.ImageContent.class::cast)
            .toList();
        var text = message.content().stream()
            .filter(ContentBlock.TextContent.class::isInstance)
            .map(ContentBlock.TextContent.class::cast)
            .map(ContentBlock.TextContent::text)
            .reduce((a, b) -> a + "\n" + b)
            .orElse("");
        var step = steps.addObject();
        step.put("type", "function_result");
        step.put("call_id", message.toolUseId());
        step.put("name", message.toolName());
        if (!images.isEmpty()) {
            var result = step.putArray("result");
            if (!text.isEmpty()) {
                result.addObject().put("type", "text").put("text", SanitizeUnicode.surrogates(text));
            }
            for (var image : images) {
                result.add(imageNode(image));
            }
        } else {
            step.put("result", SanitizeUnicode.surrogates(text));
        }
        if (message.isError()) {
            step.put("is_error", true);
        }
    }

    /** 内容块 → wire content 数组（只收 text 与 image；其它块不发送）。 */
    private static ArrayNode convertContents(List<ContentBlock> blocks) {
        ArrayNode content = null;
        for (var block : blocks) {
            JsonNode node = null;
            if (block instanceof ContentBlock.TextContent text) {
                node = JSON.createObjectNode().put("type", "text").put("text", SanitizeUnicode.surrogates(text.text()));
            } else if (block instanceof ContentBlock.ImageContent image) {
                node = imageNode(image);
            }
            if (node != null) {
                if (content == null) {
                    content = JSON.createArrayNode();
                }
                content.add(node);
            }
        }
        return content;
    }

    private static ObjectNode imageNode(ContentBlock.ImageContent image) {
        return JSON.createObjectNode()
            .put("type", "image")
            .put("mime_type", image.mediaType())
            .put("data", image.data());
    }
}
