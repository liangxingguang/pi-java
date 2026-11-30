package com.pijava.agent.harness;

import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import com.pijava.agent.compaction.CompactionSettings;
import com.pijava.ai.api.StreamIterator;
import com.pijava.ai.message.AssistantMessage;
import com.pijava.ai.message.StopReason;
import com.pijava.ai.message.ContentBlock;
import com.pijava.ai.model.ModelId;
import com.pijava.ai.stream.StreamEvent;
import com.pijava.ai.thinking.ModelThinkingLevel;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AgentHarnessTest {

    private static final ModelId<?> MODEL = ModelId.of("faux", "test-model");

    // ── Helpers ──────────────────────────────────────────────

    private static StreamFn textStreamFn(String text) {
        var partial = AssistantMessage.empty()
                .withContent(List.of(new ContentBlock.TextContent(text)))
                .withStopReason(StopReason.STOP);
        return (model, context, options) -> StreamIterator.from(List.of(
                new StreamEvent.Start(AssistantMessage.empty()),
                new StreamEvent.TextStart(0, partial.withContent(
                        List.of(new ContentBlock.TextContent("")))),
                new StreamEvent.TextDelta(0, text, partial.withStopReason((StopReason) null)),
                new StreamEvent.TextEnd(0, text, partial.withStopReason((StopReason) null)),
                new StreamEvent.StreamDone(StopReason.STOP, null, partial)
        ));
    }

    private static StreamFn errorStreamFn(String errorMsg) {
        var partial = AssistantMessage.empty().withStopReason(StopReason.ERROR);
        return (model, context, options) -> StreamIterator.from(List.of(
                new StreamEvent.Start(AssistantMessage.empty()),
                new StreamEvent.StreamError(StopReason.ERROR,
                        new RuntimeException(errorMsg), partial)
        ));
    }

    private AgentHarness createHarness(StreamFn sf) {
        return AgentHarness.create(HarnessConfig.builder()
                .streamFn(sf)
                .model(MODEL)
                .thinkingLevel(ModelThinkingLevel.off())
                .systemPrompt("")
                .activeTools(Set.of())
                .maxInputTokens(200_000)
                .telemetry(com.pijava.telemetry.NoopTelemetryContext.INSTANCE)
                .thinkingLevelMap(com.pijava.ai.thinking.ThinkingLevelMap.empty())
                .steeringMode(QueueMode.defaultMode())
                .followUpMode(QueueMode.defaultMode())
                .toolExecution(ToolExecution.defaultMode())
                .streamListener(event -> { })
                // 本类钉的是轮次语义。3d 环 A 默认开启，且错误文本如今会落进终局消息
                // （C 批次起由**生产者**落定，见 原 docs/55）—— 白名单错误（如
                // "connection refused"）会退避续跑，不是本类要钉的东西，统一关掉；
                // 环 A 自己的行为由 PostRunRetryTest 与宿主 E2E 钉。
                .retrySettings(() -> new RetrySettings(false, 3, 2_000, 60_000L))
                .build());
    }

    // ── Turn semantics ───────────────────────────────────────

    /** B302 回归：pi a00a5048d packages/agent/test/e2e.test.ts:187 basicPrompt 等价覆盖。 */
    @Test
    void fullRunCycleReturnsResponse() {
        var harness = createHarness(textStreamFn("Hi there!"));
        harness.prompt("Hello");

        var result = harness.lastAssistantMessage();
        assertThat(result).isNotNull();
        assertThat(result.content()).hasSize(1);
        assertThat(((ContentBlock.TextContent) result.content().get(0)).text())
                .isEqualTo("Hi there!");
        // A finished run leaves the lane idle (pi: activeRun cleared on finish).
        assertThat(harness.snapshot("default").operation()).isNull();
    }

    @Test
    void errorStreamReturnsErrorPartial() {
        var harness = createHarness(errorStreamFn("connection refused"));
        harness.prompt("test");

        var result = harness.lastAssistantMessage();
        assertThat(result).isNotNull();
        assertThat(result.stopReason()).isEqualTo(StopReason.ERROR);
    }

    /**
     * pi's {@code Agent.prompt} refuses a lane that is already processing
     * ("Agent is already processing."). The run has to be in flight on another
     * thread for that to be observable now — {@code prompt} is blocking, so a
     * single-threaded caller can never race itself.
     */
    @Test
    void promptWhenNotIdleThrows() throws Exception {
        var inStream = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var inner = textStreamFn("ok");
        var harness = createHarness((model, context, options) -> {
            inStream.countDown();
            try {
                release.await(10, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return inner.stream(model, context, options);
        });

        var failure = new AtomicReference<Throwable>();
        var driver = new Thread(() -> {
            try {
                harness.prompt("first");
            } catch (Throwable t) {
                failure.set(t);
            }
        });
        driver.start();
        assertThat(inStream.await(10, TimeUnit.SECONDS)).isTrue();

        assertThatThrownBy(() -> harness.prompt("second"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("not idle");

        release.countDown();
        driver.join(10_000);
        assertThat(failure.get()).isNull();
    }

    /** {@code waitForIdle} blocks until the in-flight run settles, then returns. */
    @Test
    void waitForIdleReturnsAfterTheRunSettles() throws Exception {
        var inStream = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var inner = textStreamFn("ok");
        var harness = createHarness((model, context, options) -> {
            inStream.countDown();
            try {
                release.await(10, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return inner.stream(model, context, options);
        });

        var driver = new Thread(() -> harness.prompt("go"));
        driver.start();
        assertThat(inStream.await(10, TimeUnit.SECONDS)).isTrue();

        var waiter = new Thread(() -> harness.waitForIdle("default"));
        waiter.start();
        // Still running ⇒ the waiter must still be parked.
        waiter.join(200);
        assertThat(waiter.isAlive()).isTrue();

        release.countDown();
        waiter.join(10_000);
        driver.join(10_000);
        assertThat(waiter.isAlive()).isFalse();
    }

    @Test
    void getModelReturnsConfiguredModel() {
        var harness = createHarness(textStreamFn("ok"));
        assertThat(harness.getModel()).isEqualTo(MODEL);
    }

    @Test
    void setModelUpdatesModel() {
        var harness = createHarness(textStreamFn("ok"));
        var newModel = ModelId.of("test", "new-model");
        harness.setModel(newModel);
        assertThat(harness.getModel()).isEqualTo(newModel);
    }

    @Test
    void getThinkingLevelReturnsOffByDefault() {
        var harness = createHarness(textStreamFn("ok"));
        assertThat(harness.getThinkingLevel()).isInstanceOf(ModelThinkingLevel.Off.class);
    }

    @Test
    void getActiveToolsReturnsConfiguredTools() {
        var harness = createHarness(textStreamFn("ok"));
        var tools = harness.getActiveTools();
        assertThat(tools).isEmpty();
    }

    // ── Phase 2c: Multi-lane tests ────────────────────────────

    @Test
    void defaultLaneIsCreatedOnConstruction() {
        var harness = createHarness(textStreamFn("ok"));
        assertThat(harness.laneName()).isEqualTo("default");
    }

    // ── Phase 2c: Hooks tests ─────────────────────────────────

    @Test
    void beforeRunHookIsFired() {
        var harness = createHarness(textStreamFn("ok"));
        var fired = new boolean[1];
        harness.hookSystem().onBeforeRun("default", ctx -> fired[0] = true);
        harness.prompt("test hook");
        assertThat(fired[0]).isTrue();
    }

    @Test
    void hookErrorIsRecorded() {
        var harness = createHarness(textStreamFn("ok"));
        harness.hookSystem().onBeforeRun("default", ctx -> {
            throw new RuntimeException("hook exploded");
        });
        // Should not throw — hook errors are non-fatal
        harness.prompt("test");
        assertThat(harness.lastAssistantMessage()).isNotNull();
    }

    @Test
    void hookUnsubscriptionWorks() {
        var harness = createHarness(textStreamFn("ok"));
        var fired = new boolean[1];
        var handle = harness.hookSystem().onBeforeRun("default", ctx -> fired[0] = true);
        harness.prompt("test"); // this fires the hook → fired[0] = true
        assertThat(fired[0]).isTrue();
        try { handle.close(); } catch (Exception ignored) { }

        fired[0] = false;
        harness.prompt("test2"); // hook is unsubscribed, should not fire
        assertThat(fired[0]).isFalse();
    }

    // ── Phase 2c: Close tests ─────────────────────────────────

    @Test
    void closePreventsFurtherOperations() {
        var harness = createHarness(textStreamFn("ok"));
        harness.close();
        assertThatThrownBy(() -> harness.prompt("test"))
                .isInstanceOf(HarnessClosedException.class);
        assertThatThrownBy(() -> harness.compact(new CompactionSettings(true, 10, 10)))
                .isInstanceOf(HarnessClosedException.class);
    }

    // ── Phase 2c: Skills tests ────────────────────────────────

    @Test
    void skillManagerIsAvailable() {
        var harness = createHarness(textStreamFn("ok"));
        assertThat(harness.skillManager()).isNotNull();
        assertThat(harness.skillManager().all()).isEmpty();
    }

    // ── Phase 2c: Compaction tests ────────────────────────────

    @Test
    void compactThrowsOnEmptyTranscript() {
        var harness = createHarness(textStreamFn("ok"));
        assertThatThrownBy(() ->
            harness.compact(CompactionSettings.defaults()))
                .isInstanceOf(IllegalStateException.class);
    }

    // ── Partial consumption tests ─────────────────────────────

    @Test
    void partialSnapshotUpdatedOnAllEventTypes() {
        var finalPartial = AssistantMessage.empty()
                .withContent(List.of(new ContentBlock.TextContent("all events processed")))
                .withStopReason(StopReason.STOP);
        var emptyPartial = AssistantMessage.empty();

        StreamFn allEventsFn = (model, context, options) -> StreamIterator.from(List.of(
                new StreamEvent.Start(emptyPartial),
                new StreamEvent.TextStart(0, emptyPartial),
                new StreamEvent.TextDelta(0, "hello", emptyPartial
                        .withContent(List.of(new ContentBlock.TextContent("hello")))),
                new StreamEvent.TextEnd(0, "hello", emptyPartial
                        .withContent(List.of(new ContentBlock.TextContent("hello")))),
                new StreamEvent.ThinkingStart(1, emptyPartial
                        .withContent(List.of(new ContentBlock.TextContent("hello")))),
                new StreamEvent.ThinkingDelta(1, "hmm", emptyPartial
                        .withContent(List.of(new ContentBlock.TextContent("hello"),
                                new ContentBlock.TextContent("hmm")))),
                new StreamEvent.ThinkingEnd(1, "hmm", emptyPartial
                        .withContent(List.of(new ContentBlock.TextContent("hello"),
                                new ContentBlock.TextContent("hmm")))),
                new StreamEvent.StreamDone(StopReason.STOP, null, finalPartial)
        ));

        var harness = createHarness(allEventsFn);
        harness.prompt("test with all events");

        var result = harness.lastAssistantMessage();
        assertThat(result).isNotNull();
        assertThat(result.stopReason()).isEqualTo(StopReason.STOP);
        assertThat(result.content()).isNotEmpty();
        assertThat(((ContentBlock.TextContent) result.content().get(0)).text())
                .isEqualTo("all events processed");
    }

    @Test
    void errorEventPartialPreserved() {
        var errorPartial = AssistantMessage.empty()
                .withStopReason(StopReason.ERROR);
        StreamFn errorFn = (model, context, options) -> StreamIterator.from(List.of(
                new StreamEvent.Start(AssistantMessage.empty()),
                new StreamEvent.TextStart(0, AssistantMessage.empty()),
                new StreamEvent.TextDelta(0, "partial text", errorPartial
                        .withContent(List.of(new ContentBlock.TextContent("partial text")))),
                new StreamEvent.StreamError(StopReason.ERROR,
                        new RuntimeException("test error"), errorPartial)
        ));

        var harness = createHarness(errorFn);
        harness.prompt("trigger error");

        var result = harness.lastAssistantMessage();
        assertThat(result).isNotNull();
        assertThat(result.stopReason()).isEqualTo(StopReason.ERROR);
    }

    // ── 终局错误消息的形状（3d 建、C 批次改口径）──────────────────
    // pi 把错误带在消息上（stopReason + errorMessage），循环层只是
    // `await response.result()`（agent-loop.ts:399-412）。
    //
    // ⚠️ C 批次（原 docs/55 §6.3-10）起，**落定归生产者**：这三条夹具因此改走
    // `StreamError.settle`（＝真实车道的出口），不再手搓一条裸 record。此前它们
    // 之所以能用手搓的裸 record 过关，是因为循环层有一个 `withErrorShape` 补丁
    // 替 provider 补形状 —— 那正是本包删掉的东西。夹具现在钉的是**新契约**：
    // 生产者落定 ⇒ 循环层原样投影。

    @Test
    void settledStreamErrorProjectsOntoTheMessage() {
        // 空快照（车道流到一半就断了）：settle 补 stopReason 与文本。
        var harness = createHarness((model, context, options) -> StreamIterator.from(List.of(
                new StreamEvent.Start(AssistantMessage.empty()),
                StreamEvent.StreamError.settle(StopReason.ERROR,
                        new RuntimeException("overloaded_error"), AssistantMessage.empty()))));
        harness.prompt("test");

        var result = harness.lastAssistantMessage();
        assertThat(result.stopReason()).isEqualTo(StopReason.ERROR);
        assertThat(result.errorMessage()).isEqualTo("overloaded_error");
    }

    @Test
    void settledStreamErrorKeepsTheAbortedReason() {
        var harness = createHarness((model, context, options) -> StreamIterator.from(List.of(
                new StreamEvent.Start(AssistantMessage.empty()),
                StreamEvent.StreamError.settle(StopReason.ABORTED,
                        new RuntimeException("cancelled"), AssistantMessage.empty()))));
        harness.prompt("test");

        assertThat(harness.lastAssistantMessage().stopReason()).isEqualTo(StopReason.ABORTED);
    }

    @Test
    void settledStreamErrorKeepsWhatStreamedBeforeTheFailure() {
        // F1：流到故障点为止的内容必须留在终局消息里（pi P4 实测）。
        var partial = AssistantMessage.empty()
                .withContent(List.of(new ContentBlock.TextContent("before the failure")));
        var harness = createHarness((model, context, options) -> StreamIterator.from(List.of(
                new StreamEvent.Start(AssistantMessage.empty()),
                StreamEvent.StreamError.settle(StopReason.ERROR,
                        new RuntimeException("boom"), partial))));
        harness.prompt("test");

        var result = harness.lastAssistantMessage();
        assertThat(result.stopReason()).isEqualTo(StopReason.ERROR);
        assertThat(result.errorMessage()).isEqualTo("boom");
        assertThat(result.content())
                .containsExactly(new ContentBlock.TextContent("before the failure"));
    }
}
