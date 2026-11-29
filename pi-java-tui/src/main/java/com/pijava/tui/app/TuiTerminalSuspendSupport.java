package com.pijava.tui.app;

import java.io.IOException;
import java.util.function.Supplier;

import dev.tamboui.toolkit.app.ToolkitRunner;

/**
 * B297（K12）：经 TamboUI {@code Backend} 交出/取回终端。{@code runner} 在
 * {@code PiTuiApp.start} 前为空（inline 模式也无 runner）⇒ 两臂 no-op。
 */
final class TuiTerminalSuspendSupport implements TerminalSuspendSupport {

    private final Supplier<ToolkitRunner> runner;

    TuiTerminalSuspendSupport(Supplier<ToolkitRunner> runner) {
        this.runner = runner;
    }

    @Override
    public void restore() {
        var current = runner.get();
        if (current == null) {
            return;
        }
        try {
            var backend = current.tuiRunner().backend();
            backend.disableRawMode();
            backend.leaveAlternateScreen();
            backend.showCursor();
            backend.flush();
        } catch (IOException error) {
            throw new IllegalStateException("suspend: terminal restore failed", error);
        }
    }

    @Override
    public void resume() {
        var current = runner.get();
        if (current == null) {
            return;
        }
        try {
            var backend = current.tuiRunner().backend();
            backend.enterAlternateScreen();
            backend.enableRawMode();
            backend.flush();
        } catch (IOException error) {
            throw new IllegalStateException("suspend: terminal resume failed", error);
        }
    }
}
