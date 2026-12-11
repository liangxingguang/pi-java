package com.pijava.agent.harness;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

import com.pijava.agent.harness.PiLoop.Config;
import com.pijava.agent.harness.PiLoop.Event;
import com.pijava.agent.harness.PiLoop.NextTurnContext;
import com.pijava.agent.harness.PiLoop.NextTurnUpdate;
import com.pijava.agent.harness.PiLoop.Sink;
import com.pijava.ai.message.AssistantMessage;
import com.pijava.ai.message.Message;
import com.pijava.ai.message.StopReason;
import com.pijava.ai.stream.StreamEvent;
import com.pijava.ai.thinking.ModelThinkingLevel;
import com.pijava.ai.thinking.ThinkingLevel;

/**
 * {@link PiLoop} 的内部实现：双循环、助手流翻译、以及驱动它们的小工具。
 *
 * <p>从 {@code PiLoop} 拆出，使两者都在 500 行以内（{@code CLAUDE.md} 编码规范）。
 * 公开 API 仍是 {@code PiLoop} —— 本类包内可见，不对外暴露。</p>
 *
 * <p>逐段对齐 pi {@code packages/agent/src/agent-loop.ts} @ {@code ea448f454}：
 * {@link #runLoop} 对应 {@code :163-320}，{@link #streamAssistantResponse} 对应
 * {@code :283-375}。</p>
 */
final class PiLoopRunner {

    private PiLoopRunner() {}

    // ═══════════════════════════════════════════════════════════════
    // 主循环：pi runLoop（agent-loop.ts:165-279）
    // ═══════════════════════════════════════════════════════════════

    /**
     * pi 的双循环。
     *
     * <p>外层 `while (true)`：follow-up 队列决定是否再来一轮。
     * 内层 `while (hasMoreToolCalls || pendingMessages.length > 0)`：处理 steer 与工具调用。</p>
     *
     * @param newMessages 外层首轮不重复发 {@code turn_start}（调用方已发过一次）
     */
    static void runLoop(Context initialContext, List<Message> newMessages,
                        Config initialConfig, Sink emit) {
        var context = initialContext;
        var messages = context.messages();
        var config = initialConfig;
        // pi: 已完成的上一轮（agent-loop.ts:164）。非空即「下一轮的开头」。
        // 它同时承担「首轮不发 turn_start」的判据 —— 调用方在进入本方法前已发过一次。
        NextTurnContext lastCompletedTurn = null;
        // pi: explicitContinuation（agent-loop.ts:174）——finishTurn 判 CONTINUE 且
        // 没有任何自然请求（工具结果/steering/follow-up）把它满足掉时，白送一轮
        // context-only 请求来兑现这个裁决。
        boolean explicitContinuation = false;
        // pi: 起始即检查 steer（用户可能在等待期间已经输入）
        var pending = poll(config.steeringMessages());

        while (true) {
            boolean hasMoreToolCalls = true;

            while (hasMoreToolCalls || !pending.isEmpty()) {
                // pi: preparedMessages 在**内层每轮**重新起手（agent-loop.ts:179），
                // 只有走了 prepareNextTurn 那一支才会被填上。
                var prepared = List.<Message>of();
                if (lastCompletedTurn != null) {
                    // pi: prepareNextTurn 在**下一轮的开头**调用一次（agent-loop.ts:186），
                    // 此时 finishTurn 未判 END —— 它与 finishTurn 之间隔着一次 turn_end。
                    if (config.prepareNextTurn() != null) {
                        var update = config.prepareNextTurn().apply(lastCompletedTurn);
                        if (update != null) {
                            // pi: currentContext = nextTurnSnapshot.context ?? currentContext
                            if (update.context() != null) {
                                context = copyOf(update.context());
                            }
                            prepared = update.preparedMessages();
                            config = withModelAndThinking(config, update);
                        }
                    }
                    // pi: 准备可能很慢（例如压缩）。拾取期间排队的 steer。
                    // 只在上一轮末尾那次轮询没拿到东西时才再轮询 —— 否则 one-at-a-time
                    // 模式会在一轮里塞两条（agent-loop.ts:184-189）。
                    if (pending.isEmpty()) {
                        pending = poll(config.steeringMessages());
                    }
                    emit.emit(new Event.TurnStart());
                }
                messages = context.messages();

                // pi: prepareNextTurn 交回的分段差分消息与排队消息合并后，**无条件**过一遍
                // declareToolChanges（agent-loop.ts:208-215）—— 不是「有 pending 才注入」：
                // 工具集变了但没有 pending 消息时，恰恰要靠这一支新建一条声明消息。
                var toProcess = ToolChangeDeclaration.declare(context, concat(prepared, pending));
                for (var message : toProcess) {
                    emit.emit(new Event.MessageStart(message));
                    emit.emit(new Event.MessageEnd(message));
                    messages.add(message);
                    newMessages.add(message);
                }
                pending.clear();

                // pi: prepareRequest（agent-loop.ts:219-239）——每次 provider 请求前都调
                // （含第一轮），此时 pending 已 append 进 context（:95-101）。可整体替换
                // context 或改写 model/thinking；写回 config ⇒ 对本 run 后续请求生效
                // （pi 的 config 是 run 局部）。
                if (config.prepareRequest() != null) {
                    var requestUpdate = config.prepareRequest().apply(
                        new PiLoop.PrepareRequestContext(context, config.model(), config.thinking()));
                    if (requestUpdate != null) {
                        if (requestUpdate.context() != null) {
                            // pi: currentContext = u.context ?? currentContext
                            context = copyOf(requestUpdate.context());
                        }
                        // pi: config = {...config, model, reasoning}
                        config = withRequestUpdate(config, requestUpdate);
                        messages = context.messages();   // context 可能已换，重指活列表
                    }
                }

                var message = streamAssistantResponse(context, config, emit);
                newMessages.add(message);

                // pi: error / aborted 直接收口（agent-loop.ts:245-257）——finishTurn
                // **照调**（裁决忽略，错误/中止仍是硬出口），随后 turn_end/agent_end。
                if (message.stopReason() == StopReason.ERROR
                        || message.stopReason() == StopReason.ABORTED) {
                    lastCompletedTurn = new NextTurnContext(message, List.of(), context,
                        List.copyOf(newMessages));
                    if (config.finishTurn() != null) {
                        config.finishTurn().apply(lastCompletedTurn);
                    }
                    emit.emit(new Event.TurnEnd(message, List.of()));
                    emit.emit(new Event.AgentEnd(List.copyOf(newMessages)));
                    return;
                }

                var toolCalls = PiLoopTools.callsOf(message);
                var toolResults = new ArrayList<Message.ToolResultMessage>();
                hasMoreToolCalls = false;
                if (!toolCalls.isEmpty()) {
                    // pi: length 截断 ⇒ 全部失败，不执行（:206-208 分派，:379-404 实现）
                    var batch = PiLoopTools.run(toolCalls, context, config, emit,
                        message.stopReason() == StopReason.LENGTH);
                    toolResults.addAll(batch.messages());
                    hasMoreToolCalls = !batch.terminate();
                    for (var result : toolResults) {
                        messages.add(result);
                        newMessages.add(result);
                    }
                }

                // pi: lastCompletedTurn 带的是**当时**的 context（agent-loop.ts:280-285）
                lastCompletedTurn = new NextTurnContext(message, List.copyOf(toolResults), context,
                    List.copyOf(newMessages));

                // pi: finishTurn 在 emit turn_end **之前**调用（agent-loop.ts:286-287）——
                // 钩子在 turn_end 的载荷定型前就能看到本轮完整形状。
                var decision = config.finishTurn() == null
                    ? null : config.finishTurn().apply(lastCompletedTurn);
                emit.emit(new Event.TurnEnd(message, List.copyOf(toolResults)));

                // pi: END ⇒ 直接收口，**不再查任何队列**（agent-loop.ts:289-292）。
                if (decision == PiLoop.TurnDecision.END) {
                    emit.emit(new Event.AgentEnd(List.copyOf(newMessages)));
                    return;
                }

                // pi :294-298：CONTINUE 记 explicitContinuation；工具结果待处理或
                // steering 已排到 ⇒ 这个继续裁决已被满足，清零。
                explicitContinuation = decision == PiLoop.TurnDecision.CONTINUE;
                pending = poll(config.steeringMessages());
                if (hasMoreToolCalls || !pending.isEmpty()) {
                    explicitContinuation = false;
                }
            }

            // pi: 内层结束 ⇒ 检查 follow-up，有则并入 pending 继续外层（:302-307）——
            // 这条自然请求同样满足 continue 裁决，先清零。
            var followUp = config.followUpMessages() == null
                ? List.<Message>of() : config.followUpMessages().get();
            if (!followUp.isEmpty()) {
                explicitContinuation = false;
                pending = new ArrayList<>(followUp);
                continue;
            }

            // pi :310-314：没有任何自然请求被选中 ⇒ 白送一轮 context-only 请求来兑现
            // CONTINUE 裁决（外层顶部 hasMoreToolCalls=true 重置使内层必进，走完整的
            // prepareNextTurn＋turn_start＋一次 provider 请求）。
            if (explicitContinuation) {
                explicitContinuation = false;
                continue;
            }
            break;
        }

        emit.emit(new Event.AgentEnd(List.copyOf(newMessages)));
    }

    /**
     * 复制替换进来的上下文，使 {@code messages} 变成**可变**列表。
     *
     * <p>pi 的 {@code context.messages} 是数组，天然可变；pi 的压缩也正是交回
     * {@code this.agent.state.messages.slice()}（一个新数组，{@code agent-session.ts:563}）。
     * Java 侧没有这个语言保证 —— 钩子很容易返回一个 {@code List.of(...)}，
     * 而循环随后要往里追加助手消息与工具结果。这里统一复制，让契约与 pi 的**实际行为**
     * 一致（替换后循环写的是自己那份，不回头改调用方的列表，也与 {@code .slice()} 相同）。</p>
     */
    private static Context copyOf(Context context) {
        return new Context(context.systemPrompt(), new ArrayList<>(context.messages()),
            context.tools());
    }

    /** pi: {@code config = {...config, model, reasoning}} —— 只有这两个字段可被改写。 */
    private static Config withModelAndThinking(Config config, NextTurnUpdate update) {
        return new Config(
            update.model() != null ? update.model() : config.model(),
            update.thinking() != null ? update.thinking() : config.thinking(),
            config.thinkingLevelMap(),
            config.toolExecution(), config.toolRunner(),
            config.streamFn(), config.signal(), config.steeringMessages(),
            config.followUpMessages(), config.transformContext(),
            config.prepareRequest(), config.prepareNextTurn(), config.finishTurn(),
            config.streamListener(), config.thinkingBudgets(), config.identity());
    }

    /**
     * pi: {@code config = {...config, model, reasoning}} 的 prepareRequest 路
     * （{@code agent-loop.ts:228-239}）—— 同样是只改写这两个字段（context 的替换
     * 走 {@code currentContext}，不进 config）。{@link ModelThinkingLevel.Off}
     * 就是 pi 的 {@code "off"} ⇒ {@code reasoning: undefined}（{@code reasoningOf} 消化）。
     */
    private static Config withRequestUpdate(Config config, PiLoop.RequestUpdate update) {
        return new Config(
            update.model() != null ? update.model() : config.model(),
            update.thinking() != null ? update.thinking() : config.thinking(),
            config.thinkingLevelMap(),
            config.toolExecution(), config.toolRunner(),
            config.streamFn(), config.signal(), config.steeringMessages(),
            config.followUpMessages(), config.transformContext(),
            config.prepareRequest(), config.prepareNextTurn(), config.finishTurn(),
            config.streamListener(), config.thinkingBudgets(), config.identity());
    }

    private static ArrayList<Message> poll(Supplier<List<Message>> source) {
        return source == null ? new ArrayList<>() : new ArrayList<>(source.get());
    }

    /**
     * pi 的 {@code [...preparedMessages, ...pendingMessages]}（{@code agent-loop.ts:209}）。
     *
     * <p>顺序不能反：「最后一条系统消息」是 {@code declareToolChanges} 的合并锚点，
     * 而 pending 里的消息晚于 prepared。</p>
     */
    private static List<Message> concat(List<Message> prepared, List<Message> pending) {
        if (prepared.isEmpty()) {
            return pending;
        }
        var both = new ArrayList<Message>(prepared.size() + pending.size());
        both.addAll(prepared);
        both.addAll(pending);
        return both;
    }

    // ═══════════════════════════════════════════════════════════════
    // 助手流：pi streamAssistantResponse（agent-loop.ts:283-375）
    // ═══════════════════════════════════════════════════════════════

    /**
     * 发一次 provider 请求并把流式事件翻译成消息生命周期事件。
     *
     * <p>与 pi 的三条关键规则一致：① {@code message_start} 由流的 {@code start} 事件触发；
     * ② 流中每帧用 partial 覆盖上下文的最后一条；③ 若 provider 从未发 {@code start}，
     * 则在 {@code message_end} 之前补发一次 {@code message_start}。</p>
     */
    private static Message.AssistantMessage streamAssistantResponse(
            Context context, Config config, Sink emit) {

        var messages = context.messages();
        var llmMessages = config.transformContext() != null
            ? config.transformContext().apply(List.copyOf(messages)) : List.copyOf(messages);

        // pi: llmContext = {systemPrompt: context.systemPrompt, messages: llmMessages,
        //                   tools: context.tools}（agent-loop.ts:290-301）。
        // transformContext 只改消息（pi 的 transformContext 签名也不含 systemPrompt），
        // 系统提示与工具原样透传。
        var llmContext = new Context(context.systemPrompt(), llmMessages, context.tools());
        // docs/14 B266（pi agent-loop.ts:411-417 对位）：agent 默认身份逐字段
        // 合并 HarnessConfig.identity，再随请求选项交给 StreamFn。
        var identity = com.pijava.ai.identity.ClientIdentity.merge(
            AgentIdentity.DEFAULT, config.identity());
        var options = new StreamOptions(
            java.util.OptionalInt.empty(), java.util.OptionalDouble.empty(),
            reasoningOf(config), java.util.Optional.empty(), java.util.Optional.empty(),
            config.thinkingBudgets(), identity);

        var signal = config.signal();
        // 进入本次拉取时信号是否**已经**中止。它区分两件事：
        //   · 已中止时进场 ⇒ 归工具阶段管（pi 的 prepareToolCall 逐调用回 immediate 错误，
        //     agent-loop.ts:655-661）；provider 若照样吐帧，那些帧就该被消费，
        //     否则工具阶段的「每个调用都补一个 end」根本没有调用可补。
        //   · 拉取**途中**才中止 ⇒ 循环层自己兜底，不再消费后续事件（原 docs/23 §4.4 的 A8）。
        // pi 把 signal 交给 streamFunction、由 provider 自己收尾（:307-311）；pi-java 的
        // StreamIterator 是同步拉取，不能假定 provider 照做，所以补上第二条。
        boolean abortedAtEntry = signal != null && signal.isAborted();
        var iter = config.streamFn().stream(config.model(), llmContext, options);
        Message.AssistantMessage finalMessage = null;
        boolean addedPartial = false;
        boolean consumed = false;
        boolean cutShort = false;
        try {
            while (iter.hasNext()) {
                if (signal != null && !abortedAtEntry && consumed && signal.isAborted()) {
                    cutShort = true;
                    break;
                }
                var event = iter.next();
                consumed = true;
                if (config.streamListener() != null) {
                    config.streamListener().accept(event);
                }
                if (event instanceof StreamEvent.Start(AssistantMessage partial)) {
                    addedPartial = true;
                    finalMessage = fromPartial(partial);
                    messages.add(finalMessage);
                    emit.emit(new Event.MessageStart(finalMessage));
                } else if (isUpdateEvent(event)) {
                    if (finalMessage != null) {
                        finalMessage = fromPartial(event.partial());
                        messages.set(messages.size() - 1, finalMessage);
                        emit.emit(new Event.MessageUpdate(finalMessage, event));
                    }
                } else if (event instanceof StreamEvent.StreamDone done) {
                    finalMessage = fromPartial(done.partial());
                    break;
                } else if (event instanceof StreamEvent.StreamError err) {
                    // C 批次（原 docs/55 §6.3-10）：**拿到什么就是什么** —— pi 没有
                    // 「替 provider 补形状」这一步（agent-loop.ts:399-412 只是
                    // `await response.result()`）。生产者已在车道侧落定
                    // （StreamPartialBuilder.emitError / StreamError.settle），
                    // 这里再从 Throwable 反推文本只会造出第二个真值来源。
                    // 本处原有一个 withErrorShape 补丁，随本包删除：它曾是 3d 重试环 A
                    // 白名单分类器（要求非空 errorMessage）的活命条件，而那条不变量
                    // 现在由生产者保证 —— 比补丁强。
                    finalMessage = fromPartial(err.partial());
                    break;
                }
            }
        } finally {
            iter.close();
        }

        if (finalMessage == null) {
            if (signal == null || !signal.isAborted()) {
                // provider 什么都没发 ⇒ 真错误。
                throw new IllegalStateException("stream produced no terminal message");
            }
            // 信号在**第一帧之前**就响了（调用方 abort 后才进这一轮）：没有事件可消费，
            // 这一轮仍必须有终局消息，否则调用方拿到 null。补一个空的 aborted 助手消息
            // —— pi 侧等价物是 provider 自己以 aborted 收尾的那条消息（faux.ts:321-328：
            // provider/model 来自请求、errorMessage="Request was aborted"、timestamp=now；
            // api 在循环层不可见 —— pi-java 的 ModelId 没有协议维度，故留 null，键省略）。
            finalMessage = new Message.AssistantMessage(List.of(), StopReason.ABORTED, null,
                null, config.model().provider(), config.model().modelName(),
                null, java.time.Instant.now(), "Request was aborted", null);
        }
        finalMessage = markAborted(finalMessage, signal, cutShort);
        // 批 5（pi agent-loop.ts:409）：终局结果盖<b>请求侧</b> pi 级别，
        // `config.reasoning ?? "off"`——含 "off"，error/aborted/合成消息同盖；
        // 流中 partial 不盖（与 pi message_update 不可观察一致）。
        finalMessage = finalMessage.withThinkingLevel(
            config.thinking() == null ? "off" : config.thinking().label());
        // B312 L2（docs/34 §4.2）：message_end 替换必须在写工作副本与发事件**之前**发生，
        // 返回值才是本轮定案消息 —— 后续 callsOf / TurnEnd / NextTurnContext 都读它。
        var finalized = emit.finalizeAssistantMessage(finalMessage);
        if (finalized instanceof Message.AssistantMessage assistant) {
            finalMessage = assistant;
        }
        if (addedPartial) {
            messages.set(messages.size() - 1, finalMessage);
        } else {
            messages.add(finalMessage);
            emit.emit(new Event.MessageStart(finalMessage));
        }
        emit.emit(new Event.MessageEnd(finalMessage));
        return finalMessage;
    }

    /**
     * 被中断的一轮必须以 {@code aborted} 收尾，而不是徒留一个「没有终局判定」的
     * {@code stopReason}（那样 {@code determineOutcome} 会落到 {@code completed}）。
     * 这条「落定停因」不变量服务重试判定 / 读尾 / 估算 —— <b>不再</b>服务投影剔除：
     * #58 起投影恒透传（现行 pi 主流本就把 error/aborted 消息内容发给 provider，
     * 原 docs 里 A8 的「残缺响应投影」担忧按现行 pi 行为消解）。
     *
     * <p><b>只在流真的被切断时改写</b>（{@code cutShort}，或 provider 连终局事件都没发）。
     * provider 报出了终局判定就必须采信它 —— 否则一个「进场前就已中止、但 provider 照样
     * 吐完 tool_use」的轮次会被改写成 {@code aborted}，循环随即返回，pi 的
     * {@code prepareToolCall} 那条「每个调用补一个 immediate error end」的路径就永远
     * 走不到了（{@code agent-loop.ts:655-661}）。</p>
     *
     * <p>⚠️ <b>⑩（B26）后这里的判据是字面量 {@code "pending"}，不再是 {@code null}</b>：
     * {@code finalMessage} 由每个 update 事件的 partial 重建（{@code :237}），而
     * {@code StreamPartialBuilder} 的初值已改成 pi 的 {@code "pending"} ⇒ 「没观测到终局」
     * 从 {@code null} 变成了 {@code "pending"}。若仍按 {@code != null} 判，这一支会把
     * {@code "pending"} 当成「provider 已给终局判定」原样放行 —— 中断轮的
     * {@code determineOutcome} 就会被记成 {@code completed}。pi 侧没有这条检查，
     * 因为 pi 的 provider 自己把终局 reason 写进同一个累加器对象；这里是把 pi 那条
     * 隐式不变量（落定的消息不是 {@code "pending"}）在宿主侧显式写出来。</p>
     */
    private static Message.AssistantMessage markAborted(
            Message.AssistantMessage message, com.pijava.ai.AbortSignal signal, boolean cutShort) {
        if (signal == null || !signal.isAborted()) {
            return message;
        }
        if (message.stopReason() == StopReason.ERROR
                || message.stopReason() == StopReason.ABORTED) {
            return message;
        }
        // ⑩：判据是「还没观测到终局判定」（＝占位值 PENDING，见 StopReason.isSettled）。
        // null 是同一状态的旧形状（非流式构造的消息、旧转录），一并按「没观测到」办。
        boolean noTerminalYet = !StreamEvent.isSettled(message.stopReason());
        if (!cutShort && !noTerminalYet) {
            return message;
        }
        return message.withStopReason(StopReason.ABORTED);
    }

    /** pi: 除 start/done/error 之外的流事件都是 update。 */
    private static boolean isUpdateEvent(StreamEvent event) {
        return event instanceof StreamEvent.TextStart
            || event instanceof StreamEvent.TextDelta
            || event instanceof StreamEvent.TextEnd
            || event instanceof StreamEvent.ThinkingStart
            || event instanceof StreamEvent.ThinkingDelta
            || event instanceof StreamEvent.ThinkingEnd
            || event instanceof StreamEvent.ToolCallStart
            || event instanceof StreamEvent.ToolCallDelta
            || event instanceof StreamEvent.ToolCallEnd;
    }

    /**
     * 流式 partial 类型 → 消息类型（pi-java 把两者拆成了两个类）。
     *
     * <p>3a：投影必须全字段 —— pi 的 partial 与终局是同一形状（
     * {@code assistant-message-frame.ts:77-92}），api/provider/model/usage/
     * timestamp/errorMessage 都在 provider 构造点写死、由这里带进终局消息，
     * compaction 估算与溢出守卫（3b/3c）才读得到。此前只搬 content/stopReason，
     * 是一个静默丢点。</p>
     */
    private static Message.AssistantMessage fromPartial(AssistantMessage partial) {
        return Message.AssistantMessage.fromPartial(partial);
    }

    /**
     * {@link ModelThinkingLevel} ⇒ pi 的 {@code SimpleStreamOptions.reasoning}。
     *
     * <p>pi {@code agent.ts:465}：{@code reasoning: thinkingLevel === "off" ? undefined : thinkingLevel}
     * —— <b>{@code "off"} 在请求侧就是「不传」</b>（请求构建再按 {@code thinkingEnabled} 分流，
     * {@code anthropic-messages.ts:1161-1180}）。</p>
     *
     * <p>⚠️ <b>包H5 的改动</b>：此前这里调 {@code thinkingLevelMap().forLevel(...)} 把级别
     * <b>翻译成配置</b>再投下去。那是<b>错层</b> —— 翻译要读 {@code model.compat} 与
     * {@code model.thinkingLevelMap}，而引擎层只有 {@code ModelId}。现在原样投级别，
     * 翻译归车道（{@code anthropic-messages.ts:858-904}）。</p>
     */
    private static Optional<ThinkingLevel> reasoningOf(Config config) {
        return switch (config.thinking()) {
            case ModelThinkingLevel.Off o -> Optional.empty();
            case ModelThinkingLevel.Enabled e -> Optional.of(e.level());
        };
    }
}
