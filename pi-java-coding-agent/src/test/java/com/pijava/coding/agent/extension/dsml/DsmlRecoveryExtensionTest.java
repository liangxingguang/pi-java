package com.pijava.coding.agent.extension.dsml;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.List;
import java.util.ServiceLoader;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.pijava.agent.harness.LaneState;
import com.pijava.agent.hook.HookSystem;
import com.pijava.agent.hook.MessageEndContext;
import com.pijava.agent.session.memory.MemorySessionRepository;
import com.pijava.agent.skill.SkillManager;
import com.pijava.agent.tool.ToolRegistry;
import com.pijava.ai.message.ContentBlock;
import com.pijava.ai.message.Message;
import com.pijava.ai.message.StopReason;
import com.pijava.ai.model.DefaultModelResolver;
import com.pijava.ai.provider.ProviderRegistry;
import com.pijava.ai.provider.builtin.ProviderCatalog;
import com.pijava.coding.agent.core.InMemorySettingsStorage;
import com.pijava.coding.agent.core.ProjectTrustStore;
import com.pijava.coding.agent.core.SessionServices;
import com.pijava.coding.agent.core.Settings;
import com.pijava.coding.agent.core.SettingsManager;
import com.pijava.coding.agent.extension.DefaultExtensionContext;
import com.pijava.coding.agent.extension.ExtensionEventBus;
import com.pijava.coding.agent.extension.ExtensionManager;
import com.pijava.coding.agent.extension.MarkdownTransformContext;
import com.pijava.coding.agent.extension.PiExtension;
import com.pijava.coding.agent.extension.bridge.EngineHookBridge;
import com.pijava.coding.agent.extension.event.ExtensionEventSpec;
import com.pijava.coding.agent.prompt.PromptTemplateRegistry;
import com.pijava.coding.agent.core.slash.CommandRegistry;

/**
 * B312 L3（docs/34 §4.3/§5.3）：DSML 恢复扩展的装配面——ServiceLoader 注册、
 * {@code message_end} 接线、配置门（{@code enabled}/{@code models}/
 * {@code hideWhileStreaming}）与流式显示变换器。
 */
class DsmlRecoveryExtensionTest {

    private static final String LEAK = "先看设置。\n"
        + "<｜DSML｜tool_calls>\n"
        + "<｜DSML｜invoke name=\"bash\">\n"
        + "<｜DSML｜parameter name=\"command\" string=\"true\">ls -la</｜DSML｜parameter>\n"
        + "</｜DSML｜invoke>\n"
        + "</｜DSML｜tool_calls>";

    @TempDir Path tmp;

    // ── 装配 ──────────────────────────────────────────────────

    @Test
    void builtInIsDiscoveredByServiceLoader() {
        var names = new java.util.ArrayList<String>();
        for (var ext : ServiceLoader.load(PiExtension.class)) {
            names.add(ext.name());
        }
        assertThat(names).contains(DsmlRecoveryExtension.NAME);
    }

    @Test
    void messageEndHandlerRecoversToolCallThroughTheBridge() {
        var fired = fireMessageEnd(loadedBus(), assistant(null, null, LEAK, StopReason.STOP));

        assertThat(fired).isNotNull();
        var recovered = (Message.AssistantMessage) fired;
        assertThat(recovered.stopReason()).isEqualTo(StopReason.TOOL_USE);
        assertThat(recovered.content())
            .anyMatch(ContentBlock.ToolUseContent.class::isInstance);
        assertThat(recovered.content()).noneMatch(block ->
            block instanceof ContentBlock.TextContent text && text.text().contains("DSML"));
    }

    @Test
    void cleanMessagesPassThroughUnreplaced() {
        assertThat(fireMessageEnd(loadedBus(), assistant(null, null, "plain", StopReason.STOP)))
            .isNull();
    }

    // ── 配置门 ────────────────────────────────────────────────

    @Test
    void disabledRegistersNoHandlerAndNoTransformer() {
        var harness = loaded(settings(false, null, null));

        assertThat(harness.bus().snapshot(ExtensionEventSpec.MESSAGE_END)).isEmpty();
        assertThat(harness.context().markdownTransformers()).isEmpty();
    }

    @Test
    void modelGateSkipsNonMatchingProviders() {
        var harness = loaded(settings(null, List.of("deepseek"), null));

        assertThat(fireMessageEnd(harness.bus(), assistant("ark-code", "ark-code-latest",
            LEAK, StopReason.STOP)))
            .as("不匹配的模型不解析").isNull();
        assertThat(fireMessageEnd(harness.bus(), assistant("deepseek", "deepseek-chat",
            LEAK, StopReason.STOP)))
            .as("匹配的模型照常恢复").isNotNull();
    }

    @Test
    void hideWhileStreamingFalseKeepsRecoveryButSkipsTransformer() {
        var harness = loaded(settings(null, null, false));

        assertThat(harness.context().markdownTransformers()).isEmpty();
        assertThat(fireMessageEnd(harness.bus(), assistant(null, null, LEAK, StopReason.STOP)))
            .isNotNull();
    }

    // ── 流式显示 ──────────────────────────────────────────────

    @Test
    void streamingTransformerMasksDsmlSpans() {
        var transformers = loaded(settings(null, null, null)).context().markdownTransformers();

        assertThat(transformers).hasSize(1);
        var transformer = transformers.get(0);
        assertThat(transformer.messageTypes())
            .contains(MarkdownTransformContext.MarkdownMessageType.ASSISTANT,
                MarkdownTransformContext.MarkdownMessageType.ASSISTANT_THINKING);
        var masked = transformer.transform(LEAK,
            new MarkdownTransformContext(MarkdownTransformContext.MarkdownMessageType.ASSISTANT,
                true, 80));
        assertThat(masked).contains("先看设置")
            .contains(DsmlToolCallParser.PLACEHOLDER)
            .doesNotContain("DSML");
    }

    // ═══════════════════════════════════════════════════════════
    // 夹具
    // ═══════════════════════════════════════════════════════════

    /** 装配面（bus + 父上下文）——registerInline 走 per-extension 通道。 */
    private record Loaded(ExtensionEventBus bus, DefaultExtensionContext context) {}

    private Loaded loaded(SettingsManager settings) {
        var bus = new ExtensionEventBus();
        var services = new SessionServices(settings,
            new ProjectTrustStore(tmp.resolve("trust.json")),
            ProviderRegistry.create(),
            new DefaultModelResolver(ProviderCatalog.allModels()),
            new ToolRegistry(null), CommandRegistry.withBuiltins(),
            new MemorySessionRepository(), new PromptTemplateRegistry());
        var context = new DefaultExtensionContext(services, new SkillManager(), null, bus);
        // 身份串必须是合法路径形状（sourceInfo 会 Path.of 它）；builtin 前缀同形。
        new ExtensionManager(context).registerInline(new DsmlRecoveryExtension(),
            tmp.resolve("dsml-recovery.ts").toString());
        return new Loaded(bus, context);
    }

    private ExtensionEventBus loadedBus() {
        return loaded(SettingsManager.withStorage(new InMemorySettingsStorage())).bus();
    }

    private static SettingsManager settings(Boolean enabled, List<String> models,
                                           Boolean hideWhileStreaming) {
        var value = new Settings();
        value.dsmlRecovery = new Settings.DsmlRecovery(enabled, models, hideWhileStreaming, null);
        var storage = new InMemorySettingsStorage();
        storage.writeGlobal(value);
        return SettingsManager.withStorage(storage);
    }

    /** 经 L2 对齐后的钩子链触发 assistant message_end；null ⇒ 无替换。 */
    private static Message fireMessageEnd(ExtensionEventBus bus, Message message) {
        var hooks = new HookSystem(new LaneState());
        EngineHookBridge.install(hooks, "default", bus, null);
        return hooks.fireMessageEnd("default",
            new MessageEndContext("default", "r1", message));
    }

    private static Message.AssistantMessage assistant(String provider, String model,
                                                      String text, StopReason stopReason) {
        return new Message.AssistantMessage(List.of(new ContentBlock.TextContent(text)),
            stopReason, null, "openai-completions", provider, model, null, null, null,
            null, null, null, null, null, null, null);
    }
}
