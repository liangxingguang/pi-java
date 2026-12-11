package com.pijava.agent.harness;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

import com.pijava.agent.entry.Entry;
import com.pijava.agent.tool.AgentTool;
import com.pijava.agent.tool.DefaultFileSystem;
import com.pijava.agent.tool.DefaultShellExecutor;
import com.pijava.agent.tool.ExecutionMode;
import com.pijava.agent.tool.ToolContext;
import com.pijava.agent.tool.ToolRegistry;
import com.pijava.agent.tool.ToolResult;
import com.pijava.agent.tool.ToolUpdateCallback;
import com.pijava.ai.AbortSignal;
import com.pijava.ai.api.StreamIterator;
import com.pijava.ai.message.Message;
import com.pijava.ai.message.ContentBlock;
import com.pijava.ai.message.StopReason;
import com.pijava.ai.model.ModelId;
import com.pijava.ai.stream.StreamEvent;
import com.pijava.ai.thinking.ModelThinkingLevel;
import com.pijava.ai.thinking.ThinkingLevelMap;

/**
 * B312 L2（docs/34 §4.2）：assistant 的 {@code message_end} 替换必须回流到工具分派。
 *
 * <p>对照 pi：{@code message_end} 处理器返回的新消息会被 {@code runAgentLoop} 用于
 * {@code toolCalls}。java 旧实现的替换只落在 sink（工作副本/转录/下游事件），循环仍读
 * hook 之前的局部变量 —— 本用例在旧实现上不会发出第二次请求（工具不执行）。</p>
 */
class MessageEndReplacementTest {

    private static final ModelId<?> MODEL = ModelId.of("faux", "message-end-model");

    @Test
    void aMessageEndReplacementReachesToolDispatch() {
        var requests = new CopyOnWriteArrayList<List<Message>>();
        var h = harness(requests, scripted(List.of(textTurn("leak"), textTurn("done"))));
        h.hookSystem().onMessageEnd(AgentHarness.DEFAULT_LANE, ctx -> {
            if (!(ctx.message() instanceof Message.AssistantMessage assistant)) {
                return null;
            }
            boolean leaked = assistant.content().stream().anyMatch(block ->
                block instanceof ContentBlock.TextContent text && text.text().equals("leak"));
            if (!leaked) {
                return null;
            }
            return new Message.AssistantMessage(
                List.of(new ContentBlock.ToolUseContent("tc1", "tool", Map.of())),
                StopReason.TOOL_USE, null);
        });

        h.prompt(AgentHarness.DEFAULT_LANE, "go", List.of(), null);

        assertThat(requests).as("替换出 toolUse ⇒ 工具执行后还有第二轮请求").hasSize(2);
        assertThat(requests.get(1))
            .anyMatch(message -> message instanceof Message.ToolResultMessage result
                && !result.isError());
        assertThat(transcriptOf(h))
            .filteredOn(Message.AssistantMessage.class::isInstance)
            .first()
            .satisfies(message -> assertThat(message.content())
                .anyMatch(ContentBlock.ToolUseContent.class::isInstance));
    }

    @Test
    void withoutHandlersTheLoopStillRunsOneTurn() {
        var requests = new CopyOnWriteArrayList<List<Message>>();
        var h = harness(requests, scripted(List.of(textTurn("answer"))));

        h.prompt(AgentHarness.DEFAULT_LANE, "go", List.of(), null);

        assertThat(requests).hasSize(1);
    }

    @Test
    void assistantHandlerFiresExactlyOncePerMessage() {
        var requests = new CopyOnWriteArrayList<List<Message>>();
        var h = harness(requests, scripted(List.of(textTurn("answer"))));
        var fires = new java.util.concurrent.atomic.AtomicInteger();
        h.hookSystem().onMessageEnd(AgentHarness.DEFAULT_LANE, ctx -> {
            if ("assistant".equals(ctx.role())) {
                fires.incrementAndGet();
            }
            return null;
        });

        h.prompt(AgentHarness.DEFAULT_LANE, "go", List.of(), null);

        assertThat(fires.get())
            .as("定案入口触发一次，sink 的 assistant MessageEnd 不再重复触发")
            .isEqualTo(1);
    }

    @Test
    void errorReplacementSettlesWithoutExecutingTools() {
        var requests = new CopyOnWriteArrayList<List<Message>>();
        var h = harness(requests, scripted(List.of(textTurn("leak"))));
        h.hookSystem().onMessageEnd(AgentHarness.DEFAULT_LANE, ctx -> {
            if (!(ctx.message() instanceof Message.AssistantMessage assistant)
                    || assistant.stopReason() == StopReason.ERROR) {
                return null;
            }
            return new Message.AssistantMessage(
                List.of(new ContentBlock.ToolUseContent("tc1", "tool", Map.of())),
                StopReason.ERROR, null);
        });

        h.prompt(AgentHarness.DEFAULT_LANE, "go", List.of(), null);

        assertThat(requests).as("替换后 error 收口先于工具分派 ⇒ 无第二轮").hasSize(1);
        assertThat(transcriptOf(h))
            .noneMatch(message -> message instanceof Message.ToolResultMessage);
    }

    @Test
    void roleMismatchReplacementIsIgnored() {
        var requests = new CopyOnWriteArrayList<List<Message>>();
        var h = harness(requests, scripted(List.of(textTurn("leak"), textTurn("done"))));
        h.hookSystem().onMessageEnd(AgentHarness.DEFAULT_LANE, ctx -> {
            if (!(ctx.message() instanceof Message.AssistantMessage)) {
                return null;
            }
            return new Message.UserMessage(List.of(new ContentBlock.TextContent("wrong role")));
        });

        h.prompt(AgentHarness.DEFAULT_LANE, "go", List.of(), null);

        assertThat(requests).hasSize(1);
        assertThat(transcriptOf(h))
            .as("非 assistant 的替换被定案入口丢弃 ⇒ 转录仍是助手消息")
            .noneMatch(message -> message instanceof Message.UserMessage user
                && user.content().toString().contains("wrong role"));
        assertThat(transcriptOf(h))
            .filteredOn(Message.AssistantMessage.class::isInstance)
            .first()
            .satisfies(message -> assertThat(message.content())
                .anyMatch(block -> block instanceof ContentBlock.TextContent text
                    && text.text().equals("leak")));
    }

    @Test
    void requestCarriesTheToolSchema() {
        var requests = new CopyOnWriteArrayList<List<Message>>();
        var toolNames = new CopyOnWriteArrayList<List<String>>();
        var h = harness(requests, toolNames, scripted(List.of(textTurn("answer"))));

        h.prompt(AgentHarness.DEFAULT_LANE, "go", List.of(), null);

        assertThat(toolNames).hasSize(1);
        assertThat(toolNames.get(0)).as("请求上下文带工具本体").contains("tool");
    }

    // ═══════════════════════════════════════════════════════════
    // 夹具
    // ═══════════════════════════════════════════════════════════

    private static AgentHarness harness(CopyOnWriteArrayList<List<Message>> requests,
                                        StreamFn script) {
        return harness(requests, null, script);
    }

    private static AgentHarness harness(CopyOnWriteArrayList<List<Message>> requests,
                                        CopyOnWriteArrayList<List<String>> toolNames,
                                        StreamFn script) {
        var registry = new ToolRegistry(null);
        var tool = tool();
        registry.register(tool);
        var context = new ToolContext(System.getProperty("java.io.tmpdir"), Map.of(),
            new DefaultShellExecutor(), new DefaultFileSystem());
        var capturing = capturing(requests, toolNames, script);
        return AgentHarness.create(new HarnessConfig(
            capturing, MODEL, ModelThinkingLevel.off(), "", Set.of(tool), 200_000,
            registry, context, null, null, Map.of(),
            com.pijava.telemetry.NoopTelemetryContext.INSTANCE, ThinkingLevelMap.empty(),
            QueueMode.defaultMode(), QueueMode.defaultMode(), ToolExecution.defaultMode(),
            event -> { }));
    }

    private static StreamFn capturing(List<List<Message>> requests,
                                      List<List<String>> toolNames, StreamFn inner) {
        return (model, context, options) -> {
            requests.add(List.copyOf(context.messages()));
            if (toolNames != null) {
                toolNames.add(context.tools() == null ? List.of()
                    : context.tools().stream().map(AgentTool::name).toList());
            }
            return inner.stream(model, context, options);
        };
    }

    private static StreamFn scripted(List<List<StreamEvent>> scripts) {
        var index = new AtomicInteger();
        return (model, context, options) -> {
            var script = scripts.get(index.getAndIncrement());
            return new StreamIterator() {
                private int i;

                @Override public boolean hasNext() { return i < script.size(); }
                @Override public StreamEvent next() { return script.get(i++); }
                @Override public void close() { }
            };
        };
    }

    private static List<StreamEvent> textTurn(String text) {
        var partial = com.pijava.ai.message.AssistantMessage.empty();
        var done = com.pijava.ai.message.AssistantMessage.empty()
            .withContent(List.of(new ContentBlock.TextContent(text)))
            .withStopReason(StopReason.STOP)
            .withUsage(new StreamEvent.UsageInfo(11, 7, null, null));
        return List.of(
            new StreamEvent.Start(partial),
            new StreamEvent.TextDelta(0, text, done),
            new StreamEvent.UsageInfo(11, 7, done),
            new StreamEvent.StreamDone(StopReason.STOP, null, done));
    }

    private static AgentTool<String, Void> tool() {
        return new AgentTool<>() {
            @Override public String name() { return "tool"; }
            @Override public String label() { return "tool"; }
            @Override public String description() { return "tool description"; }
            @Override public Map<String, Object> inputSchema() { return Map.of("type", "object"); }
            @Override public ExecutionMode executionMode() { return new ExecutionMode.Parallel(); }
            @Override public String prepareArguments(Map<String, Object> raw) { return ""; }
            @Override public ToolResult<Void> execute(String id, String params, AbortSignal signal,
                    ToolUpdateCallback<Void> onUpdate, ToolContext ctx) {
                return ToolResult.success("ok");
            }
        };
    }

    private static List<Message> transcriptOf(AgentHarness h) {
        return h.snapshot(AgentHarness.DEFAULT_LANE).transcript().stream()
            .filter(Entry.Message.class::isInstance)
            .map(e -> ((Entry.Message) e).message())
            .toList();
    }
}
