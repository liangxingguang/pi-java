package com.pijava.tui.component;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import com.pijava.coding.agent.core.AgentSession;
import com.pijava.coding.agent.extension.MarkdownTransformContext.MarkdownMessageType;
import com.pijava.coding.agent.extension.MarkdownTransformer;

/**
 * 批 26（docs/37 T11，map/05 R6）：tui 侧的 markdown 变换器静态持有者——
 * {@code PiTuiApp} 在会话 attach/switch 时注入会话级链供应器，渲染臂在
 * {@code MarkdownRenderer.toLogicalLines} 之前应用（pi 的
 * {@code createMarkdownTransform} 缝对位——markdown-transform.ts:1-29 语义逐字：
 * 串行链、异常吞掉续下一个、null 返回丢弃）。
 *
 * <p>静态持有的理由同 {@link ToolRenderers}（MessageBubble 是纯静态投影）。</p>
 */
public final class MarkdownTransformers {

    private static volatile Supplier<List<MarkdownTransformer>> source = List::of;
    private static volatile Supplier<Integer> widthSource = () -> -1;

    private MarkdownTransformers() {}

    /** 注入会话的变换链供应器（现读 ⇒ 会话内后注册的变换器即时生效，pi 同）。 */
    public static void install(Supplier<List<MarkdownTransformer>> value) {
        source = value == null ? List::of : value;
    }

    /** B296 R7：整会话装配——把设置模式现读缝与会话扩展链一起接上。 */
    public static void installSession(AgentSession session) {
        if (session == null) {
            install((Supplier<List<MarkdownTransformer>>) null);
            return;
        }
        install(session::markdownTransformers,
            () -> session.services().settings().compaction().getMarkdownMermaid());
    }

    /**
     * B296 R7：会话装配口——内置 Mermaid transformer 前置于扩展链。内置实例
     * 随会话存活（owner 级缓存），模式从设置现读；扩展链仍保持现读语义。
     */
    public static void install(Supplier<List<MarkdownTransformer>> value,
                               Supplier<String> mermaidMode) {
        var builtIn = new MermaidMarkdownTransformer(
            mermaidMode, MarkdownTransformers::currentWidth, () -> false);
        Supplier<List<MarkdownTransformer>> sessionSource = value == null ? List::of : value;
        source = () -> {
            var chain = new ArrayList<MarkdownTransformer>();
            chain.add(builtIn);
            var sessionChain = sessionSource.get();
            if (sessionChain != null) {
                chain.addAll(sessionChain);
            }
            return chain;
        };
    }

    /** B296 R7：视口在 flatten 时现读的内容宽度（拿不到时仍为 −1）。 */
    public static void installWidth(Supplier<Integer> value) {
        widthSource = value == null ? () -> -1 : value;
    }

    /** B296 R7：当前可用宽度；拿不到时回落 80（pi 常用列宽，窄差 D324）。 */
    public static int currentWidth() {
        Integer width = widthSource.get();
        return width != null && width > 0 ? width : 80;
    }

    /**
     * pi {@code applyMarkdownTransformers}（markdown-transform.ts:16-28 逐字语义）：
     * 串行应用；handler 抛异常 ⇒ 保留当前文本继续；返回 null ⇒ 丢弃该次结果。
     *
     * <p>旧入口保持批 26 契约：{@code isStreaming=false}、{@code availableWidth=-1}。</p>
     */
    public static String apply(String markdown, MarkdownMessageType messageType) {
        return apply(markdown, messageType, false, -1);
    }

    /** B296 R7：显式携带流式标志与可用宽的入口。 */
    public static String apply(String markdown, MarkdownMessageType messageType,
                               boolean isStreaming, int availableWidth) {
        return apply(markdown, messageType, null, null, isStreaming, availableWidth);
    }

    /**
     * L5 W8（pi {@code types.ts:1562-1568}）：渲染<b>持久化会话条目</b>时携带
     * 条目 id 与 ISO 时间——{@code messageId}/{@code timestamp} 只在从持久化条目
     * 渲染时有值，实时消息传 {@code null}。旧入口按终态、宽度缺席处理。
     */
    public static String applyForEntry(String markdown, MarkdownMessageType messageType,
                                       String messageId, String timestamp) {
        return apply(markdown, messageType, messageId, timestamp, false, -1);
    }

    /** B296 R7：持久化条目 + 显式流式/宽度（摘要卡走此口）。 */
    public static String applyForEntry(String markdown, MarkdownMessageType messageType,
                                       String messageId, String timestamp,
                                       boolean isStreaming, int availableWidth) {
        return apply(markdown, messageType, messageId, timestamp, isStreaming, availableWidth);
    }

    private static String apply(String markdown, MarkdownMessageType messageType,
                                String messageId, String timestamp,
                                boolean isStreaming, int availableWidth) {
        var chain = source.get();
        if (chain.isEmpty()) {
            return markdown;
        }
        var context = new com.pijava.coding.agent.extension.MarkdownTransformContext(
            messageType, isStreaming, availableWidth, messageId, timestamp);
        String current = markdown;
        for (var transformer : chain) {
            try {
                var transformed = transformer.transform(current, context);
                if (transformed != null) {
                    current = transformed;
                }
            } catch (RuntimeException e) {
                // pi：catch 静默续下一个（Keep the current Markdown and continue）
            }
        }
        return current;
    }
}
