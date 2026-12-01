package com.pijava.tui.app;

import java.util.function.Consumer;
import java.util.function.Supplier;

import com.pijava.tui.screen.ChatScreen;

import dev.tamboui.toolkit.app.ToolkitRunner;

/**
 * B297（K12；pi {@code handleCtrlZ} interactive-mode.ts:4677-4712 对位）：
 * 非 Windows 下 {@code Ctrl+Z} ⇒ 交还终端 → 停整个进程组 → {@code SIGCONT}
 * 后取回终端并恢复渲染；同时按 pi 语义临时忽略 {@code SIGINT} 并保活。
 */
final class SuspendController {

    static final String WINDOWS_MESSAGE =
        "Suspend to background is not supported on Windows";

    private final SignalGateway gateway;
    private final TerminalSuspendSupport terminal;
    private final Consumer<String> status;
    private final Runnable onResume;
    private final SuspendKeepAlive keepAlive = new SuspendKeepAlive();
    private boolean suspended;

    SuspendController(SignalGateway gateway, TerminalSuspendSupport terminal,
                      Consumer<String> status) {
        this(gateway, terminal, status, null);
    }

    SuspendController(SignalGateway gateway, TerminalSuspendSupport terminal,
                      Consumer<String> status, Runnable onResume) {
        this.gateway = gateway;
        this.terminal = terminal;
        this.status = status;
        this.onResume = onResume == null ? () -> { } : onResume;
    }

    /** 生产装配：FFM 信号 + TamboUI 终端 + 状态行提示；返回 router 的动作。 */
    static Runnable create(ChatScreen chatScreen, Supplier<ToolkitRunner> runner) {
        return create(chatScreen, runner, null);
    }

    /** 生产装配（L7 W6：SIGCONT 后重报 OSC 7577 恢复命令）。 */
    static Runnable create(ChatScreen chatScreen, Supplier<ToolkitRunner> runner,
                           Runnable onResume) {
        var controller = new SuspendController(new JdkPosixSignals(),
            new TuiTerminalSuspendSupport(runner), chatScreen::appendSystemText, onResume);
        return controller::suspend;
    }

    /** 挂起：仅在终端拥有期内执行；重入静默返回。 */
    void suspend() {
        if (!gateway.supported()) {
            if (status != null) {
                status.accept(WINDOWS_MESSAGE);
            }
            return;
        }
        if (suspended) {
            return;
        }
        suspended = true;
        keepAlive.acquire();
        long previous = 0L;
        boolean ignored = false;
        try {
            previous = gateway.ignoreSigint();
            ignored = true;
            terminal.restore();
            gateway.stopProcessGroup();
            terminal.resume();
            gateway.restoreSigint(previous);
            onResume.run();   // pi SIGCONT once：programResume?.reportAgain()
        } catch (RuntimeException | Error error) {
            if (ignored) {
                try {
                    gateway.restoreSigint(previous);
                } catch (RuntimeException ignoredError) {
                    // 逆序清理：保留原异常。
                }
            }
            try {
                terminal.resume();
            } catch (RuntimeException ignoredError) {
                // 逆序清理：保留原异常。
            }
            throw error;
        } finally {
            keepAlive.release();
            suspended = false;
        }
    }
}
