package com.pijava.tui.app;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.util.Locale;

/**
 * B297（K12）：JDK 25 FFM 绑定 libc 的 {@code kill}/{@code signal}。
 *
 * <p>{@code stopProcessGroup()} 调 {@code kill(0, SIGTSTP)} 停整个进程组
 * （pi {@code process.kill(0, "SIGTSTP")} 对位）；{@code kill} 在收到
 * {@code SIGCONT} 后自然返回，等价 pi 的 SIGCONT once 恢复点。SIGTSTP 号
 * 平台相关：Linux 20、macOS/BSD 18。</p>
 */
final class JdkPosixSignals implements SignalGateway {

    private static final int SIGINT = 2;
    private static final long SIG_IGN = 1L;
    private static final String[] LIBC = {"c", "libc.so.6", "/usr/lib/libSystem.B.dylib"};

    private final Arena arena = Arena.ofAuto();
    private final int sigTstp;
    private final boolean windows;
    private MethodHandle kill;
    private MethodHandle signal;
    private boolean attempted;
    private boolean ready;

    JdkPosixSignals() {
        this(System.getProperty("os.name", ""));
    }

    JdkPosixSignals(String osName) {
        String name = osName.toLowerCase(Locale.ROOT);
        windows = name.contains("windows");
        sigTstp = name.contains("mac") || name.contains("darwin") ? 18 : 20;
    }

    @Override
    public synchronized boolean supported() {
        if (!attempted) {
            attempted = true;
            ready = !windows && init();
        }
        return ready;
    }

    @Override
    public long ignoreSigint() {
        requireReady();
        try {
            var previous = (MemorySegment) signal.invoke(SIGINT, MemorySegment.ofAddress(SIG_IGN));
            return previous.address();
        } catch (Throwable error) {
            throw new IllegalStateException("signal(SIGINT, SIG_IGN) failed", error);
        }
    }

    @Override
    public void restoreSigint(long previous) {
        requireReady();
        try {
            signal.invoke(SIGINT, MemorySegment.ofAddress(previous));
        } catch (Throwable error) {
            throw new IllegalStateException("signal(SIGINT, previous) failed", error);
        }
    }

    @Override
    public void stopProcessGroup() {
        requireReady();
        try {
            int rc = (int) kill.invoke(0, sigTstp);
            if (rc != 0) {
                throw new IllegalStateException("kill(0, SIGTSTP) failed (rc=" + rc + ")");
            }
        } catch (RuntimeException error) {
            throw error;
        } catch (Throwable error) {
            throw new IllegalStateException("kill(0, SIGTSTP) failed", error);
        }
    }

    private void requireReady() {
        if (!supported()) {
            throw new IllegalStateException("POSIX signals are not available on this platform");
        }
    }

    private boolean init() {
        var linker = Linker.nativeLinker();
        for (String library : LIBC) {
            try {
                SymbolLookup lookup = SymbolLookup.libraryLookup(library, arena);
                var killSymbol = lookup.find("kill");
                var signalSymbol = lookup.find("signal");
                if (killSymbol.isEmpty() || signalSymbol.isEmpty()) {
                    continue;
                }
                kill = linker.downcallHandle(killSymbol.get(), FunctionDescriptor.of(
                    ValueLayout.JAVA_INT, ValueLayout.JAVA_INT, ValueLayout.JAVA_INT));
                signal = linker.downcallHandle(signalSymbol.get(), FunctionDescriptor.of(
                    ValueLayout.ADDRESS, ValueLayout.JAVA_INT, ValueLayout.ADDRESS));
                return true;
            } catch (RuntimeException ignored) {
                // 该候选库不可用，试下一个。
            }
        }
        return false;
    }
}
