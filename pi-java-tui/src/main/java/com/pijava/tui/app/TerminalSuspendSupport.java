package com.pijava.tui.app;

/** B297（K12）：挂起前后的终端所有权切换（pi {@code ui.stop()}/{@code ui.start()} 对位）。 */
interface TerminalSuspendSupport {

    /** 交出终端：退出 raw/alternate 屏并复显光标（pi {@code ui.stop()}）。 */
    void restore();

    /** 取回终端：重进 alternate/raw 并让下一 tick 重绘（pi {@code ui.start()}）。 */
    void resume();
}
