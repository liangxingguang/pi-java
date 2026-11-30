package com.pijava.tui.screen;

import com.pijava.agent.entry.Entry;
import com.pijava.tui.component.ChatMessage;
import com.pijava.tui.component.ChatPanel;
import com.pijava.tui.component.MetaKind;

/**
 * 批 29（E2 结构债拆分，ChatScreen 簇①通知面纯移动——行为零变化）：cache
 * 暖用量行／cache miss 通知的收口——门控（{@code showCacheMissNotices} 晚绑定
 * 现读）＋渲染＋增量去重态（暖条目 id 集、miss 跟踪器、即时臂已通知消息）。
 * {@code outputPad} 现读源由 ChatScreen 以供应器注入（现读其字段，同原
 * this.outputPad 直读语义）。
 */
final class CacheNoticeRenderer {

    private final ChatPanel chatPanel;
    private final java.util.function.IntSupplier outputPad;
    // 批 13（docs/24 T10/T11）：通知门（pi interactive-mode.ts:4111/:4185 逐字——
    // 晚绑定现读，pi 每次渲染现查同）。B305（88c6e00f7）：拆为 notices 四键。
    private java.util.function.BooleanSupplier showCacheMisses = () -> false;
    private java.util.function.BooleanSupplier showCacheWarming = () -> false;
    private java.util.function.BooleanSupplier showCompactionCosts = () -> false;
    private java.util.function.BooleanSupplier showReasoningDrops = () -> false;
    private final java.util.Set<String> liveUsageNoticeIds = new java.util.HashSet<>();
    // 批 13（T11）：miss 检测的增量跟踪器（裁决⑤）＋即时臂已通知的消息（onEntry
    // 同实例去重——pi 无此问题：pi 重建式渲染；java 是增量追加）。
    private com.pijava.tui.util.CacheMissTracker cacheMissTracker =
        com.pijava.tui.util.CacheMissTracker.noModels();
    private com.pijava.ai.message.Message.AssistantMessage lastMissNotifiedMessage;
    // L5 W2（pi cacheWarmingNotice，interactive-mode.ts:566/4351-4363）：背靠背暖行
    // 合并成一条——组件引用＋累计成本＋note。
    private ChatMessage cacheWarmingComponent;
    private double cacheWarmingCost;
    private String cacheWarmingNote;
    // L5 W7：上一响应（分支最后一条 assistant）——reasoning-drop 同类抑制用。
    private java.util.function.Supplier<java.util.Optional<
            com.pijava.ai.message.Message.AssistantMessage>> previousAssistant =
        java.util.Optional::empty;

    CacheNoticeRenderer(ChatPanel chatPanel, java.util.function.IntSupplier outputPad) {
        this.chatPanel = chatPanel;
        this.outputPad = outputPad;
    }

    /** 兼容旧调用面：一个门同时控制四类通知。 */
    void setShowCacheMissNoticesSupplier(java.util.function.BooleanSupplier supplier) {
        var gate = supplier == null ? (java.util.function.BooleanSupplier) () -> false : supplier;
        showCacheMisses = gate;
        showCacheWarming = gate;
        showCompactionCosts = gate;
        showReasoningDrops = gate;
    }

    /** B305：四键通知门现读源（settings.notices）。 */
    void setNoticesSupplier(
            java.util.function.Supplier<com.pijava.coding.agent.core.Settings.Notices> supplier) {
        if (supplier == null) {
            setShowCacheMissNoticesSupplier(null);
            return;
        }
        showCacheMisses = () -> supplier.get().value("cacheMisses");
        showCacheWarming = () -> supplier.get().value("cacheWarming");
        showCompactionCosts = () -> supplier.get().value("compactionCosts");
        showReasoningDrops = () -> supplier.get().value("reasoningDrops");
    }

    /** 批 13（T11）：miss 检测的目录查询源（provider+"/"+model ⇒ {@code catalog.find}）。 */
    void setCacheMissTrackerModels(
            java.util.function.Function<String, java.util.Optional<com.pijava.ai.catalog.ModelInfo>> models) {
        cacheMissTracker = new com.pijava.tui.util.CacheMissTracker(
            models == null ? key -> java.util.Optional.empty() : models);
    }

    /**
     * 批 13（T10，pi interactive-mode.ts:4110-4115 对位）：暖用量行的唯一收口——
     * 门控（{@code showCacheMissNotices} 晚绑定现读）＋渲染（from 是纯投影，
     * 门在调用点，批 12 T6 的 pad 参数同构）。非 cache_warm kind 由 from 滤掉。
     */
    void appendUsageNotice(Entry.Usage usage) {
        if (!showCacheWarming.getAsBoolean() || usage.usage() == null) {
            return;
        }
        // pi 只在 cache_warm kind 上调用本收口（interactive-mode.ts:3401/:3640/:4240）。
        if (!"cache_warm".equals(usage.kind())) {
            return;
        }
        // L5 W2：上一条暖行仍是末项且 note 相同 ⇒ 原地更新并累加成本。
        if (cacheWarmingComponent != null && chatPanel.last() == cacheWarmingComponent
                && java.util.Objects.equals(cacheWarmingNote, usage.note())) {
            cacheWarmingCost += usage.usage().cost().total();
            cacheWarmingComponent = ChatMessage.cacheWarmNoticeLine(
                cacheWarmingCost, cacheWarmingNote, outputPad.getAsInt());
            chatPanel.replaceLast(cacheWarmingComponent);
            return;
        }
        cacheWarmingCost = usage.usage().cost().total();
        cacheWarmingNote = usage.note();
        cacheWarmingComponent = ChatMessage.from(usage, outputPad.getAsInt());
        chatPanel.append(cacheWarmingComponent);
    }

    /**
     * B38（pi {@code addCompactionCostNotice}，interactive-mode.ts:4371-4382）：
     * 压缩摘要生成调用的账单行。门同 cache 通知（{@code showCacheMissNotices}），
     * 文案逐字「Compaction: N tokens billed (~$x.xx)」。
     */
    void appendCompactionCostNotice(com.pijava.ai.Usage usage) {
        if (!showCompactionCosts.getAsBoolean() || usage == null) {
            return;
        }
        double tokens = usage.input() + usage.output() + usage.cacheRead() + usage.cacheWrite();
        var cost = usage.cost().total() >= 0.01
            ? " (~$" + String.format(java.util.Locale.ROOT, "%.2f", usage.cost().total()) + ")"
            : "";
        chatPanel.append(new ChatMessage.System(
            "Compaction: "
                + com.pijava.coding.agent.core.CacheWarmingFormatting.formatTokens((long) tokens)
                + " tokens billed" + cost,
            MetaKind.GENERIC));
    }

    /**
     * 批 13（T11，pi interactive-mode.ts:4193-4206 逐字）：miss 通知行——
     * 门：{@code missedTokens<20_000 且 missedCost<0.1 ⇒ 不显示}；label 三态
     * （模型切换／idle 超 TTL／普通）。（pi 用 warning 主题色＋前置 Spacer；java
     * System 气泡无主题/Spacer 面——与既有 System 通知同格，风格差随 R 域既有口径。）
     */
    void appendCacheMissNotice(com.pijava.coding.agent.core.CacheStats.CacheMiss miss) {
        if (miss.missedTokens() < 20_000 && miss.missedCost() < 0.1) {
            return;
        }
        var cost = miss.missedCost() >= 0.01
            ? " (~$" + String.format(java.util.Locale.ROOT, "%.2f", miss.missedCost()) + ")"
            : "";
        var reBilled = com.pijava.coding.agent.core.CacheWarmingFormatting.formatTokens(
            miss.missedTokens()) + " tokens re-billed" + cost;
        String label = "Cache miss";
        if (miss.modelChanged()) {
            label = "Cache miss after model switch";
        } else if (miss.idleMs() >= com.pijava.coding.agent.core.CacheStats.CACHE_TTL_MS) {
            label = "Cache miss after " + Math.round(miss.idleMs() / 60_000.0) + "m idle";
        }
        chatPanel.append(new ChatMessage.System(label + ": " + reBilled, MetaKind.GENERIC));
    }

    /** L5 W7：上一响应现读源（pi {@code sessionManager.getBranch()} 反向扫描对位）。 */
    void setPreviousAssistantSupplier(
            java.util.function.Supplier<java.util.Optional<
                    com.pijava.ai.message.Message.AssistantMessage>> supplier) {
        previousAssistant = supplier == null ? java.util.Optional::empty : supplier;
    }

    /**
     * L5 W7（pi {@code maybeShowThinkingDropNotice}，interactive-mode.ts:4384-4410）：
     * provider 已报 withheld reasoning ⇒ 转录提示；同一 provider/类型且计数不增 ⇒ 不显示。
     */
    void appendReasoningDropNotice(com.pijava.ai.message.Message.AssistantMessage message) {
        if (!showReasoningDrops.getAsBoolean()) {
            return;
        }
        var dropped = com.pijava.tui.util.ReasoningDropNotice.find(message);
        if (dropped.isEmpty()) {
            return;
        }
        var previous = previousAssistant.get()
            .flatMap(com.pijava.tui.util.ReasoningDropNotice::find);
        if (com.pijava.tui.util.ReasoningDropNotice.isRepeat(dropped.get(), previous)) {
            return;
        }
        chatPanel.append(new ChatMessage.System(
            com.pijava.tui.util.ReasoningDropNotice.text(dropped.get()), MetaKind.GENERIC));
    }

    /** miss 跟踪器逐条 feed（onEntry／rebuildTranscript 同序先 feed 再渲染）。 */
    java.util.Optional<com.pijava.coding.agent.core.CacheStats.CacheMiss> feed(Entry entry) {
        return cacheMissTracker.feed(entry);
    }

    /** 即时臂已上屏的暖条目 id 查重（onEntry 的 usage 臂）。 */
    boolean liveNoticeKnown(String id) {
        return liveUsageNoticeIds.contains(id);
    }

    /** 即时臂暖条目 id 登记（SessionEventRouter 的 EntryAppended 臂——onEntry 投递时跳过）。 */
    void markLiveNotice(String id) {
        liveUsageNoticeIds.add(id);
    }

    /** message_end 即时臂的 miss 检测（SessionEventRouter 的 MessageEnd 臂）。 */
    java.util.Optional<com.pijava.coding.agent.core.CacheStats.CacheMiss> detectOnMessageEnd(
            com.pijava.ai.message.Message.AssistantMessage message) {
        return cacheMissTracker.detectOnMessageEnd(message);
    }

    /** miss 通知门现读（条目流臂／重建臂／即时臂共用）。 */
    boolean noticesEnabled() {
        return showCacheMisses.getAsBoolean();
    }

    /** 即时臂已通知的同实例判定（条目流臂／重建臂的 {@code am != lastMissNotifiedMessage}）。 */
    boolean isLastMissNotified(com.pijava.ai.message.Message.AssistantMessage message) {
        return message == lastMissNotifiedMessage;
    }

    /** 即时臂通知落位（message_end 臂的 {@code lastMissNotifiedMessage = am}——onEntry 同实例去重）。 */
    void markLastMissNotified(com.pijava.ai.message.Message.AssistantMessage message) {
        lastMissNotifiedMessage = message;
    }

    /** 批 13（T10/T11）：重建即新一轮增量流——去重集与 miss 跟踪器归零。 */
    void reset() {
        liveUsageNoticeIds.clear();
        cacheMissTracker.reset();
    }
}
