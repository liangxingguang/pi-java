package com.pijava.tui.app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * B297（K12）：挂起编排顺序、异常逆序清理、重入与 Windows 提示
 * （pi {@code handleCtrlZ} interactive-mode.ts:4677-4712 对位）。
 */
class SuspendControllerTest {

    private final List<String> calls = new ArrayList<>();
    private boolean supported = true;
    private boolean reenter;
    private boolean failRestore;
    private boolean failKill;
    private SuspendController controller;

    private SuspendController controller(List<String> status) {
        SignalGateway gateway = new SignalGateway() {
            @Override
            public boolean supported() {
                calls.add("supported");
                return supported;
            }

            @Override
            public long ignoreSigint() {
                calls.add("ignoreSigint");
                return 7L;
            }

            @Override
            public void restoreSigint(long previous) {
                calls.add("restoreSigint:" + previous);
            }

            @Override
            public void stopProcessGroup() {
                calls.add("stopProcessGroup");
                if (reenter) {
                    controller.suspend();
                }
                if (failKill) {
                    throw new IllegalStateException("kill failed");
                }
            }
        };
        TerminalSuspendSupport terminal = new TerminalSuspendSupport() {
            @Override
            public void restore() {
                calls.add("restore");
                if (failRestore) {
                    throw new IllegalStateException("restore failed");
                }
            }

            @Override
            public void resume() {
                calls.add("resume");
            }
        };
        return new SuspendController(gateway, terminal, status::add);
    }

    @Test
    void suspendRunsTerminalHandoffAroundProcessGroupStop() {
        controller = controller(new ArrayList<>());
        controller.suspend();

        assertThat(calls).containsExactly(
            "supported", "ignoreSigint", "restore", "stopProcessGroup",
            "resume", "restoreSigint:7");
    }

    @Test
    void unsupportedPlatformOnlyShowsStatusMessage() {
        var status = new ArrayList<String>();
        supported = false;
        controller = controller(status);
        controller.suspend();

        assertThat(calls).containsExactly("supported");
        assertThat(status).containsExactly(SuspendController.WINDOWS_MESSAGE);
    }

    @Test
    void killFailureRestoresSigintAndTerminalBeforeRethrowing() {
        failKill = true;
        controller = controller(new ArrayList<>());

        assertThatThrownBy(() -> controller.suspend())
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("kill failed");
        assertThat(calls).containsExactly(
            "supported", "ignoreSigint", "restore", "stopProcessGroup",
            "restoreSigint:7", "resume");
    }

    @Test
    void restoreFailureStillRestoresSigintAndTerminal() {
        failRestore = true;
        controller = controller(new ArrayList<>());

        assertThatThrownBy(() -> controller.suspend())
            .isInstanceOf(IllegalStateException.class);
        assertThat(calls).containsExactly(
            "supported", "ignoreSigint", "restore", "restoreSigint:7", "resume");
    }

    @Test
    void reentrantSuspendDoesNotStopProcessGroupTwice() {
        reenter = true;
        controller = controller(new ArrayList<>());
        controller.suspend();

        assertThat(calls.stream().filter("stopProcessGroup"::equals)).hasSize(1);
        assertThat(calls.stream().filter("ignoreSigint"::equals)).hasSize(1);
        assertThat(calls.stream().filter("resume"::equals)).hasSize(1);
        assertThat(calls.stream().filter("restoreSigint:7"::equals)).hasSize(1);
    }
}
