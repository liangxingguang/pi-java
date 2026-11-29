package com.pijava.tui.app;

/**
 * B297（K12）：{@code Ctrl+Z} 挂起所需的最小 POSIX 信号面。实现走 FFM，
 * 测试注入 fake 以避免真的停掉测试 JVM。
 */
interface SignalGateway {

    /** 当前平台是否可挂起（原生 Windows 为 false）。 */
    boolean supported();

    /** 忽略 {@code SIGINT}，返回旧 disposition 句柄。 */
    long ignoreSigint();

    /** 恢复 {@code SIGINT} 旧 disposition。 */
    void restoreSigint(long previous);

    /** 向整个进程组发 {@code SIGTSTP}（pi {@code kill(0, ...)} 对位）。 */
    void stopProcessGroup();
}
