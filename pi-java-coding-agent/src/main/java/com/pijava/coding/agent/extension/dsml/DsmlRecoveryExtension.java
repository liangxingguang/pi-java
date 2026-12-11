package com.pijava.coding.agent.extension.dsml;

import java.util.Set;

import com.pijava.ai.message.Message;
import com.pijava.coding.agent.extension.ExtensionContext;
import com.pijava.coding.agent.extension.MarkdownTransformContext;
import com.pijava.coding.agent.extension.PiExtension;
import com.pijava.coding.agent.extension.event.ExtensionEventSpec;
import com.pijava.coding.agent.extension.event.ExtensionResults;

/**
 * B312 L3（docs/34 §4.3）：DSML 工具调用恢复扩展（{@code pi-dsml} 的 pi-java 对位）。
 *
 * <p>挂在 L2 对齐后的 {@code message_end} 上：端点把 DeepSeek 工具调用回显成纯文本时，
 * 把标记还原成真实 tool call，使当轮就能执行。扩展是内置的（ServiceLoader 发现，
 * 默认激活），可用 {@code dsmlRecovery.enabled=false} 整体停用。</p>
 *
 * <p>流式显示：{@code message_update} 早于 {@code message_end}，只做替换的话终端会先看到
 * 原始标记 —— 注册一个 markdown 变换器把 DSML 段显示为 {@code ⟨tool call⟩}
 * （{@code pi-dsml} 的 {@code hideWhileStreaming}）。变换器只影响显示。</p>
 */
public final class DsmlRecoveryExtension implements PiExtension {

    /** 内置扩展名。 */
    public static final String NAME = "dsml-recovery";

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public String description() {
        return "Recovers DeepSeek DSML tool calls leaked as assistant text (built-in)";
    }

    @Override
    public void register(ExtensionContext ctx) {
        var options = DsmlRecoveryOptions.from(ctx.settings());
        if (!options.enabled()) {
            return;
        }
        try {
            ctx.on(ExtensionEventSpec.MESSAGE_END, (event, extensionCtx) -> {
                if (!(event.message() instanceof Message.AssistantMessage assistant)
                        || !options.matches(assistant.provider(), assistant.model())) {
                    return null;
                }
                var recovered = DsmlToolCallRecovery.recover(assistant);
                if (recovered == assistant) {
                    return null;
                }
                if (options.debug()) {
                    long calls = recovered.content().stream()
                        .filter(com.pijava.ai.message.ContentBlock.ToolUseContent.class::isInstance)
                        .count();
                    System.err.println("[dsml-recovery] recovered=" + calls
                        + " tool call(s) at message_end");
                }
                return new ExtensionResults.MessageEndEventResult(recovered);
            });
        } catch (IllegalStateException noEventBus) {
            // 无事件总线的退化宿主（--help 轻量道/旧测试夹具）：恢复面不可用，
            // 只保留下面的流式显示掩码（pi 的 assertActive 同形守卫，不升级为装配失败）。
        }
        if (options.hideWhileStreaming()) {
            ctx.registerMarkdownTransformer(
                (markdown, transformCtx) -> DsmlToolCallParser.mask(markdown),
                Set.of(MarkdownTransformContext.MarkdownMessageType.ASSISTANT,
                    MarkdownTransformContext.MarkdownMessageType.ASSISTANT_THINKING));
        }
    }
}
