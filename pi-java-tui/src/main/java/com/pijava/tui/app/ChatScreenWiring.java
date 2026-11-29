package com.pijava.tui.app;

import com.pijava.coding.agent.core.AgentSession;
import com.pijava.coding.agent.core.KeybindingsManager;
import com.pijava.tui.component.KeybindingHints;
import com.pijava.tui.screen.ChatScreen;
import com.pijava.tui.util.ReasoningDropNotice;

/**
 * 构造期「组件/屏幕装配」：把 session 现读源与 chatScreen 回调装到静态缝上。
 *
 * <p>批 35：从 {@link PiTuiApp} 构造器抽出，顺序与原构造体逐句一致
 * （责任件注入 → 扩展快捷键解析 → markdown/可见性现读 → chatScreen 现读源）。</p>
 */
final class ChatScreenWiring {

    private ChatScreenWiring() {}

    static void install(PiTuiApp app, ChatScreen chatScreen, AgentSession session,
                        KeybindingsManager keys, SlashFlowRouter slashFlow,
                        ExtensionHostWiring extensionHostWiring) {
        // 批 16（T4d）：工具渲染器责任链随会话注入（MessageBubble 查表消费）。
        com.pijava.tui.component.ToolRenderers.install(session.toolRenderers());
        // 批 26（docs/37 T10）：custom 消息/条目渲染器解析缝随会话注入。
        com.pijava.tui.component.CustomRenderers.install(
            session::messageRendererFor, session::entryRendererFor);
        // 批 26（docs/37 T11）：markdown 变换链随会话注入（现读供应器）。
        com.pijava.tui.component.MarkdownTransformers.installSession(session);
        // 批 26（docs/37 T9）：扩展快捷键随会话解析（pi setupExtensionShortcuts 对位）。
        app.resolveExtensionShortcuts(session);
        // 批 25（docs/36 T7）：markdown.codeBlockIndent 现读缝（switchSession 后自然生效）。
        com.pijava.tui.component.MarkdownTheme.installCodeBlockIndent(
            () -> session.services().settings().compaction().getMarkdownCodeBlockIndent());
        // hideThinkingBlock 现读：设置页切换后当前转录也立即隐藏/恢复 thinking。
        com.pijava.tui.component.MessageBubbleVisibility.install(() ->
            Boolean.TRUE.equals(session.services().settings().accessors().getHideThinkingBlock()));
        // 批 34（K8）：工具输出展开态现读缝（Ctrl+O 翻转 ⇒ 下一帧重投影）。
        com.pijava.tui.component.MessageBubbleVisibility.installToolsExpanded(
            () -> app.toolOutputExpanded);
        // L7 W7（R14/S21）：内联图片渲染开关与宽度现读（terminal.showImages/imageWidthCells）。
        com.pijava.tui.component.MessageBubbleVisibility.installImages(
            () -> session.services().settings().uiPrefs().getShowImages(),
            () -> session.services().settings().uiPrefs().getImageWidthCells());
        // B38（pi interactive-mode.ts:3902）：压缩成功重建用的上下文条目现读源。
        chatScreen.setCompactionContextSupplier(session::contextEntries);
        // 批 12（docs/23）：settings 消费键 live-read 注入——先于补全目录装配
        //（switchSession 后新会话的设置面自然生效）。
        chatScreen.setOutputPadSource(
            () -> session.services().settings().uiPrefs().getOutputPad());
        chatScreen.setEditorPaddingSource(
            () -> session.services().settings().uiPrefs().getEditorPaddingX());
        chatScreen.setAutocompleteMaxVisibleSource(
            () -> session.services().settings().uiPrefs().getAutocompleteMaxVisible());
        chatScreen.setScrollbarModeSource(
            () -> session.services().settings().uiPrefs().getFullscreenScrollbar());
        // 批 13（docs/24 T10/T11）：showCacheMissNotices 门＋miss 价目目录源（ModelKey＝p/m）。
        chatScreen.setShowCacheMissNoticesSupplier(
            () -> session.services().settings().uiPrefs().getShowCacheMissNotices());
        chatScreen.setCacheMissTrackerModels(key -> {
            var slash = key.indexOf('/');
            return slash < 0 ? java.util.Optional.empty()
                : session.modelCatalog().find(com.pijava.ai.model.ModelId.of(
                    key.substring(0, slash), key.substring(slash + 1)));
        });
        // L5 W7：reasoning-drop 同类抑制的上一响应源（pi branch 反向扫描）。
        chatScreen.setPreviousAssistantSupplier(() -> ReasoningDropNotice
            .previousAssistant(session.accumulatedEntries()));
        chatScreen.setSlashCommands(slashFlow.loadSlashItems());
        chatScreen.setCompletionBasePath(java.nio.file.Path.of(session.cwd())); // K25：@文件补全根目录
        chatScreen.setInterruptHint(KeybindingHints.keyText(keys.strokeFor(KeybindingsManager.INTERRUPT)));
        // docs/21（§3.7）：排队区 hint 行键名随绑定表取（pi getAppKeyDisplay 对位）。
        chatScreen.setDequeueHint(
            KeybindingHints.displayText(keys.strokeFor(KeybindingsManager.DEQUEUE)));
        // 批 15（T2d）：message_end 的 /bug 建议钩（pi :3586 挂点对位）。
        chatScreen.setBugReportHook(extensionHostWiring::maybeSuggestBugReport);
        chatScreen.onSubmit(slashFlow::submitPrompt);
    }
}
