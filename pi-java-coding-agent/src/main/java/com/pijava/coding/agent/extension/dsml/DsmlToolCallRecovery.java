package com.pijava.coding.agent.extension.dsml;

import java.util.ArrayList;
import java.util.List;

import com.pijava.ai.message.ContentBlock;
import com.pijava.ai.message.Message;
import com.pijava.ai.message.StopReason;

/**
 * assistant 消息级的 DSML 恢复 —— B312 L3（docs/34 §4.3）。
 *
 * <p>把 {@code text}/{@code thinking} 里的 DSML 调用还原成真实
 * {@link ContentBlock.ToolUseContent}，并从原文里移除标记。行为对齐 {@code pi-dsml}：</p>
 *
 * <ul>
 *   <li>无标记 ⇒ 返回**原对象**（引用不变，热路径零成本）；</li>
 *   <li>已有原生 tool call ⇒ 只清理泄漏文本，丢弃解析副本，避免重复执行；</li>
 *   <li>只有原 {@code stopReason} 为 {@code stop} 时才改成 {@code toolUse}
 *       —— {@code error}/{@code aborted}/{@code length} 保持原值（{@code length}
 *       仍走「截断响应不执行工具」的既有分支）；</li>
 *   <li>未知工具名原样保留，由执行层返回 not found 让模型自我纠正；</li>
 *   <li>thinking 与 text 同样恢复/清理（文法解析在 {@link DsmlToolCallParser}）。</li>
 * </ul>
 */
public final class DsmlToolCallRecovery {

    private DsmlToolCallRecovery() {}

    /** 恢复一条消息；无需改动时返回入参对象本身。 */
    public static Message recover(Message message) {
        if (!(message instanceof Message.AssistantMessage assistant)
                || !hasDsml(assistant.content())) {
            return message;
        }
        var calls = new ArrayList<ContentBlock.ToolUseContent>();
        var content = new ArrayList<ContentBlock>(assistant.content().size() + 1);
        boolean textChanged = false;
        for (var block : assistant.content()) {
            switch (block) {
                case ContentBlock.TextContent text -> {
                    var parsed = DsmlToolCallParser.parse(text.text());
                    calls.addAll(parsed.calls());
                    if (parsed.changed()) {
                        textChanged = true;
                        content.add(new ContentBlock.TextContent(parsed.text(),
                            text.textSignature()));
                    } else {
                        content.add(text);
                    }
                }
                case ContentBlock.ThinkingContent thinking -> {
                    var parsed = DsmlToolCallParser.parse(thinking.text());
                    calls.addAll(parsed.calls());
                    if (parsed.changed()) {
                        textChanged = true;
                        content.add(new ContentBlock.ThinkingContent(parsed.text(),
                            thinking.signature(), thinking.redacted()));
                    } else {
                        content.add(thinking);
                    }
                }
                default -> content.add(block);
            }
        }
        boolean hasNativeCall = assistant.content().stream()
            .anyMatch(ContentBlock.ToolUseContent.class::isInstance);
        if (hasNativeCall) {
            calls.clear();
        }
        if (calls.isEmpty() && !textChanged) {
            return assistant;
        }
        content.addAll(calls);
        boolean toToolUse = !calls.isEmpty() && assistant.stopReason() == StopReason.STOP;
        return rebuild(assistant, content, toToolUse ? StopReason.TOOL_USE : assistant.stopReason());
    }

    private static boolean hasDsml(List<ContentBlock> content) {
        for (var block : content) {
            if (block instanceof ContentBlock.TextContent text
                    && DsmlToolCallParser.containsMarker(text.text())) {
                return true;
            }
            if (block instanceof ContentBlock.ThinkingContent thinking
                    && DsmlToolCallParser.containsMarker(thinking.text())) {
                return true;
            }
        }
        return false;
    }

    private static Message.AssistantMessage rebuild(Message.AssistantMessage message,
                                                    List<ContentBlock> content,
                                                    StopReason stopReason) {
        return new Message.AssistantMessage(content, stopReason, message.deferred(),
            message.api(), message.provider(), message.model(),
            message.responseModel(), message.providerThinkingLevel(), message.thinkingLevel(),
            message.diagnostics(), message.usage(), message.timestamp(),
            message.errorMessage(), message.rawStopReason(), message.durationMs(),
            message.responseId());
    }
}
