package com.pijava.tui.app;

import java.util.concurrent.CountDownLatch;

/**
 * B297（K12）：挂起期间的 JVM 保活。pi 用 {@code setInterval(2**30)} 防止
 * Node 在停止后无 ref'ed handle 而提前退出；JVM 侧以非守护线程等价兜底，
 * 恢复路径（{@code finally}）必定释放。
 */
final class SuspendKeepAlive {

    private CountDownLatch latch;
    private Thread thread;

    synchronized void acquire() {
        if (thread != null) {
            return;
        }
        var current = new CountDownLatch(1);
        latch = current;
        thread = new Thread(() -> {
            try {
                current.await();
            } catch (InterruptedException error) {
                Thread.currentThread().interrupt();
            }
        }, "pi-java-suspend-keepalive");
        thread.setDaemon(false);
        thread.start();
    }

    synchronized void release() {
        if (thread == null) {
            return;
        }
        latch.countDown();
        thread = null;
        latch = null;
    }
}
